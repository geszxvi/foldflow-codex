package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.File;

/** Полноэкранный предпросмотр находки из каталога: картинка с зумом или видео по кругу. */
final class Viewer {

    static void show(Activity a, Sources.Hit h, Runnable onAdd, Runnable onApply, Runnable onMockup) {
        Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(0xFF000000);

        // Пока грузится оригинал — показываем уже загруженную миниатюру
        VideoView video = null;
        if (h.video) {
            video = new VideoView(a);
            root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        }
        Zoom img = new Zoom(a);
        Bitmap small = Thumbs.cached(h.thumb);
        if (small != null) img.setImageBitmap(small);
        root.addView(img, new FrameLayout.LayoutParams(-1, -1));

        TextView progress = Glass.text(a, L.t("Загружаем…"), 13, Glass.WHITE, false);
        progress.setPadding(Glass.dp(a, 14), Glass.dp(a, 7), Glass.dp(a, 14), Glass.dp(a, 7));
        progress.setBackground(Glass.chrome(a, Glass.dp(a, 16), false));
        root.addView(progress, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        // Верх: закрыть + сведения
        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        View close = Glass.circleOnPhoto(a, R.drawable.ic_close, 44);
        close.setOnClickListener(v -> d.dismiss());
        top.addView(close);
        TextView info = Glass.text(a, h.credit + (h.w > 0 ? " · " + h.w + "×" + h.h : "") + (h.video ? L.t(" · видео") : ""),
                13, Glass.WHITE, false);
        info.setMaxLines(2);
        info.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.setShadowLayer(8, 0, 1, 0xCC000000);
        if (h.link != null && !h.link.isEmpty()) {
            // автор и лицензия — ссылкой на страницу оригинала
            info.setText(info.getText() + "  ↗");
            info.setOnClickListener(v -> {
                try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(h.link))); }
                catch (Throwable ignored) { }
            });
        }
        info.setPadding(Glass.dp(a, 12), 0, 0, 0);
        top.addView(info, new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(top, tl);

        // Низ: действия
        LinearLayout bottom = new LinearLayout(a);
        bottom.setOrientation(LinearLayout.VERTICAL);
        if (!h.video) {
            TextView hint = Glass.text(a, L.t("Два касания — на весь экран · щипок — увеличить"), 11, Glass.TEXT_2, false);
            hint.setGravity(Gravity.CENTER);
            hint.setShadowLayer(8, 0, 1, 0xCC000000);
            bottom.addView(hint);
        }
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER);
        // те же кнопки-капсулы, что в окне «Применить»: компактные на узком экране; при складывании — пересобрать
        boolean[] wasNarrow = {false, false};
        Runnable fillRow = () -> {
            boolean narrow = a.getResources().getConfiguration().screenWidthDp < 600;
            if (wasNarrow[1] && wasNarrow[0] == narrow) return;
            wasNarrow[0] = narrow; wasNarrow[1] = true;
            row.removeAllViews();
            if (onMockup != null) {
                View mock = Glass.circleOnPhoto(a, R.drawable.ic_screens, narrow ? 40 : 44);
                mock.setOnClickListener(v -> { d.dismiss(); onMockup.run(); });
                ((LinearLayout.LayoutParams) mock.getLayoutParams()).rightMargin = Glass.dp(a, narrow ? 6 : 10);
                row.addView(mock);
            }
            LinearLayout add = Glass.orbPill(a, R.drawable.ic_download, narrow ? L.t("Сохранить") : L.t("В «Мои обои»"), false, narrow);
            add.setOnClickListener(v -> { d.dismiss(); onAdd.run(); });
            row.addView(add, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout apply = Glass.orbPill(a, R.drawable.ic_check, L.t("Применить"), true, narrow);
            apply.setOnClickListener(v -> { d.dismiss(); onApply.run(); });
            LinearLayout.LayoutParams apl = new LinearLayout.LayoutParams(-2, -2);
            apl.leftMargin = Glass.dp(a, narrow ? 8 : 12);
            row.addView(apply, apl);
        };
        fillRow.run();
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol) v.post(fillRow);
        });
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = Glass.dp(a, 10);
        bottom.addView(row, rl);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        int side = Glass.dp(a, 16);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            top.setPadding(side, i.top + Glass.dp(a, 10), side, 0);
            bottom.setPadding(side, 0, side, i.bottom + Glass.dp(a, 16));
            return ins;
        });

        d.setContentView(root);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0xFF000000));
            w.setLayout(-1, -1);
            w.getAttributes().windowAnimations = android.R.style.Animation_Dialog;
            w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            w.setDecorFitsSystemWindows(false);
        }
        boolean[] alive = {true};
        d.setOnDismissListener(x -> alive[0] = false);
        d.show();

        if (h.video) {
            VideoView vv = video;
            vv.setOnPreparedListener(mp -> {
                mp.setLooping(true);
                mp.setVolume(0f, 0f);
                progress.setVisibility(View.GONE);
            });
            vv.setOnInfoListener((mp, what, extra) -> {
                if (what == android.media.MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START)
                    img.animate().alpha(0f).setDuration(250).withEndAction(() -> img.setVisibility(View.GONE)).start();
                return false;
            });
            vv.setOnErrorListener((mp, what, extra) -> { progress.setText(L.t("Видео не открылось")); return true; });
            vv.setVideoURI(Uri.parse(h.full));
            vv.start();
            return;
        }

        Bg.run(() -> {
            File dir = new File(a.getCacheDir(), "full");
            dir.mkdirs();
            File f = new File(dir, Integer.toHexString(h.full.hashCode()) + ".img");
            Bitmap b = null;
            try {
                if (!f.exists() || f.length() == 0) {
                    File tmp = new File(dir, f.getName() + ".part");
                    Catalog.download(h.full, tmp, p -> a.runOnUiThread(() -> progress.setText(L.t("Загружаем… ") + p + "%")));
                    tmp.renameTo(f);
                }
                int max = Math.max(a.getResources().getDisplayMetrics().widthPixels,
                        a.getResources().getDisplayMetrics().heightPixels);
                b = Thumbs.decodeFit(f, Math.min(2560, max));
            } catch (Throwable e) { Store.log(a, L.t("предпросмотр: ") + e.getMessage()); }
            Bitmap fb = b;
            a.runOnUiThread(() -> {
                if (!alive[0]) return;
                if (fb == null) { progress.setText(L.t("Не удалось загрузить оригинал")); return; }
                progress.setVisibility(View.GONE);
                img.setImageBitmap(fb);
            });
        });
    }

    /** ImageView со щипком, перетаскиванием и двойным касанием (вписать ↔ заполнить экран). */
    static final class Zoom extends ImageView {
        private final Matrix m = new Matrix();
        private float base = 1f, fill = 1f, scale = 1f;
        private final ScaleGestureDetector sg;
        private final GestureDetector gd;

        Zoom(Context c) {
            super(c);
            setScaleType(ScaleType.MATRIX);
            sg = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector s) {
                    float f = s.getScaleFactor();
                    float ns = Math.max(base, Math.min(base * 6, scale * f));
                    f = ns / scale;
                    scale = ns;
                    m.postScale(f, f, s.getFocusX(), s.getFocusY());
                    clamp();
                    return true;
                }
            });
            gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                    m.postTranslate(-dx, -dy);
                    clamp();
                    return true;
                }
                @Override public boolean onDoubleTap(MotionEvent e) {
                    float target = Math.abs(scale - base) < 0.01f ? fill : base;
                    float f = target / scale;
                    scale = target;
                    m.postScale(f, f, e.getX(), e.getY());
                    clamp();
                    return true;
                }
            });
        }

        @Override public void setImageBitmap(Bitmap b) {
            super.setImageBitmap(b);
            fit();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            fit();
        }

        private void fit() {
            if (getDrawable() == null || getWidth() == 0) return;
            float dw = getDrawable().getIntrinsicWidth(), dh = getDrawable().getIntrinsicHeight();
            base = Math.min(getWidth() / dw, getHeight() / dh);
            fill = Math.max(getWidth() / dw, getHeight() / dh);
            scale = base;
            m.reset();
            m.postScale(base, base);
            m.postTranslate((getWidth() - dw * base) / 2f, (getHeight() - dh * base) / 2f);
            setImageMatrix(m);
        }

        private void clamp() {
            if (getDrawable() == null) return;
            RectF r = new RectF(0, 0, getDrawable().getIntrinsicWidth(), getDrawable().getIntrinsicHeight());
            m.mapRect(r);
            float dx = 0, dy = 0;
            if (r.width() <= getWidth()) dx = (getWidth() - r.width()) / 2f - r.left;
            else if (r.left > 0) dx = -r.left;
            else if (r.right < getWidth()) dx = getWidth() - r.right;
            if (r.height() <= getHeight()) dy = (getHeight() - r.height()) / 2f - r.top;
            else if (r.top > 0) dy = -r.top;
            else if (r.bottom < getHeight()) dy = getHeight() - r.bottom;
            m.postTranslate(dx, dy);
            setImageMatrix(m);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            sg.onTouchEvent(e);
            gd.onTouchEvent(e);
            return true;
        }
    }

    private Viewer() { }
}
