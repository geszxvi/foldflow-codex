package com.george.w27wall;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Process;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;

import static com.george.w27wall.ImportFiles.*;

/** Unconfirmed items are available to the private editors by ID, never to the library index. */
final class MediaImport {
    private static final ConcurrentHashMap<String, Lib.Item> drafts = new ConcurrentHashMap<>();

    static ImportFiles files(Context c) { return new ImportFiles(c.getNoBackupFilesDir()); }

    static boolean content(Uri uri) {
        return uri != null && "content".equals(uri.getScheme()) && !android.text.TextUtils.isEmpty(uri.getAuthority());
    }

    static Uri shared(Context c, Intent intent) {
        try {
            Object value = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (!(value instanceof Uri uri) || !content(uri)) return null;
            int read = Intent.FLAG_GRANT_READ_URI_PERMISSION;
            if ((intent.getFlags() & read) == 0) return null;
            return c.checkUriPermission(uri, Process.myPid(), Process.myUid(), read)
                    == PackageManager.PERMISSION_GRANTED ? uri : null;
        } catch (RuntimeException invalid) { return null; }
    }

    static File download(Context c, String url, IntConsumer progress) throws Exception {
        HttpURLConnection conn = Catalog.open(url);
        File tmp = null;
        boolean complete = false;
        try {
            tmp = files(c).create(false);
            try (InputStream in = conn.getInputStream()) {
                copy(in, tmp, conn.getContentLengthLong(), MAX_BYTES, () -> false, progress);
            }
            complete = true;
            return tmp;
        } finally {
            if (!complete) discard(tmp);
            conn.disconnect();
        }
    }

    private final Context app;
    final Lib.Item item;
    private final android.os.CancellationSignal signal = new android.os.CancellationSignal();
    volatile boolean canceled;

    void requestCancel() {
        canceled = true;
        signal.cancel();
    }

    MediaImport(Context c, String name, String tag) {
        app = c.getApplicationContext();
        item = Lib.newItem(name);
        item.id = UUID.randomUUID().toString();
        if (tag != null) item.tag = tag;
    }

    private File next() throws IOException {
        if (item.staging == null) item.staging = files(app).create(true);
        return new File(item.staging, "src_" + UUID.randomUUID());
    }

    Lib.Slot read(Uri uri) throws Exception {
        if (!content(uri)) throw new Failure(Reason.MEDIA);
        signal.throwIfCanceled();
        File raw = next();
        try (AssetFileDescriptor fd = app.getContentResolver().openAssetFileDescriptor(uri, "r", signal)) {
            if (fd == null) throw new Failure(Reason.MEDIA);
            try (InputStream in = fd.createInputStream()) {
                copy(in, raw, fd.getLength(), MAX_BYTES, () -> canceled, null);
            }
        }
        return prepare(raw);
    }

    Lib.Slot take(File owned) throws Exception {
        File raw = next();
        if (!owned.renameTo(raw)) throw new IOException("Cannot stage import");
        return prepare(raw);
    }

    // Inspect the bytes before transcoding. The provider MIME and the filename are hints only.
    private Lib.Slot prepare(File raw) throws Exception {
        if (canceled) throw new java.io.InterruptedIOException();
        long bytes = raw.length();
        if (bytes <= 0) throw new Failure(Reason.MEDIA);
        if (bytes > MAX_BYTES) throw new Failure(Reason.SIZE);
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(raw.getPath(), bounds);
        boolean video = bounds.outWidth <= 0 || bounds.outHeight <= 0;
        if (video) {
            try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
                r.setDataSource(raw.getPath());
                if (!"yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)))
                    throw new Failure(Reason.MEDIA);
                int w = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                int h = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                dimensions(w, h, true);
                if (Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)) <= 0)
                    throw new Failure(Reason.MEDIA);
                checkSpace(item.staging, Transcode.needed(raw, w, h) ? bytes : 0);
            } catch (RuntimeException invalid) { throw new Failure(Reason.MEDIA); }
        } else {
            dimensions(bounds.outWidth, bounds.outHeight, false);
        }
        Lib.Slot slot = new Lib.Slot();
        slot.type = video ? "video" : "image";
        slot.src = raw.getName() + (video ? ".mp4" : ".jpg");
        File dst = Lib.source(app, item, slot);
        if (!raw.renameTo(dst)) throw new IOException("Cannot name import");
        Lib.prepareSlot(app, item, slot, dst);
        if (!dst.isFile() || dst.length() == 0) throw new Failure(Reason.MEDIA);
        if (dst.length() > MAX_BYTES) throw new Failure(Reason.SIZE);
        if (video) {
            for (String frame : new String[]{"start", "mid", "end"})
                if (Lib.still(app, item, slot, frame).length() == 0) throw new Failure(Reason.MEDIA);
        }
        checkSpace(item.staging, 0);
        return slot;
    }

    static void stage(Lib.Item item) { drafts.put(item.id, item.copy()); }

    static Lib.Item lookup(String id) {
        if (id == null) return null;
        Lib.Item draft = drafts.get(id);
        return draft == null ? null : draft.copy();
    }

    void cancel() {
        canceled = true;
        discard(item.staging);
    }

    static void drop(String id) {
        if (id == null) return;
        Lib.Item draft = drafts.remove(id);
        if (draft != null) discard(draft.staging);
    }

    static boolean save(Context c, Lib.Item item) {
        if (item.staging == null) {
            if (item.ready ? Lib.accept(c, item) : Lib.put(c, item)) return true;
            if (item.ready) {
                Lib.Item saved = Lib.get(c, item.id);
                if (saved != null && !saved.ready && !saved.previous.isEmpty()) {
                    android.widget.Toast.makeText(c, L.t("Обе версии сохранены. Повторим замену при следующем запуске."),
                            android.widget.Toast.LENGTH_LONG).show();
                    return false;
                }
            }
        } else {
            synchronized (Lib.class) {
                if (commit(c, item)) return true;
            }
        }
        Lib.saveError(c);
        return false;
    }

    // Downloads are fully prepared off the UI thread, with the same crash recovery as gallery imports.
    static void savePrepared(Context c, Lib.Item item) throws IOException {
        synchronized (Lib.class) {
            if (item.staging == null) throw new IOException("Missing media staging");
            stage(item);
            try {
                if (!commit(c, item)) throw new IOException("Library write failed");
            } finally { drop(item.id); }
        }
    }

    private static boolean commit(Context c, Lib.Item item) {
        File from = item.staging;
        Lib.Item draft = drafts.get(item.id);
        if (draft == null || !from.equals(draft.staging) || !ownName(item.id)) return false;
        File to = new File(Lib.root(c), item.id);
        if (to.exists() || !from.isDirectory()) return false;
        File session = from.getParentFile();
        File ticket = new File(session, MOVING + item.id);
        String mark = ".from-" + session.getName();
        try {
            ticket.createNewFile();
            new File(from, mark).createNewFile();
        } catch (IOException failed) { return false; }
        if (!from.renameTo(to)) return false;
        item.staging = null;
        if (Lib.appendImport(c, item)) {
            drafts.remove(item.id);
            new File(to, mark).delete();
            ticket.delete();
            return true;
        }
        item.staging = from;
        if (to.renameTo(from)) ticket.delete();
        return false;
    }

    static void cleanPreviousRuns(Context c) {
        files(c).cleanPreviousRuns((ticket, id) -> {
            synchronized (Lib.class) {
                File dir = new File(Lib.root(c), id);
                File mark = new File(dir, ".from-" + ticket.getParentFile().getName());
                if (java.nio.file.Files.isSymbolicLink(dir.toPath())) return;
                if (mark.isFile()) {
                    try {
                        if (Lib.indexed(c, id) || Lib.active(c, id)) mark.delete();
                        else {
                            // Move only our own unfinished draft back before discarding it.
                            File tmp = new File(ticket.getParentFile(), id);
                            if (tmp.exists() || !dir.renameTo(tmp)) return;
                            discard(tmp);
                        }
                    } catch (Exception unreadable) { return; }
                }
                ticket.delete();
            }
        });
    }

    String importError(Throwable error) {
        if ("url".equals(item.tag)) {
            if (!(error instanceof Failure)) return L.t("Не удалось скачать файл. Проверьте ссылку и интернет.");
            if (((Failure) error).reason == Reason.MEDIA)
                return L.t("По ссылке не картинка и не видео. Нужна прямая ссылка на файл, а не на страницу.");
        }
        return message(error);
    }

    static String message(Throwable error) {
        if (error instanceof Failure failure) {
            if (failure.reason == Reason.MEDIA) return L.t("Не удалось открыть файл");
            if (failure.reason == Reason.SIZE) return L.t("Файл слишком большой или разрешение слишком высокое");
            if (failure.reason == Reason.SPACE) return L.t("Недостаточно свободного места");
        }
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof android.system.ErrnoException e && e.errno == android.system.OsConstants.ENOSPC)
                return L.t("Недостаточно свободного места");
        }
        if (error instanceof SecurityException) return L.t("Нет доступа к файлу. Выберите его заново.");
        return L.t("Не удалось открыть файл");
    }
}
