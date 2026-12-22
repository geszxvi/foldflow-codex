package com.george.w27wall;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

/** Only the listed disk caches and unconfirmed collection entries are disposable. */
final class WallpaperStorage {
    private static final long PREVIEWS = 500L << 20, THUMBS = 150L << 20;
    private static final long WEEK = 7L * 24 * 60 * 60 * 1000;
    private static final Pattern THUMB = Pattern.compile("(?:[0-9a-f]{1,8}|ff-[0-9a-f]{64})[.]jpg");
    private static final Pattern FULL = Pattern.compile("[0-9a-f]{1,8}[.]img");
    private static final Pattern TRANSFER = Pattern.compile(
            "[0-9a-f]{8}(?:-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})?_[ab][.](?:jpg|mp4)");
    private static final Pattern OLD_RENDER = Pattern.compile("living_[0-9]{10,19}[.]mp4");
    private static final Object MAINTENANCE = new Object(); // workers only
    private static final Map<File, Integer> busy = new HashMap<>();
    private static final AtomicBoolean queued = new AtomicBoolean();
    private static final AtomicBoolean fullScan = new AtomicBoolean();
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static long nextCheck;

    static final class Usage {
        long installed, saved, previews, thumbs, temporary, auxiliary, available, freed;
        boolean incomplete;
    }

    private static final class Entry {
        final File file;
        final String id;
        final long bytes, stamp;
        Entry(File file, String id, long bytes) {
            this.file = file;
            this.id = id;
            this.bytes = bytes;
            stamp = file.lastModified();
        }
    }

    // One pin per reader, including concurrent decodes of the same URL.
    static void begin(File file) {
        synchronized (busy) { busy.put(file, busy.getOrDefault(file, 0) + 1); }
    }

    static void end(Context context, File file, boolean thumbnail) {
        try {
            if (file.isFile()) file.setLastModified(System.currentTimeMillis());
        } finally {
            synchronized (busy) {
                int n = busy.getOrDefault(file, 0);
                if (n <= 1) busy.remove(file);
                else busy.put(file, n - 1);
            }
            enqueue(context, !thumbnail);
        }
    }

    // Each activity takes its own pin. Android can restore a child without its parent.
    static final class Review {
        private Runnable release;

        Lib.Item open(Context context, String id) {
            Lib.Item item = Lib.openForReview(context, id);
            if (item != null && Lib.disposablePreview(item)) {
                Context app = context.getApplicationContext();
                Lib.Item opened = item.copy();
                Bg.run(() -> touchPreview(app, opened));
                release = () -> {
                    try { touchPreview(app, opened); }
                    finally {
                        Lib.releasePreview(opened.id);
                        schedule(app);
                    }
                };
            }
            return item;
        }

        void close() {
            if (release != null) Bg.run(release);
            release = null;
        }
    }

    private static void touchPreview(Context c, Lib.Item item) {
        File dir = Lib.dir(c, item);
        if (!Files.isSymbolicLink(dir.toPath())) dir.setLastModified(System.currentTimeMillis());
    }

    static void download(Context context, String url, File file, Updater.Progress progress) throws Exception {
        File tmp = MediaImport.files(context).create(false);
        try {
            Catalog.download(url, tmp, progress);
            if (tmp.length() == 0) throw new IOException("Empty preview");
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally { tmp.delete(); }
    }

    static void onResume(Context c) {
        long now = SystemClock.elapsedRealtime();
        if (now < nextCheck) return;
        nextCheck = now + 60 * 60 * 1000L;
        schedule(c);
    }

    static void schedule(Context c) { enqueue(c, true); }

    private static void enqueue(Context c, boolean full) {
        if (full) fullScan.set(true);
        if (!queued.compareAndSet(false, true)) return;
        Context app = c.getApplicationContext();
        ui.postDelayed(() -> Bg.run(() -> {
            synchronized (MAINTENANCE) {
                queued.set(false);
                boolean all = fullScan.getAndSet(false);
                WallpaperStorage scan = new WallpaperStorage(app);
                try {
                    scan.scan(all, false);
                    scan.clean(false);
                } catch (Exception failed) {
                    android.util.Log.w("FoldFlow", "Cache maintenance deferred", failed);
                }
                if (scan.changed || scan.usage.freed > 0) ui.post(LibraryPart::refreshAfterTrim);
            }
        }), 3000);
    }

    static Usage inspect(Context c, boolean clear) throws Exception {
        synchronized (MAINTENANCE) {
            WallpaperStorage scan = new WallpaperStorage(c);
            scan.scan(true, true);
            if (!clear) return scan.usage;
            scan.clean(true);
            WallpaperStorage after = new WallpaperStorage(c);
            after.scan(true, true);
            after.usage.freed = scan.usage.freed;
            after.usage.incomplete = scan.usage.incomplete;
            return after.usage;
        }
    }

    private final Context app;
    private final Usage usage = new Usage();
    private final List<Entry> previews = new ArrayList<>(), thumbs = new ArrayList<>(), parts = new ArrayList<>();
    private boolean changed;

    private WallpaperStorage(Context context) { app = context.getApplicationContext(); }

    private static File[] children(File dir) throws IOException {
        if (!dir.exists() || Files.isSymbolicLink(dir.toPath())) return new File[0];
        File[] files = dir.listFiles();
        if (files == null && dir.exists()) throw new IOException("Cannot read cache");
        return files == null ? new File[0] : files;
    }

    private void scan(boolean all, boolean details) throws Exception {
        cache("thumbs", THUMB, thumbs);
        if (!all) return;
        cache("full", FULL, previews);
        cache("transfers", TRANSFER, parts);
        cache("", OLD_RENDER, parts);
        List<Lib.Item> items = Lib.storageSnapshot(app);
        for (Lib.Item item : items) {
            boolean active = Lib.active(app, item.id);
            boolean preview = !active && Lib.disposablePreview(item);
            if (!details && !preview) continue;
            File dir = Lib.dir(app, item);
            if (!dir.isDirectory() || Files.isSymbolicLink(dir.toPath())) continue;
            long bytes = 0;
            boolean flat = true;
            for (File f : children(dir)) {
                if (Files.isSymbolicLink(f.toPath()) || !f.isFile()) { flat = false; continue; }
                String name = f.getName();
                if (!preview && (name.endsWith("_rev.mp4") || name.endsWith(".fast.mp4")))
                    usage.auxiliary += f.length();
                else bytes += f.length();
            }
            if (active) usage.installed += bytes;
            else if (preview) {
                usage.previews += bytes;
                if (flat && Lib.reclaimable(app, items, item)) {
                    previews.add(new Entry(dir, item.id, bytes));
                    usage.available += bytes;
                }
            } else if (item.kept || item.fav) usage.saved += bytes;
            else usage.temporary += bytes; // e.g. a surprise still awaiting a decision
        }
    }

    private void cache(String folder, Pattern pattern, List<Entry> group) throws IOException {
        File dir = folder.isEmpty() ? app.getCacheDir() : new File(app.getCacheDir(), folder);
        for (File file : children(dir)) {
            if (!file.isFile() || Files.isSymbolicLink(file.toPath())) continue;
            String name = file.getName();
            boolean oldPart = name.endsWith(".part") && pattern.matcher(name.substring(0, name.length() - 5)).matches();
            if (!oldPart && !pattern.matcher(name).matches()) continue;
            List<Entry> dest = oldPart ? parts : group;
            Entry e = new Entry(file, null, file.length());
            if (dest == thumbs) usage.thumbs += e.bytes;
            else if (dest == previews) usage.previews += e.bytes;
            else usage.temporary += e.bytes;
            synchronized (busy) {
                if (busy.containsKey(file)) continue;
                dest.add(e);
                usage.available += e.bytes;
            }
        }
    }

    private void clean(boolean clear) throws Exception {
        for (Entry e : parts) remove(e);
        trim(thumbs, clear, THUMBS, Long.MIN_VALUE);
        trim(previews, clear, PREVIEWS, System.currentTimeMillis() - WEEK);
    }

    private boolean remove(Entry e) {
        synchronized (busy) {
            File f = e.file;
            if (busy.containsKey(f) || Files.isSymbolicLink(f.toPath()) || !f.isFile()
                    || f.lastModified() != e.stamp || f.length() != e.bytes) return false;
            if (!f.delete()) { usage.incomplete = true; return false; }
            usage.freed += e.bytes;
            return true;
        }
    }

    private void trim(List<Entry> entries, boolean clear, long limit, long cutoff) throws Exception {
        long total = 0;
        for (Entry e : entries) total += e.bytes;
        if (entries.isEmpty() || (!clear && total <= limit && cutoff == Long.MIN_VALUE)) return;
        entries.sort(Comparator.comparingLong(e -> e.stamp));
        Map<String, Long> selected = new HashMap<>();
        for (Entry e : entries) {
            if (!clear && total <= limit && e.stamp > cutoff) break;
            if (e.id != null) selected.put(e.id, e.stamp);
            else if (!remove(e)) continue;
            total -= e.bytes;
        }
        if (selected.isEmpty()) return;
        changed = Lib.trimPreviews(app, selected);
        if (!changed) return;
        for (Entry e : entries) if (e.id != null && selected.containsKey(e.id)) {
            if (!e.file.exists()) usage.freed += e.bytes;
            else usage.incomplete = true;
        }
    }
}
