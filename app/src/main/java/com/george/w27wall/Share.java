package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.MediaStore;

import java.io.OutputStream;

/**
 * «Поделиться парой»: картинка-макет Fold — внешний и внутренний экран рядом с хромированными рамками
 * и подписью. Сохраняется в «Галерея → Pictures/Fold Flow 2» и сразу открывается меню «Поделиться».
 */
final class Share {

    static void pair(Activity a, Lib.Item it) { current(a, it, it, it.shown(a)); }

    /** Внешний экран — из одних обоев, внутренний — из других (как сейчас стоит на телефоне). */
    static void current(Activity a, Lib.Item coverItem, Lib.Item innerItem, String title) {
        if (coverItem == null && innerItem == null) return;
        Lib.Item it = coverItem != null ? coverItem : innerItem;
        Dialog wait = Glass.sheet(a, L.t("Готовим картинку…"), null, new String[]{}, null);
        Bg.run(() -> {
            Uri uri = null;
            try {
                Bitmap card = render(a, coverItem, innerItem, title);
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.DISPLAY_NAME, "FoldFlow_" + it.id + "_" + System.currentTimeMillis() + ".jpg");
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Fold Flow 2");
                uri = a.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (uri != null) try (OutputStream os = a.getContentResolver().openOutputStream(uri)) {
                    card.compress(Bitmap.CompressFormat.JPEG, 93, os);
                }
                card.recycle();
            } catch (Throwable e) { Store.log(a, L.t("поделиться: ") + e); uri = null; }
            Uri fu = uri;
            a.runOnUiThread(() -> {
                try { wait.dismiss(); } catch (Throwable ignored) { }
                if (fu == null) {
                    android.widget.Toast.makeText(a, L.t("Не получилось подготовить картинку"), android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent send = new Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, fu)
                        .putExtra(Intent.EXTRA_TEXT, title + (Store.foldable(a)?L.t(" — обои для Galaxy Z Fold · Fold Flow 2"):" · Fold Flow 2"))
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(Intent.createChooser(send, L.t("Поделиться обоями")));
            });
        });
    }

    private static Bitmap render(Activity a, Lib.Item ci, Lib.Item ii, String title) {
        boolean solo=!Store.foldable(a);
        int W = solo?1080:2000, H = solo?1920:1400;
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint bg = new Paint();
        bg.setShader(new LinearGradient(0, 0, 0, H, 0xFF101114, 0xFF000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, bg);

        float ac = Store.aspect(a, Store.COVER), ai = Store.aspect(a, Store.INNER);
        float sh = H * 0.72f, gap = 70;
        float cw = sh * ac, iw = sh * ai;
        float left = (W - cw - iw - gap) / 2f, top = H * 0.1f;
        if (ci == null) ci = ii;
        if (ii == null) ii = ci;
        if(solo){
            float w=Math.min(W*.88f,sh*ac);
            drawScreen(a,c,ci,ci.cover!=null?ci.cover:ci.any(),Store.COVER,new RectF((W-w)/2,top,(W+w)/2,top+sh),44);
        }else{
        drawScreen(a, c, ci, ci.cover != null ? ci.cover : ci.any(), Store.COVER, new RectF(left, top, left + cw, top + sh), 44);
        drawScreen(a, c, ii, ii.inner != null ? ii.inner : ii.any(), Store.INNER,
                new RectF(left + cw + gap, top, left + cw + gap + iw, top + sh), 30);

        }
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(0xF2FFFFFF);
        t.setTextSize(52);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextAlign(Paint.Align.CENTER);
        c.drawText(title, W / 2f, top + sh + 110, t);
        t.setColor(0x80FFFFFF);
        t.setTextSize(30);
        t.setLetterSpacing(0.25f);
        c.drawText("FOLD FLOW 2", W / 2f, top + sh + 165, t);
        return out;
    }

    private static void drawScreen(Activity a, Canvas c, Lib.Item it, Lib.Slot s, String screen, RectF r, float rad) {
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        rim.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                new int[]{0xFFFFFFFF, 0xFF6E6E73, 0xFFBFBFC4}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad + 8, rad + 8, rim);
        RectF in = new RectF(r.left + 7, r.top + 7, r.right - 7, r.bottom - 7);
        Paint black = new Paint(Paint.ANTI_ALIAS_FLAG);
        black.setColor(0xFF000000);
        c.drawRoundRect(in, rad, rad, black);
        if (s == null) return;
        Bitmap b = s.video()
                ? Lib.decode(Lib.still(a, it, s, "end"), 1600)
                : Lib.preview(a, it, s, screen, 1600);
        if (b == null) return;
        if (s.video()) {
            float[] k = Lib.effectiveCrop(s, Store.aspect(a, screen));
            android.graphics.Rect src = new android.graphics.Rect(Math.round(k[0] * b.getWidth()), Math.round(k[1] * b.getHeight()),
                    Math.round(k[2] * b.getWidth()), Math.round(k[3] * b.getHeight()));
            drawRounded(c, b, src, in, rad);
        } else drawRounded(c, b, null, in, rad);
        b.recycle();
    }

    private static void drawRounded(Canvas c, Bitmap b, android.graphics.Rect src, RectF dst, float rad) {
        int save = c.save();
        android.graphics.Path p = new android.graphics.Path();
        p.addRoundRect(dst, rad, rad, android.graphics.Path.Direction.CW);
        c.clipPath(p);
        c.drawBitmap(b, src, dst, new Paint(Paint.FILTER_BITMAP_FLAG));
        c.restoreToCount(save);
    }

    private Share() { }
}
