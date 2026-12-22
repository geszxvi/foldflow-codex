package com.george.w27wall;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/** All calls serialized by Lib.class. The only commit point is the same-directory rename. */
final class LibraryIndex {
    static final String RECEIPT = "library_restore_receipt";
    private static final String BEFORE = ".before-restore-";
    private static final String PREPARING = ".restore-preparing";
    private static final String RETIRE = ".retire-";
    private static final String TEMP = "index.json.tmp";

    static File index(Context c) { return new File(Lib.root(c), "index.json"); }

    static boolean safeId(String id) {
        return id != null && id.matches("[a-zA-Z0-9_-]+");
    }

    static void requireSpace(File dir, long bytes) throws IOException {
        // Keep enough room for a small metadata edit even on an almost full phone.
        if (dir.getUsableSpace() - Math.max(0L, bytes) < 64 * 1024L)
            throw new ImportFiles.Failure(ImportFiles.Reason.SPACE);
    }

    static byte[] read(Context c) throws IOException {
        File file = index(c);
        if (Files.notExists(file.toPath())) return null;
        return Files.readAllBytes(file.toPath());
    }

    static void write(Context c, byte[] expected, byte[] bytes) throws IOException {
        File root = Lib.root(c);
        File tmp = new File(root, TEMP);
        requireSpace(root, bytes.length);
        if (!Arrays.equals(expected, read(c))) throw new IOException("Library changed during edit");
        try {
            try (FileOutputStream stream = new FileOutputStream(tmp)) {
                stream.write(bytes);
                stream.getFD().sync();
            }
            if (!Arrays.equals(bytes, Files.readAllBytes(tmp.toPath())))
                throw new IOException("Incomplete library index");
            Files.move(tmp.toPath(), index(c).toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally { tmp.delete(); }
    }

    // The old index is durable before moving any directories. The same receipt as the
    // preferences decides on restart whether to retain the new index or roll it back.
    static File beginRestore(Context c) throws IOException {
        recoverRestore(c);
        File root = Lib.root(c);
        byte[] old = read(c);
        if (old == null) old = new byte[]{'[', ']'};
        ImportFiles.checkSpace(root, old.length);
        File preparing = new File(root, PREPARING);
        File before = new File(root, BEFORE + java.util.UUID.randomUUID());
        try {
            try (FileOutputStream stream = new FileOutputStream(preparing)) {
                stream.write(old);
                stream.getFD().sync();
            }
            Files.move(preparing.toPath(), before.toPath(), StandardCopyOption.ATOMIC_MOVE);
            return before;
        } finally { preparing.delete(); }
    }

    static void recoverRestore(Context c) throws IOException {
        File root = Lib.root(c);
        new File(root, PREPARING).delete();
        File[] pending = root.listFiles((d, n) -> n.startsWith(BEFORE)
                && ImportFiles.ownName(n.substring(BEFORE.length())));
        if (pending == null || pending.length > 1) throw new IOException("Restore state unavailable");
        if (pending.length == 0) return;
        File before = pending[0];
        if (!before.isFile() || Files.isSymbolicLink(before.toPath())) throw new IOException("Restore state");
        if (before.getName().equals(Store.prefs(c).getString(RECEIPT, null))) {
            if (!before.delete()) throw new IOException("Pending restore cleanup");
        } else {
            Files.move(before.toPath(), index(c).toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // Only retire directories explicitly recorded by this app. Never sweep unknown media.
    private static File ticket(Context c, String id) {
        return new File(Lib.root(c), RETIRE + id);
    }

    static boolean mark(Context c, String id) {
        if (!safeId(id)) return false;
        File f = ticket(c, id);
        try { return f.createNewFile() || f.isFile(); }
        catch (IOException failed) { return false; }
    }

    static void forget(Context c, String id) { ticket(c, id).delete(); }

    static void recover(Context c) {
        File root = Lib.root(c);
        new File(root, TEMP).delete();
        if (!index(c).isFile()) return;
        File[] pending = root.listFiles((dir, name) -> name.startsWith(RETIRE));
        if (pending == null) return;
        for (File f : pending) {
            String id = f.getName().substring(RETIRE.length());
            if (!safeId(id) || !f.isFile()) continue;
            try {
                if (Lib.indexed(c, id)) f.delete();
                else Lib.purgeRemoved(c, id);
            } catch (Exception unreadable) { return; }
        }
    }

    private LibraryIndex() {}
}
