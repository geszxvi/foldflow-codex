package com.george.w27wall;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Общий пул фоновых задач приложения: до 4 потоков с пониженным приоритетом, простаивающие
 * закрываются через 30 с. Вместо отдельного нового потока на каждое действие — нет всплесков
 * нагрузки, когда разом стартует много загрузок, и интерфейс не дёргается.
 */
final class Bg {

    private static final AtomicInteger N = new AtomicInteger();
    private static final ThreadPoolExecutor POOL = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), r -> {
                Thread t = new Thread(() -> {
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
                    r.run();
                }, "ff-bg-" + N.incrementAndGet());
                t.setDaemon(true);
                return t;
            });

    static { POOL.allowCoreThreadTimeOut(true); }

    /** Выполнить в фоне. Ошибка задачи не роняет пул и попадает в журнал. */
    static void run(Runnable r) {
        POOL.execute(() -> {
            try { r.run(); }
            catch (Throwable e) { android.util.Log.w("FoldFlow", "фоновая задача", e); }
        });
    }

    private Bg() { }
}
