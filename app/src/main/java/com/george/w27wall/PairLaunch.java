package com.george.w27wall;

import android.content.Context;
import android.content.SharedPreferences;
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

    static final String READY = "pair_clip_ready_";

    static boolean supports(Lib.Item it) {
        return it != null && "collection".equals(it.tag) && it.pair() && it.inner.video()
                && it.scene.isEmpty() && !it.origin.endsWith(":phone2");
    }

    // Only installed pre-160 copies need an extra file. A fresh download already
    // has the approved cut. Playback itself never waits for a network request.
    private static String legacy(String origin, File original) {
        if ("col:magnetism_v1".equals(origin) && original.length() == 7007205L) return "magnetism_v1";
        if ("col:resonance_1".equals(origin) && original.length() == 2071434L) return "resonance_v2";
        return null;
    }

    private static String digest(File file) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] chunk = new byte[65536];
            int n;
            while ((n = in.read(chunk)) != -1) sha.update(chunk, 0, n);
        }
        StringBuilder id = new StringBuilder();
        for (byte b : sha.digest()) id.append(String.format(Locale.ROOT, "%02x", b & 255));
        return id.toString();
    }

    private static File cut(File original) {
        return new File(original.getParentFile(), original.getName() + ".fast.mp4");
    }

    private static boolean verified(Context app, String name, File orig, File fast) throws Exception {
        boolean magnet = "magnetism_v1".equals(name);
        if (fast.length() != (magnet ? 7677642L : 2593130L)) return false;
        String key = "checked_" + name;
        SharedPreferences prefs = app.getSharedPreferences("launch_sources", Context.MODE_PRIVATE);
        String identity = orig.getPath() + "|" + orig.lastModified() + "|" + fast.getPath() + "|" + fast.lastModified();
        if (identity.equals(prefs.getString(key, ""))) return true;
        String old = magnet ? "e8204fbc4c24c913a35fb8dcd0bea7404da77424ede830f778ca1b918177a4c6"
                : "589fb03b82c229f6f8416763d0505949077bfc25b9ddce87fab0718330f6c55e";
        if (!old.equals(digest(orig)) || !legacyMedia(name).hash.equals(digest(fast))) return false;
        prefs.edit().putString(key, identity).apply();
        return true;
    }

    private static CollectionFiles.Media legacyMedia(String name) throws Exception {
        boolean magnet = "magnetism_v1".equals(name);
        return new CollectionFiles.Media(CollectionFiles.V30, name + "_fast_inner.mp4",
                magnet ? "1faae3fb15938dd0be6b717cb00360bcd845c03ddb7582092beb272f521114e5"
                        : "2abaa0932302f32d8e969225cffdfc0c6ef6b21dff510cc324d033c4ea9da1ae",
                magnet ? 7677642L : 2593130L);
    }

    static boolean open(Context app, MediaPlayer player, String origin, File original) throws Exception {
        String name = legacy(origin, original);
        if (name == null) return false;
        File fast = cut(original);
        if (!verified(app, name, original, fast)) return false;
        player.setDataSource(fast.getAbsolutePath());
        return true;
    }

    // Run from the app's library worker. Keep the saved original, including
    // user crops, stills, history and favorites. Retry offline misses next time.
    static synchronized void refresh(Context app) {
        if (!Net.online(app)) return;
        for (Lib.Item it : Lib.all(app)) {
            if (!it.kept || !supports(it)) continue;
            File src = Lib.source(app, it, it.inner);
            String name = legacy(it.origin, src);
            if (name == null) continue;
            File target = cut(src);
            File tmp = null;
            try {
                if (verified(app, name, src, target)) continue;
                tmp = MediaImport.files(app).create(false);
                legacyMedia(name).download(tmp, null);
                if (verified(app, name, src, tmp) && tmp.renameTo(target))
                    Store.prefs(app).edit().putLong(READY + it.id, System.currentTimeMillis()).apply();
            } catch (Exception ignored) {
                Store.log(app, L.t("коллекция: ") + name);
            } finally { if (tmp != null) tmp.delete(); }
        }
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
        final boolean original, warm;
        final int gain, motionIndex;
        final String title;
        volatile long first, second, last, motion;
        volatile int count;
        Sample(long visibleAt, long signal, long preparedMs, boolean original,
               boolean warm, int gain, String title, long length) {
            this.title = title;
            // Measured frame indices only for known encodes. Other clips report
            // actual first/second swap timing without guessing their motion.
            motionIndex = length == 7677642L ? 3 : length == 2593130L ? 1 :
                    length == 7007205L ? 12 : length == 2071434L ? 4 : -1;
            this.visibleAt = visibleAt;
            this.signal = signal;
            this.preparedMs = preparedMs;
            this.original = original;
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
                    (ru ? "Быстрый старт" : "Fast start");
            String unit = ru ? " мс" : " ms";
            return title
                    + " · " + mode + (warm ? (ru ? " · готов заранее" : " · ready") : "")
                    + (ru ? "\nСигнал → показ " : "\nSignal → visible ") + Math.max(0, visibleAt-signal) + unit
                    + (ru ? " · подготовка " : " · prepare ") + preparedMs + unit
                    + (ru ? "\nПоказ → старт " : "\nVisible → start ") + (start-visibleAt) + unit
                    + (ru ? " · компенсация до " : " · catch-up up to ") + gain + unit
                    + (ru ? "\nПоказ → кадры 1 и 2 " : "\nVisible → frames 1 and 2 ")
                    + (first == 0 ? "—" : first-visibleAt) + " / " + (second == 0 ? "—" : second-visibleAt) + unit
                    + (motion == 0 ? "" : (ru ? "\nДо движения ≈ " : "\nMotion ≈ ") + (motion-visibleAt) + unit)
                    + "\n" + fps + (ru ? " к/с · пропущено " : " fps · dropped ") + (dropped >= 0 ? dropped : "—");
        }
    }

    private PairLaunch() {}
}
