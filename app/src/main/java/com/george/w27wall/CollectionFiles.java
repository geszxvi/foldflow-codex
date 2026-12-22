package com.george.w27wall;

import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.regex.Pattern;

/** Only the list follows main. Every media URL is built here from a commit and one filename. */
final class CollectionFiles {
    static final String V30 = "7c3a0d32cec8e6841efda37fd4080ec4d58638e4";
    private static final String REPO = "https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/";
    private static final String BASE = REPO + "main/collection/";
    static final int LIST_LIMIT = 1024 * 1024;
    private static final Pattern NAME = Pattern.compile("[a-zA-Z0-9_][a-zA-Z0-9_-]{0,159}[.](jpg|mp4)");
    private static final Pattern COMMIT = Pattern.compile("[0-9a-f]{40}");
    private static final Pattern HASH = Pattern.compile("[0-9a-f]{64}");

    static final class Media {
        final String name, url, hash;
        final long bytes;

        Media(String commit, String name, String hash, long bytes) throws IOException {
            if (!COMMIT.matcher(commit).matches() || !NAME.matcher(name).matches()
                    || !HASH.matcher(hash).matches() || bytes < 1
                    || bytes > (name.endsWith(".jpg") ? 8L : 256L) * ImportFiles.MIB)
                throw new IOException("Invalid collection asset");
            this.name = name;
            this.url = REPO + commit + "/collection/" + name;
            this.hash = hash;
            this.bytes = bytes;
        }

        boolean matches(File file) throws Exception {
            if (!file.isFile() || file.length() != bytes) return false;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new FileInputStream(file)) {
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) > 0) digest.update(buf, 0, n);
            }
            return hash.equals(hex(digest.digest()));
        }

        // The destination is a unique private work file, never a published library path.
        void download(File dst, Updater.Progress progress) throws Exception {
            long until = SystemClock.elapsedRealtime() + (name.endsWith(".jpg") ? 45000L : 180000L);
            ImportFiles.checkSpace(dst.getParentFile(), bytes);
            HttpURLConnection conn = open(url);
            boolean complete = false;
            try {
                long announced = conn.getContentLengthLong();
                if (announced != -1 && announced != bytes) throw new IOException("Wrong media size");
                try (InputStream in = conn.getInputStream()) {
                    ImportFiles.copy(in, dst, bytes, bytes, () -> SystemClock.elapsedRealtime() >= until,
                            progress == null ? null : progress::on);
                }
                if (SystemClock.elapsedRealtime() >= until) throw new SocketTimeoutException();
                if (!matches(dst))
                    throw new IOException("Collection verification failed");
                complete = true;
            } finally {
                conn.disconnect();
                if (!complete) dst.delete();
            }
        }

        File thumbnailPath(File dir) { return new File(dir, "ff-" + hash + ".jpg"); }

        File thumbnail(android.content.Context context, File dir) throws Exception {
            File cached = thumbnailPath(dir);
            if (matches(cached)) return cached;
            // Keep a previously cached offline thumbnail only if the actual bytes match.
            File legacy = new File(dir, Integer.toHexString((BASE + name).hashCode()) + ".jpg");
            File tmp = MediaImport.files(context).create(false);
            try {
                if (legacy.isFile() && legacy.length() == bytes) {
                    try { Files.copy(legacy.toPath(), tmp.toPath(), StandardCopyOption.REPLACE_EXISTING); }
                    catch (IOException evicted) { tmp.delete(); }
                }
                if (!matches(tmp)) download(tmp, null);
                Files.move(tmp.toPath(), cached.toPath(), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                return cached;
            } finally { tmp.delete(); }
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setRequestProperty("Accept-Encoding", "identity");
        try {
            // raw.githubusercontent.com serves these paths directly. Reject every redirect.
            if (conn.getResponseCode() != 200) throw new IOException("Collection HTTP status");
            String encoding = conn.getContentEncoding();
            if (encoding != null && !"identity".equalsIgnoreCase(encoding))
                throw new IOException("Unexpected encoding");
            return conn;
        } catch (IOException | RuntimeException e) {
            conn.disconnect();
            throw e;
        }
    }

    static byte[] fetchList() throws IOException {
        long until = SystemClock.elapsedRealtime() + 30000L;
        HttpURLConnection conn = open(BASE + "collection.json?t=" + System.currentTimeMillis());
        try {
            long size = conn.getContentLengthLong();
            if (size > LIST_LIMIT || size == 0) throw new IOException("Bad manifest length");
            try (InputStream in = conn.getInputStream()) {
                byte[] data = read(in, until);
                if (size != -1 && data.length != size) throw new IOException("Partial manifest");
                return data;
            }
        } finally { conn.disconnect(); }
    }

    static byte[] read(InputStream in, long until) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        while (true) {
            int n = in.read(buffer);
            if (SystemClock.elapsedRealtime() >= until) throw new SocketTimeoutException();
            if (n < 0) break;
            if (n == 0 || out.size() + n > LIST_LIMIT) throw new IOException("Bad manifest");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    static String sha(byte[] data) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(data));
    }

    private static String hex(byte[] data) {
        char[] result = new char[data.length * 2];
        String digits = "0123456789abcdef";
        int pos = 0;
        for (byte b : data) {
            result[pos++] = digits.charAt((b & 255) >>> 4);
            result[pos++] = digits.charAt(b & 15);
        }
        return new String(result);
    }

    private CollectionFiles() {}
}
