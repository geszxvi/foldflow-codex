package com.george.w27wall;

import android.content.Context;
import android.util.JsonReader;
import android.util.JsonToken;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.regex.Pattern;

/** Parse a whole candidate without mutating the current list, translations or library. */
final class CollectionManifest {
    static final int BASE_VERSION = 30;
    static final String ORIGINAL = "d6076b5943e7478601a261bfad12423a691c5792b14ee18041cdfdf508e091bf";
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_][A-Za-z0-9_-]{0,95}");
    private static final String CACHE = "collection-v2.cache";
    final int version;
    final List<Collection.Pair> pairs;
    final Map<String,String> names = new HashMap<>();
    final Set<String> english = new HashSet<>();
    private final Set<String> referenced = new HashSet<>();
    private final String commit;

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException("Invalid collection manifest");
    }

    private static String text(JSONObject obj, String key) throws Exception {
        Object value = obj.get(key);
        require(value instanceof String);
        String s = (String) value;
        require(!s.trim().isEmpty() && s.length() <= 180);
        for (int i=0; i<s.length(); i++) require(!Character.isISOControl(s.charAt(i)));
        return s;
    }

    private static String id(JSONObject o, String key) throws Exception {
        String value = text(o, key);
        require(ID.matcher(value).matches());
        return value;
    }

    private static long number(JSONObject obj, String key) throws Exception {
        Object n = obj.get(key);
        require(n instanceof Long || n instanceof Integer);
        return ((Number) n).longValue();
    }

    // Android JSONObject(String) is lenient. Enforce JSON syntax, unique keys and a bounded nesting depth.
    private static Object value(JsonReader reader, int depth) throws Exception {
        require(depth <= 5);
        switch (reader.peek()) {
            case BEGIN_OBJECT:
                reader.beginObject();
                JSONObject o = new JSONObject();
                while (reader.hasNext()) {
                    String k = reader.nextName();
                    require(!o.has(k) && k.length() <= 180 && o.length() < 4608);
                    o.put(k, value(reader, depth+1));
                }
                reader.endObject();
                return o;
            case BEGIN_ARRAY:
                reader.beginArray();
                JSONArray a = new JSONArray();
                while (reader.hasNext()) {
                    require(a.length() < 512);
                    a.put(value(reader, depth+1));
                }
                reader.endArray();
                return a;
            case STRING: return reader.nextString();
            case NUMBER: return Long.parseLong(reader.nextString());
            case BOOLEAN: return reader.nextBoolean();
            default: throw new IOException("Invalid field");
        }
    }

    private static JSONObject root(byte[] data) throws Exception {
        require(data.length > 0 && data.length <= CollectionFiles.LIST_LIMIT);
        try (JsonReader reader = new JsonReader(new InputStreamReader(new ByteArrayInputStream(data),
                StandardCharsets.UTF_8.newDecoder()))) {
            reader.setLenient(false);
            JSONObject root = (JSONObject) value(reader, 0);
            require(reader.peek() == JsonToken.END_DOCUMENT);
            return root;
        }
    }

    private CollectionFiles.Media file(JSONObject files, JSONObject row, String key, boolean image) throws Exception {
        String name = text(row, key);
        require(name.endsWith(image ? ".jpg" : ".mp4"));
        JSONObject entry = files.getJSONObject(name);
        CollectionFiles.Media m = new CollectionFiles.Media(commit, name, text(entry, "sha256"), number(entry, "bytes"));
        referenced.add(name);
        return m;
    }

    private static void color(Collection.Pair p, JSONObject row) throws Exception {
        if (row.has("color")) {
            JSONObject color = row.getJSONObject("color");
            p.group = id(color, "group");
            String title = text(color, "title"), en = text(color, "title_en");
            String label = text(color, "label"), enLabel = text(color, "label_en");
            String hex = text(color, "hex");
            require(hex.matches("#[0-9a-fA-F]{6}"));
            p.title = L.russian() ? title : en;
            p.color = L.russian() ? label : enLabel;
            p.swatch = android.graphics.Color.parseColor(hex);
        } else if (p.work.equals("plume_red") || p.work.equals("plume_blue")) {
            // Collections 30 and 31 predate color metadata. Preserve both original works.
            boolean red = p.work.equals("plume_red");
            p.group = "plume";
            p.title = L.t("Дым");
            p.color = L.t(red ? "Красный" : "Синий");
            p.swatch = red ? 0xFFE14539 : 0xFF427AFF;
        }
    }

    CollectionManifest(byte[] data) throws Exception {
        JSONObject root = root(data);
        require(number(root, "schema") == 2);
        long v = number(root, "version");
        require(v >= BASE_VERSION && v <= Integer.MAX_VALUE);
        version = (int) v;
        commit = text(root, "media_commit");
        JSONObject files = root.getJSONObject("files");
        List<Collection.Pair> list = new ArrayList<>();
        Set<String> ids = new HashSet<>(), revisions = new HashSet<>(), works = new HashSet<>();
        for (String section : new String[]{"live", "items"}) {
            boolean live = section.equals("live");
            if (live && !root.has(section)) continue;
            JSONArray rows = root.getJSONArray(section);
            require(rows.length() + list.size() <= 512);
            for (int i=0; i<rows.length(); i++) {
                JSONObject o = rows.getJSONObject(i);
                Collection.Pair p = new Collection.Pair();
                p.id = id(o, "id");
                p.order = list.size();
                p.work = id(o, "work");
                p.revision = id(o, "revision");
                require(ids.add(p.id) && revisions.add(p.revision) && works.add(p.work));
                String ru = text(o, "name"), en = text(o, "name_en");
                names.put(ru, en);
                names.put(en, ru);
                english.add(en);
                p.name = L.t("Затмение").equals("Затмение") ? ru : en;
                if (live) {
                    require("live".equals(text(o, "kind")));
                    p.scene = id(o, "scene");
                    require(LiveScenes.source(p.scene) != null);
                } else {
                    require(!o.has("kind") || "video".equals(text(o, "kind")));
                    require(!o.has("scene"));
                }
                p.thumb = file(files, o, "thumb", true);
                p.cover = file(files, o, "cover", live);
                p.inner = file(files, o, "inner", live);
                require(!p.cover.name.equals(p.inner.name));
                p.coverBytes = p.cover.bytes;
                p.innerBytes = p.inner.bytes;
                require(number(o,"cover_bytes") == p.coverBytes && number(o,"inner_bytes") == p.innerBytes);
                if (!live) {
                    color(p, o);
                    p.phone = file(files, o, "phone", false);
                    p.phoneThumb = file(files, o, "phone_thumb", true);
                    p.phoneBytes = p.phone.bytes;
                    require(number(o,"phone_bytes") == p.phoneBytes);
                } else {
                    require(!o.has("phone") && !o.has("phone_thumb") && !o.has("phone_bytes") && !o.has("phone_preview"));
                }
                for (String key : new String[]{"preview", "cover_preview", "inner_preview", "phone_preview"})
                    if (o.has(key)) file(files, o, key, false);
                require(o.has("cover_preview") == o.has("inner_preview"));
                list.add(p);
            }
        }
        require(!list.isEmpty() && referenced.size() == files.length());
        referenced.clear();
        Collection.pin(list);
        Map<String,List<Collection.Pair>> groups = new HashMap<>();
        for (Collection.Pair p : list) if (!p.group.isEmpty())
            groups.computeIfAbsent(p.group, k -> new ArrayList<>()).add(p);
        for (List<Collection.Pair> group : groups.values()) {
            if (group.size() < 2) continue;
            Set<Integer> swatches = new HashSet<>();
            List<Collection.Pair> options = Collections.unmodifiableList(group);
            for (Collection.Pair p : group) {
                require(swatches.add(p.swatch));
                p.colors = options;
            }
        }
        pairs = Collections.unmodifiableList(list);
    }

    // The existing beta manifest has no hashes. Ship metadata only for its exact verified Git snapshot.
    static CollectionManifest baseline(Context c) throws Exception {
        try (InputStream in = c.getAssets().open("collection-v30.json")) {
            CollectionManifest result = new CollectionManifest(CollectionFiles.read(in, Long.MAX_VALUE));
            require(result.version == BASE_VERSION && CollectionFiles.V30.equals(result.commit));
            return result;
        }
    }

    static CollectionManifest local(Context c) throws Exception {
        return readCache(new File(c.getNoBackupFilesDir(), CACHE));
    }

    private static CollectionManifest readCache(File file) throws Exception {
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            byte[] expected = new byte[64];
            in.readFully(expected);
            byte[] data = CollectionFiles.read(in, Long.MAX_VALUE);
            require(CollectionFiles.sha(data).equals(new String(expected, StandardCharsets.US_ASCII)));
            CollectionManifest saved = new CollectionManifest(data);
            require(saved.version > BASE_VERSION);
            return saved;
        }
    }

    static void persist(Context c, byte[] data) throws Exception {
        File dir = c.getNoBackupFilesDir();
        File tmp = new File(dir, CACHE + ".tmp");
        try {
            ImportFiles.checkSpace(dir, data.length + 64L);
            String hash = CollectionFiles.sha(data);
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(hash.getBytes(StandardCharsets.US_ASCII));
                out.write(data);
                out.getFD().sync();
            }
            readCache(tmp);
            Files.move(tmp.toPath(), new File(dir, CACHE).toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } finally { tmp.delete(); }
    }
}
