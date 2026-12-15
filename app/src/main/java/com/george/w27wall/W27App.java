package com.george.w27wall;

import android.app.Application;

/** Ловит падения: текст ошибки сохраняется, при следующем запуске он виден в «Диагностике». */
public class W27App extends Application {
    private static volatile android.content.Context APP;
    static android.content.Context ctx() { return APP; }

    @Override
    public void onCreate() {
        super.onCreate();
        APP = getApplicationContext();
        L.init(this);                            // язык интерфейса: выбранный в настройках или системный
        // Retire only the old experiment's disposable frame indexes.
        android.content.SharedPreferences prefs = Store.prefs(this);
        if (!prefs.getBoolean("cleanup_hinge_159", false)) Bg.run(() -> {
            java.io.File[] files = getCacheDir().listFiles((dir, name) ->
                    name.matches("hinge1-[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}([.]tmp)?"));
            if (files == null) return;
            boolean cleared = true;
            for (java.io.File f : files) if (f.isFile() && !f.delete()) cleared = false;
            prefs.edit().remove("fx_hinge_pairs").putBoolean("cleanup_hinge_159", cleared).apply();
        });
        Bg.run(() -> Net.trimCache(this));      // потолок кэша — 300 МБ
        Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                String s = sw.toString();
                if (s.length() > 3000) s = s.substring(0, 3000);
                Store.prefs(this).edit().putString("last_crash",
                        new java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.US).format(new java.util.Date())
                                + L.t(" · поток ") + t.getName() + "\n" + s).commit();
            } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
        });
        startWatchdog();
    }

    /**
     * Сторож зависаний: если главный поток не отвечает дольше 4 секунд, записываем, на какой строке
     * кода он застрял (и что делают остальные потоки приложения). При следующем запуске отчёт показывается.
     */
    private void writeFreeze(String r) {
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(new java.io.File(getFilesDir(), "freeze.txt"))) {
            o.write(r.getBytes("UTF-8"));
            o.getFD().sync();
        } catch (Throwable ignored) { }
    }

    // ---------- журнал последних событий: что происходило перед зависанием ----------

    private static final java.util.ArrayDeque<String> EVENTS = new java.util.ArrayDeque<>();
    static volatile String where = "";                  // открытый раздел приложения (или пусто, если оно свёрнуто)

    /** Записать событие (складывание, смена экрана, открытие раздела…). Хранятся 40 последних, только в памяти. */
    static void ev(String m) {
        long t = android.os.SystemClock.uptimeMillis();
        synchronized (EVENTS) {
            EVENTS.addLast(t + "|" + Thread.currentThread().getName() + "|" + m);
            while (EVENTS.size() > 40) EVENTS.removeFirst();
        }
    }

    /** Обстановка на момент зависания: телефон, экран, обои, эффекты, последние события. */
    private String context(long now) {
        StringBuilder b = new StringBuilder();
        try {
            b.append("телефон: ").append(android.os.Build.MODEL).append(" · Android ").append(android.os.Build.VERSION.RELEASE).append('\n');
            android.hardware.display.DisplayManager dm = (android.hardware.display.DisplayManager) getSystemService(DISPLAY_SERVICE);
            if (dm != null) for (android.view.Display d : dm.getDisplays()) {
                android.graphics.Point pt = new android.graphics.Point();
                d.getRealSize(pt);
                String st = d.getState() == android.view.Display.STATE_ON ? "вкл" : d.getState() == android.view.Display.STATE_OFF ? "выкл" : "сост." + d.getState();
                b.append("экран ").append(d.getDisplayId()).append(": ").append(pt.x).append("×").append(pt.y).append(" · ").append(st).append('\n');
            }
            b.append("приложение: ").append(where.isEmpty() ? "свёрнуто" : where).append('\n');
            android.content.SharedPreferences p = Store.prefs(this);
            for (String sc : new String[]{Store.COVER, Store.INNER}) {
                Lib.Item it = Lib.get(this, p.getString(Store.activeKey(sc), ""));
                Lib.Slot sl = it == null ? null : it.slot(sc);
                b.append("обои ").append(sc).append(": ").append(it == null ? "нет" : it.name)
                        .append(sl == null ? "" : sl.video() ? " (видео " + sl.w + "×" + sl.h + ")" : " (картинка)").append('\n');
            }
            StringBuilder fx = new StringBuilder();
            for (String k : new String[]{Store.FX_RIPPLE, Store.FX_PARALLAX, Store.FX_DIM, Store.FX_REVERSE, Store.FX_UNLOCK, Store.FX_NIGHT, Store.FX_SPARKLES, Store.FX_GLARE, Store.FX_TAPSPARK})
                for (String k2 : p.getAll().keySet()) if (k2.equals(k) || k2.startsWith(k + "@")) if (p.getBoolean(k2, false)) fx.append(k2.replace("fx_", "")).append(' ');
            b.append("эффекты: ").append(fx.length() == 0 ? "нет" : fx.toString().trim()).append('\n');
        } catch (Throwable e) { b.append("(обстановка: ").append(e.getClass().getSimpleName()).append(")\n"); }
        try { b.append(UnfoldWallpaperService.states()); } catch (Throwable ignored) { }
        b.append("последние события (с до зависания):\n");
        synchronized (EVENTS) {
            for (String e : EVENTS) {
                String[] x = e.split("\\|", 3);
                long ago = now - Long.parseLong(x[0]);
                b.append("  -").append(String.format(java.util.Locale.US, "%.1f", ago / 1000f)).append(" ").append(x[2])
                        .append(x[1].equals("main") ? "" : "  [" + x[1] + "]").append('\n');
            }
        }
        return b.toString();
    }

    private void startWatchdog() {
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        long[] tick = {android.os.SystemClock.uptimeMillis()};
        long[] tickA = {android.os.SystemClock.uptimeMillis()};
        Thread w = new Thread(() -> {
            boolean reported = false;
            long[] lag = {0};
            int slow = 0;
            while (true) {
                long sent = android.os.SystemClock.uptimeMillis();
                main.post(() -> { tick[0] = android.os.SystemClock.uptimeMillis(); lag[0] = tick[0] - sent; });
                // асинхронное сообщение проходит мимо «барьера» кадра: если оно дошло, а обычное нет —
                // главный поток не занят, а ждёт кадр от системы (это другая беда, чем долгая работа)
                android.os.Message am = android.os.Message.obtain(main, () -> tickA[0] = android.os.SystemClock.uptimeMillis());
                am.setAsynchronous(true);
                main.sendMessage(am);
                try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
                long stuck = android.os.SystemClock.uptimeMillis() - tick[0];
                // ловим и долгую остановку, и «рваную» — много коротких остановок подряд (сторож раньше их не видел)
                boolean bad = stuck >= 1500 || lag[0] >= 500;
                slow = bad ? slow + 1 : 0;
                if (stuck < 3000 && slow < 4) { if (slow == 0) reported = false; continue; }
                if (reported) continue;
                reported = true;
                try {
                    // 1) сразу и коротко: где стоит главный поток — это главное, пишем первым
                    StringBuilder sb = new StringBuilder();
                    sb.append(new java.text.SimpleDateFormat("dd.MM HH:mm:ss", java.util.Locale.US).format(new java.util.Date()))
                            .append(" · ЗАВИСАНИЕ ").append(stuck / 1000).append(" с · память ")
                            .append((Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20).append("/")
                            .append(Runtime.getRuntime().maxMemory() >> 20).append(" МБ\n")
                            .append(android.os.SystemClock.uptimeMillis() - tickA[0] < 1500
                                    ? "главный поток свободен, но ждёт кадр от системы (барьер кадра)\n"
                                    : "главный поток занят работой\n")
                            .append("main:\n");
                    StackTraceElement[] st = android.os.Looper.getMainLooper().getThread().getStackTrace();
                    for (int i = 0; i < Math.min(28, st.length); i++) sb.append("  ").append(st[i]).append('\n');
                    writeFreeze(sb.toString());
                    sb.append(context(android.os.SystemClock.uptimeMillis() - stuck));
                    // 2) затем, если получится, — чем заняты остальные потоки
                    for (java.util.Map.Entry<Thread, StackTraceElement[]> en : Thread.getAllStackTraces().entrySet()) {
                        Thread th = en.getKey();
                        if (th == android.os.Looper.getMainLooper().getThread() || th == Thread.currentThread()) continue;
                        if (th.getState() != Thread.State.RUNNABLE && th.getState() != Thread.State.BLOCKED) continue;
                        if (en.getValue().length == 0) continue;
                        sb.append(th.getName()).append(" (").append(th.getState()).append("):\n");
                        for (int i = 0; i < Math.min(6, en.getValue().length); i++) sb.append("  ").append(en.getValue()[i]).append('\n');
                    }
                    String r = sb.toString();
                    writeFreeze(r.length() > 9000 ? r.substring(0, 9000) : r);
                } catch (Throwable ignored) { }
            }
        }, "ff-watchdog");
        w.setDaemon(true);
        w.start();
    }
}
