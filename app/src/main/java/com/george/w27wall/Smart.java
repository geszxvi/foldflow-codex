package com.george.w27wall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PointF;
import android.media.FaceDetector;

/**
 * Умная обрезка: находит, где в кадре главное (лица, а если их нет — самые «насыщенные» детали),
 * и подбирает кадр под экран так, чтобы это не обрезалось ни на узком внешнем, ни на внутреннем.
 */
final class Smart {

    /** Точка интереса в долях кадра (0..1). */
    static float[] focus(Bitmap src) {
        try {
            int w = 240, h = Math.max(2, Math.round(240f * src.getHeight() / src.getWidth()));
            Bitmap small = Bitmap.createScaledBitmap(src, w & ~1, h, true).copy(Bitmap.Config.RGB_565, false);
            // 1) лица
            FaceDetector fd = new FaceDetector(small.getWidth(), small.getHeight(), 5);
            FaceDetector.Face[] faces = new FaceDetector.Face[5];
            int n = fd.findFaces(small, faces);
            if (n > 0) {
                float sx = 0, sy = 0, sw = 0;
                PointF p = new PointF();
                for (int i = 0; i < n; i++) {
                    if (faces[i] == null || faces[i].confidence() < 0.3f) continue;
                    faces[i].getMidPoint(p);
                    float wt = faces[i].eyesDistance();
                    sx += p.x * wt; sy += (p.y + wt * 0.6f) * wt; sw += wt;   // чуть ниже глаз — всё лицо
                }
                if (sw > 0) return new float[]{sx / sw / small.getWidth(), sy / sw / small.getHeight()};
            }
            // 2) детали: контраст и насыщенность, центр «тяжести» интересного
            int[] px = new int[small.getWidth() * small.getHeight()];
            small.getPixels(px, 0, small.getWidth(), 0, 0, small.getWidth(), small.getHeight());
            int W = small.getWidth(), H = small.getHeight();
            double ax = 0, ay = 0, aw = 0;
            for (int y = 1; y < H - 1; y++) for (int x = 1; x < W - 1; x++) {
                int c = px[y * W + x], r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                int l = (r * 3 + g * 6 + b) / 10;
                int cr = px[y * W + x + 1], cd = px[(y + 1) * W + x];
                int lr = (((cr >> 16) & 255) * 3 + ((cr >> 8) & 255) * 6 + (cr & 255)) / 10;
                int ld = (((cd >> 16) & 255) * 3 + ((cd >> 8) & 255) * 6 + (cd & 255)) / 10;
                int sat = Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                double e = Math.abs(l - lr) + Math.abs(l - ld) + sat * 0.35;
                e = e * e;
                ax += x * e; ay += y * e; aw += e;
            }
            if (aw <= 0) return new float[]{0.5f, 0.5f};
            float fx = (float) (ax / aw / W), fy = (float) (ay / aw / H);
            // не уводим кадр в самый край: немного тянем к центру
            return new float[]{0.5f + (fx - 0.5f) * 0.8f, 0.5f + (fy - 0.5f) * 0.8f};
        } catch (Throwable e) {
            return new float[]{0.5f, 0.5f};
        }
    }

    /** Самый большой кадр нужных пропорций (aspect = ширина/высота экрана) вокруг точки интереса. */
    static float[] crop(float[] focus, int srcW, int srcH, float aspect) {
        float w = srcW, h = srcH;
        float cw, ch;
        if (w / h > aspect) { ch = h; cw = h * aspect; } else { cw = w; ch = w / aspect; }
        float cx = focus[0] * w, cy = focus[1] * h;
        float l = Math.max(0, Math.min(w - cw, cx - cw / 2)), t = Math.max(0, Math.min(h - ch, cy - ch / 2));
        return new float[]{l / w, t / h, (l + cw) / w, (t + ch) / h};
    }

    /** Половинка из исходника с умной обрезкой под экран. */
    static Lib.Slot slotFor(Context c, Lib.Item it, Lib.Slot base, String screen) {
        Lib.Slot s = base.copy();
        try {
            Bitmap b = Lib.decode(Lib.still(c, it, base, "mid"), 640);
            if (b != null && base.w > 0 && base.h > 0) {
                s.crop = crop(focus(b), base.w, base.h, Store.aspect(c, screen));
                b.recycle();
            }
        } catch (Throwable ignored) { }
        return s;
    }

    private Smart() { }
}
