package com.george.w27wall;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * Плавающая панель вкладок.
 *  - Активная вкладка — хромированная капсула со сферой и переливающимся кольцом.
 *  - Подпись появляется при переходе и через пару секунд сворачивается — остаётся только иконка.
 *  - Капсула «перетекает» к новой вкладке: передний край летит быстрее заднего, капсула вытягивается.
 *  - Зажми панель и веди пальцем влево-вправо — выбор переезжает под палец, с лёгкой вибрацией.
 */
final class DockView extends FrameLayout {

    interface Listener { void onSelect(int index); }

    private static final long LABEL_HOLD_MS = 1800;

    private final int[] icons;
    private final String[] labels;
    private final ImageView[] iconViews;
    private final Glass.OrbView orb;
    private final TextView label;
    private final Drawable track, pill;
    private final int slot, pad, orbSize, labelGap;
    private Listener listener;

    private int active;
    private float head, tail;            // позиция переднего и заднего края капсулы, в номерах вкладок
    private float expand;                // 0..1 — насколько раскрыта подпись
    private int labelW;
    private ValueAnimator headAnim, tailAnim, expandAnim;
    private float labelAlpha = 1f;
    private ValueAnimator alphaAnim;
    /** Сворачивание в два шага: подпись гаснет, затем капсула сжимается до сферы. */
    private final Runnable collapse = () -> fadeLabel(0f, 120, () -> animateExpand(0f, 280));

    // жест «зажал и веди»
    private boolean scrubbing;
    private float downX;
    private int scrubIndex = -1;
    private final int touchSlop;

    DockView(Context c, int[] icons, String[] labels, int initial) {
        super(c);
        this.icons = icons;
        this.labels = labels;
        slot = Glass.dp(c, 58);
        pad = Glass.dp(c, 6);
        orbSize = Glass.dp(c, 44);
        labelGap = Glass.dp(c, 12);
        touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();
        setWillNotDraw(false);
        setClipChildren(false);
        track = Glass.chrome(c, Glass.dp(c, 34), false);
        pill = Glass.chrome(c, Glass.dp(c, 28), true);
        setElevation(Glass.dp(c, 14));

        iconViews = new ImageView[icons.length];
        for (int i = 0; i < icons.length; i++) {
            ImageView iv = new ImageView(c);
            final int target=i;
            iv.setContentDescription(labels[i]);
            iv.setFocusable(true);iv.setSelected(i==initial);
            iv.setAccessibilityDelegate(new View.AccessibilityDelegate(){
                @Override public void onInitializeAccessibilityNodeInfo(View v,android.view.accessibility.AccessibilityNodeInfo info){
                    super.onInitializeAccessibilityNodeInfo(v,info);
                    info.setClassName("android.widget.Button");info.setClickable(true);
                    info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
                }
                @Override public boolean performAccessibilityAction(View v,int action,android.os.Bundle b){
                    if(action==android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK){
                        select(target);if(listener!=null)listener.onSelect(target);return true;
                    }
                    return super.performAccessibilityAction(v,action,b);
                }
            });
            iv.setImageResource(icons[i]);
            iv.setAlpha(0.7f);
            addView(iv, new LayoutParams(Glass.dp(c, 24), Glass.dp(c, 24), Gravity.TOP | Gravity.START));
            iconViews[i] = iv;
        }
        orb = new Glass.OrbView(c, icons[initial], true);
        addView(orb, new LayoutParams(orbSize, orbSize, Gravity.TOP | Gravity.START));
        label = Glass.text(c, labels[initial], 16, Glass.WHITE, false);
        label.setSingleLine(true);
        label.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        orb.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(label, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START));

        active = initial;
        head = tail = initial;
        measureLabel();
        expand = 1f;
        postDelayed(collapse, LABEL_HOLD_MS);
    }

    void setListener(Listener l) { listener = l; }

    // ---------- значок «есть новое» ----------
    private boolean[] badges;
    private final android.graphics.Paint badgePaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

    /** Точка-уведомление над вкладкой (например, «доступно обновление» у «Настроек»). */
    void setBadge(int index, boolean on) {
        if (badges == null) badges = new boolean[icons.length];
        if (badges[index] == on) return;
        badges[index] = on;
        invalidate();
    }

    int getActive() { return active; }

    /** Переключить вкладку с анимацией (сама панель не вызывает listener). */
    /**
     * Переключить вкладку. Порядок, чтобы ничего не «тянулось» криво:
     * 1) подпись старой вкладки гаснет, капсула сжимается до сферы (иконки встают на место);
     * 2) сфера перетекает к новой вкладке;
     * 3) на месте раскрывается подпись новой вкладки.
     */
    void select(int index) {
        if (index == active) { showLabelBriefly(); return; }
        removeCallbacks(collapse);
        removeCallbacks(reveal);
        active = index;
        for(int i=0;i<iconViews.length;i++)iconViews[i].setSelected(i==index);
        orb.setIcon(icons[index]);
        fadeLabel(0f, 70, null);
        animateExpand(0f, 120);
        animateEdge(true, index, 280, new PathInterpolator(0.3f, 0f, 0.1f, 1f));
        animateEdge(false, index, 360, new PathInterpolator(0.5f, 0f, 0.2f, 1f));
        postDelayed(reveal, 170);                       // подпись — чуть раньше, чем сфера доедет
    }

    private final Runnable reveal = this::doReveal;

    private void doReveal() {
        label.setText(labels[active]);
        measureLabel();
        showLabelBriefly();
    }

    private void showLabelBriefly() {
        removeCallbacks(collapse);
        animateExpand(1f, 200);
        fadeLabel(1f, 150, null);
        postDelayed(collapse, LABEL_HOLD_MS);
    }

    private void fadeLabel(float to, long dur, Runnable end) {
        if (alphaAnim != null) alphaAnim.cancel();
        ValueAnimator a = ValueAnimator.ofFloat(labelAlpha, to);
        a.setDuration(dur);
        a.addUpdateListener(v -> { labelAlpha = (float) v.getAnimatedValue(); label.setAlpha(labelAlpha); });
        if (end != null) a.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator x) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator x) { if (!cancelled) end.run(); }
        });
        a.start();
        alphaAnim = a;
    }

    // ---------- анимации ----------

    private void animateEdge(boolean isHead, int to, long dur, android.animation.TimeInterpolator interp) {
        ValueAnimator old = isHead ? headAnim : tailAnim;
        if (old != null) old.cancel();
        float from = isHead ? head : tail;
        ValueAnimator a = ValueAnimator.ofFloat(from, to);
        a.setDuration(dur);
        a.setInterpolator(interp);
        a.addUpdateListener(v -> {
            if (isHead) head = (float) v.getAnimatedValue(); else tail = (float) v.getAnimatedValue();
            layoutChildrenNow();
            invalidate();
        });
        a.start();
        if (isHead) headAnim = a; else tailAnim = a;
    }

    private void animateExpand(float to, long dur) {
        if (expandAnim != null) expandAnim.cancel();
        ValueAnimator a = ValueAnimator.ofFloat(expand, to);
        a.setDuration(dur);
        a.setInterpolator(new DecelerateInterpolator(1.6f));
        a.addUpdateListener(v -> {
            expand = (float) v.getAnimatedValue();
            requestLayout();
            invalidate();
        });
        a.start();
        expandAnim = a;
    }

    private void measureLabel() {
        label.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        labelW = label.getMeasuredWidth() + labelGap + Glass.dp(getContext(), 10);
    }

    // ---------- геометрия ----------

    private float extra() { return labelW * expand; }

    /** Левая граница вкладки i (дробная — для промежуточных положений). */
    private float slotLeft(float i) {
        float x = pad + i * slot;
        float e = extra();
        if (i > active) x += e * Math.min(1f, i - active);
        return x;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = Math.round(pad * 2 + icons.length * slot + extra());
        int h = pad * 2 + Glass.dp(getContext(), 50);
        for (int i = 0; i < getChildCount(); i++) {
            View ch = getChildAt(i);
            LayoutParams lp = (LayoutParams) ch.getLayoutParams();
            ch.measure(lp.width > 0 ? MeasureSpec.makeMeasureSpec(lp.width, MeasureSpec.EXACTLY)
                            : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                    lp.height > 0 ? MeasureSpec.makeMeasureSpec(lp.height, MeasureSpec.EXACTLY)
                            : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        layoutChildrenNow();
    }

    private void layoutChildrenNow() {
        int h = getHeight() > 0 ? getHeight() : getMeasuredHeight();
        int cy = h / 2;
        for (int i = 0; i < iconViews.length; i++) {
            ImageView iv = iconViews[i];
            int w = iv.getMeasuredWidth();
            int x = Math.round(slotLeft(i) + (slot - w) / 2f);
            iv.layout(x, cy - w / 2, x + w, cy + w / 2);
            // иконка под капсулой прячется — её показывает сфера
            float d = Math.abs(i - head);
            iv.setAlpha(d < 0.5f ? 0f : 0.7f);
        }
        float px = pillLeft();
        int ox = Math.round(headSlotLeft() + (slot - orbSize) / 2f);
        orb.layout(ox, cy - orbSize / 2, ox + orbSize, cy + orbSize / 2);
        int lx = ox + orbSize + labelGap;
        int lw = label.getMeasuredWidth(), lh = label.getMeasuredHeight();
        label.layout(lx, cy - lh / 2, lx + lw, cy + lh / 2);
        label.setAlpha(labelAlpha);
    }

    private float headSlotLeft() { return slotLeft(head); }

    private float pillLeft() { return Math.min(slotLeft(head), slotLeft(tail)); }

    @Override
    protected void dispatchDraw(Canvas c) {
        int h = getHeight();
        track.setBounds(0, 0, getWidth(), h);
        track.draw(c);
        float left = Math.min(slotLeft(head), slotLeft(tail)) + Glass.dp(getContext(), 1);
        float right = Math.max(slotLeft(head), slotLeft(tail)) + slot + extra() - Glass.dp(getContext(), 1);
        int inset = pad - Glass.dp(getContext(), 2);
        pill.setBounds(Math.round(left), inset, Math.round(right), h - inset);
        pill.draw(c);
        super.dispatchDraw(c);
        if (badges != null) {
            int cy = h / 2;
            float r = Glass.dp(getContext(), 4.5f), ring = Glass.dp(getContext(), 2f);
            for (int i = 0; i < badges.length; i++) {
                if (!badges[i]) continue;
                boolean onOrb = Math.abs(i - head) < 0.5f;
                float x, y;
                if (onOrb) {
                    float ox = headSlotLeft() + (slot - orbSize) / 2f;
                    x = ox + orbSize * 0.84f;
                    y = cy - orbSize * 0.36f;
                } else {
                    x = slotLeft(i) + slot / 2f + Glass.dp(getContext(), 11);
                    y = cy - Glass.dp(getContext(), 11);
                }
                badgePaint.setShadowLayer(0, 0, 0, 0);
                badgePaint.setColor(0xFF050506);
                c.drawCircle(x, y, r + ring, badgePaint);
                badgePaint.setShadowLayer(Glass.dp(getContext(), 4), 0, 0, 0x99FFFFFF);
                badgePaint.setColor(0xFFFFFFFF);
                c.drawCircle(x, y, r, badgePaint);
            }
        }
    }

    /** Подпись рисуется только внутри капсулы — никогда не вылезает за её край. */
    @Override
    protected boolean drawChild(Canvas c, View child, long time) {
        if (child != label) return super.drawChild(c, child, time);
        c.save();
        c.clipRect(pill.getBounds().left, 0, pill.getBounds().right - Glass.dp(getContext(), 8), getHeight());
        boolean r = super.drawChild(c, child, time);
        c.restore();
        return r;
    }

    // ---------- жест ----------

    private int indexAt(float x) {
        for (int i = icons.length - 1; i >= 0; i--) if (x >= slotLeft(i)) return i;
        return 0;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                scrubbing = false;
                scrubIndex = active;
                getParent().requestDisallowInterceptTouchEvent(true);
                animate().scaleX(0.97f).scaleY(0.97f).setDuration(100).start();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!scrubbing && Math.abs(e.getX() - downX) > touchSlop) scrubbing = true;
                if (scrubbing) {
                    int i = indexAt(e.getX());
                    if (i != scrubIndex) {
                        scrubIndex = i;
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        select(i);
                        if (listener != null) listener.onSelect(i);
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
                animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                if (!scrubbing) {
                    int i = indexAt(e.getX());
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    select(i);
                    if (listener != null) listener.onSelect(i);
                }
                scrubbing = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                animate().scaleX(1f).scaleY(1f).setDuration(180).start();
                scrubbing = false;
                return true;
        }
        return super.onTouchEvent(e);
    }
}
