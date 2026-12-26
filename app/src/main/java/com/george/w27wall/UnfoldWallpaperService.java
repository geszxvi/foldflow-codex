package com.george.w27wall;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.service.wallpaper.WallpaperService;
import android.view.Surface;
import android.view.SurfaceHolder;

import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Живые обои для Galaxy Z Fold (v1.5).
 *
 * Рисование — OpenGL: сначала мгновенно показывается заранее сохранённый кадр,
 * затем без вспышек подхватывается видео. Видео готовится сразу при запуске обоев,
 * ещё до того как появится экран, — так анимация при раскрытии стартует быстрее.
 *
 * На Samsung Fold процесс обоев перезапускается при смене экрана, поэтому
 * «предыдущий экран» хранится в настройках.
 */
public class UnfoldWallpaperService extends WallpaperService {

    private static android.os.Handler MEDIA;

    /** Общий фоновый поток для всех видеоплееров обоев (оба экрана): подготовка и освобождение по очереди. */
    static synchronized android.os.Handler media() {
        if (MEDIA == null) {
            android.os.HandlerThread t = new android.os.HandlerThread("w27-media");
            t.start();
            MEDIA = new android.os.Handler(t.getLooper());
        }
        return MEDIA;
    }

    private static java.util.concurrent.ExecutorService DECODER;

    static synchronized java.util.concurrent.ExecutorService decoder() {
        if (DECODER == null) DECODER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> new Thread(r, "w27-decode"));
        return DECODER;
    }

    /** Общий кэш готовых кадров: несколько экземпляров обоев (рабочий стол, блокировка, превью) не декодируют одно и то же. */
    static final android.util.LruCache<String, Bitmap> STILLS = new android.util.LruCache<String, Bitmap>(
            (int) Math.min(96L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 6)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    static Bitmap cachedDecode(File f, int maxSide) {
        if (f == null) return null;
        String key = f.getPath() + "|" + f.lastModified() + "|" + maxSide;
        synchronized (STILLS) { Bitmap b = STILLS.get(key); if (b != null) return b; }
        Bitmap b = Lib.decode(f, maxSide);
        if (b != null) synchronized (STILLS) { STILLS.put(key, b); }
        return b;
    }

    /** Экраны, на которых прямо сейчас работают наши обои (не превью). Приложение и обои — в одном процессе. */
    static final java.util.Map<Object, String> LIVE = new java.util.concurrent.ConcurrentHashMap<>();

    /** Состояние всех живых экземпляров обоев — для отчёта о зависании. */
    static String states() {
        StringBuilder b = new StringBuilder();
        for (Object o : LIVE.keySet())
            if (o instanceof UnfoldEngine) try { b.append(((UnfoldEngine) o).state()).append('\n'); } catch (Throwable ignored) { }
        return b.toString();
    }

    static boolean runningOn(String screen) {
        return screen != null && LIVE.containsValue(screen);
    }

    /** Какой вариант обоев (светлая обложка — тёмный текст) работает на этом экране; null — не знаем. */
    static Boolean lightOn(String screen) {
        if (screen == null) return null;
        for (java.util.Map.Entry<Object, String> e : LIVE.entrySet())
            if (screen.equals(e.getValue()) && e.getKey() instanceof UnfoldEngine) return ((UnfoldEngine) e.getKey()).lightVariant();
        return null;
    }

    @Override
    public Engine onCreateEngine() {
        return new UnfoldEngine();
    }

    private class UnfoldEngine extends Engine implements
            SharedPreferences.OnSharedPreferenceChangeListener, SurfaceTexture.OnFrameAvailableListener {

        private static final long TRIGGER_WINDOW_MS = 6000;
        private static final long IMAGE_ANIM_MS = 900;
        private static final int M_BLANK = 0, M_STILL = 1, M_VIDEO = 2;

        private final Handler main = new Handler(Looper.getMainLooper());
        private HandlerThread glThread;
        private Handler gl;
        private final GlScene scene = new GlScene();
        private volatile Surface videoSurface;

        private SharedPreferences prefs;
        private String screen;
        private int width, height;
        private String loadedSig;

        // главный поток
        private Lib.Item item;
        private volatile String liveScene;                   // живая сцена текущих обоев (null — картинка/видео)
        private volatile long armAt;                         // когда экран подготовили к анимации
        private boolean liveArmed;                           // экран вот-вот загорится — держим первый кадр сцены
        private boolean liveBroken;                          // сцена не собралась на этом телефоне — показываем готовый кадр
        private volatile Lib.Slot slot;
        private MediaPlayer player;
        private boolean prepared;
        private boolean visible, switchChecked, pendingPlay;
        private long pendingAt;
        private long physicalAt;
        private boolean reverseMode;          // сейчас загружено обратное видео
        // эффекты (GL-поток)
        private long rippleStart = -1;
        private float parTargetX, parTargetY, parX, parY;
        private float[] baseOri;
        private volatile boolean fxPosted;
        private volatile long frameAt;                       // когда последний раз рисовали кадр (uptime)
        private volatile boolean glVisible, saving;
        private volatile android.app.WallpaperColors colors;
        private long lastPlayAt;          // когда телефон физически начали открывать/закрывать (elapsedRealtime)
        private long createdAt = SystemClock.elapsedRealtime();
        private android.hardware.SensorManager sensors;
        private float lastAngle = -1f;
        private boolean pairInner, quick, atStart, refreshCut;
        private volatile boolean retired;
        private boolean rateChanged;
        private long visibleAt, surfaceAt, prepareMs, preparedAt, sourceLength;
        private int rateStep, dropBase;
        private float normalSpeed;
        private volatile PairLaunch.Sample sample;

        private void primeStart() {
            if (!quick || visible || retired || item == null || reverseMode
                    || saving || displayOff) return;
            if (player == null && backup == null && !preparing) {
                prepareVideo(Lib.source(UnfoldWallpaperService.this, item, slot));
            } else if (prepared && !atStart && !isPlayingSafe()) {
                try {
                    player.seekTo(0, MediaPlayer.SEEK_CLOSEST_SYNC);
                    atStart = true;
                } catch (IllegalStateException ignored) { }
            }
        }

        private void finishSample() {
            PairLaunch.Sample s = sample;
            sample = null;
            if (s == null) return;
            int dropped = PairLaunch.drops(player);
            String summary = s.report(L.russian(),
                    dropped >= dropBase && dropBase >= 0 ? dropped - dropBase : -1);
            prefs.edit().putString(PairLaunch.LAST, summary).apply();
            log(summary);
        }

        // Called only during playback. A delayed speed setter on a paused
        // MediaPlayer can restart it while the wallpaper is hidden.
        private void adjustRate(long now) {
            PairLaunch.Sample s = sample;
            if (s == null || s.gain == 0 || rateStep >= 4 || !visible) return;
            int step = (int) Math.min(4, (now - s.start) / 200);
            if (step <= rateStep) return;
            rateStep = step;
            float speed = normalSpeed * (1f + s.gain / 500f * (1f - step / 4f));
            try {
                player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed));
                rateChanged = step != 4;
            } catch (RuntimeException ignored) {
                rateStep = 4;
                try {
                    player.setPlaybackParams(player.getPlaybackParams().setSpeed(normalSpeed));
                    rateChanged = false;
                } catch (RuntimeException failed) { rateChanged = true; }
            }
        }

        // GL-поток
        private int mode = M_BLANK;
        private CountDownLatch awaitFrame;
        private float[] crop = {0, 0, 1, 1};
        private float[] stillCrop = {0, 0, 1, 1};
        private Bitmap startBmp, holdBmp;
        private long animStart = -1;
        private long playOnceAt;

        private final BroadcastReceiver screenReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())
                        || android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED.equals(i.getAction())) {
                    refreshSaving();
                } else if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                    displayOff = true;
                    suspendPlayback();
                    // Первый кадр анимации кладём, только если при следующем включении она действительно начнётся
                    // (разблокировка, «всегда», свои обои блокировки). Иначе — финальный кадр: раньше экран мог
                    // так и остаться на первом кадре, если телефон не раскрывали (застывшие обои на внешнем экране)
                    boolean expect = hasLock() || prefs.getBoolean(Store.FX_UNLOCK, false)
                            || Store.always(UnfoldWallpaperService.this, prefs);
                    if (expect && !saving) {
                        armAt = SystemClock.elapsedRealtime();     // не начнётся — вернём обычный кадр (disarm)
                        gl.post(() -> showStill(true));
                    } else gl.post(() -> { if (animStart < 0) showStill(false); });
                    // свои обои для блокировки: готовим их, пока экран погашен
                    if (hasLock()) main.postDelayed(() -> { loadedSig = null; loadItem(); }, 700);
                } else if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) {
                    displayOff = false;
                    updateMotion();
                    log(L.t("экран включён"));
                    if (hasLock()) loadItem();
                    request();
                } else if (Intent.ACTION_USER_PRESENT.equals(i.getAction()) && hasLock()) {
                    // разблокировали — с обоев блокировки переходим на обои рабочего стола с анимацией
                    log(L.t("разблокировка: обои рабочего стола"));
                    loadedSig = null;
                    loadItem();
                    lastPlayAt = 0;
                    request();
                } else if (Intent.ACTION_USER_PRESENT.equals(i.getAction()) && prefs.getBoolean(Store.FX_UNLOCK, false)) {
                    log(L.t("разблокировка"));
                    if (pairInner && sample != null) return;
                    lastPlayAt = 0;                          // разрешаем запуск сразу после «экран включён»
                    request();
                }
            }
        };

        private int hingeDelay = -1;

        /** При выключенном дисплее и в режиме экономии датчик не нужен. */
        private void hingeRate(int delay) {
            if (sensors == null || delay == hingeDelay) return;
            android.hardware.Sensor hinge = sensors.getDefaultSensor(android.hardware.Sensor.TYPE_HINGE_ANGLE);
            if (hinge == null) return;
            sensors.unregisterListener(hingeListener);
            if (delay >= 0) sensors.registerListener(hingeListener, hinge, delay);
            else lastAngle = -1;
            hingeDelay = delay;
        }

        private void refreshSaving() {
            boolean next = Store.saving(UnfoldWallpaperService.this, prefs);
            if (next == saving) return;
            saving = next;
            if (saving) {
                suspendPlayback();
                boolean video = slot != null && slot.video();
                gl.post(() -> {
                    if (video) showStill(false);
                    else render();
                });
            } else updateMotion();
        }

        private void suspendPlayback() {
            pendingPlay = reverseMode = false;
            recoveries = 0;
            armAt = physicalAt = 0;
            releasePlayer();
            updateMotion();
        }

        private void updateMotion() {
            glVisible = visible && !displayOff && !saving;
            hingeRate(displayOff || saving || isPreview() ? -1 : visible
                    ? android.hardware.SensorManager.SENSOR_DELAY_FASTEST : android.hardware.SensorManager.SENSOR_DELAY_NORMAL);
            updateTiltSensor();
            main.removeCallbacks(restGuard);
            main.removeCallbacks(aliveGuard);
            if (glVisible) {
                gl.post(() -> { if (glVisible) { kickFx(); startLiveTick(); } });
                main.postDelayed(restGuard, 3000);
                main.postDelayed(aliveGuard, 2500);
            } else {
                gl.post(() -> {
                    gl.removeCallbacks(liveTick);
                    gl.removeCallbacks(imageFrame);
                    gl.removeCallbacks(fxFrame);
                    fxPosted = liveArmed = scene.burstAlive = false;
                    animStart = rippleStart = -1;
                    awaitFrame = null;
                });
            }
        }

        private final Runnable holdWatcher = new Runnable() {
            @Override
            public void run() {
                if (player == null || !prepared) return;
                try {
                    if (!player.isPlaying()) {
                        if (visible && expectingVideo)
                            main.postDelayed(this, 16);
                        else { finishSample(); gl.post(() -> kickFx()); }
                        return;
                    }   // ролик доиграл — эффекты идут дальше
                    adjustRate(SystemClock.elapsedRealtime());
                    int stop = stopPoint();
                    if (!reverseMode && stop < player.getDuration() - 30 && player.getCurrentPosition() >= stop) {
                        // Never let an old position returned just after seek cancel this launch.
                        if (delivered == frameBase && SystemClock.uptimeMillis() - watchStart < 350) {
                            main.postDelayed(this, 16);
                            return;
                        }
                        if (delivered == frameBase || (delivered - frameBase < 2 && stop > 500 && SystemClock.uptimeMillis() - watchStart > 350)) {
                            recoverPlayer("нет смены кадров до остановки"); return;
                        }
                        stopWatch();
                        player.pause();
                        finishSample();
                        // видео встало: кадров от ролика больше нет — разбудить цикл эффектов (искры, параллакс)
                        gl.post(() -> kickFx());
                        return;
                    }
                    main.postDelayed(this, 16);
                } catch (IllegalStateException ignored) { }
            }
        };

        // ---------- жизненный цикл ----------

        @Override
        public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            setTouchEventsEnabled(true);      // касания по пустому месту рабочего стола — для ряби
            prefs = new FxPrefs(Store.prefs(UnfoldWallpaperService.this), () -> screen);   // эффекты этого экрана
            prefs.registerOnSharedPreferenceChangeListener(this);

            glThread = new HandlerThread("w27-gl");
            glThread.start();
            gl = new Handler(glThread.getLooper());
            gl.post(this::initScene);

            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_SCREEN_ON);
            f.addAction(Intent.ACTION_SCREEN_OFF);
            f.addAction(Intent.ACTION_USER_PRESENT);
            f.addAction(Intent.ACTION_BATTERY_CHANGED);
            f.addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
            saving = Store.saving(UnfoldWallpaperService.this, prefs);
            android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
            displayOff = pm != null && !pm.isInteractive();
            registerReceiver(screenReceiver, f, Context.RECEIVER_NOT_EXPORTED);

            // Датчик шарнира: точный момент, когда телефон начали открывать или закрывать.
            // Записывается сразу на диск — процесс обоев на Fold при смене экрана перезапускается.
            sensors = (android.hardware.SensorManager) getSystemService(Context.SENSOR_SERVICE);
            updateMotion();

            // Экран известен ещё до появления поверхности — начинаем готовить видео сразу
            screen = Store.screenFor(UnfoldWallpaperService.this, engineDisplay());
            log(L.t("обои запущены на ") + screen + (isPreview() ? L.t(" (превью)") : ""));
            loadItem();
        }

        private android.view.Display engineDisplay() {
            try { return getDisplayContext().getDisplay(); }
            catch (RuntimeException unavailable) { return null; }
        }

        private void initScene() {
            if (retired || videoSurface != null) return;
            try { videoSurface = scene.init(this, gl); }
            catch (RuntimeException failure) {
                log("EGL init · " + failure.getClass().getSimpleName());
                scene.release();
            }
        }

        private final android.hardware.SensorEventListener hingeListener = new android.hardware.SensorEventListener() {
            @Override
            public void onSensorChanged(android.hardware.SensorEvent e) {
                float a = e.values[0];
                if (lastAngle >= 0) {
                    if (lastAngle < 12f && a >= 12f) {
                        mark("unfold_at");
                        if (!isPreview()) prefs.edit().putLong("unfold_signal", e.timestamp / 1_000_000L).apply();
                        armStart(Store.INNER);
                        W27App.ev("раскрывают телефон");
                    }
                    else if (lastAngle > 150f && a <= 150f) { mark("fold_at"); armStart(Store.COVER); W27App.ev("складывают телефон"); }
                }
                lastAngle = a;
            }
            @Override
            public void onAccuracyChanged(android.hardware.Sensor s, int acc) { }
        };

        /**
         * Телефон начали открывать (или закрывать): экран, который сейчас загорится, заранее
         * перерисовываем на первый кадр анимации. Иначе система на миг показывает то, что было
         * на нём в прошлый раз (финальный кадр), и при быстром раскрытии видна вспышка.
         */
        private void armStart(String target) {
            if (isPreview() || visible || saving || displayOff || !target.equals(screen) || slot == null) return;
            armAt = SystemClock.elapsedRealtime();
            if (liveScene != null || !slot.video()) {
                // живая сцена — её первый кадр; картинка — в начале своего приближения
                gl.post(() -> { if (!visible) { liveArmed = true; render(); } });
                return;
            }
            if (Store.COVER.equals(target) && prefs.getBoolean(Store.FX_REVERSE, false) && item != null && !"collection".equals(item.tag)) return;
            primeStart();
            gl.post(() -> { if (!glVisible && startBmp != null) showStill(true); });
        }

        /** Экран готовили к анимации, а она так и не началась — возвращаем обычный кадр. */
        private void disarm(long armed, boolean last) {
            if (armAt != armed || lastPlayAt >= armed) return;
            if (expectingVideo || (pendingPlay && (!last || preparing || recoveries > 0))) return;                // видео ещё готовится — подождём
            armAt = 0;
            if (last && pendingPlay && !isPlayingSafe()) pendingPlay = false;   // так и не запустилось — не ждём
            gl.post(() -> {
                if (animStart >= 0) return;
                if (liveArmed) { liveArmed = false; render(); }
                else if (mode == M_STILL && !expectingVideo) showStill(false);
                else if (mode == M_VIDEO && last) main.post(this::settleInterrupted);
            });
        }

        private void mark(String key) {
            // apply(), не commit(): запись на диск в главном потоке при каждом гашении экрана тормозила обои
            prefs.edit().putLong(key, SystemClock.elapsedRealtime()).apply();
        }

        @Override
        public void onDestroy() {
            retired = true;
            glVisible = visible = false;
            firstFrame = new CountDownLatch(0);
            super.onDestroy();
            LIVE.remove(this);
            if (sensors != null) { sensors.unregisterListener(hingeListener); sensors.unregisterListener(tilt); }
            main.removeCallbacksAndMessages(null);
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            try { unregisterReceiver(screenReceiver); } catch (Throwable ignored) { }
            releasePlayer();
            gl.post(() -> {
                gl.removeCallbacksAndMessages(null);
                recycleStills();
                videoSurface = null;
                try { scene.release(); } finally { glThread.quitSafely(); }
            });
        }

        @Override
        public void onSurfaceCreated(SurfaceHolder holder) {
            super.onSurfaceCreated(holder);
            surfaceAt = SystemClock.elapsedRealtime();
            trace("поверхность создана");
            Surface s = holder.getSurface();
            gl.post(() -> {
                initScene();
                if (!retired && videoSurface != null && s.isValid() && !scene.attach(s)) log("EGL: нет поверхности");
            });
        }

        @Override
        public void onSurfaceChanged(SurfaceHolder holder, int format, int w, int h) {
            super.onSurfaceChanged(holder, format, w, h);
            trace("поверхность " + w + "×" + h);
            width = w;
            height = h;
            String s = Store.rememberScreen(UnfoldWallpaperService.this, engineDisplay(), w, h);
            if (!isPreview() && s != null) {
                LIVE.put(this, s);
                // какой вариант обоев (цвет текста) стоит на этом экране — помним, даже когда экран выключен
                prefs.edit().putBoolean(Store.installedKey(s), true).putBoolean("tone_on_" + s, lightVariant()).apply();
            }
            boolean changed = s != null && !s.equals(screen);
            if (changed) {
                screen = s;
                switchChecked = false;
            }
            // Уточнение размера поверхности меняет обрезку, но не источник декодера.
            float[] resized = !changed && slot != null && slot.video() && w > 0 && h > 0
                    ? Lib.effectiveCrop(slot, (float) w / h) : null;
            gl.post(() -> {
                scene.setSize(w, h);
                if (resized != null) crop = stillCrop = resized;
                if (!changed) render();
            });
            loadItem();
            checkSwitch();
        }

        @Override
        public void onSurfaceRedrawNeeded(SurfaceHolder holder) {
            super.onSurfaceRedrawNeeded(holder);
            trace("перерисовка");
            // Один бюджет на первый доступный кадр и перерисовку поверхности.
            long w0 = SystemClock.uptimeMillis();
            try { firstFrame.await(400, TimeUnit.MILLISECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            long waited = SystemClock.uptimeMillis() - w0;
            if (waited > 300) W27App.ev("обои " + screen + ": ждали кадр " + waited + " мс");
            runOnGl(this::render, Math.max(0, 400 - waited));
        }

        @Override
        public void onSurfaceDestroyed(SurfaceHolder holder) {
            super.onSurfaceDestroyed(holder);
            trace("поверхность убрана");
            runOnGl(scene::detach, 400);
        }

        @Override
        public void onVisibilityChanged(boolean v) {
            trace(v ? "видно" : "скрыто");
            if (v && !visible) visibleAt = SystemClock.elapsedRealtime();
            visible = v;
            updateMotion();
            if (v) {
                Store.rotateIfDue(UnfoldWallpaperService.this);
                if (!isPreview() && screen != null) {
                    // Загорелся этот экран — значит, другой погас. Сразу кладём на другой первый кадр анимации:
                    // когда телефон раскроют или закроют, система на миг покажет именно его, а не финальный кадр.
                    // Не зависит от датчика шарнира, который сообщает о раскрытии с опозданием.
                    for (Object o : LIVE.keySet())
                        if (o != this && o instanceof UnfoldEngine && !screen.equals(((UnfoldEngine) o).screen))
                            ((UnfoldEngine) o).armStart(((UnfoldEngine) o).screen);
                    // Этот экран готовили к анимации, а она не началась (энергосбережение, режим) — показываем обычный кадр
                    long armed = armAt;
                    if (armed > 0) { main.postDelayed(() -> disarm(armed, false), 900); main.postDelayed(() -> disarm(armed, true), 2500); }
                }
            }
            if (!v) {
                if (!isPreview() && screen != null) mark("hidden_" + screen + "_at");
                switchChecked = false;
                pausePlayer();
                scheduleIdleRelease();
                for (Object o : LIVE.keySet())
                    if (o instanceof UnfoldEngine other && other != this && other.quick && !other.visible)
                        other.scheduleIdleRelease();
                if (refreshCut && quick) { loadedSig = null; loadItem(); }
                if (quick && Store.COVER.equals(prefs.getString(Store.KEY_LAST_VISIBLE, null))) primeStart();
                return;
            }
            // превью-экземпляр стал виден — теперь можно готовить видео;
            // и для обычных обоев: если плеер потерян (отобран системой, ошибка) — поднимаем заново
            if (player == null && backup == null && !preparing && !videoOnly && decoderRetry == null
                    && !reverseMode && item != null && slot != null && slot.video()) {
                if (!isPreview()) log(L.t("плеер восстановлен при показе"));
                prepareVideo(Lib.source(UnfoldWallpaperService.this, item, slot));
            }
            boolean once = playOnceAt > 0 && SystemClock.elapsedRealtime() - playOnceAt < 15000;
            if (once) { playOnceAt = 0; log(L.t("проиграть анимацию — по кнопке")); }
            // A physical handoff wins over screen-on and "always" on the same display change.
            boolean handoff = pairInner && !switchChecked
                    && Store.COVER.equals(prefs.getString(Store.KEY_LAST_VISIBLE, null));
            if (!handoff && (once || Store.always(UnfoldWallpaperService.this, prefs))) request();
            checkSwitch();
            if (!pendingPlay) settleInterrupted();
            tryPlay();
        }

        /**
         * Анимацию прервали на середине (ушли в приложение, погас экран, система забрала обои) и запускать её
         * снова никто не собирается — тогда плеер стоял бы на случайном промежуточном кадре. Ставим кадр остановки.
         */
        private void settleInterrupted() {
            if (expectingVideo || reverseMode || player == null || !prepared || isPlayingSafe()) return;
            if (quick && atStart) {
                if (armAt == 0) gl.post(() -> showStill(false));
                return;
            }
            int pos, stop;
            try { pos = player.getCurrentPosition(); stop = stopPoint(); } catch (IllegalStateException e) { return; }
            if (pos >= stop - 80) return;                    // уже на кадре остановки
            MediaPlayer p = player;
            try { p.seekTo(stop, MediaPlayer.SEEK_CLOSEST); } catch (IllegalStateException ignored) { }
            gl.post(() -> { if (animStart < 0) showStill(false); });
            log(L.t("анимация была прервана — показан кадр остановки"));
        }

        /** Обои стали видны на другом экране, чем в прошлый раз, — это раскрытие или закрытие. */
        private void checkSwitch() {
            if (!visible || screen == null || switchChecked || isPreview()) return;
            switchChecked = true;
            String last = prefs.getString(Store.KEY_LAST_VISIBLE, null);
            if (!screen.equals(last)) {
                prefs.edit().putString(Store.KEY_LAST_VISIBLE, screen).apply();
                if (last != null) {
                    long now = SystemClock.elapsedRealtime();
                    long hinge = prefs.getLong(Store.INNER.equals(screen) ? "unfold_at" : "fold_at", 0);
                    long hidden = prefs.getLong("hidden_" + last + "_at", 0);
                    long t = now - hinge < 4000 ? hinge : now - hidden < 4000 ? hidden : createdAt;
                    log(L.t("переход ") + last + " → " + screen + L.t(": шарнир ") + (now - hinge < 4000 ? (now - hinge) + L.t(" мс назад") : "—")
                            + L.t(", обои запущены ") + (now - createdAt) + L.t(" мс назад"));
                    if (Store.INNER.equals(last) && Store.COVER.equals(screen) && startReverse(t)) return;
                    if (pairInner && Store.COVER.equals(last))
                        t = PairLaunch.earliest(now, prefs.getLong("unfold_signal", hinge), hidden, surfaceAt);
                    request(t);
                }
            }
        }

        /** Закрыли телефон: на внешнем экране ролик идёт назад (если включено и обратное видео готово). */
        private boolean startReverse(long phys) {
            if (saving || displayOff || !prefs.getBoolean(Store.FX_REVERSE, false) || item == null || slot == null || !slot.video()) return false;
            if ("collection".equals(item.tag)) return false;   // у пар коллекции своя анимация закрытия
            File rev = Reverser.revFile(UnfoldWallpaperService.this, item, slot);
            if (!rev.exists()) return false;
            releasePlayer();
            reverseMode = true;
            recoveries = 0;
            gl.post(() -> showStill(false));                 // обратный ролик начинается с кадра остановки
            pendingPlay = true;
            pendingAt = SystemClock.elapsedRealtime();
            physicalAt = phys;
            prepareVideo(rev);
            log(L.t("обратная анимация (") + screen + ")");
            return true;
        }

        @Override
        public void onSharedPreferenceChanged(SharedPreferences p, String key) {
            if (retired) return;
            if (key == null || Store.SYS_SAVER.equals(key)) refreshSaving();
            if (quick && item != null && (PairLaunch.READY + item.id).equals(key)) {
                if (visible) refreshCut = true;
                else { loadedSig = null; loadItem(); }
            }
            if (PairLaunch.ORIGINAL.equals(key) && pairInner) {
                main.post(() -> { loadedSig = null; loadItem(); });
            }
            if (key == null || key.startsWith("active_") || "library_rev".equals(key) || Store.KEY_HOLD.equals(key)) {
                main.removeCallbacks(reload);
                main.post(reload);
            }
            if (Store.SYS_COLORS.equals(key)) main.post(this::notifyColorsChanged);
            if (Store.KEY_PLAY_ONCE.equals(key)) playOnceAt = SystemClock.elapsedRealtime();   // проиграть, когда обои станут видны
            if (key != null && (key.startsWith("fx_") || key.startsWith("adj_"))) {
                main.post(this::updateTiltSensor);
                gl.post(this::render);
            }
        }

        // ---------- загрузка обоев ----------

        private final Runnable reload = () -> { loadedSig = null; loadItem(); };

        /** Есть ли отдельные обои для экрана блокировки на этом экране. */
        private boolean hasLock() {
            return screen != null && prefs.getString(Store.lockKey(screen), null) != null;
        }

        private boolean keyguardLocked() {
            try {
                android.app.KeyguardManager km = getSystemService(android.app.KeyguardManager.class);
                return km != null && km.isKeyguardLocked();
            } catch (Throwable e) { return false; }
        }

        private void loadItem() {
            if (retired || screen == null) return;
            String id = prefs.getString(Store.activeKey(screen), null);
            String lockId = prefs.getString(Store.lockKey(screen), null);
            if (lockId != null && keyguardLocked() && Lib.get(UnfoldWallpaperService.this, lockId) != null) id = lockId;
            float aspect = width > 0 && height > 0 ? (float) width / height : Store.aspect(UnfoldWallpaperService.this, screen);
            // Подпись — по самим обоям этого экрана (файл и кадр), а не по «ревизии библиотеки»:
            // раньше любое сохранение любых обоев (даже просто открыть их в приложении) заставляло
            // оба экрана заново готовить свои видео — это и подвешивало приложение.
            Lib.Item it = Lib.get(UnfoldWallpaperService.this, id);
            Lib.Slot sl = it == null ? null : it.slot(screen);
            String sig = screen + "|" + id + "|" + (sl == null ? "-" : sl.src + java.util.Arrays.toString(sl.crop))
                    + "|" + (sl != null && sl.video() ? "video" : Math.round(aspect * 100))
                    + "|" + prefs.getString(Store.KEY_HOLD, "end");
            if (sig.equals(loadedSig)) return;
            loadedSig = sig;
            long t0 = SystemClock.uptimeMillis();
            releasePlayer();
            recoveries = 0;
            reverseMode = false;
            videoFile = null;

            slot = sl;
            item = slot == null ? null : it;
            pairInner = !isPreview() && Store.INNER.equals(screen) && PairLaunch.supports(item)
                    && slot.video() && !prefs.getBoolean(Store.TEST_PHONE, false);
            quick = pairInner && !prefs.getBoolean(PairLaunch.ORIGINAL, false);
            refreshCut = false;
            CountDownLatch ready = new CountDownLatch(item == null ? 0 : 1);
            firstFrame.countDown();
            firstFrame = ready;
            // живая сцена — только на тех экранах, где она есть; на остальных обычная картинка из её кадров
            liveScene = item != null && item.scene != null && !item.scene.isEmpty()
                    && LiveScenes.onScreen(item.scene, !Store.COVER.equals(screen)) ? item.scene : null;
            if (glVisible) startLiveTick();
            if (item == null) {
                gl.post(() -> { recycleStills(); scene.setStill(null); mode = M_BLANK; render(); });
                return;
            }

            float[] c = Lib.effectiveCrop(slot, aspect);
            Lib.Item fItem = item;
            Lib.Slot fSlot = slot;

            log("загрузка обоев (" + screen + "): " + item.name + " · " + (SystemClock.uptimeMillis() - t0) + " мс");
            if (slot.video()) {
                File start = Lib.still(UnfoldWallpaperService.this, item, slot, "start");
                File hold = Lib.still(UnfoldWallpaperService.this, item, slot,
                        "end".equals(prefs.getString(Store.KEY_HOLD, "end")) ? "end" : "mid");
                // нужен первый кадр анимации: запуск уже запрошен или телефон только что раскрыли/закрыли на этот экран
                // (обои пересоздаются при раскрытии — запрос на запуск придёт чуть позже)
                long hingeAt = prefs.getLong(Store.INNER.equals(screen) ? "unfold_at" : "fold_at", 0);
                boolean wantStart = !saving && (pendingPlay || SystemClock.elapsedRealtime() - hingeAt < 4000
                        || (quick && Store.COVER.equals(prefs.getString(Store.KEY_LAST_VISIBLE, null))));
                gl.post(() -> {
                    recycleStills();
                    awaitFrame = null;
                    mode = M_STILL;
                    stillIsStart = wantStart;
                    crop = stillCrop = c;
                });
                // Картинки декодируются в отдельном потоке (общий кэш на все экземпляры обоев),
                // а GL-поток только загружает готовое — он не занят по секунде и главный поток его не ждёт
                decoder().execute(() -> {
                    // Сначала тот кадр, который нужен прямо сейчас (при раскрытии — первый кадр анимации),
                    // и сразу на экран; второй — следом. Раньше экран ждал оба и успевал показать чёрное.
                    File first = wantStart ? start : hold;
                    if (ready != firstFrame) return;
                    Bitmap fb = cachedDecode(first, 2600);
                    gl.post(() -> {
                        if (ready != firstFrame) return;
                        if (wantStart) startBmp = fb; else holdBmp = fb;
                        if (mode != M_VIDEO && stillIsStart == wantStart && fb != null) {
                            drawStill(fb);
                            ready.countDown();
                        }
                    });
                    if (ready != firstFrame) return;
                    Bitmap sb = wantStart ? fb : cachedDecode(start, 2600), hb = wantStart ? cachedDecode(hold, 2600) : fb;
                    gl.post(() -> {
                        if (ready != firstFrame) return;
                        startBmp = sb;
                        holdBmp = hb;
                        if (mode != M_VIDEO) {
                            Bitmap b = stillIsStart ? sb : hb;
                            if (b == null) b = stillIsStart ? hb : sb;
                            drawStill(b);
                            ready.countDown();
                        }
                        updateColors(holdBmp);
                    });
                });
                // превью-экземпляры (в выборе обоев) готовят видео, только когда их видно — декодеров на всех не хватает
                if (!isPreview() || visible) prepareVideo(Lib.source(UnfoldWallpaperService.this, item, slot));
            } else {
                File src = Lib.source(UnfoldWallpaperService.this, fItem, fSlot);
                String key = src.getPath() + "|" + java.util.Arrays.toString(c) + "|" + Math.max(width, 1080) + "x" + Math.max(height, 1080);
                decoder().execute(() -> {
                    if (ready != firstFrame) return;
                    Bitmap got;
                    synchronized (STILLS) { got = STILLS.get(key); }
                    if (got == null) {
                        got = decodeRegion(src, fSlot, c);
                        if (ready != firstFrame) return;
                        if (got != null) synchronized (STILLS) { STILLS.put(key, got); }
                    }
                    Bitmap fb = got;
                    gl.post(() -> {
                    if (ready != firstFrame) return;
                    recycleStills();
                    holdBmp = fb;
                    stillCrop = new float[]{0, 0, 1, 1};
                    updateColors(holdBmp);
                    if (holdBmp != null) {
                        scene.setStill(holdBmp);
                        loadedStill = null;
                        mode = M_STILL;
                        log(L.t("картинка готова (") + screen + ") " + holdBmp.getWidth() + "×" + holdBmp.getHeight());
                    } else {
                        mode = M_BLANK;
                    }
                    render();
                    ready.countDown();
                    main.post(this::tryPlay);
                    });
                });
            }
        }

        /** Отдельный сигнал для каждой загрузки. Кадр может прийти как из JPEG, так и из видео. */
        private volatile CountDownLatch firstFrame = new CountDownLatch(0);

        /**
         * Плеер создаётся, готовится и освобождается в отдельном общем потоке «w27-media», строго по очереди.
         * Обои живут в одном процессе с приложением: раньше release() и подготовка шли в главном потоке
         * и при смене обоев подвешивали интерфейс приложения (чёрный экран, «не отвечает»).
         */
        private int playerGen;
        private final java.util.concurrent.atomic.AtomicInteger latestGen = new java.util.concurrent.atomic.AtomicInteger();
        private MediaPlayer mediaOwned;                       // только в потоке плееров: последний созданный плеер этого экземпляра

        // Per visible playback request, independent of the UI watchdog.
        private volatile boolean expectingVideo;
        private int recoveries;
        private volatile int delivered;
        private int frameBase;
        private long watchStart;
        private volatile long videoAt;
        private volatile SilentVideo backup;
        private boolean videoOnly;
        private Runnable decoderRetry;
        private File videoFile;
        private boolean displayOff;

        private void videoIssue(String why) {
            String detail = screen + (backup != null ? " · video-only" : " · player")
                    + " · " + why + " · frames=" + (expectingVideo ? delivered - frameBase : 0);
            W27App.ev(detail);
            Bg.run(() -> {
                String music = "?";
                try {
                    android.media.AudioManager audio = getSystemService(android.media.AudioManager.class);
                    music = Boolean.toString(audio.isMusicActive());
                } catch (RuntimeException ignored) { }
                Store.log(UnfoldWallpaperService.this, detail + " · music=" + music);
            });
        }

        private boolean canRecover() {
            return visible && !retired && !displayOff && item != null && slot != null &&
                    slot.video() && !saving;
        }

        private final Runnable videoCheck = new Runnable() {
            @Override public void run() {
                if (!expectingVideo || !visible || retired || displayOff) return;
                long now = SystemClock.uptimeMillis();
                long gap = now - Math.max(watchStart, videoAt);
                if ((delivered - frameBase < 2 && now - watchStart >= 850) ||
                        gap >= 900 || (backup == null && !isPlayingSafe() && gap >= 350)) {
                    recoverPlayer("нет новых кадров " + gap + " мс");
                    return;
                }
                main.postDelayed(this, 200);
            }
        };

        private void watchVideo() {
            main.removeCallbacks(prepareCheck);
            main.removeCallbacks(videoCheck);
            frameBase = delivered;
            watchStart = SystemClock.uptimeMillis();
            expectingVideo = true;
            main.postDelayed(videoCheck, 600);
        }

        private void stopWatch() {
            expectingVideo = false;
            main.removeCallbacks(videoCheck);
            main.removeCallbacks(prepareCheck);
        }

        private final Runnable prepareCheck = () -> {
            if (pendingPlay && visible && !displayOff && !prepared && backup == null)
                recoverPlayer("тайм-аут подготовки");
        };

        private void watchPreparation() {
            if (pendingPlay && visible && !displayOff && !main.hasCallbacks(prepareCheck))
                main.postDelayed(prepareCheck, 2300);
        }

        private void recoverPlayer(String why) {
            if (retired || item == null || slot == null || !slot.video()) return;
            boolean requested = pendingPlay || expectingVideo;
            boolean reverse = reverseMode;
            boolean silent = videoOnly;
            File file = videoFile;
            videoIssue(why);
            releasePlayer();
            reverseMode = false;
            pendingPlay = false;
            if (!requested || !canRecover() || ++recoveries > 2) {
                if (requested && !visible && !displayOff) pendingPlay = true;
                gl.post(() -> showStill(false));
                return;
            }
            if (file == null) file = Lib.source(UnfoldWallpaperService.this, item, slot);
            final File source = file;
            if (recoveries == 1) {
                // Give the visible wallpaper priority over a warm decoder on the hidden display.
                for (Object o : LIVE.keySet()) {
                    if (o instanceof UnfoldEngine other && other != this && !other.visible
                            && !other.pendingPlay && !other.retired && (other.player != null || other.preparing)) {
                        other.releasePlayer();
                        other.reverseMode = false;
                    }
                }
                if (!silent) {
                    playVideoOnly(source, reverse, 0);
                    return;
                }
            }
            pendingPlay = true;
            pendingAt = SystemClock.elapsedRealtime();
            physicalAt = 0;
            decoderRetry = () -> {
                decoderRetry = null;
                if (!pendingPlay || !canRecover()) {
                    pendingPlay = false;
                    gl.post(() -> showStill(false));
                    return;
                }
                reverseMode = reverse;
                prepareVideo(source);
                tryPlay();
            };
            main.postDelayed(decoderRetry, silent && recoveries == 2 ? 1500 : 450);
        }

        private void playVideoOnly(File source, boolean reverse, int offset) {
            int gen = playerGen;
            boolean half = !reverse && !"end".equals(prefs.getString(Store.KEY_HOLD, "end"));
            float speed = Store.speed(prefs);
            Handler worker = media();
            SilentVideo video = new SilentVideo(worker, error -> main.postDelayed(() -> {
                if (retired || gen != playerGen || backup == null) return;
                if (error != null || delivered == frameBase) {
                    recoverPlayer(error == null ? "нет кадра" : error);
                    return;
                }
                stopWatch();
                backup = null;
                reverseMode = false;
                if (reverse) videoOnly = false;
                gl.post(() -> { if (reverse) showStill(true); kickFx(); });
                log(screen + " · video-only OK");
            }, 80));
            backup = video;
            reverseMode = reverse;
            watchVideo();
            lastPlayAt = SystemClock.elapsedRealtime();
            CountDownLatch ready = firstFrame;
            gl.post(() -> awaitFrame = ready);
            worker.post(() -> {
                if (gen == latestGen.get()) video.start(source, videoSurface, speed, half, offset);
                else video.close();
            });
        }

        private volatile boolean preparing;

        private final Runnable idleRelease = () -> {
            if (visible || retired) return;
            // Сохраняем быстрый старт раскрытия, пока внешние обои действительно видны.
            if (quick && !saving && !displayOff) {
                for (Object o : LIVE.keySet())
                    if (o instanceof UnfoldEngine other && other.glVisible && Store.COVER.equals(other.screen)) return;
            }
            releasePlayer();
            reverseMode = false;
        };

        private void scheduleIdleRelease() {
            main.removeCallbacks(idleRelease);
            if (!visible && (preparing || player != null)) main.postDelayed(idleRelease, 3000);
        }

        private void prepareVideo(File f) {
            if (retired || saving || displayOff || backup != null || videoOnly || decoderRetry != null) return;
            videoFile = f;
            preparing = true;
            scheduleIdleRelease();
            watchPreparation();
            String candidate = quick && !reverseMode ? item.origin : null;
            long begin = SystemClock.elapsedRealtime();
            int gen = ++playerGen;
            latestGen.set(gen);
            Runnable prepare = () -> {
                if (gen != latestGen.get()) return;           // уже запрошен более новый — этот не создаём
                // прежний плеер этого экземпляра должен отпустить поверхность до того, как к ней подключится новый,
                // иначе новый падает с IllegalStateException («не удалось открыть видео»)
                if (mediaOwned != null) { try { mediaOwned.release(); } catch (Throwable ignored) { } mediaOwned = null; }
                // Muting a MediaPlayer still opens its audio track. Inspect locally before allocating it.
                try {
                    if (SilentVideo.hasAudio(f)) {
                        main.post(() -> {
                            if (gen != playerGen || retired) return;
                            main.removeCallbacks(prepareCheck);
                            preparing = false;
                            videoOnly = true;
                            if (pendingPlay) tryPlay();
                        });
                        return;
                    }
                } catch (Exception e) {
                    main.post(() -> openFailed(gen, null, f, e));
                    return;
                }
                if (gen != latestGen.get()) return;
                Surface surf = videoSurface;
                MediaPlayer m;
                try { m = new MediaPlayer(); } catch (RuntimeException e) {
                    main.post(() -> openFailed(gen, candidate, f, e));
                    return;
                }
                mediaOwned = m;
                try {
                    long length = f.length();
                    boolean optimizedFile = candidate != null && PairLaunch.open(
                            UnfoldWallpaperService.this, m, candidate, f);
                    if (!optimizedFile) m.setDataSource(f.getAbsolutePath());
                    if (surf == null || !surf.isValid()) throw new IllegalStateException("surface");
                    m.setSurface(surf);
                    m.setVolume(0f, 0f);
                    m.setLooping(false);
                    m.setOnPreparedListener(x -> main.post(() -> {
                        if (gen != playerGen || player != x) return;
                        preparing = false;
                        main.removeCallbacks(prepareCheck);
                        prepared = true;
                        atStart = quick;
                        sourceLength = optimizedFile ? (length == 7007205L ? 7677642L : 2593130L) : length;
                        preparedAt = SystemClock.elapsedRealtime();
                        prepareMs = preparedAt - begin;
                        log(L.t("видео готово (") + screen + ")");
                        if (quick && !visible && !saving) {
                            try { x.seekTo(0, MediaPlayer.SEEK_CLOSEST_SYNC); }
                            catch (IllegalStateException ignore) { atStart = false; }
                        }
                        if (pendingPlay) tryPlay();
                        else if (!quick && !reverseMode) try { x.seekTo(stopPoint(), MediaPlayer.SEEK_CLOSEST); } catch (IllegalStateException ignored) { }
                    }));
                    m.setOnErrorListener((x, what, extra) -> {
                        main.post(() -> {
                            log(L.t("ошибка видео ") + what + "/" + extra);
                            // Система могла отобрать видеодекодер (другое приложение, нехватка памяти) — плеер больше не играет.
                            // Пересоздаём его, иначе обои навсегда остаются неподвижным кадром.
                            if (gen == playerGen) {
                                quick = false;
                                recoverPlayer(L.t("ошибка плеера") + " " + what + "/" + extra);
                            }
                        });
                        return true;
                    });
                    m.setOnCompletionListener(x -> main.post(() -> {
                        if (gen != playerGen) return;
                        if (expectingVideo && delivered == frameBase) {
                            recoverPlayer("завершено без кадров");
                            return;
                        }
                        stopWatch();
                        if (!reverseMode) { finishSample(); gl.post(() -> kickFx()); return; }   // ролик доиграл до конца — искры продолжают
                        reverseMode = false;
                        gl.post(() -> showStill(true));          // конец обратного ролика = начало обычного
                        releasePlayer();
                        if (item != null && slot != null) prepareVideo(Lib.source(UnfoldWallpaperService.this, item, slot));
                    }));
                } catch (Throwable e) {
                    main.post(() -> openFailed(gen, candidate, f, e));
                    try { m.release(); } catch (Throwable ignored) { }
                    if (mediaOwned == m) mediaOwned = null;
                    return;
                }
                // сначала отдаём плеер главному потоку, потом готовим — onPrepared придёт уже после
                main.post(() -> {
                    if (gen != playerGen) return;                // устаревший — его освободит следующий запрос в потоке плееров
                    player = m;
                    prepared = false;
                });
                try { m.prepareAsync(); } catch (Throwable e) {
                    main.post(() -> openFailed(gen, candidate, f, e));
                }
            };
            // Сначала GL создаёт видеоповерхность. Главный поток не ждёт компиляцию шейдеров.
            if (videoSurface != null) media().post(prepare);
            else gl.post(() -> { if (gen == latestGen.get()) media().post(prepare); });
        }

        private void openFailed(int gen, String candidate, File file, Throwable error) {
            if (gen != playerGen || retired) return;
            preparing = false;
            log(L.t("не удалось открыть видео: ") + error.getClass().getSimpleName());
            if (candidate != null) {
                quick = false;
                releasePlayer();
                prepareVideo(file);
                if (pendingPlay) tryPlay();
            } else recoverPlayer("открытие · " + error.getClass().getSimpleName());
        }

        private Bitmap decodeRegion(File f, Lib.Slot it, float[] c) {
            try {
                Rect r = new Rect(Math.round(c[0] * it.w), Math.round(c[1] * it.h),
                        Math.round(c[2] * it.w), Math.round(c[3] * it.h));
                r.intersect(0, 0, it.w, it.h);
                int tw = Math.max(width, 1080), th = Math.max(height, 1080);
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = 1;
                while (r.width() / (o.inSampleSize * 2) >= tw && r.height() / (o.inSampleSize * 2) >= th) o.inSampleSize *= 2;
                BitmapRegionDecoder d = BitmapRegionDecoder.newInstance(f.getAbsolutePath(), false);
                Bitmap b;
                try { b = d.decodeRegion(r, o); }
                finally { d.recycle(); }
                if (b != null) return b;
            } catch (Throwable e) {
                log("region decoder: " + e.getClass().getSimpleName());
            }
            // Запасной путь: декодируем целиком и вырезаем нужную часть
            try {
                Bitmap full = Lib.decode(f, 4096);
                if (full == null) { log(L.t("картинка не читается: ") + f.getName()); return null; }
                int l = Math.round(c[0] * full.getWidth()), t = Math.round(c[1] * full.getHeight());
                int rr = Math.round(c[2] * full.getWidth()), bb = Math.round(c[3] * full.getHeight());
                l = Math.max(0, l); t = Math.max(0, t);
                rr = Math.min(full.getWidth(), Math.max(l + 1, rr)); bb = Math.min(full.getHeight(), Math.max(t + 1, bb));
                Bitmap part = Bitmap.createBitmap(full, l, t, rr - l, bb - t);
                if (part != full) full.recycle();
                return part;
            } catch (Throwable e) {
                log(L.t("картинка не читается: ") + e.getClass().getSimpleName());
                return null;
            }
        }

        // ---------- воспроизведение (главный поток) ----------

        private void request() { request(0); }

        private void request(long phys) {
            // Защита от двойного запуска: при закрытии телефона сразу после перехода приходит ещё и
            // «экран включён» — из-за этого ролик начинался заново и было видно рывок.
            if (pairInner && phys == 0 && pendingPlay && physicalAt > 0) return;
            if (phys == 0 && SystemClock.elapsedRealtime() - lastPlayAt < 1500) {
                log(L.t("повторный запуск пропущен"));
                return;
            }
            pendingPlay = true;
            if (backup != null || decoderRetry != null) { releasePlayer(); reverseMode = false; }
            recoveries = 0;
            pendingAt = SystemClock.elapsedRealtime();
            physicalAt = phys;
            if (item != null && slot.video() && !(quick && visible && prepared && player != null))
                gl.post(() -> showStill(true));
            tryPlay();
        }

        private void tryPlay() {
            if (!pendingPlay || !visible || item == null || retired || displayOff) return;
            if (saving) {
                // Экономия заряда: без анимации, сразу финальный кадр
                pendingPlay = false;
                gl.post(() -> showStill(false));
                log(screen + " · " + L.t("экономия заряда: анимация пропущена"));
                return;
            }
            boolean always = Store.always(UnfoldWallpaperService.this, prefs);
            if (!always && SystemClock.elapsedRealtime() - pendingAt > TRIGGER_WINDOW_MS) {
                pendingPlay = false;
                // запуск опоздал и отменён — до этого уже показали первый кадр анимации; возвращаем кадр остановки,
                // иначе обои так и стояли бы на начале (это и было «замерло в самом начале»)
                gl.post(() -> { if (animStart < 0 && !expectingVideo) showStill(false); });
                log(L.t("запуск опоздал — показан кадр остановки"));
                return;
            }
            if (slot.video()) {
                if (backup != null || decoderRetry != null) return;
                if (!videoOnly && player == null && !preparing)
                    prepareVideo(Lib.source(UnfoldWallpaperService.this, item, slot));
                if (!videoOnly && (player == null || !prepared)) {
                    watchPreparation();
                    return;
                }
                pendingPlay = false;
                // Анимация идёт в такт с физическим открытием: если видео готовилось N мс,
                // начинаем не с нуля, а с N-й миллисекунды — как будто оно стартовало вместе с шарниром.
                int offset = 0;
                // Пары коллекции стыкуются кадр в кадр с внешним экраном — их всегда с самого начала,
                // иначе пропуск первых миллисекунд даёт скачок между экранами
                boolean seamless = "collection".equals(item.tag);
                if (physicalAt > 0 && !seamless && !"start".equals(prefs.getString("sync", "hinge"))) {
                    offset = (int) Math.max(0, (SystemClock.elapsedRealtime() - physicalAt - prefs.getInt("sync_lead_ms", 0)) * Store.speed(prefs));
                    if (!videoOnly) {
                        try { offset = Math.min(offset, Math.max(0, stopPoint() - 300)); }
                        catch (IllegalStateException lost) {
                            pendingPlay = true;
                            recoverPlayer("плеер недоступен перед запуском");
                            return;
                        }
                    }
                }
                long signal = physicalAt;
                physicalAt = 0;
                if (videoOnly) {
                    playVideoOnly(videoFile, reverseMode, offset);
                    return;
                }
                int fOffset = offset;
                boolean rev = reverseMode;
                CountDownLatch frame = firstFrame;
                gl.post(() -> { if (fOffset == 0) showStill(!rev); awaitFrame = frame; });
                lastPlayAt = SystemClock.elapsedRealtime();
                try {
                    boolean ready = quick && atStart && offset == 0;
                    if (!ready) player.seekTo(offset, quick ? MediaPlayer.SEEK_CLOSEST_SYNC : MediaPlayer.SEEK_CLOSEST);
                    atStart = false;
                    normalSpeed = Store.speed(prefs);
                    int gain = quick && signal > 0 && normalSpeed <= 1.5f
                            ? PairLaunch.compensation(lastPlayAt - signal) : 0;
                    rateStep = -1;
                    if (pairInner && signal > 0) {
                        sample = new PairLaunch.Sample(visibleAt, signal, prepareMs, !quick,
                                ready && preparedAt <= visibleAt, gain, item.name, sourceLength);
                    }
                    watchVideo();
                    player.start();
                    if (gain > 0) adjustRate(lastPlayAt);
                    else if (rateChanged || Math.abs(normalSpeed - 1f) > 0.01f) {
                        player.setPlaybackParams(player.getPlaybackParams().setSpeed(normalSpeed));
                        rateChanged = false;
                    }
                    if (sample != null) dropBase = PairLaunch.drops(player);
                    main.removeCallbacks(holdWatcher);
                    main.post(holdWatcher);
                    log(L.t("анимация ▶ (") + screen + L.t(") с ") + offset + L.t(" мс"));
                } catch (Throwable e) {
                    // плеер в нерабочем состоянии — пересоздаём и запускаем, как только будет готов
                    pendingPlay = true;
                    quick = false;
                    recoverPlayer(L.t("плеер не запустился"));
                }
            } else {
                pendingPlay = false;
                gl.post(() -> {
                    if (holdBmp == null && liveScene == null) return;
                    lastPlayAt = SystemClock.elapsedRealtime();
                    animStart = SystemClock.uptimeMillis();
                    gl.post(imageFrame);
                });
                log(L.t("анимация ▶ (") + screen + ")");
            }
        }

        private int stopPoint() {
            int d = player.getDuration();
            int stop = "end".equals(prefs.getString(Store.KEY_HOLD, "end")) ? d : d / 2;
            return Math.max(0, Math.min(stop, d - 50));
        }

        private void pausePlayer() {
            stopWatch();
            if (recoveries > 0) { pendingPlay = false; recoveries = 0; }
            if (backup != null || decoderRetry != null) {
                releasePlayer();
                reverseMode = false;
                gl.post(() -> showStill(false));
                return;
            }
            finishSample();
            main.removeCallbacks(holdWatcher);
            try { if (player != null && prepared && player.isPlaying()) player.pause(); } catch (IllegalStateException ignored) { }
        }

        private void releasePlayer() {
            stopWatch();
            main.removeCallbacks(idleRelease);
            if (decoderRetry != null) main.removeCallbacks(decoderRetry);
            decoderRetry = null;
            videoOnly = false;
            SilentVideo previous = backup;
            backup = null;
            if (previous != null) media().post(previous::close);
            finishSample();
            atStart = rateChanged = false;
            main.removeCallbacks(holdWatcher);
            prepared = false;
            preparing = false;
            latestGen.set(++playerGen);                       // плеер, который ещё готовится, тоже отменяем
            player = null;
            media().post(() -> {                              // освобождаем то, что создано для этого экземпляра
                if (mediaOwned != null) { try { mediaOwned.release(); } catch (Throwable ignored) { } mediaOwned = null; }
            });
        }

        // ---------- GL-поток ----------

        /** Неподвижный кадр: начало анимации (start=true) или кадр остановки. */
        private void showStill(boolean start) {
            awaitFrame = null;
            stillIsStart = start;
            drawStill(start ? startBmp : holdBmp);
        }

        // Поздний JPEG может закрыть паузу до первого кадра, не отменяя ожидание видео.
        private void drawStill(Bitmap b) {
            if (b == null) return;
            if (mode == M_STILL && loadedStill == b && scene.hasStill()) {
                if (saving) render();
                return;
            }
            scene.setStill(b);
            loadedStill = b;
            mode = M_STILL;
            render();
        }
        private Bitmap loadedStill;
        private volatile boolean stillIsStart;

        /**
         * Сторож покоя: обои видны, анимация не идёт и не ждёт запуска — значит, на экране должен быть кадр остановки.
         * Если там первый кадр или ролик застрял посередине (запуск сорвался, система забрала плеер,
         * экран погас на середине) — тихо ставим правильный кадр. Проверка дешёвая, раз в 4 секунды, пока экран виден.
         */
        private final Runnable restGuard = new Runnable() {
            @Override public void run() {
                if (!visible || isPreview()) return;
                main.postDelayed(this, 4000);
                if (expectingVideo || reverseMode || liveScene != null || slot == null || !slot.video()) return;
                long now = SystemClock.elapsedRealtime();
                if (pendingPlay && now - pendingAt < 6000) return;      // запуск ещё может состояться
                if (now - lastPlayAt < 1500 || isPlayingSafe()) return;  // анимация идёт или только что закончилась
                if (pendingPlay) { pendingPlay = false; log(L.t("зависший запуск отменён")); }
                if (player != null && prepared) settleInterrupted();
                gl.post(() -> {
                    if (animStart >= 0 || expectingVideo) return;
                    if (mode == M_STILL && stillIsStart) { showStill(false); log(L.t("снят застывший первый кадр")); }
                });
            }
        };

        // Video has its own frame deadline, including short clips and unsolicited pauses.
        private final Runnable aliveGuard = new Runnable() {
            @Override public void run() {
                if (!visible || isPreview()) return;
                main.postDelayed(this, 2000);
                if (expectingVideo || isPlayingSafe()) return;
                long now = SystemClock.uptimeMillis();
                boolean sparks = prefs.getBoolean(Store.FX_SPARKLES, false);
                boolean live = liveScene != null && !liveBroken && LiveScenes.animatesAtRest(liveScene);
                if ((sparks || live) && now - frameAt > 1500) {
                    log(L.t("эффекты застыли — перезапущены"));
                    W27App.ev("обои " + screen + ": кадров нет " + (now - frameAt) + " мс — перезапуск эффектов");
                    gl.post(() -> { fxPosted = false; kickFx(); });
                    if (live) startLiveTick();
                }
            }
        };

        /** Одна строка для отчёта о зависании: что сейчас делают эти обои. */
        String state() {
            long ago = frameAt == 0 ? -1 : SystemClock.uptimeMillis() - frameAt;
            // Diagnostic sampling never calls MediaPlayer from the UI watchdog.
            Lib.Slot current = slot;
            String v = backup != null ? "video-only" : expectingVideo ? "ждём кадры" : "в покое";
            if (current != null) v += " · " + current.type + " " + current.w + "×" + current.h;
            return "обои " + screen + (saving ? " (экономия)" : glVisible ? " (видно)" : " (скрыто)") + ": кадр " + (ago < 0 ? "ещё не было" : ago + " мс назад")
                    + " · " + v + (preparing ? " · готовится" : "");
        }

        @Override
        public void onFrameAvailable(SurfaceTexture st) {
            if (retired || !scene.latchVideo() || !glVisible) return;
            if (awaitFrame != null) {
                if (awaitFrame != firstFrame || !expectingVideo) return;
                mode = M_VIDEO;
            }
            if (mode != M_VIDEO) return;
            frameAt = SystemClock.uptimeMillis();
            videoAt = frameAt;
            delivered++;
            applyFx();
            scene.drawVideo(crop, 1f, 1f);
            if (awaitFrame != null) {
                awaitFrame.countDown();
                awaitFrame = null;
            }
            PairLaunch.Sample s = sample;
            if (s != null && glVisible && scene.hasWindow()) s.frame();
        }

        /** Живая сцена в покое: медленно дышит (24 кадра в секунду), пока экран виден. В режиме энергосбережения — стоит. */
        private final Runnable liveTick = new Runnable() {
            @Override
            public void run() {
                if (!glVisible || liveScene == null || liveBroken || !LiveScenes.animatesAtRest(liveScene)) return;
                if (animStart < 0 && mode != M_VIDEO) render();
                gl.postDelayed(this, 42);
            }
        };

        private void startLiveTick() {
            gl.removeCallbacks(liveTick);
            if (liveScene != null && !isPreview()) gl.post(liveTick);
        }

        private final Runnable imageFrame = new Runnable() {
            @Override
            public void run() {
                if (!glVisible || animStart < 0) return;
                boolean live = liveScene != null && !liveBroken;
                long dur = live ? LiveScenes.duration(liveScene, !Store.COVER.equals(screen)) : IMAGE_ANIM_MS;
                float t = Math.min(1f, (SystemClock.uptimeMillis() - animStart) / (float) dur);
                render();                                     // кадр анимации рисует общий render() — с теми же эффектами
                if (t < 1f) gl.postDelayed(this, live ? 4 : 16);   // живую сцену ведём на частоте экрана (ждёт смена кадра)
                else { animStart = -1; liveArmed = false; kickFx(); }            // анимация закончилась — эффекты (искры, параллакс) идут дальше
            }
        };

        /** Сообщить системе основные цвета обоев — по ним One UI строит палитру интерфейса. */
        private void updateColors(Bitmap b) {
            if (b == null || isPreview()) return;
            try {
                Bitmap small = Bitmap.createScaledBitmap(b, Math.max(1, b.getWidth() / 8), Math.max(1, b.getHeight() / 8), true);
                colors = android.app.WallpaperColors.fromBitmap(small);
                if (small != b) small.recycle();
                main.post(() -> { if (!retired) notifyColorsChanged(); });
            } catch (Throwable ignored) { }
        }

        @Override
        public android.app.WallpaperColors onComputeColors() {
            if (prefs == null) return null;
            return prefs.getBoolean(Store.SYS_COLORS, true) ? colors : null;
        }

        private long sparkAt, sparkCfgAt;

        /** Применить эффекты из настроек к сцене (GL-поток). */
        private void applyFx() {
            float dim = prefs.getBoolean(Store.FX_DIM, false) ? prefs.getInt(Store.FX_DIM_LEVEL, 30) * 0.008f : 0f;
            if (Store.isNight(prefs)) dim = Math.max(dim, prefs.getInt(Store.FX_NIGHT_LEVEL, 50) * 0.008f);
            scene.dim = dim;
            float[] ad = Store.adjust(prefs);
            System.arraycopy(ad, 0, scene.adj, 0, ad.length);
            // Искры больше не включаются/выключаются по видимости обоев: при разблокировке система несколько раз
            // подряд скрывает и показывает обои, и искры то пропадали, то появлялись — экран «мигал».
            // Теперь они просто плавно появляются и гаснут, а видимость влияет только на то, крутить ли кадры.
            boolean want = prefs.getBoolean(Store.FX_SPARKLES, false) && !saving;
            long nowF = SystemClock.uptimeMillis();
            float dtF = sparkAt == 0 ? 0f : Math.min(0.1f, (nowF - sparkAt) / 1000f);
            sparkAt = nowF;
            float target = want ? 1f : 0f;
            if (saving || dtF == 0f) scene.sparkLevel = target;
            scene.sparkLevel += Math.signum(target - scene.sparkLevel) * Math.min(Math.abs(target - scene.sparkLevel), dtF * 2.5f);
            scene.sparkles = want || scene.sparkLevel > 0.002f;
            if (scene.sparkles && nowF - sparkCfgAt > 1000) { scene.spark.configure(prefs); sparkCfgAt = nowF; }
            boolean par = prefs.getBoolean(Store.FX_PARALLAX, false);
            scene.extraScale = par ? 1.07f : 1f;
            scene.offX = par ? parX : 0f;
            scene.offY = par ? parY : 0f;
            // Блик: полоса стоит у края и проезжает по картинке при наклоне; датчик — общий с параллаксом
            boolean glr = prefs.getBoolean(Store.FX_GLARE, false);
            scene.glareAmp = glr ? prefs.getInt(Store.FX_GLARE_LEVEL, 50) * 0.011f : 0f;
            scene.glarePos = 0.42f + (glr ? (parX - parY) * 7f : 0f);
            if (rippleStart >= 0) {
                float t = (SystemClock.uptimeMillis() - rippleStart) / 1000f;
                if (t > 2.4f) { rippleStart = -1; scene.ripAmp = 0f; }
                else { scene.ripT = t; scene.ripAmp = 1f; }
            } else {
                scene.ripAmp = 0f;
            }
        }

        /** Кадр эффектов, когда видео стоит (рябь, параллакс). */
        private final Runnable fxFrame = new Runnable() {
            @Override
            public void run() {
                fxPosted = false;
                if (!glVisible) return;
                if (animStart >= 0) return;                  // кадры сейчас ведёт анимация картинки; она сама продолжит эффекты
                render();
                boolean videoRunning = mode == M_VIDEO && expectingVideo;
                if (videoRunning) return;                    // кадры видео сами перерисовывают экран
                if (rippleStart >= 0 || scene.burstAlive) { fxPosted = true; gl.postDelayed(this, 16); }
                else if (scene.sparkles && glVisible) { fxPosted = true; gl.postDelayed(this, 33); }   // 30 к/с — бережём заряд
            }
        };

        private void kickFx() {
            if (!glVisible || fxPosted) return;
            fxPosted = true;
            gl.post(fxFrame);
        }

        private boolean isPlayingSafe() {
            if (backup != null) return true;
            try { return player != null && player.isPlaying(); } catch (Throwable e) { return false; }
        }

        private float downX, downY;
        private long downAt;

        @Override
        public void onTouchEvent(android.view.MotionEvent e) {
            super.onTouchEvent(e);
            if (!(prefs.getBoolean(Store.FX_RIPPLE, false) || prefs.getBoolean(Store.FX_TAPSPARK, false)) || width == 0) return;
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = e.getX(); downY = e.getY(); downAt = SystemClock.uptimeMillis();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                    float slop = 24 * getResources().getDisplayMetrics().density;
                    if (Math.hypot(e.getX() - downX, e.getY() - downY) < slop && SystemClock.uptimeMillis() - downAt < 500) {
                        tapFx(e.getX(), e.getY(), L.t("касание"));
                    }
                    break;
            }
        }

        private long lastRippleAt;

        /** Касание пустого места: рябь и/или вспышка искр — что включено. */
        private void tapFx(float x, float y, String src) {
            if (!glVisible || width <= 0 || height <= 0) return;
            long now = SystemClock.uptimeMillis();
            if (now - lastRippleAt < 120) return;          // касание и команда «tap» могут прийти обе
            lastRippleAt = now;
            if (prefs.getBoolean(Store.FX_RIPPLE, false)) startRipple(x, y, src);
            if (prefs.getBoolean(Store.FX_TAPSPARK, false)) {
                float fx = x / width, fy = y / height;
                gl.post(() -> {
                    scene.spark.configure(prefs);          // цвет — как у искр в настройках
                    scene.fireBurst(fx, fy);
                    kickFx();
                });
            }
        }

        private void startRipple(float x, float y, String src) {
            float fx = x / width, fy = y / height;
            log(L.t("рябь: ") + src);
            gl.post(() -> {
                scene.ripX = fx;
                scene.ripY = fy;
                rippleStart = SystemClock.uptimeMillis();
                kickFx();
            });
        }

        @Override
        public android.os.Bundle onCommand(String action, int x, int y, int z, android.os.Bundle extras, boolean result) {
            if ("android.wallpaper.tap".equals(action) && width > 0) {
                tapFx(x, y, L.t("команда tap"));
            }
            return super.onCommand(action, x, y, z, extras, result);
        }

        // ---------- параллакс ----------

        /**
         * Параллакс по наклону. Раньше брались абсолютные углы (getOrientation): когда телефон держат вертикально,
         * эти углы «перескакивают» (крен прыгает на ±180°) — обои дёргались и уезжали. Теперь считается только
         * изменение поворота относительно исходного положения (getAngleChange) — устойчиво в любом положении,
         * с учётом поворота экрана, а медленный «возврат к центру» сделан отдельным фильтром.
         */
        private final android.hardware.SensorEventListener tilt = new android.hardware.SensorEventListener() {
            final float[] rot = new float[9], base = new float[9], ch = new float[3];
            boolean hasBase;
            float driftX, driftY;
            @Override
            public void onSensorChanged(android.hardware.SensorEvent e) {
                android.hardware.SensorManager.getRotationMatrixFromVector(rot, e.values);
                if (!hasBase || baseOri == null) {
                    System.arraycopy(rot, 0, base, 0, 9);
                    hasBase = true;
                    baseOri = new float[0];                     // признак: база задана
                    driftX = driftY = 0f;
                }
                android.hardware.SensorManager.getAngleChange(ch, rot, base);   // [поворот, наклон вперёд, наклон вбок]
                float pitch = ch[1], roll = ch[2];
                if (Math.abs(pitch) > 1.2f || Math.abs(roll) > 1.2f) {            // повернули телефон совсем — новая база
                    System.arraycopy(rot, 0, base, 0, 9);
                    driftX = driftY = 0f;
                    return;
                }
                // медленный возврат к центру: держите телефон под новым углом — обои плавно вернутся
                driftX += (roll - driftX) * 0.004f;
                driftY += (pitch - driftY) * 0.004f;
                float x = (roll - driftX) * 0.12f, y = -(pitch - driftY) * 0.12f;
                int r = 0;
                try { r = getDisplayContext().getDisplay().getRotation(); } catch (Throwable ignored) { }
                if (r == android.view.Surface.ROTATION_90) { float t = x; x = -y; y = t; }
                else if (r == android.view.Surface.ROTATION_270) { float t = x; x = y; y = -t; }
                else if (r == android.view.Surface.ROTATION_180) { x = -x; y = -y; }
                parTargetX = clamp(x);
                parTargetY = clamp(y);
                gl.post(() -> {
                    // плавность: смещение догоняет цель покадрово, в такт экрану (а не рывками по событиям датчика)
                    if (parLoop) return;
                    parLoop = true;
                    parLastNs = 0;
                    android.view.Choreographer.getInstance().postFrameCallback(parFrame);
                });
            }
            @Override public void onAccuracyChanged(android.hardware.Sensor s, int a) { }
        };

        private boolean parLoop;
        private long parLastNs;

        /** Кадр параллакса в GL-потоке, синхронно с обновлением экрана; останавливается, когда картинка догнала цель. */
        private final android.view.Choreographer.FrameCallback parFrame = new android.view.Choreographer.FrameCallback() {
            @Override
            public void doFrame(long ns) {
                if (!glVisible) { parLoop = false; return; }
                float dt = parLastNs == 0 ? 0.016f : Math.min(0.05f, (ns - parLastNs) / 1e9f);
                parLastNs = ns;
                float k = 1f - (float) Math.exp(-dt * 8f);          // мягкое догоняние, одинаковое при 60 и 120 Гц
                parX += (parTargetX - parX) * k;
                parY += (parTargetY - parY) * k;
                boolean moving = Math.abs(parTargetX - parX) + Math.abs(parTargetY - parY) > 0.0003f;
                // во время видео кадры рисует само видео (оно берёт свежее смещение), во время анимации картинки — она
                if (!(mode == M_VIDEO && expectingVideo) && animStart < 0) render();
                if (moving && glVisible) android.view.Choreographer.getInstance().postFrameCallback(this);
                else { parLoop = false; parLastNs = 0; }
            }
        };

        private float clamp(float v) { return Math.max(-0.055f, Math.min(0.055f, v)); }

        private void updateTiltSensor() {
            if (sensors == null) return;
            sensors.unregisterListener(tilt);
            baseOri = null;
            if (glVisible && !isPreview() && (prefs.getBoolean(Store.FX_PARALLAX, false) || prefs.getBoolean(Store.FX_GLARE, false))) {
                android.hardware.Sensor rv = sensors.getDefaultSensor(android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR);
                if (rv != null) sensors.registerListener(tilt, rv, android.hardware.SensorManager.SENSOR_DELAY_GAME);
            }
        }

        private void render() {
            frameAt = SystemClock.uptimeMillis();
            applyFx();
            if (mode == M_VIDEO) scene.drawVideo(crop, 1f, 1f);
            else if (liveScene != null && !liveBroken && mode != M_VIDEO) {
                boolean inner = !Store.COVER.equals(screen);
                float u;
                if (animStart >= 0) u = LiveScenes.story(liveScene, inner, (SystemClock.uptimeMillis() - animStart) / (float) LiveScenes.duration(liveScene, inner));
                else u = liveArmed ? LiveScenes.story(liveScene, inner, 0f) : (inner ? 2f : 1f);
                float clock = (SystemClock.uptimeMillis() % 3_600_000L) / 1000f;
                float debris = animStart >= 0 && inner ? (SystemClock.uptimeMillis() - animStart) / 1000f : 99f;
                if (!scene.drawLive(liveScene, u, clock, debris)) { liveBroken = true; log(L.t("живая сцена не поддерживается — показываю картинку")); render(); }
            }
            else if (mode == M_STILL && scene.hasStill()) {
                // Если идёт анимация появления картинки — любой кадр (эффекты, перерисовка системой) рисуем
                // в том же её состоянии. Раньше цикл эффектов рисовал между кадрами анимации обычную картинку,
                // кадры чередовались — при разблокировке экран мигал (с любым быстрым эффектом).
                if (animStart >= 0) {
                    float t = Math.min(1f, (SystemClock.uptimeMillis() - animStart) / (float) IMAGE_ANIM_MS);
                    float e = 1f - (float) Math.pow(1f - t, 3);
                    // только мягкое приближение, без проявления из чёрного — иначе при быстром раскрытии виден чёрный кадр
                    scene.drawStill(stillCrop, 1.08f - 0.08f * e, 1f);
                } else scene.drawStill(stillCrop, liveArmed ? 1.08f : 1f, 1f);
            }
            else scene.drawBlank();
        }

        private void recycleStills() {
            // картинки общие для всех экземпляров обоев (кэш) — не уничтожаем, просто отпускаем
            loadedStill = startBmp = holdBmp = null;
        }

        // Синхронизация нужна только перед показом и уничтожением системной поверхности.
        private void runOnGl(Runnable r, long waitMs) {
            if (Looper.myLooper() == gl.getLooper()) { r.run(); return; }
            CountDownLatch done = new CountDownLatch(1);
            if (!gl.post(() -> { try { r.run(); } finally { done.countDown(); } })) return;   // поток уже остановлен
            try {
                if (!done.await(waitMs, TimeUnit.MILLISECONDS) && waitMs > 0) W27App.ev("GL timeout · " + screen);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }

        boolean lightVariant() { return UnfoldWallpaperService.this instanceof UnfoldWallpaperServiceLight; }

        /** Подробный след для диагностики мерцания: включается в «Диагностике», пишет 2 минуты. */
        private void trace(String m) {
            W27App.ev("обои " + screen + (isPreview() ? " превью" : "") + ": " + m);
            if (SystemClock.elapsedRealtime() < prefs.getLong("trace_until", 0))
                Store.log(UnfoldWallpaperService.this, "· " + screen + (isPreview() ? " превью" : "") + " #" + Integer.toHexString(hashCode() & 0xfff)
                        + " · " + m + " · режим " + mode);
        }

        private void log(String m) {
            if (!isPreview()) Store.log(UnfoldWallpaperService.this, m);
        }
    }
}
