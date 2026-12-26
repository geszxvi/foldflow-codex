package com.george.w27wall;

import android.app.Application;

/** Ловит падения: текст ошибки сохраняется, при следующем запуске он виден в «Диагностике». */
public class W27App extends Application {
    private static volatile android.content.Context APP;
    static android.content.Context ctx() { return APP; }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_BACKGROUND || (level >= TRIM_MEMORY_RUNNING_LOW && level < TRIM_MEMORY_UI_HIDDEN))
            UnfoldWallpaperService.STILLS.evictAll();
    }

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
        startDiagnostics(prefs);
        Bg.run(() -> {
            Lib.recover(this);
            BackupArchive.cleanPreviousRuns(this);
            MediaImport.cleanPreviousRuns(this);
            WallpaperStorage.schedule(this);
        });
    }

    // Only the most recent process of this package is relevant. Wallpaper engines may
    // restart before an Activity is ever opened, so keep confirmed reports until shown.
    static final String REPORT = "confirmed_exit";
    static final String STALL = "last_ui_delay";
    private static final String START = "process_start", PID = "process_id";
    private final Object wake = new Object();
    private volatile long generation;
    private volatile boolean foreground;
    private int resumed;

    private void startDiagnostics(android.content.SharedPreferences prefs) {
        long start = System.currentTimeMillis() - (android.os.SystemClock.elapsedRealtime()
                - android.os.Process.getStartElapsedRealtime());
        long previous = prefs.getLong(START, 0);
        int pid = prefs.getInt(PID, 0);
        String crash = prefs.getString("last_crash", null);
        String header = "Fold Flow 2 " + prefs.getString("process_version", "?")
                + " · Android " + android.os.Build.VERSION.RELEASE + " · " + android.os.Build.MODEL + "\n";
        android.content.SharedPreferences.Editor edit = prefs.edit()
                .putString("process_version", Updater.installedName(this))
                .putLong(START, start).putInt(PID, android.os.Process.myPid());
        if (crash != null) edit.putString(REPORT, header + crash).remove("last_crash");
        edit.apply();
        Bg.run(() -> {
            // A legacy freeze.txt could be written by a completely healthy background process.
            new java.io.File(getFilesDir(), "freeze.txt").delete();
            if (previous <= 0 || pid <= 0 || previous >= start) return;
            try {
                android.app.ActivityManager am = getSystemService(android.app.ActivityManager.class);
                for (android.app.ApplicationExitInfo e :
                        am.getHistoricalProcessExitReasons(getPackageName(), pid, 4)) {
                    long at = e.getTimestamp();
                    if (at < previous || at > start || e.getPid() != pid ||
                            !getProcessName().equals(e.getProcessName())) continue;
                    int reason = e.getReason();
                    String kind = switch (reason) {
                        case android.app.ApplicationExitInfo.REASON_ANR -> "ANR";
                        case android.app.ApplicationExitInfo.REASON_CRASH -> "Java crash";
                        case android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash";
                        default -> null;
                    };
                    if (kind == null) return;
                    String info = new java.text.SimpleDateFormat("dd.MM HH:mm:ss", java.util.Locale.US)
                            .format(new java.util.Date(at)) + " · Android · " + kind + " · PID " + pid;
                    Store.log(this, info);
                    if (crash == null) {
                        long sampled = prefs.getLong("ui_delay_at", 0);
                        if ("ANR".equals(kind) && sampled >= previous && sampled <= at && at - sampled < 60000)
                            info += "\n" + prefs.getString(STALL, "");
                        prefs.edit().putString(REPORT, header + info).apply();
                    }
                    return;
                }
            } catch (RuntimeException ignored) { } // No exit record is not evidence of a crash.
        });
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(android.app.Activity a) {
                if (++resumed == 1) {
                    synchronized (wake) { generation++; foreground = true; wake.notifyAll(); }
                }
            }
            @Override public void onActivityPaused(android.app.Activity a) {
                if (--resumed == 0) {
                    synchronized (wake) { foreground = false; generation++; wake.notifyAll(); }
                }
            }
            @Override public void onActivityCreated(android.app.Activity a, android.os.Bundle b) { }
            @Override public void onActivityStarted(android.app.Activity a) { }
            @Override public void onActivityStopped(android.app.Activity a) { }
            @Override public void onActivityDestroyed(android.app.Activity a) { }
            @Override public void onActivitySaveInstanceState(android.app.Activity a, android.os.Bundle b) { }
        });
        startWatchdog();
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
            // Сторож не должен ждать блокировку библиотеки, пока основной поток завис.
            java.util.Map<String, ?> values = Store.prefs(this).getAll();
            StringBuilder fx = new StringBuilder();
            for (String k : new String[]{Store.FX_RIPPLE, Store.FX_PARALLAX, Store.FX_DIM, Store.FX_REVERSE, Store.FX_UNLOCK, Store.FX_NIGHT, Store.FX_SPARKLES, Store.FX_GLARE, Store.FX_TAPSPARK})
                for (String k2 : values.keySet()) if (k2.equals(k) || k2.startsWith(k + "@")) if (Boolean.TRUE.equals(values.get(k2))) fx.append(k2.replace("fx_", "")).append(' ');
            b.append("эффекты: ").append(fx.length() == 0 ? "нет" : fx.toString().trim()).append('\n');
        } catch (Throwable e) { b.append("(обстановка: ").append(e.getClass().getSimpleName()).append(")\n"); }
        try { b.append(UnfoldWallpaperService.states()); } catch (Throwable ignored) { }
        b.append("последние события (с до проверки):\n");
        synchronized (EVENTS) {
            for (String e : EVENTS) {
                String[] x = e.split("\\|", 3);
                long ago = now - Long.parseLong(x[0]);
                if (ago < 0) continue;
                b.append("  -").append(String.format(java.util.Locale.US, "%.1f", ago / 1000f)).append(" ").append(x[2])
                        .append(x[1].equals("main") ? "" : "  [" + x[1] + "]").append('\n');
            }
        }
        return b.toString();
    }

    private void startWatchdog() {
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        Thread w = new Thread(() -> {
            try {
                while (true) {
                    long epoch;
                    synchronized (wake) {
                        while (!foreground) wake.wait();
                        epoch = generation;
                    }
                    // One outstanding message. Time the reply itself, not the age of the last tick.
                    long sent = android.os.SystemClock.uptimeMillis();
                    java.util.concurrent.atomic.AtomicLong reply = new java.util.concurrent.atomic.AtomicLong();
                    main.post(() -> reply.set(android.os.SystemClock.uptimeMillis()));
                    boolean saved = false;
                    long last = sent;
                    while (foreground && generation == epoch) {
                        synchronized (wake) {
                            if (generation != epoch) break;
                            wake.wait(1000);
                        }
                        if (!foreground || generation != epoch) break;
                        long now = android.os.SystemClock.uptimeMillis();
                        long end = reply.get();
                        long delay = (end == 0 ? now : end) - sent;
                        if (now - last > 2500) saved = true; // Monitor itself was descheduled.
                        last = now;
                        if (!saved && (delay >= 5000 || (end != 0 && delay >= 1000))) {
                            saved = true;
                            try {
                                String note = "UI · " + delay + " ms · " +
                                        (end == 0 ? "ожидание ответа" : "ответ получен");
                                StringBuilder details = new StringBuilder(note);
                                if (end == 0) {
                                    StackTraceElement[] frames = main.getLooper().getThread().getStackTrace();
                                    for (int i = 0; i < Math.min(24, frames.length); i++)
                                        details.append("\n  ").append(frames[i]);
                                    details.append('\n').append(context(sent));
                                }
                                if (generation == epoch && foreground) {
                                    Store.log(this, note);
                                    if (delay >= 5000) Store.prefs(this).edit()
                                            .putLong("ui_delay_at", System.currentTimeMillis())
                                            .putString(STALL, details.toString()).apply();
                                }
                            } catch (RuntimeException ignored) { }
                        }
                        if (end != 0) break;
                    }
                }
            } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
        }, "ff-watchdog");
        w.setDaemon(true);
        w.start();
    }
}
