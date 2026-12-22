package com.george.w27wall;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.util.JsonReader;
import android.util.JsonToken;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Untrusted ZIPs are never unpacked directly into the live library. */
final class BackupArchive {
    private static final long TOTAL = 2L << 30;
    private static final int COUNT = 10000;
    private static final String RUN = "restore-" + UUID.randomUUID();
    private static final String ID = "[a-zA-Z0-9_-]{1,128}";
    private static final String FILE = "[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,239}";
    private static final String INDEX = "library/index.json", SETTINGS = "settings.json", AI = "ai.enc";

    JSONObject settings;
    JSONArray index;
    byte[] encrypted;
    private static final class Dimensions {
        final boolean video;
        final int width, height;

        Dimensions(boolean video, int width, int height) throws IOException {
            ImportFiles.dimensions(width, height, video);
            this.video = video;
            this.width = width;
            this.height = height;
        }
    }

    private final Set<String> names = new HashSet<>();
    private long total;

    static File session(Context c) {
        return new File(new File(c.getNoBackupFilesDir(), RUN), UUID.randomUUID().toString());
    }

    static void cleanPreviousRuns(Context c) {
        for (File root : new File[]{c.getCacheDir(), c.getNoBackupFilesDir()}) {
            File[] old = root.listFiles();
            if (old == null) continue;
            for (File f : old) {
                String n = f.getName();
                if (n.startsWith("restore-") && !RUN.equals(n) && ImportFiles.ownName(n.substring(8)))
                    discard(f);
            }
        }
    }

    static void discard(File file) {
        if (file == null) return;
        if (!Files.isSymbolicLink(file.toPath()) && file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) discard(child);
        }
        file.delete();
    }

    private static void valid(boolean ok) throws IOException {
        if (!ok) throw new IOException("Invalid backup");
    }

    private static void limit(boolean ok) throws IOException {
        if (!ok) throw new ImportFiles.Failure(ImportFiles.Reason.SIZE);
    }

    // Shared by export and import. Limits refer to uncompressed bytes.
    void account(String name, long size) throws IOException {
        limit(names.size() < COUNT);
        valid(size >= 0 && name.length() <= 400 && names.add(name));
        long max;
        if (SETTINGS.equals(name)) max = ImportFiles.MIB;
        else if (INDEX.equals(name)) max = 16 * ImportFiles.MIB;
        else if (AI.equals(name)) max = 256;
        else if (name.endsWith("/")) {
            valid(size == 0 && name.matches("library/(" + ID + "/)?"));
            return;
        } else {
            valid(name.matches("library/" + ID + "/" + FILE));
            max = ImportFiles.MAX_BYTES;
        }
        limit(size <= max && size <= TOTAL - total);
        total += size;
    }

    static BackupArchive inspect(Context c, Uri uri, File tmp) throws Exception {
        valid(tmp.mkdirs() && !Files.isSymbolicLink(tmp.toPath()));
        File archive = new File(tmp, "backup.zip");
        BackupArchive result = new BackupArchive();
        try {
            // A seekable copy allows checking the ZIP directory and available space up front.
            try (InputStream input = c.getContentResolver().openInputStream(uri)) {
                valid(input != null);
                ImportFiles.copy(input, archive, -1, TOTAL + 64 * ImportFiles.MIB, () -> false, null);
            }
            try (ZipFile zip = new ZipFile(archive)) {
                limit(zip.size() <= COUNT);
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    valid(entry.getMethod() == ZipEntry.STORED || entry.getMethod() == ZipEntry.DEFLATED);
                    result.account(entry.getName(), entry.getSize());
                }
                valid(result.names.contains(SETTINGS));
                ImportFiles.checkSpace(tmp, result.total);
                result.settings = new JSONObject(json(bytes(zip, SETTINGS)));
                if (result.names.contains(AI)) result.encrypted = bytes(zip, AI);
                result.index = result.names.contains(INDEX) ? new JSONArray(json(bytes(zip, INDEX))) : new JSONArray();
                result.extract(zip, tmp);
            }
            return result;
        } finally { archive.delete(); }
    }

    private static byte[] bytes(ZipFile zip, String name) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        copy(zip, zip.getEntry(name), out, null);
        return out.toByteArray();
    }

    private static void copy(ZipFile zip, ZipEntry entry, OutputStream out, File dir) throws Exception {
        byte[] buffer = new byte[65536];
        long count = 0, next = 0;
        CRC32 crc = new CRC32();
        try (InputStream in = zip.getInputStream(entry)) {
            int n;
            while ((n = in.read(buffer)) != -1) {
                valid(n > 0 && n <= entry.getSize() - count);
                if (dir != null && count >= next) {
                    ImportFiles.checkSpace(dir, Math.min(ImportFiles.MIB, entry.getSize() - count));
                    next = count + ImportFiles.MIB;
                }
                crc.update(buffer, 0, n);
                out.write(buffer, 0, n);
                count += n;
            }
        }
        valid(count == entry.getSize() && crc.getValue() == entry.getCrc());
    }

    // Limit nesting and object count before org.json constructs the in-memory tree.
    private static String json(byte[] data) throws Exception {
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            int depth = 0, tokens = 0;
            java.util.ArrayDeque<Set<String>> keys = new java.util.ArrayDeque<>();
            while (reader.peek() != JsonToken.END_DOCUMENT) {
                limit(++tokens <= 500000);
                switch (reader.peek()) {
                    case BEGIN_ARRAY: reader.beginArray(); depth++; break;
                    case BEGIN_OBJECT: reader.beginObject(); keys.push(new HashSet<>()); depth++; break;
                    case END_ARRAY: reader.endArray(); depth--; break;
                    case END_OBJECT: reader.endObject(); keys.pop(); depth--; break;
                    case NAME: valid(keys.element().add(reader.nextName())); break;
                    default: reader.skipValue();
                }
                limit(depth <= 12);
            }
            valid(depth == 0);
        }
        return text;
    }

    private void extract(ZipFile zip, File tmp) throws Exception {
        Set<String> ids = new HashSet<>();
        limit(index.length() <= COUNT);
        File library = new File(tmp, "library");
        valid(library.mkdir());
        for (int i = 0; i < index.length(); i++) {
            JSONObject item = index.getJSONObject(i);
            String id = item.getString("id");
            valid(id.matches(ID) && ids.add(id));
            File dir = new File(library, id);
            valid(dir.mkdir());
            java.util.Map<String, Dimensions> sources = new java.util.HashMap<>();
            for (String key : new String[]{"base", "cover", "inner"}) {
                if (!item.has(key)) continue;
                JSONObject slot = item.getJSONObject(key);
                String src = slot.getString("src"), type = slot.optString("type", "video");
                valid(src.matches(FILE) && (type.equals("video") || type.equals("image")));
                boolean video = type.equals("video");
                checkCrop(slot);
                Dimensions size = sources.get(src);
                if (size == null) {
                    size = media(zip, dir, src, video);
                    sources.put(src, size);
                } else valid(size.video == video);
                slot.put("w", size.width);
                slot.put("h", size.height);
                if (video) for (String frame : new String[]{"start", "mid", "end"}) {
                    String name = src + "_" + frame + ".jpg";
                    if (names.contains("library/" + id + "/" + name) && !new File(dir, name).exists())
                        media(zip, dir, name, false);
                }
            }
            valid(!sources.isEmpty());
            item.remove("previous");
        }
        // Older exports can include obsolete edits or optimized copies. Never install them.
        for (String name : names) if (name.startsWith("library/") && !INDEX.equals(name)
                && !name.endsWith("/")) valid(ids.contains(name.split("/")[1]));
    }

    private static void checkCrop(JSONObject slot) throws Exception {
        if (!slot.has("crop")) return;
        JSONArray rect = slot.getJSONArray("crop");
        valid(rect.length() == 4);
        for (int i = 0; i < 4; i++) valid(rect.getDouble(i) >= 0 && rect.getDouble(i) <= 1);
        valid(rect.getDouble(2) > rect.getDouble(0) && rect.getDouble(3) > rect.getDouble(1));
    }

    private static Dimensions media(ZipFile zip, File dir, String name, boolean video) throws Exception {
        String path = "library/" + dir.getName() + "/" + name;
        ZipEntry entry = zip.getEntry(path);
        valid(entry != null && path.equals(entry.getName()));
        valid(entry.getSize() > 0);
        File file = new File(dir, name);
        valid(file.getCanonicalFile().getParentFile().equals(dir.getCanonicalFile()) && file.createNewFile());
        try (FileOutputStream out = new FileOutputStream(file)) {
            copy(zip, entry, out, dir);
            out.getFD().sync();
        }
        if (video) {
            try (MediaMetadataRetriever r = new MediaMetadataRetriever()) {
                r.setDataSource(file.getAbsolutePath());
                valid("yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)));
                int w = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                int h = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                valid(Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)) > 0);
                return new Dimensions(true, w, h);
            }
        } else {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getPath(), bounds);
            return new Dimensions(false, bounds.outWidth, bounds.outHeight);
        }
    }
}
