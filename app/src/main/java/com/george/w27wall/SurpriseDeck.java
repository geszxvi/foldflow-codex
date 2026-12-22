package com.george.w27wall;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * «Находки»: поверх «Моих обоев» (страница слегка затемнена и остаётся видна) — одна стеклянная плашка:
 * сверху «‹ Находки», в центре карточка с парой, снизу «Пропустить · счётчик · Нравится».
 * Свайп вправо — «Нравится» (в «Мои обои»), влево — «Пропустить». Нажатие на карточку — окно «Применить».
 * За один раз — пять находок, потом плашка закрывается.
 */
final class SurpriseDeck {

    static final int LIMIT = 5;

    private final DiscoverPart host;
    private final Dialog d;
    private final View dim;
    private final FrameLayout shell;        // плашка + кромка поверх неё
    private final FrameLayout stage;        // место для карточки
    private final Glass.RingBorder ring;    // переливающаяся кромка — загорается при «Нравится»
    private Dots dots;
    private View card;
    private Lib.Item cur, next;
    private Bitmap[] curBm;
    private boolean loadingNext, closed;
    private int W, H, shown, decided, liked;
    private final java.util.Map<String, Bitmap[]> pics = new java.util.HashMap<>();

    static void open(DiscoverPart host) { new SurpriseDeck(host); }

    private SurpriseDeck(DiscoverPart a) {
        host = a;
        measure();
        d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        FrameLayout root = new FrameLayout(a);
        root.setClipChildren(false);
        dim = new View(a);
        dim.setBackgroundColor(0x59000000);              // лёгкое затемнение: «Мои обои» остаются видны
        dim.setAlpha(0f);
        dim.setOnClickListener(v -> dismiss());          // нажатие мимо плашки — закрыть
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout panel = new LinearLayout(a);
        // кромку меряем точно по плашке в каждом проходе (иначе Android берёт старый замер, и она отстаёт)
        shell = new FrameLayout(a) {
            @Override protected void onMeasure(int ws, int hs) {
                super.onMeasure(ws, hs);
                if (ring != null) ring.measure(
                        View.MeasureSpec.makeMeasureSpec(panel.getMeasuredWidth(), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(panel.getMeasuredHeight(), View.MeasureSpec.EXACTLY));
            }
        };
        shell.setClipChildren(false);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setClipChildren(false);
        panel.setClickable(true);                        // нажатие по плашке не закрывает окно
        int pp = Glass.dp(a, 14);
        panel.setPadding(pp, Glass.dp(a, 8), pp, Glass.dp(a, 6));
        panel.setBackground(glassBg(Glass.dp(a, 30)));

        // шапка: ‹ слева, «Находки» по центру
        FrameLayout head = new FrameLayout(a);
        View back = iconBtn(R.drawable.ic_back, null, 24);
        head.addView(back, new FrameLayout.LayoutParams(Glass.dp(a, 44), Glass.dp(a, 44), Gravity.START | Gravity.CENTER_VERTICAL));
        back.setOnClickListener(v -> dismiss());
        TextView title = Glass.text(a, L.t("Находки"), 17, Glass.WHITE, true);
        head.addView(title, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        panel.addView(head, new LinearLayout.LayoutParams(-1, Glass.dp(a, 44)));

        // карточка
        stage = new FrameLayout(a);
        stage.setClipChildren(false);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Glass.dp(a, 260), Glass.dp(a, 190));
        sl.topMargin = Glass.dp(a, 4);
        panel.addView(stage, sl);

        // низ: Пропустить · счётчик · Нравится
        LinearLayout bar = new LinearLayout(a);
        bar.setGravity(Gravity.CENTER);
        View no = iconBtn(R.drawable.ic_close, L.t("Пропустить"), 26);
        View yes = iconBtn(R.drawable.ic_heart, L.t("Нравится"), 26);
        bar.addView(no, new LinearLayout.LayoutParams(Glass.dp(a, 96), -2));
        bar.addView(counter(), new LinearLayout.LayoutParams(Glass.dp(a, 84), -2));
        bar.addView(yes, new LinearLayout.LayoutParams(Glass.dp(a, 96), -2));
        no.setOnClickListener(v -> decide(false));
        yes.setOnClickListener(v -> decide(true));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        bl.topMargin = Glass.dp(a, 6);
        panel.addView(bar, bl);

        shell.addView(panel, new FrameLayout.LayoutParams(-2, -2));
        ring = new Glass.RingBorder(a, Glass.dp(a, 30));
        ring.setAlpha(0f);
        ring.setActive(true);
        ring.follow = panel;                             // кромка меряется по плашке в том же проходе — не отстаёт
        shell.addView(ring, new FrameLayout.LayoutParams(-2, -2));
        root.addView(shell, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout(-1, -1);
            w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        host.onScreenChange = this::relayout;           // складывание/раскладывание — перестроить
        d.setOnDismissListener(x -> {
            closed = true;
            if (host.onScreenChange != null) host.onScreenChange = null;
            if (next != null && !next.kept) Lib.delete(host, next.id);   // подгруженный, но не показанный
            if (cur != null && !cur.kept) Lib.delete(host, cur.id);      // показанный, но без решения
            host.cleanSurprises(null);
            host.build();
        });
        d.show();

        // появление: затемнение проявляется, плашка выплывает из глубины
        dim.animate().alpha(1f).setDuration(240).start();
        shell.setAlpha(0f);
        shell.setScaleX(0.92f);
        shell.setScaleY(0.92f);
        shell.setTranslationY(Glass.dp(a, 24));
        shell.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0).setDuration(420)
                .setInterpolator(new DecelerateInterpolator(2f)).start();
        showLoading();
        fetch();
    }

    private void dismiss() {
        if (!d.isShowing() || closed) return;
        closed = true;
        dim.animate().alpha(0f).setDuration(200).start();
        shell.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).translationY(Glass.dp(host, 16)).setDuration(220)
                .withEndAction(() -> { if (d.isShowing()) d.dismiss(); }).start();
    }

    private void measure() {
        W = host.getResources().getDisplayMetrics().widthPixels;
        H = host.getResources().getDisplayMetrics().heightPixels;
    }

    /** Экран сменился (сложили/раскрыли): пересчитать размеры и перерисовать текущую карточку. */
    private void relayout() {
        if (closed) return;
        measure();
        if (cur != null && curBm != null) { Lib.Item it = cur; pics.put(it.id, curBm); cur = null; shown--; show(it); }
        else if (cur == null) showLoading();
    }

    // ---------------- загрузка ----------------

    private void fetch() {
        if (loadingNext || closed) return;
        if (shown + (next != null ? 1 : 0) >= LIMIT) return;   // больше, чем покажем, не грузим
        loadingNext = true;
        Bg.run(() -> {
            Lib.Item it = null;
            try { it = host.findSurprise(false); } catch (Throwable e) { Store.log(host, L.t("удиви меня: ") + e.getMessage()); }
            Bitmap[] bm = render(it);
            Lib.Item fit = it;
            host.runOnUiThread(() -> {
                loadingNext = false;
                if (closed) { if (fit != null) Lib.delete(host, fit.id); return; }
                if (fit == null) { if (cur == null) showError(); return; }
                pics.put(fit.id, bm);
                if (cur == null) show(fit); else next = fit;
            });
        });
    }

    /** Картинки для карточки: внешний и внутренний экраны (или один). */
    private Bitmap[] render(Lib.Item it) {
        if (it == null) return null;
        int side = Math.max(600, Math.min(W, H));
        Bitmap c = null, i = null;
        try { c = EditorThumb.renderItem(host, it, Store.COVER, side); } catch (Throwable ignored) { }
        try { if (Store.foldable(host)) i = EditorThumb.renderItem(host, it, Store.INNER, side); } catch (Throwable ignored) { }
        return new Bitmap[]{c, i};
    }

    private void showLoading() {
        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        Glass.OrbView orb = new Glass.OrbView(host, R.drawable.ic_dice, true);
        col.addView(orb, new LinearLayout.LayoutParams(Glass.dp(host, 56), Glass.dp(host, 56)));
        TextView t = Glass.text(host, L.t("Ищем что-нибудь красивое…"), 14, Glass.TEXT_2, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Glass.dp(host, 12), 0, 0);
        col.addView(t, new LinearLayout.LayoutParams(-1, -2));
        FrameLayout box = new FrameLayout(host);
        box.addView(col, new FrameLayout.LayoutParams(-1, -1));
        swapCard(box, Glass.dp(host, 260), Glass.dp(host, 190));
    }

    private void showError() {
        TextView t = Glass.text(host, L.t("Не удалось найти обои. Проверьте интернет и попробуйте ещё раз."), 14, Glass.TEXT_2, false);
        t.setGravity(Gravity.CENTER);
        FrameLayout box = new FrameLayout(host);
        box.addView(t, new FrameLayout.LayoutParams(-1, -1));
        box.setOnClickListener(v -> { showLoading(); fetch(); });
        swapCard(box, Glass.dp(host, 260), Glass.dp(host, 190));
    }

    // ---------------- карточка ----------------

    /** Индикатор свайпа в центре карточки: стеклянный круг со значком и подписью. */
    private static final class Cue { View box; ImageView icon; TextView label; }

    private void show(Lib.Item it) {
        cur = it;
        shown++;
        if (dots != null) dots.set(decided, shown);
        Bitmap[] bm = pics.remove(it.id);
        curBm = bm;

        // экраны рядом, в настоящих пропорциях; плашка не шире 88% экрана, картинки не выше половины
        float ac = Store.aspect(host, Store.COVER), ai = Store.aspect(host, Store.INNER);
        boolean two = bm != null && bm[0] != null && bm[1] != null;
        int availW = Math.min(Math.round(W * 0.88f), Glass.dp(host, 620)) - 2 * Glass.dp(host, 14);
        int availH = Math.round(H * 0.5f);
        int gap = Glass.dp(host, 8);
        int h = two ? Math.min(availH, Math.round((availW - gap) / (ac + ai))) : Math.min(availH, Math.round(availW / ac));
        int contentW = two ? Math.round(h * (ac + ai)) + gap : Math.round(h * ac);

        LinearLayout col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout screens = new LinearLayout(host);
        screens.setGravity(Gravity.CENTER);
        for (int k = 0; k < 2; k++) {
            Bitmap b = bm == null ? null : bm[k];
            if (b == null) continue;
            ImageView iv = new ImageView(host);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setImageBitmap(b);
            Glass.roundClip(iv, Glass.dp(host, k == 0 ? 14 : 12));
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(Math.round(h * (k == 0 ? ac : ai)), h);
            if (k == 1 && two) il.leftMargin = gap;
            screens.addView(iv, il);
        }
        col.addView(screens);
        String topic = it.name.replace(L.t("Находка · "), "").replace(L.t("Сюрприз · "), "");
        boolean twin = it.cover != null && it.inner != null && !it.cover.src.equals(it.inner.src);
        TextView name = Glass.text(host, (twin ? L.t("Пара на тему «") : L.t("Обои на тему «")) + topic + "»", 14, Glass.TEXT_2, false);
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(0, Glass.dp(host, 10), 0, 0);
        col.addView(name, new LinearLayout.LayoutParams(contentW, -2));

        FrameLayout box = new FrameLayout(host);
        box.addView(col, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));

        // индикатор в центре картинок
        Cue cue = new Cue();
        LinearLayout cb = new LinearLayout(host);
        cb.setOrientation(LinearLayout.VERTICAL);
        cb.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout circle = new FrameLayout(host);
        android.graphics.drawable.GradientDrawable cg = new android.graphics.drawable.GradientDrawable();
        cg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        cg.setColor(0x8C101012);
        cg.setStroke(Glass.dp(host, 1), 0x66FFFFFF);
        circle.setBackground(cg);
        ImageView ic = Glass.icon(host, R.drawable.ic_heart_on, 30);
        circle.addView(ic, new FrameLayout.LayoutParams(Glass.dp(host, 30), Glass.dp(host, 30), Gravity.CENTER));
        cb.addView(circle, new LinearLayout.LayoutParams(Glass.dp(host, 76), Glass.dp(host, 76)));
        TextView lb = Glass.text(host, "", 14, Glass.WHITE, false);
        lb.setLetterSpacing(0.08f);
        lb.setShadowLayer(10, 0, 1, 0xCC000000);
        lb.setPadding(0, Glass.dp(host, 8), 0, 0);
        cb.addView(lb);
        cb.setAlpha(0f);
        FrameLayout.LayoutParams cbl = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        cbl.topMargin = Math.max(0, h / 2 - Glass.dp(host, 52));
        box.addView(cb, cbl);
        cue.box = cb; cue.icon = ic; cue.label = lb;
        box.setTag(cue);

        // точный размер по содержимому
        col.measure(View.MeasureSpec.makeMeasureSpec(contentW, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        attachSwipe(box);
        swapCard(box, contentW, col.getMeasuredHeight());
        fetch();                                         // следующая — заранее
    }

    /** Новая карточка мягко проявляется, плашка подстраивает размер. */
    private android.animation.ValueAnimator sizeAnim;

    /** Плашка плавно меняет размер настоящими проходами разметки — кромка и точки идут вместе с ней. */
    private void resizeStage(int w, int h) {
        ViewGroup.LayoutParams sl = stage.getLayoutParams();
        if (sizeAnim != null) sizeAnim.cancel();
        int w0 = sl.width, h0 = sl.height;
        if (w0 == w && h0 == h) return;
        if (!stage.isLaidOut()) { sl.width = w; sl.height = h; stage.setLayoutParams(sl); return; }
        sizeAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        sizeAnim.setDuration(320);
        sizeAnim.setInterpolator(new DecelerateInterpolator(1.6f));
        sizeAnim.addUpdateListener(an -> {
            float k = (float) an.getAnimatedValue();
            sl.width = Math.round(w0 + (w - w0) * k);
            sl.height = Math.round(h0 + (h - h0) * k);
            stage.setLayoutParams(sl);
        });
        sizeAnim.start();
    }

    private void swapCard(View box, int w, int h) {
        if (card != null && card.getParent() == stage) stage.removeView(card);   // загрузка или ошибка
        resizeStage(w, h);
        stage.addView(box, new FrameLayout.LayoutParams(w, h, Gravity.CENTER));
        box.setAlpha(0f);
        box.setScaleX(0.94f);
        box.setScaleY(0.94f);
        box.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(360)
                .setInterpolator(new DecelerateInterpolator(2f)).start();
        card = box;
    }

    // ---------------- свайп ----------------

    private void attachSwipe(View v) {
        float[] start = new float[2];
        boolean[] dragging = {false};
        VelocityTracker[] vt = {null};
        int slop = android.view.ViewConfiguration.get(host).getScaledTouchSlop();
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = e.getRawX(); start[1] = e.getRawY();
                    dragging[0] = false;
                    vt[0] = VelocityTracker.obtain();
                    vt[0].addMovement(e);
                    view.animate().cancel();
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    if (vt[0] != null) vt[0].addMovement(e);
                    float dx = e.getRawX() - start[0], dy = e.getRawY() - start[1];
                    if (!dragging[0] && Math.hypot(dx, dy) > slop) dragging[0] = true;
                    if (dragging[0]) drag(view, dx, dy * 0.3f);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float dx = e.getRawX() - start[0];
                    float vx = 0;
                    if (vt[0] != null) { vt[0].addMovement(e); vt[0].computeCurrentVelocity(1000); vx = vt[0].getXVelocity(); vt[0].recycle(); vt[0] = null; }
                    if (!dragging[0]) {
                        if (e.getActionMasked() == MotionEvent.ACTION_UP) openApply();
                        return true;
                    }
                    float fling = Glass.dp(host, 900);
                    if (dx > W * 0.25f || vx > fling) decide(true);
                    else if (dx < -W * 0.25f || vx < -fling) decide(false);
                    else springBack(view);
                    return true;
                }
            }
            return false;
        });
    }

    private final android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
    private final android.graphics.Paint layer = new android.graphics.Paint();

    private void drag(View v, float dx, float dy) {
        v.setTranslationX(dx);
        v.setTranslationY(dy);
        v.setRotation(dx / W * 12f);
        Object t = v.getTag();
        if (!(t instanceof Cue)) return;
        Cue c = (Cue) t;
        float k = Math.min(1f, Math.abs(dx) / (W * 0.22f));
        boolean like = dx > 0;
        c.icon.setImageResource(like ? R.drawable.ic_heart_on : R.drawable.ic_close);
        c.label.setText(like ? L.t("Нравится") : L.t("Пропустить"));
        c.box.setAlpha(k);
        c.box.setScaleX(0.7f + 0.3f * k);
        c.box.setScaleY(0.7f + 0.3f * k);
        ring.setAlpha(like ? k : 0f);                    // вправо — загорается кромка плашки
        float g = like ? 0f : k;                         // влево — карточка гаснет и сереет
        if (g > 0.01f) {
            cm.setSaturation(1f - 0.9f * g);
            layer.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
            if (v.getLayerType() != View.LAYER_TYPE_HARDWARE) v.setLayerType(View.LAYER_TYPE_HARDWARE, layer);
            else v.setLayerPaint(layer);
            v.setAlpha(1f - 0.35f * g);
        } else if (v.getLayerType() != View.LAYER_TYPE_NONE) {
            v.setLayerType(View.LAYER_TYPE_NONE, null);
            v.setAlpha(1f);
        }
    }

    private void springBack(View v) {
        Object t = v.getTag();
        if (t instanceof Cue) ((Cue) t).box.animate().alpha(0f).scaleX(0.7f).scaleY(0.7f).setDuration(180).start();
        ring.animate().alpha(0f).setDuration(200).start();
        v.setLayerType(View.LAYER_TYPE_NONE, null);
        v.animate().translationX(0).translationY(0).rotation(0).alpha(1f).setDuration(380)
                .setInterpolator(new OvershootInterpolator(1.4f)).start();
    }

    /** Решение по текущей карточке: true — нравится, false — пропустить. */
    private void decide(boolean keep) {
        if (cur == null || card == null) return;
        Lib.Item it = cur;
        if (keep && !saveFind(it)) { springBack(card); return; }
        View v = card;
        cur = null;
        curBm = null;
        card = null;
        v.setOnTouchListener(null);
        Object tg = v.getTag();
        if (tg instanceof Cue) {                         // нажали кнопку, а не свайпнули — показать индикатор
            Cue c = (Cue) tg;
            c.icon.setImageResource(keep ? R.drawable.ic_heart_on : R.drawable.ic_close);
            c.label.setText(keep ? L.t("Нравится") : L.t("Пропустить"));
            c.box.setAlpha(1f); c.box.setScaleX(1f); c.box.setScaleY(1f);
        }
        decided++;
        if (keep) liked++;
        if (dots != null) dots.set(decided, shown);
        if (keep) {
            ring.setAlpha(1f);
            ring.animate().alpha(0f).setStartDelay(260).setDuration(420).start();
            // «нравится»: карточка взлетает вправо и уменьшается, в центре вспыхивает сердце
            v.animate().translationX(W * 0.8f).translationY(-H * 0.14f).rotation(18f).scaleX(0.55f).scaleY(0.55f).alpha(0f)
                    .setDuration(420).setInterpolator(new AccelerateInterpolator(1.2f)).setListener(gone(v)).start();
            heartBurst();
        } else {
            ring.animate().alpha(0f).setDuration(150).start();
            // «пропустить»: карточка улетает влево и падает, слегка сжимаясь
            v.animate().translationX(-W * 0.9f).translationY(H * 0.1f).rotation(-24f).scaleX(0.9f).scaleY(0.9f).alpha(0f)
                    .setDuration(360).setInterpolator(new AccelerateInterpolator(1.4f)).setListener(gone(v)).start();
            String id = it.id;
            stage.postDelayed(() -> Lib.delete(host, id), 400);
        }
        v.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM);
        if (decided >= LIMIT) {                          // все пять просмотрены — плашка закрывается
            stage.postDelayed(() -> {
                if (closed) return;
                android.widget.Toast.makeText(host, liked == 0 ? L.t("Ничего не сохранено")
                        : L.t("Сохранено в «Мои обои»: ") + liked + L.t(" из ") + LIMIT, android.widget.Toast.LENGTH_SHORT).show();
                dismiss();
            }, 520);
            return;
        }
        stage.postDelayed(() -> {
            if (closed) return;
            if (next != null) { Lib.Item n = next; next = null; show(n); }
            else { showLoading(); fetch(); }
        }, 280);
    }

    private AnimatorListenerAdapter gone(View v) {
        return new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) { ViewGroup p = (ViewGroup) v.getParent(); if (p != null) p.removeView(v); }
        };
    }

    private void heartBurst() {
        ImageView h = new ImageView(host);
        h.setImageResource(R.drawable.ic_heart_on);
        int s = Glass.dp(host, 96);
        stage.addView(h, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        h.setScaleX(0.3f);
        h.setScaleY(0.3f);
        h.setAlpha(0f);
        h.animate().scaleX(1.2f).scaleY(1.2f).alpha(1f).setDuration(220).setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> h.animate().scaleX(1.6f).scaleY(1.6f).alpha(0f).setDuration(320).setListener(gone(h)).start()).start();
    }

    /** Нажатие на карточку — окно «Применить» с этими обоями (находка считается сохранённой). */
    private boolean saveFind(Lib.Item it) {
        it.kept = true;
        if (Lib.put(host, it)) return true;
        it.kept = false;
        Lib.saveError(host);
        return false;
    }

    private void openApply() {
        if (cur == null) return;
        Lib.Item it = cur;
        if (!saveFind(it)) return;
        cur = null;
        dismiss();
        host.openApply(it.id);
    }

    // ---------------- мелочи оформления ----------------

    /** Значок без круга, с подписью снизу (или без неё) — как кнопки в «Галерее». */
    private View iconBtn(int icon, String label, int sizeDp) {
        LinearLayout b = new LinearLayout(host);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, Glass.dp(host, 6), 0, Glass.dp(host, 6));
        ImageView iv = Glass.icon(host, icon, sizeDp);
        iv.setAlpha(0.9f);
        b.addView(iv, new LinearLayout.LayoutParams(Glass.dp(host, sizeDp), Glass.dp(host, sizeDp)));
        if (label != null) {
            TextView t = Glass.text(host, label, 12, Glass.TEXT_2, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Glass.dp(host, 6), 0, 0);
            b.addView(t, new LinearLayout.LayoutParams(-2, -2));
            b.setContentDescription(label);
        }
        b.setClickable(true);
        b.setOnTouchListener((v, ev) -> {
            int am = ev.getActionMasked();
            if (am == MotionEvent.ACTION_DOWN) {
                iv.animate().scaleX(0.8f).scaleY(0.8f).alpha(1f).setDuration(100).start();
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            } else if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL) {
                iv.animate().scaleX(1f).scaleY(1f).alpha(0.9f).setDuration(280).setInterpolator(new OvershootInterpolator(2.4f)).start();
            }
            return false;
        });
        return b;
    }

    /** Счётчик: пять точек (просмотренные — светлые, текущая — в кольце) и подпись «2 из 5». */
    private View counter() {
        LinearLayout b = new LinearLayout(host);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER_HORIZONTAL);
        b.setPadding(0, Glass.dp(host, 6), 0, Glass.dp(host, 6));
        dots = new Dots(host);
        b.addView(dots, new LinearLayout.LayoutParams(Glass.dp(host, 74), Glass.dp(host, 26)));
        b.addView(dots.label, new LinearLayout.LayoutParams(-2, -2));
        return b;
    }

    static final class Dots extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        final TextView label;
        private int done, current;
        Dots(android.content.Context c) {
            super(c);
            label = Glass.text(c, "", 12, Glass.TEXT_2, false);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, Glass.dp(c, 6), 0, 0);
            set(0, 0);
        }
        void set(int done, int shown) {
            this.done = done;
            current = Math.max(done, shown - 1);
            label.setText(Math.min(LIMIT, Math.max(1, shown)) + L.t(" из ") + LIMIT);
            invalidate();
        }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float r = Glass.dp(getContext(), 3f), cy = getHeight() / 2f;
            float pad = r * 2.1f + Glass.dp(getContext(), 1.2f);      // место под кольцо у крайних точек
            float step = (getWidth() - 2 * pad) / (LIMIT - 1);
            for (int i = 0; i < LIMIT; i++) {
                float cx = pad + step * i;
                p.setStyle(android.graphics.Paint.Style.FILL);
                p.setColor(i < done ? 0xE6FFFFFF : 0x40FFFFFF);
                c.drawCircle(cx, cy, r, p);
                if (i == current && i >= done) {
                    p.setStyle(android.graphics.Paint.Style.STROKE);
                    p.setStrokeWidth(Glass.dp(getContext(), 1.2f));
                    p.setColor(0xE6FFFFFF);
                    c.drawCircle(cx, cy, r * 2.1f, p);
                }
            }
        }
    }

    /** Полупрозрачное стекло с тонкой кромкой. */
    private android.graphics.drawable.Drawable glassBg(int r) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xB81C1C20, 0xC7101012});
        g.setCornerRadius(r);
        g.setStroke(Glass.dp(host, 1), 0x40FFFFFF);
        return g;
    }
}
