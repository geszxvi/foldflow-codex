package com.george.w27wall;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Плавное раскрытие/сворачивание и смена содержимого. Содержимое всегда меряется в полный рост
 * и не сжимается — меняется только высота «окошка», лишнее обрезается. Поэтому при анимации
 * ничего внутри не деформируется и не перескакивает.
 */
final class SmoothBox extends FrameLayout {

    private boolean open = true;
    private int fromH;
    private float t = 1f;
    private ValueAnimator anim;
    // мягкий разгон и долгое плавное торможение — раскрытие читается глазом, без «щелчка»
    private static final android.view.animation.Interpolator EASE = new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f);
    static final int OPEN_MS = 520, CLOSE_MS = 440;

    SmoothBox(Context c) {
        super(c);
        setClipChildren(true);
        setClipToPadding(true);
    }

    boolean isOpen() { return open; }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws);
        int ch = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            LayoutParams lp = (LayoutParams) v.getLayoutParams();
            v.measure(getChildMeasureSpec(ws, getPaddingLeft() + getPaddingRight(), lp.width),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            ch = Math.max(ch, v.getMeasuredHeight());
        }
        int target = open && ch > 0 ? ch + getPaddingTop() + getPaddingBottom() : 0;
        int h = anim != null ? Math.round(fromH + (target - fromH) * t) : target;
        setMeasuredDimension(w, Math.max(0, h));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t0, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View v = getChildAt(i);
            if (v.getVisibility() == GONE) continue;
            int x = getPaddingLeft(), y = getPaddingTop();
            v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
        }
    }

    private void morph(int dur, Runnable end) {
        if (anim != null) { anim.removeAllListeners(); anim.cancel(); }
        fromH = getHeight();
        t = 0f;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(dur);
        anim.setInterpolator(EASE);
        anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); requestLayout(); });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                anim = null;
                t = 1f;
                requestLayout();
                if (end != null) end.run();
            }
        });
        requestLayout();
        anim.start();
    }

    /** Открыть или закрыть (по желанию — с анимацией). */
    void setOpen(boolean o, boolean animate) {
        if (o == open && anim == null) return;
        open = o;
        View c = getChildCount() > 0 ? getChildAt(0) : null;
        if (!animate || !isLaidOut()) {
            if (anim != null) { anim.removeAllListeners(); anim.cancel(); anim = null; }
            if (c != null) c.setAlpha(1f);
            requestLayout();
            return;
        }
        if (c != null) {
            c.animate().cancel();
            if (o) {                                      // содержимое проявляется чуть позже начала раскрытия и слегка «всплывает»
                c.setTranslationY(-dp(10));
                c.animate().alpha(1f).translationY(0f).setStartDelay(90).setDuration(OPEN_MS - 60).setInterpolator(EASE).start();
            } else {
                c.animate().alpha(0f).translationY(-dp(8)).setStartDelay(0).setDuration(CLOSE_MS - 120).setInterpolator(EASE).start();
            }
        }
        morph(o ? OPEN_MS : CLOSE_MS, () -> { if (c != null && open) { c.setAlpha(1f); c.setTranslationY(0f); } });
    }

    /** Сменить содержимое: старое гаснет, высота плавно подстраивается под новое, новое проявляется. */
    void swap(View next) {
        View cur = getChildCount() > 0 ? getChildAt(0) : null;
        if (next == null) { setOpen(false, true); return; }
        if (cur == next && open) return;
        Runnable put = () -> {
            removeAllViews();
            if (next.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup) next.getParent()).removeView(next);
            next.setAlpha(0f);
            addView(next, new LayoutParams(-1, -2));
            open = true;
            morph(OPEN_MS - 40, null);
            next.animate().cancel();
            next.setTranslationY(-dp(10));
            next.animate().alpha(1f).translationY(0f).setStartDelay(80).setDuration(OPEN_MS - 80).setInterpolator(EASE).start();
        };
        if (cur != null && open && getHeight() > 0) {
            cur.animate().cancel();
            cur.animate().alpha(0f).setDuration(170).setInterpolator(EASE).withEndAction(put).start();
        } else put.run();
    }
}
