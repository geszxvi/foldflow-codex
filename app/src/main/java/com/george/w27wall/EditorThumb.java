package com.george.w27wall;

import android.content.Context;
import android.graphics.Bitmap;

import java.io.File;

/** Картинка обоев, уже обрезанная под экран (для превью в «Находках» и проверки яркости). */
public final class EditorThumb {
    private EditorThumb() { }


    /** Старые файлы обложек (опыт с Android 16) больше не нужны — удалить один раз. */
    static void cleanup(Context c) {
        File d = new File(c.getFilesDir(), "thumbs");
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) //noinspection ResultOfMethodCallIgnored
            f.delete();
        //noinspection ResultOfMethodCallIgnored
        d.delete();
    }

    /** Картинка этих обоев на этом экране — обрезанная под экран; для видео — последний кадр. */
    static Bitmap renderItem(Context c, Lib.Item it, String screen, int maxSide) throws Exception {
        Lib.Slot sl = it == null ? null : it.slot(screen);
        if (sl == null) return null;
        Bitmap b;
        if (sl.video()) {
            Bitmap full = Lib.decode(Lib.still(c, it, sl, "end"), maxSide);
            if (full == null) return null;
            float[] k = Lib.effectiveCrop(sl, Store.aspect(c, screen));
            int l = Math.round(k[0] * full.getWidth()), t = Math.round(k[1] * full.getHeight());
            int r = Math.min(full.getWidth(), Math.max(l + 2, Math.round(k[2] * full.getWidth())));
            int bt = Math.min(full.getHeight(), Math.max(t + 2, Math.round(k[3] * full.getHeight())));
            b = Bitmap.createBitmap(full, l, t, r - l, bt - t);
        } else b = Lib.preview(c, it, sl, screen, maxSide);
        return b;
    }
}
