package com.george.w27wall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * «Мои обои». Каждые обои — папка во внутренней памяти приложения.
 * У обоев есть половинки для внешнего и/или внутреннего экрана; у каждой половинки
 * свой файл (или общий) и своя обрезка. Обе половинки — это пара.
 */
final class Lib {

    /** Половинка обоев для одного экрана (или исходник, ещё не обрезанный). */
    static final class Slot {
        String src;                           // имя файла в папке обоев
        String type;                          // "video" | "image"
        int w, h;                             // размер исходника
        float[] crop;                         // l,t,r,b в долях; null — по центру

        boolean video() { return "video".equals(type); }

        Slot copy() {
            Slot s = new Slot();
            s.src = src; s.type = type; s.w = w; s.h = h;
            s.crop = crop == null ? null : crop.clone();
            return s;
        }
    }

    static final class Item {
        Item copy() {
            Item i = new Item();
            i.staging = staging;
            i.id = id; i.name = name; i.created = created;
            i.base = base == null ? null : base.copy();
            i.cover = cover == null ? null : cover.copy();
            i.inner = inner == null ? null : inner.copy();
            i.tag = tag; i.fav = fav; i.kept = kept; i.origin = origin; i.scene = scene; i.folder = folder; i.previous = previous; i.ready = ready;
            return i;
        }

        File staging;  // Private import only, never persisted.
        String id, name;
        String folder = "", previous = "";
        boolean ready;

        /** Имя для показа — на языке приложения: «ИИ · …» ↔ «AI · …», пары коллекции — по словарю коллекции. */
        String shown() { return shown(null); }
        String shown(Context c) {
            if (name == null) return "";
            String[][] pre = {{"ИИ · ", "AI · "}, {"Находка · ", "Find · "}, {"Сюрприз · ", "Surprise · "}};
            for (String[] p : pre)
                for (String x : p)
                    if (name.startsWith(x)) return L.t(p[0]) + name.substring(x.length());
            String ff = name.startsWith("Fold Flow · ") ? "Fold Flow · " : "Fold Flow 2 · ";
            if (name.startsWith(ff)) {
                String t = Collection.localName(c != null ? c : W27App.ctx(), name.substring(ff.length()));
                if (t != null) return "Fold Flow 2 · " + t;
            }
            return name;
        }
        long created;
        Slot base;                            // исходный файл, из которого делаются половинки
        Slot cover, inner;
        String tag = "";                      // откуда: wallhaven | pixabay | ai | surprise | catalog | gallery | builtin
        boolean fav;                          // избранное
        boolean kept = true;                  // сюрприз, который ещё не решили оставить, — false
        String origin = "";                   // откуда именно (пара коллекции, файл по содержимому, фото галереи) — чтобы не плодить копии
        String scene = "";                    // живая сцена (рисует видеокарта); слоты — её готовые кадры для превью

        boolean pair()             { return cover != null && inner != null; }
        Slot slot(String screen)   { return Store.COVER.equals(screen) ? cover : inner; }
        void setSlot(String screen, Slot s) { if (Store.COVER.equals(screen)) cover = s; else inner = s; }
        Slot any()                 { return inner != null ? inner : cover != null ? cover : base; }
    }

    /** Обои, уже взятые из того же источника (сохранённые), или null. */
    static Item byOrigin(Context c, String origin) {
        if (origin == null || origin.isEmpty()) return null;
        for (Item it : all(c)) if (origin.equals(it.origin) && it.kept) return it;
        return null;
    }

    /** Отпечаток файла по содержимому: размер + SHA-1 первых 2 МБ. Одинаковая картинка — одинаковый отпечаток. */
    static String fileKey(File f) {
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-1");
            byte[] buf = new byte[65536];
            long left = 2L << 20;
            int n;
            while (left > 0 && (n = in.read(buf, 0, (int) Math.min(buf.length, left))) > 0) { md.update(buf, 0, n); left -= n; }
            StringBuilder sb = new StringBuilder("h:").append(f.length()).append(':');
            for (byte x : md.digest()) sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (Throwable e) { return ""; }
    }

    static File root(Context c) {
        File f = new File(c.getFilesDir(), "library");
        f.mkdirs();
        return f;
    }

    static File dir(Context c, Item it)             { return it.staging != null ? it.staging : new File(root(c), it.id); }
    static File source(Context c, Item it, Slot s)  { return new File(dir(c, it), s.src); }

    /** Кадр для показа: у картинки — сама картинка, у видео — start / mid / end. */
    static File still(Context c, Item it, Slot s, String which) {
        return s.video() ? new File(dir(c, it), s.src + "_" + which + ".jpg") : source(c, it, s);
    }

    // ---------- чтение / запись ----------

    // Caller snapshots are isolated from the cache. An unreadable index is never an empty library.
    private static List<Item> cache;
    private static byte[] committedIndex;
    private static final java.util.Set<String> pending = new java.util.HashSet<>();

    private static List<Item> snapshot(Context c) throws Exception {
        if (cache == null) {
            LibraryIndex.recoverRestore(c);
            List<Item> parsed = new ArrayList<>();
            committedIndex = readIndex(c, parsed);
            cache = parsed;
        }
        List<Item> items = new ArrayList<>(cache.size());
        for (Item it : cache) items.add(it.copy());
        return items;
    }

    static synchronized List<Item> all(Context c) {
        try {
            List<Item> items = snapshot(c);
            if (!pending.isEmpty()) items.removeIf(i -> pending.contains(i.id));
            return items;
        } catch (Exception failed) { return new ArrayList<>(); }
    }

    private static byte[] readIndex(Context c, List<Item> out) throws Exception {
        byte[] bytes = LibraryIndex.read(c);
        if (bytes != null) parse(c, new JSONArray(new String(bytes, "UTF-8")), out);
        return bytes;
    }

    private static void parse(Context c, JSONArray arr, List<Item> out) throws Exception {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Item it = new Item();
            it.id = o.getString("id");
            if (!LibraryIndex.safeId(it.id) || !seen.add(it.id)) throw new java.io.IOException("Invalid library ID");
            for (String key : new String[]{"base", "cover", "inner"}) {
                if (!o.has(key)) continue;
                String src = o.getJSONObject(key).getString("src");
                if (!src.matches("[a-zA-Z0-9_][a-zA-Z0-9_.-]*")) throw new java.io.IOException("Invalid slot");
            }
            it.name = o.optString("name", L.t("Обои"));
            it.created = o.optLong("created");
            it.base = slotFrom(o.optJSONObject("base"));
            it.cover = slotFrom(o.optJSONObject("cover"));
            it.inner = slotFrom(o.optJSONObject("inner"));
            it.tag = o.optString("tag", "");
            it.fav = o.optBoolean("fav", false);
            it.kept = o.optBoolean("kept", true);
            it.origin = o.optString("origin", "");
            it.folder = o.optString("folder","");
            it.previous = o.optString("previous","");
            it.ready = o.optBoolean("ready",false);
            it.scene = o.optString("scene", "");
            // The old waves and the newer loop once shared an ID. Keep both
            // addressable without changing any saved file or active library ID.
            if (("col:resonance_1".equals(it.origin) || "col:resonance_1:phone2".equals(it.origin))
                    && it.inner != null && it.inner.src != null && source(c, it, it.inner).length() == 6611187L) {
                it.origin = it.origin.replace("resonance_1", "resonance_waves_v1");
                if (it.name.matches("Fold Flow( 2)? · (Резонанс|Resonance)"))
                    it.name += it.name.endsWith("Resonance") ? " · Waves" : " · Волны";
            }
            out.add(it);
        }
    }

    static synchronized boolean indexed(Context c, String id) throws Exception {
        List<Item> items = new ArrayList<>();
        readIndex(c, items);
        for (Item it : items) if (id.equals(it.id)) return true;
        return false;
    }

    static synchronized boolean appendImport(Context c, Item item) {
        try {
            List<Item> items = snapshot(c);
            if (!validMedia(c, item) || find(items, item.id) != null) return false;
            items.add(0, item);
            return saveAll(c, items);
        } catch (Exception failed) { return false; }
    }

    static synchronized boolean mergeBackup(Context c, JSONArray added) throws Exception {
        List<Item> items = snapshot(c);
        List<Item> restored = new ArrayList<>();
        parse(c, added, restored);
        for (Item it : restored) {
            if (!validMedia(c, it) || find(items, it.id) != null) return false;
            items.add(it);
        }
        return saveAll(c, items, false);
    }

    static synchronized void rollbackRestore(Context c) throws Exception {
        cache = null;
        committedIndex = null;
        snapshot(c); // recovers the old index before letting a reader access it
    }

    private static boolean saveAll(Context c, List<Item> items) {
        return saveAll(c, items, true);
    }

    private static boolean saveAll(Context c, List<Item> items, boolean notify) {
        try {
            JSONArray arr = new JSONArray();
            for (Item it : items) {
                JSONObject o = new JSONObject();
                if (it.staging != null) return false;
                o.put("id", it.id);
                o.put("name", it.name);
                o.put("created", it.created);
                if (it.base != null) o.put("base", slotTo(it.base));
                if (it.cover != null) o.put("cover", slotTo(it.cover));
                if (it.inner != null) o.put("inner", slotTo(it.inner));
                if (!it.tag.isEmpty()) o.put("tag", it.tag);
                if (it.fav) o.put("fav", true);
                if (!it.kept) o.put("kept", false);
                if (!it.origin.isEmpty()) o.put("origin", it.origin);
                if (!it.scene.isEmpty()) o.put("scene", it.scene);
                if (!it.folder.isEmpty()) o.put("folder",it.folder);
                if (!it.previous.isEmpty()) o.put("previous",it.previous);
                if (it.ready) o.put("ready",true);
                arr.put(o);
            }
            List<Item> verified = new ArrayList<>();
            parse(c, arr, verified);
            byte[] next = arr.toString().getBytes("UTF-8");
            LibraryIndex.write(c, committedIndex, next);
            committedIndex = next;
            cache = verified;
        } catch (Exception failed) { return false; }
        if (notify) notifyChanged(c);
        return true;
    }

    static Item get(Context c, String id) {
        if (id == null) return null;
        for (Item it : all(c)) if (it.id.equals(id)) return it;
        return MediaImport.lookup(id);
    }

    private static void notifyChanged(Context c) {
        try {
            Store.prefs(c).edit().putLong("library_rev", System.currentTimeMillis()).apply();
        } catch (RuntimeException ignored) { } // The index has already committed.
    }

    static void saveError(Context c) {
        String msg = root(c).getUsableSpace() < 1024 * 1024
                ? L.t("Недостаточно свободного места") : L.t("Не удалось сохранить обои. Проверьте свободное место.");
        android.widget.Toast.makeText(c, msg, android.widget.Toast.LENGTH_LONG).show();
    }

    private static Item find(List<Item> items, String id) {
        for (Item it : items) if (it.id.equals(id)) return it;
        return null;
    }

    static synchronized boolean available(Context c, String id) {
        Item it = get(c, id);
        return it != null && !it.ready && validMedia(c, it);
    }

    private static boolean validMedia(Context c, Item it) {
        if (it == null || it.staging != null || !LibraryIndex.safeId(it.id) || it.any() == null) return false;
        for (Slot slot : new Slot[]{it.base, it.cover, it.inner}) {
            if (slot == null) continue;
            if (slot.src == null || !slot.src.matches("[a-zA-Z0-9_][a-zA-Z0-9_.-]*")) return false;
            File f = source(c, it, slot);
            if (!f.isFile() || f.length() <= 0) return false;
        }
        return true;
    }

    static synchronized boolean setOrigin(Context c, String id, String key) {
        Item current = get(c, id);
        if (current == null || !current.origin.isEmpty()) return true;
        current.origin = key;
        return put(c, current);
    }

    // Updates never resurrect an entry removed while an editor or worker was open.
    static synchronized boolean put(Context c, Item item) {
        if (!validMedia(c, item) || pending.contains(item.id)) return false;
        try {
            List<Item> items = snapshot(c);
            Item old = find(items, item.id);
            if (old == null || old.ready != item.ready || !old.previous.equals(item.previous)) return false;
            items.set(items.indexOf(old), item);
            return saveAll(c, items);
        } catch (Exception failed) { return false; }
    }

    static synchronized boolean editSelection(Context c, java.util.Set<String> ids, String folder) {
        try {
            List<Item> items = snapshot(c);
            boolean favorite = false;
            for (Item it : items) if (ids.contains(it.id) && !it.fav) favorite = true;
            for (Item it : items) if (ids.contains(it.id) && !pending.contains(it.id)) {
                if (folder != null) it.folder = folder;
                else it.fav = favorite;
                if (folder != null || favorite) it.kept = true;
            }
            return saveAll(c, items);
        } catch (Exception failed) { return false; }
    }

    private static final String[] SCREEN_KEYS = {Store.activeKey(Store.COVER), Store.activeKey(Store.INNER),
            Store.lockKey(Store.COVER), Store.lockKey(Store.INNER)};

    static boolean active(Context c, String id) {
        android.content.SharedPreferences prefs = Store.prefs(c);
        for (String key : SCREEN_KEYS) if (id.equals(prefs.getString(key, null))) return true;
        return false;
    }

    // Never infer that a directory is disposable from its age or name alone.
    static boolean disposablePreview(Item it) {
        return it.ready && !it.kept && !it.fav && "collection".equals(it.tag)
                && it.folder.isEmpty() && it.staging == null;
    }

    private static final java.util.Map<String, Integer> readers = new java.util.HashMap<>();
    private static final java.util.Map<String, Object> opening = new java.util.HashMap<>();

    static synchronized void holdPreview(String id) {
        readers.put(id, readers.getOrDefault(id, 0) + 1);
    }

    static synchronized void releasePreview(String id) {
        int count = readers.getOrDefault(id, 0);
        if (count <= 1) readers.remove(id);
        else readers.put(id, count - 1);
    }

    // Bridge startActivity -> onCreate. A failed launch must not pin a preview forever.
    static synchronized boolean openingPreview(Context c, String id) {
        if (get(c, id) == null) return false;
        Object ticket = new Object();
        opening.put(id, ticket);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            synchronized (Lib.class) { opening.remove(id, ticket); }
        }, 15000);
        return true;
    }

    static synchronized Item openForReview(Context c, String id) {
        Item it = get(c, id);
        opening.remove(id);
        if (it != null && disposablePreview(it)) holdPreview(id);
        return it;
    }

    static synchronized List<Item> storageSnapshot(Context c) throws Exception {
        List<Item> items = snapshot(c);
        items.removeIf(it -> pending.contains(it.id));
        return items;
    }

    static synchronized boolean reclaimable(Context c, List<Item> items, Item it) {
        return disposablePreview(it) && !active(c, it.id) && !pending.contains(it.id)
                && !opening.containsKey(it.id) && !readers.containsKey(it.id) && !replacing(items, it.id);
    }

    // Re-read the current index under the same lock as acceptance, undo and assignment.
    static synchronized boolean trimPreviews(Context c, java.util.Map<String, Long> selected) throws Exception {
        List<Item> items = snapshot(c), gone = new ArrayList<>();
        for (Item it : items) {
            Long stamp = selected.get(it.id);
            if (stamp == null || !reclaimable(c, items, it)) continue;
            File folder = dir(c, it);
            if (java.nio.file.Files.isSymbolicLink(folder.toPath()) || folder.lastModified() != stamp) continue;
            gone.add(it);
        }
        if (!retire(c, items, gone)) throw new java.io.IOException("Preview index");
        return !gone.isEmpty();
    }

    private static boolean replacing(List<Item> items, String id) {
        for (Item it : items)
            if (!it.ready && !it.previous.isEmpty() && (it.id.equals(id) || it.previous.equals(id))) return true;
        return false;
    }

    // Hide for five seconds only in memory. A crash during Undo leaves the original index intact.
    static synchronized List<Item> hideForUndo(Context c, List<String> ids) {
        List<Item> hidden = new ArrayList<>();
        List<Item> items = all(c);
        for (Item it : items) {
            if (ids.contains(it.id) && !active(c, it.id) && !replacing(items, it.id)) {
                pending.add(it.id);
                hidden.add(it);
            }
        }
        if (!hidden.isEmpty()) notifyChanged(c);
        return hidden;
    }

    static synchronized void undo(Context c, List<Item> hidden) {
        for (Item it : hidden) pending.remove(it.id);
        notifyChanged(c);
    }

    static synchronized boolean finishDelete(Context c, List<Item> hidden) {
        try {
            List<Item> items = snapshot(c);
            List<Item> gone = new ArrayList<>();
            for (Item it : hidden) {
                Item current = find(items, it.id);
                if (current == null || !pending.contains(it.id) || active(c, it.id) || replacing(items, it.id))
                    return false;
                gone.add(current);
            }
            return retire(c, items, gone);
        } catch (Exception failed) { return false; }
        finally { undo(c, hidden); }
    }

    // Background cleanup is limited to disposable entries. Never clear a screen assignment to delete a file.
    static synchronized void delete(Context c, String id) {
        try {
            List<Item> items = snapshot(c);
            Item it = find(items, id);
            if (it == null || pending.contains(id) || replacing(items, id) || active(c, id)) return;
            if (it.kept && !"builtin".equals(it.tag)) return;
            retire(c, items, java.util.Collections.singletonList(it));
        } catch (Exception ignored) { }
    }

    private static boolean retire(Context c, List<Item> items, List<Item> gone) {
        if (gone.isEmpty()) return true;
        // A previous wallpaper switch may still be queued by SharedPreferences.apply().
        // Flush it before removing the former active media, even after a process restart.
        if (!Store.prefs(c).edit().putLong("library_rev", System.nanoTime()).commit()) return false;
        return retireAfterFlush(c, items, gone);
    }

    private static boolean retireAfterFlush(Context c, List<Item> items, List<Item> gone) {
        for (Item it : gone) {
            if (active(c, it.id) || !LibraryIndex.mark(c, it.id)) return false;
            items.remove(it);
        }
        if (!saveAll(c, items)) return false;
        // One disk check per batch. Recheck the live assignments before each physical removal.
        try {
            if (java.util.Arrays.equals(committedIndex, LibraryIndex.read(c)))
                for (Item it : gone) purgeUnreferenced(c, it.id);
        } catch (Exception deferred) { /* recovery will retry the marked directories */ }
        return true;
    }

    static synchronized void purgeRemoved(Context c, String id) {
        if (!LibraryIndex.safeId(id) || active(c, id) || MediaImport.lookup(id) != null) return;
        try {
            if (cache == null) snapshot(c);
            if (find(cache, id) != null || !java.util.Arrays.equals(committedIndex, LibraryIndex.read(c))) return;
        } catch (Exception unreadable) { return; }
        purgeUnreferenced(c, id);
    }

    private static void purgeUnreferenced(Context c, String id) {
        if (cache == null || find(cache, id) != null || active(c, id) || MediaImport.lookup(id) != null) return;
        File dir = new File(root(c), id);
        if (java.nio.file.Files.isSymbolicLink(dir.toPath())) return;
        ImportFiles.discard(dir);
        if (!dir.exists()) LibraryIndex.forget(c, id);
    }

    static synchronized void purge(Context c, Item it) {
        if (it.staging != null) {
            if (MediaImport.lookup(it.id) == null) ImportFiles.discard(it.staging);
        } else purgeRemoved(c, it.id);
    }

    /** Keep every active copy. Remove inactive duplicates in a single index transaction. */
    static synchronized int dedupe(Context c) {
        try {
            List<Item> items = snapshot(c);
            java.util.Set<String> origins = new java.util.HashSet<>(), duplicate = new java.util.HashSet<>();
            for (Item it : items) if (it.kept && !it.ready && !it.origin.isEmpty() && !origins.add(it.origin))
                duplicate.add(it.origin);
            if (duplicate.isEmpty()) return 0;
            java.util.Map<String, Item> winners = new java.util.HashMap<>();
            List<Item> gone = new ArrayList<>();
            for (Item it : items) {
                if (!it.kept || it.ready || !duplicate.contains(it.origin) || pending.contains(it.id)
                        || replacing(items, it.id) || !validMedia(c, it)) continue;
                Item win = winners.get(it.origin);
                if (win == null) { winners.put(it.origin, it); continue; }
                boolean used = active(c, it.id), otherUsed = active(c, win.id);
                if (used && otherUsed) continue;
                boolean prefer = used != otherUsed ? used : it.fav != win.fav ? it.fav : it.created > win.created;
                Item keep = prefer ? it : win;
                keep.fav |= it.fav || win.fav;
                winners.put(it.origin, keep);
                gone.add(prefer ? win : it);
            }
            return retire(c, items, gone) ? gone.size() : 0;
        } catch (Exception failed) { return 0; }
    }

    // A confirmed new version retains its predecessor ID until the screen preferences are durable.
    // Preview-only downloads have ready=true and must never be accepted by startup recovery.
    static synchronized boolean accept(Context c, Item edited) {
        try {
            List<Item> items = snapshot(c);
            Item stored = find(items, edited.id);
            if (stored == null || !validMedia(c, edited) || pending.contains(edited.id)) return false;
            if (!stored.ready) {
                if (!stored.previous.isEmpty()) return finishReplacement(c, stored.id);
                return false;
            }
            Item fresh = edited.copy();
            fresh.ready = false;
            fresh.kept = true;
            fresh.previous = stored.previous;
            Item old = find(items, fresh.previous);
            if (old == null || old.id.equals(fresh.id)) fresh.previous = "";
            else {
                if (pending.contains(old.id) || replacing(items, old.id) || !old.kept || old.ready
                        || !"collection".equals(fresh.tag) || !"collection".equals(old.tag)) return false;
                fresh.fav |= old.fav;
                fresh.folder = old.folder;
                fresh.name = old.name;
            }
            items.set(items.indexOf(stored), fresh);
            if (!saveAll(c, items)) return false;
            return fresh.previous.isEmpty() || finishReplacement(c, fresh.id);
        } catch (Exception failed) { return false; }
    }

    private static boolean finishReplacement(Context c, String id) throws Exception {
        List<Item> items = snapshot(c);
        Item fresh = find(items, id);
        if (fresh == null || fresh.ready || !fresh.kept || !validMedia(c, fresh)) return false;
        Item old = find(items, fresh.previous);
        if (old == null || old == fresh || pending.contains(old.id)
                || !"collection".equals(fresh.tag) || !"collection".equals(old.tag)) return false;
        android.content.SharedPreferences prefs = Store.prefs(c);
        android.content.SharedPreferences.Editor edit = prefs.edit();
        for (String key : SCREEN_KEYS) if (old.id.equals(prefs.getString(key, null))) edit.putString(key, id);
        List<String> history = Store.history(c);
        if (java.util.Collections.replaceAll(history, old.id, id))
            edit.putString("history", String.join(",", new java.util.LinkedHashSet<>(history)));
        if (!edit.putLong("library_rev", System.nanoTime()).commit()) return false;
        fresh.previous = "";
        return retireAfterFlush(c, items, java.util.Collections.singletonList(old));
    }

    static synchronized void recover(Context c) {
        try {
            List<Item> items = snapshot(c);
            LibraryIndex.recover(c);
            for (Item it : items) if (!it.ready && it.kept && !it.previous.isEmpty())
                finishReplacement(c, it.id);
        } catch (Exception failed) {
            android.util.Log.w("FoldFlow", "Library recovery deferred");
        }
    }

    private static Slot slotFrom(JSONObject o) {
        if (o == null) return null;
        Slot s = new Slot();
        s.src = o.optString("src");
        s.type = o.optString("type", "video");
        s.w = o.optInt("w");
        s.h = o.optInt("h");
        JSONArray a = o.optJSONArray("crop");
        if (a != null && a.length() == 4) {
            s.crop = new float[]{(float) a.optDouble(0), (float) a.optDouble(1),
                    (float) a.optDouble(2), (float) a.optDouble(3)};
        }
        return s;
    }

    private static JSONObject slotTo(Slot s) throws Exception {
        JSONObject o = new JSONObject();
        o.put("src", s.src);
        o.put("type", s.type);
        o.put("w", s.w);
        o.put("h", s.h);
        if (s.crop != null) {
            JSONArray a = new JSONArray();
            for (float v : s.crop) a.put((double) v);
            o.put("crop", a);
        }
        return o;
    }

    // Editing state travels between Android screens without changing active slots.
    static void draft(android.os.Bundle b,Item item) {
        try {
            for(String role:new String[]{Store.COVER,Store.INNER})
                if(item.slot(role)!=null)b.putString("draft_"+role,slotTo(item.slot(role)).toString());
        } catch(Exception ignored){}
    }
    static void restoreDraft(android.os.Bundle b,Item item){
        if(b==null||item==null)return;
        for(String role:new String[]{Store.COVER,Store.INNER})try{
            String json=b.getString("draft_"+role);
            if(json!=null)item.setSlot(role,slotFrom(new JSONObject(json)));
        }catch(Exception ignored){}
    }
    static android.content.Intent preview(Context c,Item it){
        android.content.Intent x=new android.content.Intent(c,PreviewActivity.class);
        android.os.Bundle b=new android.os.Bundle();
        draft(b,it);
        return x.putExtras(b).putExtra("item",it.id);
    }

    // ---------- импорт ----------

    static Item newItem(String name) {
        Item it = new Item();
        it.id = UUID.randomUUID().toString();
        it.name = name;
        it.created = System.currentTimeMillis();
        return it;
    }

    static Item prepareNew(Context c, String name) throws java.io.IOException {
        Item it = newItem(name);
        it.staging = MediaImport.files(c).create(true);
        return it;
    }

    /** Копирует файл в папку обоев и готовит кадры. Не из главного потока. */
    static Slot importStream(Context c, Item it, InputStream in, boolean video, String ext) throws Exception {
        File d = dir(c, it);
        d.mkdirs();
        Slot s = new Slot();
        s.type = video ? "video" : "image";
        s.src = "src_" + UUID.randomUUID().toString() + "." + ext;
        File dst = new File(d, s.src);
        try (OutputStream os = new FileOutputStream(dst)) {
            byte[] buf = new byte[1 << 16];
            int n;
            long remaining = 0;
            while ((n = in.read(buf)) > 0) {
                if (remaining < n) {
                    ImportFiles.checkSpace(d, ImportFiles.MIB);
                    remaining = ImportFiles.MIB;
                }
                os.write(buf, 0, n);
                remaining -= n;
            }
        }
        return prepareSlot(c, it, s, dst);
    }

    static Slot prepareSlot(Context c, Item it, Slot s, File dst) throws Exception {
        File d = dst.getParentFile();
        if (s.video()) {
            // Тяжёлое видео пережимаем под экран с частыми ключевыми кадрами — старт анимации мгновенный
            try (MediaMetadataRetriever probe = new MediaMetadataRetriever()) {
                probe.setDataSource(dst.getAbsolutePath());
                int pw = Integer.parseInt(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                int ph = Integer.parseInt(probe.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                if (Transcode.needed(dst, pw, ph)) {
                    File light = new File(d, s.src + ".light.mp4");
                    try {
                        if (Transcode.run(dst, light) && light.length() > 0 && light.renameTo(dst)) {
                            Store.log(c, L.t("видео облегчено: ") + (dst.length() / 1024 / 1024) + L.t(" МБ"));
                        }
                    } finally { light.delete(); }
                }
            } catch (Throwable ignored) { }
            MediaMetadataRetriever r = new MediaMetadataRetriever();
            try {
                r.setDataSource(dst.getAbsolutePath());
                long durUs = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)) * 1000;
                s.w = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                s.h = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                saveFrame(r.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST), still(c, it, s, "start"));
                saveFrame(r.getFrameAtTime(durUs / 2, MediaMetadataRetriever.OPTION_CLOSEST), still(c, it, s, "mid"));
                saveFrame(r.getFrameAtTime(Math.max(0, durUs - 60_000), MediaMetadataRetriever.OPTION_CLOSEST), still(c, it, s, "end"));
            } finally {
                r.release();
            }
        } else {
            // Любую картинку (HEIC, PNG, WebP, повёрнутое фото) приводим к обычному JPEG:
            // так её одинаково надёжно читают и обрезка, и обои.
            Bitmap bmp = decodeAny(dst, 3200);          // больше экрану не нужно, а память бережём
            dst.delete();
            if (bmp == null) throw new IllegalStateException("not an image");
            s.src = s.src.substring(0, s.src.lastIndexOf('.')) + ".jpg";
            File jpg = new File(d, s.src);
            try (OutputStream os = new FileOutputStream(jpg)) {
                if (!bmp.compress(Bitmap.CompressFormat.JPEG, 95, os)) throw new java.io.IOException();
                s.w = bmp.getWidth();
                s.h = bmp.getHeight();
            } finally { bmp.recycle(); }
        }
        if (s.video() && (still(c, it, s, "start").length() == 0 || still(c, it, s, "mid").length() == 0))
            throw new java.io.IOException("Missing video preview");
        return s;
    }

    // Write directly to the new item. Avoid running a second lossy import pass.
    static Slot clip(Context c,Item dest,File input,long start,long end) throws Exception {
        dir(c,dest).mkdirs();
        Slot s=new Slot();
        s.src="clip_"+UUID.randomUUID()+".mp4";s.type="video";
        File file=source(c,dest,s);
        Transcode.segment(input,file,start,end);
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{
            r.setDataSource(file.getAbsolutePath());
            long us=Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION))*1000;
            Bitmap first=r.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST);
            if(first==null||us<=0)throw new java.io.IOException();
            s.w=first.getWidth();s.h=first.getHeight();
            saveFrame(first,still(c,dest,s,"start"));
            saveFrame(r.getFrameAtTime(us/2,MediaMetadataRetriever.OPTION_CLOSEST),still(c,dest,s,"mid"));
            saveFrame(r.getFrameAtTime(us-1,MediaMetadataRetriever.OPTION_CLOSEST),still(c,dest,s,"end"));
            return s;
        }finally{r.release();}
    }

    static Item cutCopy(Context c,Item src,long start,long split,long end)throws Exception{
        Item out=prepareNew(c, src.shown(c)+" · "+(split>0?L.t("Моя пара"):L.t("Мой фрагмент")));
        out.kept=false;out.tag="studio";
        File input=source(c,src,src.base);
        try{
            ImportFiles.checkSpace(out.staging, input.length());
            out.cover=clip(c,out,input,start,split>0?split:end);
            out.inner=split>0?clip(c,out,input,split,end):out.cover.copy();
            out.base=out.cover.copy();
            return out;
        }catch(Exception ex){purge(c,out);throw ex;}
    }

    private static void saveFrame(Bitmap b, File f) throws Exception {
        if (b == null) return;
        try (OutputStream os = new FileOutputStream(f)) {
            if (!b.compress(Bitmap.CompressFormat.JPEG, 92, os)) throw new java.io.IOException();
        } finally { b.recycle(); }
    }

    /** Декодирует файл не крупнее maxSide по длинной стороне. */
    static Bitmap decode(File f, int maxSide) {
        if (f == null || !f.exists()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            if (o.outWidth > 0) {
                int sample = 1;
                while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= maxSide) sample *= 2;
                BitmapFactory.Options d = new BitmapFactory.Options();
                d.inSampleSize = sample;
                Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), d);
                if (b != null) return b;
            }
        } catch (Throwable ignored) { }
        return decodeAny(f, maxSide);
    }

    /** Системный декодер: понимает HEIC/AVIF и поворот по EXIF. */
    static Bitmap decodeAny(File f, int maxSide) {
        try {
            return android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(f), (dec, info, src) -> {
                dec.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                int m = Math.max(w, h);
                if (m > maxSide) {
                    float k = (float) maxSide / m;
                    dec.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
                }
            });
        } catch (Throwable e) {
            return null;
        }
    }

    /** Итоговая область исходника (в долях) под экран с пропорцией aspect. */
    static float[] effectiveCrop(Slot s, float aspect) {
        float[] c = s.crop != null ? s.crop.clone() : new float[]{0, 0, 1, 1};
        float w = Math.max(1, s.w), h = Math.max(1, s.h);
        float cw = (c[2] - c[0]) * w, ch = (c[3] - c[1]) * h;
        if (cw / ch > aspect) {
            float nw = ch * aspect, dx = (cw - nw) / 2 / w;
            c[0] += dx; c[2] -= dx;
        } else {
            float nh = cw / aspect, dy = (ch - nh) / 2 / h;
            c[1] += dy; c[3] -= dy;
        }
        return c;
    }

    /** Превью половинки, уже обрезанное (для списков). */
    static Bitmap preview(Context c, Item it, Slot s, String screen, int maxSide) {
        Bitmap full = decode(still(c, it, s, "mid"), maxSide);
        if (full == null) return null;
        float[] k = effectiveCrop(s, Store.aspect(c, screen));
        int l = Math.round(k[0] * full.getWidth()), t = Math.round(k[1] * full.getHeight());
        int r = Math.round(k[2] * full.getWidth()), b = Math.round(k[3] * full.getHeight());
        l = Math.max(0, l); t = Math.max(0, t);
        r = Math.min(full.getWidth(), Math.max(l + 1, r)); b = Math.min(full.getHeight(), Math.max(t + 1, b));
        Bitmap out = Bitmap.createBitmap(full, l, t, r - l, b - t);
        if (out != full) full.recycle();
        return out;
    }

    /**
     * Пара из одной картинки: делает версию для другого экрана. Картинка целиком вписывается
     * в новый формат, а пустые поля заполняются её же размытым продолжением.
     */
    static Slot companion(Context c, Item it, Slot base, String toScreen) throws Exception {
        Bitmap src = decode(source(c, it, base), 2000);         // меньше памяти: 3000 px роняли приложение
        if (src == null) throw new IllegalStateException("decode");
        float aspect = Store.aspect(c, toScreen);
        int H = 2200, W = Math.round(H * aspect);
        Bitmap out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv = new android.graphics.Canvas(out);
        android.graphics.Paint pf = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);

        // фон: картинка «по центру с обрезкой», сильно размытая и чуть затемнённая
        float sc = Math.max((float) W / src.getWidth(), (float) H / src.getHeight());
        int cw = Math.round(W / sc), ch = Math.round(H / sc);
        android.graphics.Rect crop = new android.graphics.Rect((src.getWidth() - cw) / 2, (src.getHeight() - ch) / 2,
                (src.getWidth() + cw) / 2, (src.getHeight() + ch) / 2);
        Bitmap small = Bitmap.createBitmap(Math.max(8, W / 28), Math.max(8, H / 28), Bitmap.Config.ARGB_8888);
        new android.graphics.Canvas(small).drawBitmap(src, crop, new android.graphics.Rect(0, 0, small.getWidth(), small.getHeight()), pf);
        Bitmap mid = Bitmap.createScaledBitmap(small, Math.max(8, W / 9), Math.max(8, H / 9), true);
        cv.drawBitmap(mid, null, new android.graphics.Rect(0, 0, W, H), pf);
        cv.drawColor(0x40000000);
        small.recycle();
        mid.recycle();

        // сверху — вся картинка целиком, с мягко растворяющимися краями
        float fs = Math.min((float) W / src.getWidth(), (float) H / src.getHeight());
        int fw = Math.round(src.getWidth() * fs), fh = Math.round(src.getHeight() * fs);
        int fx = (W - fw) / 2, fy = (H - fh) / 2;
        Bitmap fg = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas fc = new android.graphics.Canvas(fg);
        fc.drawBitmap(src, null, new android.graphics.Rect(0, 0, fw, fh), pf);
        android.graphics.Paint mask = new android.graphics.Paint();
        mask.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
        boolean vertical = fh < H;            // поля сверху и снизу
        int feather = Math.round((vertical ? fh : fw) * 0.12f);
        if (vertical) {
            mask.setShader(new android.graphics.LinearGradient(0, 0, 0, fh,
                    new int[]{0x00000000, 0xFF000000, 0xFF000000, 0x00000000},
                    new float[]{0f, feather / (float) fh, 1f - feather / (float) fh, 1f}, android.graphics.Shader.TileMode.CLAMP));
        } else {
            mask.setShader(new android.graphics.LinearGradient(0, 0, fw, 0,
                    new int[]{0x00000000, 0xFF000000, 0xFF000000, 0x00000000},
                    new float[]{0f, feather / (float) fw, 1f - feather / (float) fw, 1f}, android.graphics.Shader.TileMode.CLAMP));
        }
        fc.drawRect(0, 0, fw, fh, mask);
        cv.drawBitmap(fg, fx, fy, null);
        fg.recycle();
        src.recycle();

        Slot s = new Slot();
        s.type = "image";
        s.src = "auto_" + toScreen + "_" + UUID.randomUUID().toString() + ".jpg";
        try (OutputStream os = new FileOutputStream(new File(dir(c, it), s.src))) {
            if (!out.compress(Bitmap.CompressFormat.JPEG, 94, os)) throw new java.io.IOException();
        }
        s.w = W;
        s.h = H;
        out.recycle();
        return s;
    }

    private Lib() { }
}
