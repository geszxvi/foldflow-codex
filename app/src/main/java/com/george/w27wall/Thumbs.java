package com.george.w27wall;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Превью для сеток каталога: ограниченный пул загрузки, декодирование сразу в размер
 * ячейки (а не целиком 1920×1080) и кэш в памяти. Без этого длинная лента тормозит.
 */
final class Thumbs {

    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final LruCache<String, Bitmap> MEM = new LruCache<String, Bitmap>(
            (int) Math.min(Runtime.getRuntime().maxMemory() / 6, 64L * 1024 * 1024)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    /** Показать превью url в ImageView; targetW — ширина ячейки в пикселях. */
    static void load(Activity a, String url, ImageView into, int targetW) {
        if (url == null || url.isEmpty()) return;
        into.setTag(url);
        Bitmap hit = MEM.get(url);
        if (hit != null) { into.setImageBitmap(hit); return; }
        into.setImageDrawable(null);
        POOL.execute(() -> {
            if (!url.equals(into.getTag())) return;               // ячейку уже прокрутили и переиспользовали
            try {
                File dir = new File(a.getCacheDir(), "thumbs");
                dir.mkdirs();
                File f = new File(dir, Integer.toHexString(url.hashCode()) + ".jpg");
                if (f.exists()) f.setLastModified(System.currentTimeMillis());   // свежие не удаляются при чистке
                if (!f.exists() || f.length() == 0) {
                    File tmp = new File(dir, f.getName() + ".part");
                    Catalog.download(url, tmp, null);
                    tmp.renameTo(f);
                }
                Bitmap b = decode(f, targetW);
                if (b == null) return;
                MEM.put(url, b);
                a.runOnUiThread(() -> { if (url.equals(into.getTag())) into.setImageBitmap(b); });
            } catch (Throwable ignored) { }
        });
    }

    // Collection thumbnails never use the generic URL-only cache without verification.
    static void collection(Activity a, CollectionFiles.Media media, ImageView into, int targetW) {
        String key = "ff:" + media.hash + ":" + targetW;
        if (!key.equals(into.getTag())) into.setImageDrawable(null);
        local(into, key, () -> {
            File dir = new File(a.getCacheDir(), "thumbs");
            if (!dir.mkdirs() && !dir.isDirectory()) return null;
            File file = media.thumbnail(a, dir);
            file.setLastModified(System.currentTimeMillis());
            return decodeFit(file, Math.max(1, targetW));
        });
    }

    /** Отпустить картинку у ячейки, ушедшей далеко за экран. */
    static void release(ImageView iv) {
        iv.setImageDrawable(null);
    }

    /** Ключ для локального превью: зависит от файла, обрезки, экрана и размера — после правок ключ меняется сам. */
    static String key(Lib.Item it, Lib.Slot s, String screen, int size) {
        String crop = s.crop == null ? "c" : s.crop[0] + "," + s.crop[1] + "," + s.crop[2] + "," + s.crop[3];
        return "lib:" + it.id + ":" + s.src + ":" + crop + ":" + screen + ":" + size;
    }

    /**
     * Единый загрузчик для локальных картинок (превью «Моих обоев», макеты): тот же пул из 4 потоков
     * и тот же кэш в памяти, что у каталога. Любая ошибка декодирования — просто пустая картинка, без падения.
     */
    static void local(ImageView into, String key, java.util.concurrent.Callable<Bitmap> make) {
        into.setTag(key);
        Bitmap hit = MEM.get(key);
        if (hit != null) { into.setImageBitmap(hit); return; }
        POOL.execute(() -> {
            if (!key.equals(into.getTag())) return;
            Bitmap b;
            long t0 = android.os.SystemClock.uptimeMillis();
            try { b = make.call(); } catch (Throwable e) { b = null; Store.log(into.getContext(), "превью: ошибка " + e.getClass().getSimpleName()); }
            long dt = android.os.SystemClock.uptimeMillis() - t0;
            if (dt > 400) Store.log(into.getContext(), "превью готовилось " + dt + " мс" + (b != null ? " (" + b.getWidth() + "×" + b.getHeight() + ")" : ""));
            if (b == null) return;
            MEM.put(key, b);
            Bitmap fb = b;
            into.post(() -> { if (key.equals(into.getTag())) into.setImageBitmap(fb); });
        });
    }

    static Bitmap cached(String url) {
        return url == null ? null : MEM.get(url);
    }

    /** Декодировать так, чтобы длинная сторона была не больше maxSide. */
    static Bitmap decodeFit(File f, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (o.outWidth <= 0) return null;
        int s = 1;
        while (Math.max(o.outWidth, o.outHeight) / s > maxSide) s *= 2;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = s;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), d);
    }

    static Bitmap decode(File f, int targetW) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (o.outWidth <= 0) return null;
        int s = 1;
        while (o.outWidth / (s * 2) >= targetW) s *= 2;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = s;
        d.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), d);
    }

    private Thumbs() { }
}
