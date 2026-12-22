package com.george.w27wall;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Closed namespace for imports. Neither provider names nor URLs become file names. */
final class ImportFiles {
    static final long MIB = 1024L * 1024;
    static final long MAX_BYTES = 512 * MIB;
    static final long RESERVE = 32 * MIB;
    private static final String RUN = UUID.randomUUID().toString();

    enum Reason { SPACE, SIZE, MEDIA }
    static final class Failure extends IOException {
        final Reason reason;
        Failure(Reason reason) { super(reason.name()); this.reason = reason; }
    }

    private final File root;
    ImportFiles(File privateRoot) { root = new File(privateRoot, "media-imports"); }

    private File run() { return new File(root, RUN); }

    File create(boolean directory) throws IOException {
        File parent = run();
        if (!parent.mkdirs() && !parent.isDirectory()) throw new IOException("Import directory");
        File f = new File(parent, UUID.randomUUID().toString());
        if (!(directory ? f.mkdir() : f.createNewFile())) throw new IOException("Import staging");
        return f;
    }

    // Only the opaque name travels back from the private WebActivity.
    File take(String name) throws IOException {
        if (!ownName(name)) throw new IOException("Invalid import");
        File f = new File(run(), name);
        if (!f.isFile() || Files.isSymbolicLink(f.toPath())
                || !run().getCanonicalFile().equals(f.getCanonicalFile().getParentFile()))
            throw new IOException("Missing import");
        return f;
    }

    static boolean ownName(String name) {
        return name != null && name.matches("[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}");
    }

    // A ticket bridges the short gap between moving the directory and committing the index.
    static final String MOVING = "moving-";
    interface Recovery { void recover(File ticket, String id); }

    void cleanPreviousRuns(Recovery recovery) {
        File[] old = root.listFiles();
        if (old == null) return;
        for (File dir : old) {
            if (RUN.equals(dir.getName()) || !ownName(dir.getName()) || Files.isSymbolicLink(dir.toPath())) continue;
            File[] files = dir.listFiles();
            if (files == null) continue;
            for (File f : files) {
                String name = f.getName();
                if (ownName(name)) discard(f);
                else if (name.startsWith(MOVING) && ownName(name.substring(MOVING.length()))
                        && f.isFile() && !Files.isSymbolicLink(f.toPath()))
                    recovery.recover(f, name.substring(MOVING.length()));
            }
            dir.delete();
        }
    }

    static void discard(File f) {
        if (f == null) return;
        if (f.isDirectory() && !Files.isSymbolicLink(f.toPath())) {
            File[] files = f.listFiles();
            if (files != null) for (File child : files) child.delete();
        }
        f.delete();
    }

    static void checkSpace(File dir, long bytes) throws Failure {
        if (dir.getUsableSpace() < bytes + RESERVE) throw new Failure(Reason.SPACE);
    }

    static void dimensions(int w, int h, boolean video) throws Failure {
        if (w <= 0 || h <= 0) throw new Failure(Reason.MEDIA);
        if (Math.max(w,h) > (video ? 8192 : 32768) || (long) w*h > (video ? 40_000_000L : 256_000_000L))
            throw new Failure(Reason.SIZE);
    }

    static void copy(InputStream in, File dst, long expected, long limit, BooleanSupplier canceled,
                     IntConsumer progress) throws IOException {
        if (expected > limit) throw new Failure(Reason.SIZE);
        File dir = dst.getParentFile();
        checkSpace(dir, Math.max(0, expected));
        long written = 0, nextCheck = 0;
        int last = -1;
        try (FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            while (true) {
                if (canceled.getAsBoolean()) throw new InterruptedIOException();
                int n = in.read(buf);
                if (n < 0) break;
                if (n == 0) throw new IOException("Empty read");
                if (written + n > limit) throw new Failure(Reason.SIZE);
                if (written >= nextCheck) {
                    checkSpace(dir, n);
                    nextCheck = written + MIB;
                }
                out.write(buf, 0, n);
                written += n;
                if (progress != null && expected > 0) {
                    int pct = (int) Math.min(100, written * 100 / expected);
                    if (pct != last) progress.accept(last = pct);
                }
            }
        }
        if (written == 0 || (expected >= 0 && written != expected)) throw new Failure(Reason.MEDIA);
        checkSpace(dir, 0);
    }
}
