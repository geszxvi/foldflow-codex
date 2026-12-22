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

    // Список держим в памяти: раньше каждый экран заново читал и разбирал index.json по нескольку раз
    private static List<Item> cache;
    private static long cacheStamp = -1;

    static synchronized List<Item> all(Context c) {
        File idx = new File(root(c), "index.json");
        long stamp = idx.exists() ? idx.lastModified() ^ idx.length() : 0;
        if (cache == null || stamp != cacheStamp) { cache = readAll(c); cacheStamp = stamp; }
        List<Item> out = new ArrayList<>(cache.size());
        for (Item it : cache) out.add(it.copy());          // копии — чужие правки не портят кэш
        return out;
    }

    private static List<Item> readAll(Context c) {
        List<Item> items = new ArrayList<>();
        try { readIndex(c, items); } catch (Exception ignored) { }
        return items;
    }

    private static void readIndex(Context c, List<Item> out) throws Exception {
        File f = new File(root(c), "index.json");
        if (!f.exists()) return;
        byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
        JSONArray arr = new JSONArray(new String(b, "UTF-8"));
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Item it = new Item();
            it.id = o.getString("id");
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

    // Never replace an unreadable index with a single newly imported item.
    static synchronized boolean appendImport(Context c, Item item) {
        if (item.staging != null) return false;
        try {
            List<Item> items = new ArrayList<>();
            readIndex(c, items);
            for (Item old : items) if (old.id.equals(item.id)) return false;
            items.add(0, item);
            return saveAll(c, items);
        } catch (Exception unreadable) { return false; }
    }

    static synchronized boolean saveAll(Context c, List<Item> items) {
        File tmp = new File(root(c), "index.json.tmp");
        File idx = new File(root(c), "index.json");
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
            try (FileOutputStream os = new FileOutputStream(tmp)) {
                os.write(arr.toString().getBytes("UTF-8"));
            }
            if (!tmp.renameTo(idx)) { tmp.delete(); return false; }
        } catch (Exception failed) { tmp.delete(); return false; }
        // The rename committed the index. A cache or notification failure must not undo the media move.
        try {
            cache = new ArrayList<>();
            for (Item it : items) cache.add(it.copy());
            cacheStamp = idx.lastModified() ^ idx.length();
            Store.prefs(c).edit().putLong("library_rev", System.currentTimeMillis()).apply();
        } catch (RuntimeException ignored) { cache = null; }
        return true;
    }

    static Item get(Context c, String id) {
        if (id == null) return null;
        for (Item it : all(c)) if (it.id.equals(id)) return it;
        return MediaImport.lookup(id);
    }

    static synchronized boolean put(Context c, Item item) {
        List<Item> items = all(c);
        boolean found = false;
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).id.equals(item.id)) { items.set(i, item); found = true; }
        }
        if (!found) items.add(0, item);
        return saveAll(c, items);
    }

    static synchronized void delete(Context c, String id) {
        List<Item> items = all(c);
        Item gone = null;
        for (Item it : items) if (it.id.equals(id)) gone = it;
        if (gone == null) return;
        items.remove(gone);
        File d = dir(c, gone);
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) f.delete();
        d.delete();
        saveAll(c, items);
    }

    /**
     * Склеить повторы в «Моих обоях»: обои из одного источника (одинаковая метка «откуда») и пары
     * коллекции с одинаковым названием (в том числе разные версии одной пары). Остаются те, что стоят
     * на экране, иначе избранные, иначе самые новые; экраны и история переводятся на оставшиеся.
     * Возвращает, сколько повторов убрано. Не из главного потока.
     */
    static synchronized int dedupe(Context c) {
        List<Item> items = all(c);
        android.content.SharedPreferences p = Store.prefs(c);
        String[] keys = {Store.activeKey(Store.COVER), Store.activeKey(Store.INNER), Store.lockKey(Store.COVER), Store.lockKey(Store.INNER)};
        java.util.Set<String> used = new java.util.HashSet<>();
        for (String k : keys) { String v = p.getString(k, null); if (v != null) used.add(v); }
        java.util.Map<String, List<Item>> groups = new java.util.LinkedHashMap<>();
        for (Item it : items) {
            if (!it.kept) continue;
            String g = !it.origin.isEmpty() ? "o:" + it.origin : null;
            if (g == null) continue;
            groups.computeIfAbsent(g, x -> new ArrayList<>()).add(it);
        }
        int removed = 0;
        android.content.SharedPreferences.Editor e = null;
        for (List<Item> g : groups.values()) {
            if (g.size() < 2) continue;
            Item win = null;
            for (Item it : g) {
                if (win == null) { win = it; continue; }
                boolean u = used.contains(it.id), wu = used.contains(win.id);
                if (u != wu) { if (u) win = it; continue; }
                if (it.fav != win.fav) { if (it.fav) win = it; continue; }
                if (it.created > win.created) win = it;
            }
            boolean fav = false;
            for (Item it : g) fav |= it.fav;
            for (Item it : g) {
                if (it == win) continue;
                if (e == null) e = p.edit();
                for (String k : keys) if (it.id.equals(p.getString(k, null))) e.putString(k, win.id);
                delete(c, it.id);
                removed++;
            }
            if (fav && !win.fav) { Item w = get(c, win.id); if (w != null) { w.fav = true; put(c, w); } }
        }
        if (e != null) e.apply();
        if (removed > 0) Store.log(c, "убраны повторы в «Моих обоях»: " + removed);
        return removed;
    }

    /** Поставить новые обои на место старых: экраны, история и «избранное» переходят к новым, старые удаляются. */
    static synchronized void replace(Context c, Item old, Item fresh) {
        android.content.SharedPreferences p = Store.prefs(c);
        android.content.SharedPreferences.Editor e = p.edit();
        for (String k : new String[]{Store.activeKey(Store.COVER), Store.activeKey(Store.INNER), Store.lockKey(Store.COVER), Store.lockKey(Store.INNER)})
            if (old.id.equals(p.getString(k, null))) e.putString(k, fresh.id);
        String h = "," + p.getString("history", "") + ",";
        if (h.contains("," + old.id + ",")) e.putString("history", h.replace("," + old.id + ",", "," + fresh.id + ",").replaceAll("^,|,$", ""));
        e.apply();
        Item n = get(c, fresh.id);
        if (n != null) { n.fav |= old.fav; n.folder = old.folder; n.name = old.name; n.kept = true; n.previous=""; n.ready=false; put(c, n); }
        delete(c, old.id);
        Store.log(c, "обновлена версия: " + old.name);
    }

    /** Убрать из списка, но оставить файлы — чтобы можно было «Вернуть». */
    static synchronized void accept(Context c, Item it) {
        if (!it.ready && it.previous.isEmpty()) return;
        Item old=it.previous.isEmpty()?null:get(c,it.previous);
        it.kept=true; it.ready=false; it.previous="";
        put(c,it);
        if (old!=null && !old.id.equals(it.id)) replace(c,old,it);
    }

    static synchronized Item softDelete(Context c, String id) {
        List<Item> items = all(c);
        Item gone = null;
        for (Item it : items) if (it.id.equals(id)) gone = it;
        if (gone == null) return null;
        items.remove(gone);
        saveAll(c, items);
        return gone;
    }

    /** Вернуть удалённое (файлы на месте). */
    static synchronized void restore(Context c, Item it) {
        List<Item> items = all(c);
        for (Item x : items) if (x.id.equals(it.id)) return;
        items.add(it);
        items.sort((a, b) -> Long.compare(b.created, a.created));
        saveAll(c, items);
    }

    /** Окончательно стереть файлы удалённого. */
    static void purge(Context c, Item it) {
        if (get(c, it.id) != null) return;       // успели вернуть
        File d = dir(c, it);
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) f.delete();
        d.delete();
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
        it.id = UUID.randomUUID().toString().substring(0, 8);
        it.name = name;
        it.created = System.currentTimeMillis();
        return it;
    }

    /** Копирует файл в папку обоев и готовит кадры. Не из главного потока. */
    static Slot importStream(Context c, Item it, InputStream in, boolean video, String ext) throws Exception {
        File d = dir(c, it);
        d.mkdirs();
        Slot s = new Slot();
        s.type = video ? "video" : "image";
        s.src = "src_" + UUID.randomUUID().toString().substring(0, 6) + "." + ext;
        File dst = new File(d, s.src);
        try (OutputStream os = new FileOutputStream(dst)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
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
        Item out=newItem(src.shown(c)+" · "+(split>0?L.t("Моя пара"):L.t("Мой фрагмент")));
        out.kept=false;out.tag="studio";
        if (src.staging != null) {
            out.id = UUID.randomUUID().toString();
            out.staging = MediaImport.files(c).create(true);
        }
        File input=source(c,src,src.base);
        try{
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
        s.src = "auto_" + toScreen + "_" + UUID.randomUUID().toString().substring(0, 4) + ".jpg";
        try (OutputStream os = new FileOutputStream(new File(dir(c, it), s.src))) {
            out.compress(Bitmap.CompressFormat.JPEG, 94, os);
        }
        s.w = W;
        s.h = H;
        out.recycle();
        return s;
    }

    private Lib() { }
}
