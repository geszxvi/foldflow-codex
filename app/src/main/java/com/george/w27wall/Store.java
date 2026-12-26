package com.george.w27wall;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Point;
import android.view.Display;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Общие настройки приложения и обоев + короткий журнал для диагностики. */
final class Store {
    static final String PREFS = "w27";

    static final String COVER = "cover";
    static final String INNER = "inner";

    static final String KEY_MODE = "mode";                 // "unfold" | "always"
    static final String KEY_HOLD = "hold";                 // "middle" | "end"
    static final String KEY_LAST_VISIBLE = "last_visible_screen";
    static final String KEY_PENDING_APPLY = "pending_apply";
    static final String KEY_LOG = "log";
    static final String KEY_SEEDED = "seeded_v4";
    static final String KEY_PLAY_ONCE = "play_once";        // «Проиграть анимацию»: время нажатия

    // Дополнительные функции — все выключены по умолчанию
    static final String FX_RIPPLE = "fx_ripple";          // рябь от касания
    static final String FX_PARALLAX = "fx_parallax";      // параллакс от наклона
    static final String FX_DIM = "fx_dim";                // затемнение включено
    static final String FX_DIM_LEVEL = "fx_dim_level";    // 0..100
    static final String FX_REVERSE = "fx_reverse";        // обратная анимация при закрытии
    static final String KEY_SPEED = "speed";              // "0.5" | "0.75" | "1" | "1.5" | "2"

    static final String SYS_COLORS = "sys_colors";          // цвета системы под обои (вкл. по умолчанию)
    static final String FX_UNLOCK = "fx_unlock";            // анимация при разблокировке
    static final String FX_NIGHT = "fx_night";              // ночное затемнение
    static final String FX_NIGHT_FROM = "fx_night_from";    // час начала, "22"
    static final String FX_NIGHT_TO = "fx_night_to";        // час окончания, "7"
    static final String FX_NIGHT_LEVEL = "fx_night_level";  // 0..100
    static final String FX_SPARKLES = "fx_sparkles";        // блёстки
    static final String FX_GLARE = "fx_glare";              // блик при наклоне
    static final String FX_GLARE_LEVEL = "fx_glare_level";  // 0..100
    static final String FX_TAPSPARK = "fx_tapspark";        // искры от касания
    static final String SYS_SAVER = "sys_saver";            // экономия заряда
    static final String SYS_ROTATE = "sys_rotate";          // смена обоев по расписанию
    static final String SYS_ROTATE_EVERY = "sys_rotate_every"; // часы: "1" | "6" | "24"
    static final String KEY_ROTATED_AT = "rotated_at";

    /** Сейчас ночь по настройкам ночного затемнения. */
    static boolean isNight(SharedPreferences p) {
        if (!p.getBoolean(FX_NIGHT, false)) return false;
        int from = Integer.parseInt(p.getString(FX_NIGHT_FROM, "22")), to = Integer.parseInt(p.getString(FX_NIGHT_TO, "7"));
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return from <= to ? (h >= from && h < to) : (h >= from || h < to);
    }

    /** Экономия заряда включена и сейчас нужна (режим энергосбережения или мало заряда). */
    static boolean saving(Context c, SharedPreferences p) { return savingReason(c, p) != null; }

    /** Почему сейчас действует экономия заряда (для подсказки в приложении) или null, если не действует. */
    static String savingReason(Context c, SharedPreferences p) {
        if (!p.getBoolean(SYS_SAVER, false)) return null;
        android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm != null && pm.isPowerSaveMode()) return L.t("включено энергосбережение");
        android.os.BatteryManager bm = (android.os.BatteryManager) c.getSystemService(Context.BATTERY_SERVICE);
        if (bm != null && !bm.isCharging()) {
            int level = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (level >= 0 && level <= 20) return L.t("заряд 20% или меньше");
        }
        return null;
    }

    static final String SYS_ROTATE_FAV = "sys_rotate_fav";   // менять только среди избранных

    /** История: какие обои реально стояли на экранах (новые — первыми). */
    static void markUsed(Context c, String id) {
        SharedPreferences p = prefs(c);
        java.util.List<String> h = new java.util.ArrayList<>(java.util.Arrays.asList(p.getString("history", "").split(",")));
        h.remove(id);
        h.remove("");
        h.add(0, id);
        while (h.size() > 12) h.remove(h.size() - 1);
        p.edit().putString("history", String.join(",", h)).apply();
    }

    static java.util.List<String> history(Context c) {
        java.util.List<String> h = new java.util.ArrayList<>(java.util.Arrays.asList(prefs(c).getString("history", "").split(",")));
        h.remove("");
        return h;
    }

    /** Обои, из которых выбирает расписание и «следующие»: без неоставленных сюрпризов; по желанию — только избранные. */
    static java.util.List<Lib.Item> rotationPool(Context c) {
        java.util.List<Lib.Item> all = new java.util.ArrayList<>();
        String folder=prefs(c).getString("sys_folder","");
        boolean fav=prefs(c).getBoolean(SYS_ROTATE_FAV,false);
        for(Lib.Item it:Lib.all(c)){
            if(!it.kept||it.ready||(it.cover==null&&it.inner==null)||Collection.otherVariant(c,it))continue;
            if(!folder.isEmpty()?!folder.equals(it.folder):(fav&&!it.fav))continue;
            all.add(it);
        }
        return all;
    }

    static Lib.Item upcoming(Context c){
        java.util.List<Lib.Item> pool=rotationPool(c);
        SharedPreferences p=prefs(c);
        boolean fold=foldable(c);
        String cur=p.getString(activeKey(fold?INNER:COVER),p.getString(activeKey(COVER),null));
        int pos=-1;
        for(int i=0;i<pool.size();i++)if(pool.get(i).id.equals(cur))pos=i;
        for(int i=1;i<=pool.size();i++){
            Lib.Item it=pool.get((pos+i)%pool.size());
            if(!it.id.equals(cur))return it;
        }
        return null;
    }

    static Lib.Item next(Context c){
        synchronized (Lib.class) {
            Lib.Item it=upcoming(c);
            if(it==null || !Lib.available(c, it.id))return null;
            SharedPreferences.Editor e=prefs(c).edit();
            if(it.cover!=null)e.putString(activeKey(COVER),it.id);
            if(it.inner!=null)e.putString(activeKey(INNER),it.id);
            e.putLong(KEY_ROTATED_AT,System.currentTimeMillis()).apply();
            markUsed(c,it.id);return it;
        }
    }

    /** Если включено расписание и пора — сменить обои. */
    static void rotateIfDue(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean(SYS_ROTATE, false)) return;
        long every = Long.parseLong(p.getString(SYS_ROTATE_EVERY, "24")) * 3600_000L;
        long last = p.getLong(KEY_ROTATED_AT, 0);
        if (last == 0) { p.edit().putLong(KEY_ROTATED_AT, System.currentTimeMillis()).apply(); return; }
        if (System.currentTimeMillis() - last >= every) {
            Lib.Item it = next(c);
            if (it != null) log(c, L.t("расписание: поставлены «") + it.name + "»");
        }
    }

    static float speed(SharedPreferences p) {
        try { return Float.parseFloat(p.getString(KEY_SPEED, "1")); } catch (Throwable e) { return 1f; }
    }

    static String activeKey(String screen)    { return "active_" + screen; }      // id обоев из «Мои обои»
    /**
     * Складной ли телефон (есть датчик шарнира). На обычных телефонах и планшетах приложение
     * работает в режиме одного экрана: без пар и без макета Fold.
     */
    /** Проверка на Fold: включить «как обычный телефон» (журнал диагностики) — для теста без второго телефона. */
    static final String TEST_PHONE = "test_phone";

    /** Источники для разработчика: каталог Wallhaven (у сайта нет прав на картинки — только для личной проверки). */
    static final String DEV_SOURCES = "dev_sources";

    /** Анимация при каждом показе: так выбрано — или телефон не складной (раскрытия у него не бывает). */
    static boolean always(Context c, SharedPreferences p) {
        return !foldable(c) || "always".equals(p.getString(KEY_MODE, "unfold"));
    }

    static boolean foldable(Context c) {
        boolean f = !prefs(c).getBoolean(TEST_PHONE,false) && hasFoldScreen(c);
        single = !f;
        return f;
    }

    private static volatile Boolean hardwareFold;
    private static boolean hasFoldScreen(Context c){
        if(hardwareFold==null)hardwareFold=foldable0(c);
        return hardwareFold;
    }
    private static boolean foldable0(Context c) {
        try {
            if (c.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_HINGE_ANGLE)) return true;
            android.hardware.SensorManager sm = c.getSystemService(android.hardware.SensorManager.class);
            return sm != null && sm.getDefaultSensor(android.hardware.Sensor.TYPE_HINGE_ANGLE) != null;
        } catch (RuntimeException unavailable) { return false; }
    }

    // тонировка обоев: 0..100, 50 — без изменений
    static final String TINT_ON = "fx_tint", TINT_B = "fx_tint_b", TINT_C = "fx_tint_c", TINT_S = "fx_tint_s", TINT_W = "fx_tint_w";

    /** Тонировка в виде [яркость, контраст, насыщенность, теплота] от −1 до 1 (0 — как есть). */
    static float[] tint(SharedPreferences p) {
        if (true) return new float[4];                     // тонировка убрана: затемнение — через «Темнее»
        return new float[]{(p.getInt(TINT_B, 50) - 50) / 100f, (p.getInt(TINT_C, 50) - 50) / 80f,
                (p.getInt(TINT_S, 50) - 50) / 50f, (p.getInt(TINT_W, 50) - 50) / 50f};
    }

    // Настройка картинки, как в фоторедакторе: −100..100, 0 — как есть. Порядок важен (шейдеры читают по индексу).
    static final String[] ADJ_KEYS = {"adj_bright", "adj_contrast", "adj_high", "adj_shadow", "adj_sat",
            "adj_vib", "adj_warm", "adj_tint", "adj_vignette"};

    static float[] adjust(SharedPreferences p) {
        float[] a = new float[ADJ_KEYS.length];
        for (int i = 0; i < a.length; i++) a[i] = p.getInt(ADJ_KEYS[i], 0) / 100f;
        return a;
    }

    static boolean adjusted(float[] a) {
        for (float v : a) if (Math.abs(v) > 0.001f) return true;
        return false;
    }

    static String lockKey(String screen)      { return "active_lock_" + screen; } // отдельные обои для экрана блокировки
    static String installedKey(String screen) { return "installed_" + screen; }   // живые обои стоят на экране
    static String aspectKey(String screen)    { return "aspect_" + screen; }      // ширина/высота в портрете

    static String other(String screen) { return COVER.equals(screen) ? INNER : COVER; }

    /** У обычного (не складного) телефона один экран — тогда он просто «Экран», без «внешний/внутренний». */
    static volatile boolean single;

    static String title(String screen) {
        if (single) return L.t("Экран");
        return COVER.equals(screen) ? L.t("Внешний экран") : L.t("Внутренний экран");
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // shortcut: the ratio distinguishes book-style panels only, until a device exposes their roles.
    static String screenFor(boolean fold, int w, int h) {
        if (!fold) return COVER;
        if (w <= 0 || h <= 0) return null;
        return (float) Math.min(w, h) / Math.max(w, h) > 0.6f ? INNER : COVER;
    }

    private static Point displaySize(Display display) {
        Point size = new Point();
        if (display != null && display.isValid()) {
            try {
                Display.Mode mode = display.getMode();
                if (mode != null) size.set(mode.getPhysicalWidth(), mode.getPhysicalHeight());
                if (size.x <= 0 || size.y <= 0) display.getRealSize(size);
            } catch (RuntimeException unavailable) { size.set(0, 0); }
        }
        return size;
    }

    static String screenFor(Context c, Display display) {
        Point size = displaySize(display);
        return screenFor(foldable(c), size.x, size.y);
    }

    // Only use window/surface dimensions when the display has no usable size.
    static String rememberScreen(Context c, Display display, int fallbackW, int fallbackH) {
        Point size = displaySize(display);
        if (size.x <= 0 || size.y <= 0) size.set(fallbackW, fallbackH);
        String screen = screenFor(foldable(c), size.x, size.y);
        if (size.x > 0 && size.y > 0 && !prefs(c).getBoolean(TEST_PHONE, false)) {
            float aspect = (float) Math.min(size.x, size.y) / Math.max(size.x, size.y);
            String key = aspectKey(screen);
            if (Math.abs(prefs(c).getFloat(key, -1f) - aspect) > 0.0001f)
                prefs(c).edit().putFloat(key, aspect).apply();
        }
        return screen;
    }

    /**
     * Первый запуск: узнать пропорции экранов сразу у системы, не дожидаясь, пока пользователь откроет каждый.
     * Пишем только то, чего ещё нет — текущий дисплей уточнит значение при открытии.
     * Внешние и «презентационные» дисплеи (DeX, трансляция) пропускаем.
     */
    static void primeAspects(Context c) {
        if (prefs(c).getBoolean(TEST_PHONE, false)) return;
        boolean fold = foldable(c);
        try {
            android.hardware.display.DisplayManager dm = c.getSystemService(android.hardware.display.DisplayManager.class);
            if (dm == null) return;
            SharedPreferences p = prefs(c);
            for (Display d : dm.getDisplays()) {
                if ((d.getFlags() & (Display.FLAG_PRESENTATION | Display.FLAG_PRIVATE)) != 0) continue;
                Point size = displaySize(d);
                int w = size.x, h = size.y;
                if (Math.min(w, h) < 600) continue;
                String s = screenFor(fold, w, h);
                if (s == null || p.contains(aspectKey(s))) continue;
                p.edit().putFloat(aspectKey(s), (float) Math.min(w, h) / Math.max(w, h)).apply();
                log(c, "пропорции экрана " + s + " из системы: " + w + "×" + h);
            }
        } catch (Throwable ignored) { }
    }

    /** Пропорция экрана (ширина/высота). По умолчанию — Galaxy Z Fold8 Ultra. */
    static float aspect(Context c, String screen) {
        float def = COVER.equals(screen) ? 1080f / 2520f : 2256f / 2504f;
        return prefs(c).getFloat(aspectKey(screen), def);
    }

    // Журнал: раньше каждая строка переписывала весь файл настроек (apply), а Android при каждом переходе
    // между экранами ждёт, пока все такие записи дойдут до диска. Теперь — память + отдельный файл в фоне.
    private static final java.util.ArrayDeque<String> LOG = new java.util.ArrayDeque<>();
    private static boolean logLoaded, logDirty;
    private static final java.util.concurrent.ExecutorService LOG_IO = java.util.concurrent.Executors.newSingleThreadExecutor();

    private static java.io.File logFile(Context c) { return new java.io.File(c.getFilesDir(), "journal.txt"); }

    private static void loadLog(Context c) {
        if (logLoaded) return;
        logLoaded = true;
        try {
            java.io.File f = logFile(c);
            String old = f.exists() ? new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8")
                    : prefs(c).getString(KEY_LOG, "");                 // перенос старого журнала из настроек
            if (!f.exists() && prefs(c).contains(KEY_LOG)) prefs(c).edit().remove(KEY_LOG).apply();
            for (String l : old.split("\n")) if (!l.isEmpty() && LOG.size() < 60) LOG.addLast(l);
        } catch (Throwable ignored) { }
    }

    /**
     * Стоят ли наши живые обои на экране блокировки. Если блокировке поставили свою картинку
     * (например, через Галерею Samsung), у неё появляется отдельный id — значит, там уже не наши обои.
     */
    static boolean lockIsOurs(Context c) {
        try {
            android.app.WallpaperManager wm = android.app.WallpaperManager.getInstance(c);
            if (wm.getWallpaperId(android.app.WallpaperManager.FLAG_LOCK) < 0) {
                android.app.WallpaperInfo i = wm.getWallpaperInfo();
                return i != null && c.getPackageName().equals(i.getPackageName());
            }
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                android.app.WallpaperInfo li = wm.getWallpaperInfo(android.app.WallpaperManager.FLAG_LOCK);
                return li != null && c.getPackageName().equals(li.getPackageName());
            }
            return false;
        } catch (Throwable e) {
            return true;              // не смогли проверить — не пугаем ложной тревогой
        }
    }

    static void log(Context c, String msg) {
        Context app = c.getApplicationContext();
        String time = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
        synchronized (LOG) {
            loadLog(app);
            LOG.addFirst(time + "  " + msg);
            while (LOG.size() > 60) LOG.removeLast();
            if (logDirty) return;                                     // запись уже запланирована
            logDirty = true;
        }
        LOG_IO.execute(() -> {
            try { Thread.sleep(500); } catch (InterruptedException ignored) { }
            String text;
            synchronized (LOG) { logDirty = false; text = String.join("\n", LOG); }
            try { java.nio.file.Files.write(logFile(app).toPath(), text.getBytes("UTF-8")); } catch (Throwable ignored) { }
        });
    }

    static String logText(Context c) {
        synchronized (LOG) { loadLog(c.getApplicationContext()); return String.join("\n", LOG); }
    }

    static void clearLog(Context c) {
        synchronized (LOG) { LOG.clear(); logLoaded = true; }
        LOG_IO.execute(() -> logFile(c.getApplicationContext()).delete());
        prefs(c).edit().remove(KEY_LOG).apply();
    }

    private Store() { }
}
