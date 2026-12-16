package com.george.w27wall;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Веер последних фото и видео с телефона, как в настройках обоев Samsung: центральная карточка крупнее,
 * боковые повёрнуты и уходят назад. Листается пальцем.
 * Нажатие на центральную — предпросмотр; долгое нажатие — выбрать две для пары (1 — внешний, 2 — внутренний);
 * последняя карточка — «Все фото».
 */
final class GalleryFan extends FrameLayout {
    interface Listener {
        void pick(Uri uri);
        void pair(Uri cover, Uri inner);
        void more();
        void selecting(int count);
    }

    private final List<FrameLayout> cards = new ArrayList<>();
    private final List<Uri> uris = new ArrayList<>();          // null — карточка «Все фото»
    private final List<TextView> badges = new ArrayList<>();
    private final List<Integer> sel = new ArrayList<>();
    private float pos;
    private final GestureDetector gd;
    private Listener listener;
    private android.animation.ValueAnimator settle;

    GalleryFan(Context c) {
        super(c);
        setClipChildren(false);
        setClipToPadding(false);
        setChildrenDrawingOrderEnabled(true);          // ближняя к центру карточка — сверху, без теней
        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { if (settle != null) settle.cancel(); return true; }
            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                getParent().requestDisallowInterceptTouchEvent(true);
                pos = Math.max(0, Math.min(cards.size() - 1, pos + dx / step()));
                layoutCards();
                return true;
            }
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                snapTo(Math.round(pos - vx / step() * 0.18f));
                return true;
            }
            @Override public void onLongPress(MotionEvent e) {
                if(!Store.foldable(getContext()))return;
                int hit = hitCard(e.getX());
                if (hit < 0 || uris.get(hit) == null) return;
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                toggle(hit);
            }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                int hit = hitCard(e.getX());
                if (hit < 0) return false;
                if (!sel.isEmpty() && uris.get(hit) != null) { toggle(hit); return true; }   // идёт выбор пары
                if (hit != Math.round(pos)) { snapTo(hit); return true; }
                FrameLayout v = cards.get(hit);
                v.animate().scaleX(v.getScaleX() * 0.94f).scaleY(v.getScaleY() * 0.94f).setDuration(90).withEndAction(() -> {
                    layoutCards();
                    if (listener == null) return;
                    if (uris.get(hit) == null) listener.more(); else listener.pick(uris.get(hit));
                }).start();
                return true;
            }
        });
    }

    void setListener(Listener l) { listener = l; }

    /** Сбросить выбор пары. */
    void clearSelection() {
        sel.clear();
        paintBadges();
    }

    private void toggle(int i) {
        Integer k = i;
        if (sel.contains(k)) sel.remove(k); else sel.add(k);
        paintBadges();
        if (listener != null) listener.selecting(sel.size());
        if (sel.size() == 2 && listener != null) {
            Uri a = uris.get(sel.get(0)), b = uris.get(sel.get(1));
            postDelayed(() -> { clearSelection(); if (listener != null) { listener.selecting(0); listener.pair(a, b); } }, 250);
        }
    }

    private void paintBadges() {
        for (int i = 0; i < badges.size(); i++) {
            TextView b = badges.get(i);
            if (b == null) continue;
            int n = sel.indexOf(i);
            if (n < 0) { b.animate().alpha(0f).setDuration(150).start(); continue; }
            b.setText(n == 0 ? "1 · " + L.t("внешний") : "2 · " + L.t("внутренний"));
            b.animate().alpha(1f).setDuration(150).start();
        }
    }

    void setPhotos(List<Uri> list, List<Bitmap> thumbs, List<Boolean> video) {
        removeAllViews();
        cards.clear();
        uris.clear();
        badges.clear();
        sel.clear();
        Context c = getContext();
        int r = Glass.dp(c, 16);
        for (int i = 0; i <= list.size(); i++) {
            boolean more = i == list.size();
            FrameLayout card = new FrameLayout(c);
            card.setBackgroundColor(0xFF1A1A1C);
            Glass.roundClip(card, r);
            if (more) {
                // последняя карточка — «Все фото»: открыть Галерею
                card.setBackground(Glass.chrome(c, r, false));
                android.widget.LinearLayout in = new android.widget.LinearLayout(c);
                in.setOrientation(android.widget.LinearLayout.VERTICAL);
                in.setGravity(Gravity.CENTER);
                ImageView gi = Glass.icon(c, R.drawable.ic_gallery, 30);
                in.addView(gi, new android.widget.LinearLayout.LayoutParams(Glass.dp(c, 30), Glass.dp(c, 30)));
                TextView t = Glass.text(c, L.t("Все фото"), 13, Glass.WHITE, false);
                t.setGravity(Gravity.CENTER);
                t.setPadding(0, Glass.dp(c, 8), 0, 0);
                in.addView(t);
                card.addView(in, new LayoutParams(-1, -1));
                badges.add(null);
            } else {
                ImageView iv = new ImageView(c);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageBitmap(thumbs.get(i));
                card.addView(iv, new LayoutParams(-1, -1));
                if (video.get(i)) {
                    View play = Glass.circleOnPhoto(c, R.drawable.ic_play, 34);
                    play.setClickable(false);
                    LayoutParams pl = new LayoutParams(Glass.dp(c, 34), Glass.dp(c, 34), Gravity.BOTTOM | Gravity.END);
                    pl.rightMargin = pl.bottomMargin = Glass.dp(c, 8);
                    card.addView(play, pl);
                }
                TextView badge = Glass.text(c, "", 11, 0xFF111113, true);
                badge.setPadding(Glass.dp(c, 9), Glass.dp(c, 3), Glass.dp(c, 9), Glass.dp(c, 3));
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFFAFAFC, 0xFFC4C4CA});
                bg.setCornerRadius(Glass.dp(c, 10));
                badge.setBackground(bg);
                badge.setAlpha(0f);
                LayoutParams bl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
                bl.leftMargin = bl.topMargin = Glass.dp(c, 8);
                card.addView(badge, bl);
                badges.add(badge);
            }
            addView(card, new LayoutParams(cardW(), cardH(), Gravity.CENTER));
            cards.add(card);
            uris.add(more ? null : list.get(i));
        }
        pos = Math.min(2, Math.max(0, list.size() - 1));
        post(this::layoutCards);
    }

    private int cardW() {
        int w = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels - Glass.dp(getContext(), 80);
        return Math.min(Glass.dp(getContext(), 200), Math.round(w * 0.34f));
    }
    private int cardH() { return Math.round(cardW() * 1.05f); }
    private float step() { return cardW() * 0.62f; }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        for (FrameLayout v : cards) {
            LayoutParams l = (LayoutParams) v.getLayoutParams();
            l.width = cardW();
            l.height = cardH();
            v.setLayoutParams(l);
        }
        post(this::layoutCards);
    }

    @Override protected int getChildDrawingOrder(int count, int i) {
        Integer[] idx = new Integer[count];
        for (int k = 0; k < count; k++) idx[k] = k;
        java.util.Arrays.sort(idx, (a, b) -> Float.compare(Math.abs(b - pos), Math.abs(a - pos)));
        return idx[i];
    }

    private void snapTo(int i) {
        int t = Math.max(0, Math.min(cards.size() - 1, i));
        if (settle != null) settle.cancel();
        settle = android.animation.ValueAnimator.ofFloat(pos, t);
        settle.setDuration(320);
        settle.setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f));
        settle.addUpdateListener(a -> { pos = (float) a.getAnimatedValue(); layoutCards(); });
        settle.start();
    }

    /** Раскладка веера: смещение на всю ширину, поворот «вглубь», размер — по расстоянию от центра. */
    private void layoutCards() {
        float cam = 8000 * getResources().getDisplayMetrics().density;
        for (int i = 0; i < cards.size(); i++) {
            FrameLayout v = cards.get(i);
            float d = i - pos, ad = Math.abs(d);
            float sign = Math.signum(d);
            v.setCameraDistance(cam);
            float maxOff = Math.max(step(), (getWidth() - cardW() * 0.7f) / 2f);
            float k = (float) ((1 - Math.exp(-ad * 0.85)) / (1 - Math.exp(-2.5 * 0.85)));
            v.setTranslationX(sign * maxOff * Math.min(1.15f, k));
            v.setRotationY(-sign * Math.min(ad, 1.5f) * 22f);
            float sc = 1f - Math.min(ad, 2.5f) * 0.13f;
            v.setScaleX(sc);
            v.setScaleY(sc);
            v.setAlpha(ad > 2.6f ? Math.max(0f, 1f - (ad - 2.6f) * 2f) : 1f);
        }
        invalidate();
    }

    private int hitCard(float x) {
        float cx = getWidth() / 2f;
        int best = -1;
        float bestZ = -1e9f;
        for (int i = 0; i < cards.size(); i++) {
            FrameLayout v = cards.get(i);
            float half = cardW() * v.getScaleX() / 2f, center = cx + v.getTranslationX();
            float z = -Math.abs(i - pos);
            if (x >= center - half && x <= center + half && z > bestZ && v.getAlpha() > 0.2f) { best = i; bestZ = z; }
        }
        return best;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        boolean r = gd.onTouchEvent(e);
        if ((e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL)
                && (settle == null || !settle.isRunning())) snapTo(Math.round(pos));
        return r || super.onTouchEvent(e);
    }
}
