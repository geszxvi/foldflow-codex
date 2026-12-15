package com.george.w27wall;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.os.SystemClock;
import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;
import java.util.Locale;

/** Time-based playback only. Hinge timestamps never select a frame. */
final class PairLaunch {
    static final String ORIGINAL = "diag_original_pair_start";
    static final String LAST = "diag_last_pair_start";

    static boolean supports(Lib.Item it) {
        return it != null && "collection".equals(it.tag) && it.inner != null && it.inner.video()
                && ("col:resonance_1".equals(it.origin) || "col:magnetism_v1".equals(it.origin));
    }

    // Only the two precise network revisions have alternate cuts. Never substitute
    // a loop for the bundled waves, a user edit, a phone cut or a future revision.
    static boolean open(Context app, MediaPlayer player, String origin, File original) throws Exception {
        boolean magnet = "col:magnetism_v1".equals(origin);
        if (original.length() != (magnet ? 7007205L : 2071434L)) return false;
        String expected = magnet ? "e8204fbc4c24c913a35fb8dcd0bea7404da77424ede830f778ca1b918177a4c6"
                : "589fb03b82c229f6f8416763d0505949077bfc25b9ddce87fab0718330f6c55e";
        SharedPreferences cache = app.getSharedPreferences("launch_sources", Context.MODE_PRIVATE);
        String identity = original.getPath() + "|" + original.lastModified() + "|" + expected;
        if (!identity.equals(cache.getString(origin, ""))) {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            try (FileInputStream in = new FileInputStream(original)) {
                byte[] chunk = new byte[65536];
                int n;
                while ((n = in.read(chunk)) != -1) sha.update(chunk, 0, n);
            }
            StringBuilder id = new StringBuilder();
            for (byte b : sha.digest()) id.append(String.format(Locale.ROOT, "%02x", b & 255));
            if (!expected.contentEquals(id)) return false;
            cache.edit().putString(origin, identity).apply();
        }
        String asset = magnet ? "launch/magnetism_v1_inner.mp4" : "launch/resonance_v2_inner.mp4";
        try (AssetFileDescriptor fd = app.getAssets().openFd(asset)) {
            player.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
        }
        return true;
    }

    static long earliest(long now, long hinge, long hidden, long surface) {
        // Ignore saved timestamps from a previous gesture or a previous boot.
        long t = now;
        if (hinge > 0 && hinge <= now && now - hinge <= 1200) t = hinge;
        if (hidden > 0 && hidden <= now && now - hidden <= 900) t = Math.min(t, hidden);
        if (t == now && surface > 0 && surface <= now && now - surface <= 400) t = surface;
        return t;
    }

    // The extra speed decays in four steps (1, .75, .5, .25) of 200 ms.
    // Integrated gain = initial gain * 500 ms. Never skip the shared pose.
    static int compensation(long elapsed) {
        if (elapsed < 50 || elapsed > 1800) return 0;
        return (int) Math.min(125, (elapsed - 50) * .5);
    }

    static int drops(MediaPlayer p) {
        try {
            return p.getMetrics().getInt(MediaPlayer.MetricsConstants.FRAMES_DROPPED, -1);
        } catch (RuntimeException ignored) { return -1; }
    }

    // GL records swaps. Main thread reads a summary once per transition.
    static final class Sample {
        final long visibleAt, signal, preparedMs, start;
        final boolean original, alternate, warm;
        final int gain, motionIndex;
        final boolean magnet;
        volatile long first, second, last, motion;
        volatile int count;
        Sample(long visibleAt, long signal, long preparedMs, boolean original,
               boolean alternate, boolean warm, int gain, String origin, long length) {
            magnet = "col:magnetism_v1".equals(origin);
            // Approximate onset: first index with mean absolute RGB change >0.35
            // at 282x313 in the measured cut. No GL readback on the hot path.
            motionIndex = alternate ? (magnet ? 3 : 1)
                    : length == (magnet ? 7007205L : 2071434L) ? (magnet ? 12 : 4) : -1;
            this.visibleAt = visibleAt;
            this.signal = signal;
            this.preparedMs = preparedMs;
            this.original = original;
            this.alternate = alternate;
            this.warm = warm;
            this.gain = gain;
            start = SystemClock.elapsedRealtime();
        }
        void frame() {
            long now = SystemClock.elapsedRealtime();
            if (count == 0) first = now;
            else if (count == 1) second = now;
            if (count == motionIndex) motion = now;
            last = now;
            count++;
        }
        String report(boolean ru, int dropped) {
            int n = count;
            String fps = last > first ? String.valueOf(Math.round((n-1)*1000f/(last-first))) : "—";
            String mode = original ? (ru ? "Исходный" : "Original") :
                    (alternate ? (ru ? "Быстрый старт" : "Fast start") : (ru ? "Исходное видео + тайминг" : "Original clip + timing"));
            String unit = ru ? " мс" : " ms";
            return (magnet ? (ru ? "Магнетизм" : "Magnetism") : (ru ? "Резонанс" : "Resonance"))
                    + " · " + mode + (warm ? (ru ? " · готов заранее" : " · ready") : "")
                    + (ru ? "\nСигнал → показ " : "\nSignal → visible ") + Math.max(0, visibleAt-signal) + unit
                    + (ru ? " · подготовка " : " · prepare ") + preparedMs + unit
                    + (ru ? "\nПоказ → старт " : "\nVisible → start ") + (start-visibleAt) + unit
                    + (ru ? " · компенсация до " : " · catch-up up to ") + gain + unit
                    + (ru ? "\nПоказ → кадры 1 и 2 " : "\nVisible → frames 1 and 2 ")
                    + (first == 0 ? "—" : first-visibleAt) + " / " + (second == 0 ? "—" : second-visibleAt) + unit
                    + (ru ? "\nДо движения ≈ " : "\nMotion ≈ ") + (motion == 0 ? "—" : motion-visibleAt) + unit
                    + "\n" + fps + (ru ? " к/с · пропущено " : " fps · dropped ") + (dropped >= 0 ? dropped : "—");
        }
    }

    private PairLaunch() {}
}
