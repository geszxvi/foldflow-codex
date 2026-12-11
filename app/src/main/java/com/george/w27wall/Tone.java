package com.george.w27wall;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;

/**
 * Цвет текста поверх обоев (время, заряд, сеть, подписи значков).
 * Samsung выбирает его не по цветам, которые сообщают живые обои, а по их обложке. Поэтому обоев два
 * варианта: с тёмной обложкой (текст светлый) и со светлой (текст тёмный). Приложение само решает,
 * какой нужен под текущую картинку, и предлагает переключиться — одно системное подтверждение.
 */
final class Tone {

    static final String KEY = "tone_light";               // нужны ли «светлые» обои (тёмный текст)

    private Tone() { }

    static ComponentName component(Context c, boolean light) {
        return new ComponentName(c, light ? UnfoldWallpaperServiceLight.class : UnfoldWallpaperService.class);
    }

    /** Какой из двух вариантов стоит сейчас; null — стоят не наши обои. */
    static Boolean activeLight(Context c) {
        try {
            android.app.WallpaperInfo i = android.app.WallpaperManager.getInstance(c).getWallpaperInfo();
            if (i == null || !c.getPackageName().equals(i.getPackageName())) return null;
            return UnfoldWallpaperServiceLight.class.getName().equals(i.getServiceName());
        } catch (Throwable e) { return null; }
    }

    /** Вариант на конкретном экране: у Fold обои ставятся на каждый экран отдельно. */
    static Boolean lightOn(Context c, String screen) {
        Boolean b = UnfoldWallpaperService.lightOn(screen);
        if (b != null) return b;
        android.content.SharedPreferences p = Store.prefs(c);
        if (screen != null && p.contains("tone_on_" + screen)) return p.getBoolean("tone_on_" + screen, false);
        return activeLight(c);
    }

    static final String PENDING = "tone_pending";           // экран, где ещё надо сменить вариант

    /** Нужен вариант по сохранённой оценке картинки (для окна установки). */
    static ComponentName wanted(Context c) { return component(c, Store.prefs(c).getBoolean(KEY, false)); }

    /** Светлая ли картинка рабочего стола этого экрана — по той же оценке, что у Android для обычных обоев. */
    private static Boolean light(Context c, String screen) {
        return lightOf(c, Lib.get(c, Store.prefs(c).getString(Store.activeKey(screen), null)), screen);
    }

    /** Светлая ли картинка этих обоев на этом экране (null — не удалось оценить). Не в главном потоке. */
    static Boolean lightOf(Context c, Lib.Item it, String screen) {
        try {
            Lib.Slot sl = it == null ? null : it.slot(screen);
            if (sl == null) return null;
            Bitmap b = sl.video() ? Lib.decode(Lib.still(c, it, sl, "end"), 400) : Lib.preview(c, it, sl, screen, 400);
            if (b == null) return null;
            int w = b.getWidth(), h = b.getHeight(), topH = Math.max(1, h / 8);
            int[] px = new int[w * h];
            b.getPixels(px, 0, w, 0, 0, w, h);
            double top = 0, all = 0;
            for (int i = 0; i < px.length; i++) {
                int col = px[i];
                double l = (0.2126 * ((col >> 16) & 255) + 0.7152 * ((col >> 8) & 255) + 0.0722 * (col & 255)) / 255.0;
                all += l;
                if (i < w * topH) top += l;
            }
            top /= w * topH;
            all /= px.length;
            // тёмный текст — только если светлая и верхняя полоса (строка состояния), и картинка в целом
            return top > 0.6 && all > 0.5;
        } catch (Throwable e) { return null; }
    }

    /**
     * После смены обоев: оценить картинки и, если нужен другой вариант, предложить переключиться.
     * Тёмный текст — только когда светлые обои на всех экранах: если хоть один тёмный, текст светлый.
     */
    static void check(Activity a, Runnable install) {
        Context c = a.getApplicationContext();
        Bg.run(() -> {
            boolean light = true, any = false;
            String[] scr = Store.foldable(c) ? new String[]{Store.COVER, Store.INNER} : new String[]{Store.screenFor(a.getWindowManager().getDefaultDisplay())};
            for (String s : scr) {
                Boolean l = light(c, s);
                if (l == null) continue;
                any = true;
                light &= l;
            }
            if (!any) return;
            boolean want = light;
            Store.prefs(c).edit().putBoolean(KEY, want).apply();
            a.runOnUiThread(() -> {
                Boolean now = lightOn(c, Store.screenFor(a.getDisplay()));
                if (now == null || now == want || a.isFinishing()) return;
                Store.log(c, "цвет текста: нужны " + (want ? "светлые" : "тёмные") + " обои — предлагаю переключить");
                Glass.sheet(a, want ? L.t("Светлые обои") : L.t("Тёмные обои"),
                        want ? L.t("Чтобы время, заряд и подписи значков стали тёмными и читались на светлой картинке, подтвердите установку — одно нажатие. Выберите «Главный экран и экран блокировки».")
                                : L.t("Чтобы время, заряд и подписи значков стали светлыми и читались на тёмной картинке, подтвердите установку — одно нажатие. Выберите «Главный экран и экран блокировки»."),
                        new String[]{L.t("Установить"), L.t("Не сейчас")}, i -> { if (i == 0) install.run(); });
            });
        });
    }
}
