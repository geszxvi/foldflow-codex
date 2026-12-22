package com.george.w27wall;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.List;

/**
 * «Коллекция Fold Flow 2» — наши собственные пары-анимации. Лежат на сервере обновлений,
 * каждая уже разрезана: начало — под внешний экран, продолжение — под внутренний.
 * Список кэшируется: без сети показывается последний полученный.
 */
final class Collection {

    static final String BASE = Updater.BASE + "collection/";
    private static final String PREF = "ff2_collection_json";

    static final class Pair {
        String id, name, thumb, cover, inner, teaser, phoneTeaser, coverPreview, innerPreview, work, revision;
        long coverBytes,innerBytes,phoneBytes;
        int order;
        String phone;                         // склейка «внешний + середина внутреннего» — для обычных телефонов
        String phoneThumb;                    // превью для обычного телефона: финальный кадр склейки, вертикально
        String scene = "";                    // не пусто — живая сцена: cover/inner — её кадры-картинки
    }

    static List<Pair> cache;
    static long cacheAt;

    /** Не из главного потока. */
    static List<Pair> load(Context c) {
        // список свежий при каждом открытии коллекции (он весит пару килобайт); память — только от двойного запроса подряд
        if (cache != null && System.currentTimeMillis() - cacheAt < 15_000L) return cache;
        String json = null;
        try {
            HttpURLConnection con = Catalog.open(BASE + "collection.json?t=" + System.currentTimeMillis());
            try (InputStream in = con.getInputStream()) { json = Net.readText(in); }
            finally { con.disconnect(); }
            Store.prefs(c).edit().putString(PREF, json).apply();
        } catch (Throwable e) {
            Store.log(c, L.t("коллекция: ") + e.getMessage());
            json = Store.prefs(c).getString(PREF, null);
        }
        List<Pair> out = parse(json);
        if (!out.isEmpty()) { cache = out; cacheAt = System.currentTimeMillis(); }
        return out;
    }

    /** Названия пар на двух языках: «Чёрная дыра» ↔ «Black Hole» — чтобы сохранённые обои показывались на языке приложения. */
    static final java.util.Map<String, String> NAMES = new java.util.concurrent.ConcurrentHashMap<>();
    static final java.util.Map<String, Boolean> EN = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile boolean namesTried;

    /** Название пары коллекции на текущем языке; null — такой пары в коллекции нет. */
    static String localName(Context c, String title) {
        if (NAMES.isEmpty() && c != null && !namesTried) { namesTried = true; try { cached(c); } catch (Throwable ignored) { } }
        String other = NAMES.get(title);
        if (other == null) return null;
        boolean wantEn = !L.t("Затмение").equals("Затмение");
        boolean isEn = EN.containsKey(title);
        return wantEn == isEn ? title : other;
    }

    static List<Pair> cached(Context c) {
        return cache != null ? cache : parse(Store.prefs(c).getString(PREF, null));
    }

    private static List<Pair> parse(String json) {
        List<Pair> out = new ArrayList<>();
        if (json == null) json = "{\"items\":[]}";
        try {
            JSONObject root = new JSONObject(json);
            // живые сцены лежат в отдельном списке "live" — старые версии приложения его не видят и не скачают картинки вместо видео
            JSONArray a = new JSONArray();
            JSONArray lv = root.optJSONArray("live");
            if (lv != null) for (int i = 0; i < lv.length(); i++) a.put(lv.get(i));
            JSONArray its = root.getJSONArray("items");
            for (int i = 0; i < its.length(); i++) a.put(its.get(i));
            boolean en = !L.t("Затмение").equals("Затмение");
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Pair p = new Pair();
                p.id = o.getString("id");
                p.order = i;
                p.work = o.optString("work",stable(p.id));
                p.revision = o.optString("revision",p.id);
                if (o.has("preview")) p.teaser=abs(o.getString("preview"));
                if(o.has("cover_preview"))p.coverPreview=abs(o.getString("cover_preview"));
                if(o.has("inner_preview"))p.innerPreview=abs(o.getString("inner_preview"));
                if (o.has("phone_preview")) p.phoneTeaser=abs(o.getString("phone_preview"));
                p.coverBytes=o.optLong("cover_bytes"); p.innerBytes=o.optLong("inner_bytes"); p.phoneBytes=o.optLong("phone_bytes");
                p.name = en ? o.optString("name_en", o.optString("name")) : o.optString("name");
                String ru = o.optString("name"), enName = o.optString("name_en", ru);
                if (!ru.isEmpty()) { NAMES.put(ru, enName); NAMES.put(enName, ru); EN.put(enName, Boolean.TRUE); }
                p.thumb = abs(o.getString("thumb"));
                p.cover = abs(o.getString("cover"));
                p.inner = abs(o.getString("inner"));
                p.phone = o.has("phone") ? abs(o.getString("phone")) : null;
                p.phoneThumb = o.has("phone_thumb") ? abs(o.getString("phone_thumb")) : null;
                if ("live".equals(o.optString("kind"))) {
                    p.scene = o.optString("scene", "");
                    if (LiveScenes.source(p.scene) == null) continue;   // сцена из новой версии — эта версия её не умеет
                }
                out.add(p);
            }
        } catch (Throwable ignored) { }
        pin(out);
        return out;
    }

    /** Лучшие пары — всегда первыми, в этом порядке (по началу id, чтобы новые версии тех же обоев тоже вставали вперёд). */
    private static final String[] TOP = {"morphogenesis_", "metal_", "flower_", "orbits_"};

    private static void pin(List<Pair> list) {
        List<Pair> top = new ArrayList<>();
        for (String pre : TOP)
            for (Pair p : list)
                if (p.id.startsWith(pre) && !top.contains(p)) { top.add(p); break; }
        list.removeAll(top);
        list.addAll(0, top);
    }

    static boolean portrait(Context c,Pair p) {
        return p.phone!=null && p.scene.isEmpty() && !Store.foldable(c);
    }
    static String stable(String id) {
        return id.replaceFirst("_p[0-9]+$","").replaceFirst("_(?:v|bl)?[0-9]+$","");
    }
    static String origin(Context c,Pair p) {
        return "col:"+p.revision+(portrait(c,p)?":phone2":"");
    }
    static boolean sameWork(Pair p,Lib.Item it) {
        if (!it.origin.startsWith("col:")) return false;
        String old=it.origin.substring(4).replaceFirst(":phone[0-9]*$","");
        return stable(old).equals(p.work) || old.equals(p.id);
    }
    static boolean otherVariant(Context c,Lib.Item it) {
        if (!"collection".equals(it.tag) || !it.origin.startsWith("col:") || !it.scene.isEmpty()) return false;
        if(it.origin.endsWith(":phone2"))return Store.foldable(c);
        if(Store.foldable(c))return false;
        for (Pair x:cached(c)) if (sameWork(x,it) && x.phone!=null)
            return it.origin.endsWith(":phone2")!=portrait(c,x);
        return false;
    }

    private static String abs(String u) { return u.startsWith("http") ? u : BASE + u; }

    /** Скачать пару и собрать обои (ещё не сохранённые — сохранятся, если применить или нажать «Сохранить»). Не из главного потока. */
    static Lib.Item download(Context c, Pair p, String previous, Updater.Progress prog) throws Exception {
        Lib.Item it = Lib.prepareNew(c, "Fold Flow 2 · " + p.name);
        it.tag = "collection";
        it.origin = origin(c, p);
        it.scene = p.scene;
        boolean live = !p.scene.isEmpty();
        String ext = live ? "jpg" : "mp4";
        boolean phone = portrait(c,p);
        it.ready=true;
        it.previous=previous;
        it.kept=false;
        java.io.File dir=new java.io.File(c.getCacheDir(),"transfers");
        dir.mkdirs();
        java.io.File a=new java.io.File(dir,it.id+"_a."+ext), b=new java.io.File(dir,it.id+"_b."+ext);
        long total=p.coverBytes+p.innerBytes;
        int split=phone?95:total>0&&p.coverBytes>0&&p.innerBytes>0?(int)(94*p.coverBytes/total):40;
        boolean complete=false;
        try {
            long estimate = phone ? p.phoneBytes : total;
            if (estimate > 0 && estimate < Long.MAX_VALUE / 3)
                ImportFiles.checkSpace(dir, 2 * estimate);
            Catalog.download(phone?p.phone:p.cover,a,prog==null?null:x->prog.on(x*split/100));
            if (!phone) Catalog.download(p.inner,b,prog==null?null:x->prog.on(split+x*(94-split)/100));
            try (InputStream in=new java.io.FileInputStream(a)) { it.cover=Lib.importStream(c,it,in,!live,ext); }
            if(prog!=null)prog.on(97);
            // Aliases share one physical file. A wide display may use the inner slot in phone mode.
            if(phone) it.inner=it.cover.copy();
            else try (InputStream in=new java.io.FileInputStream(b)) { it.inner=Lib.importStream(c,it,in,!live,ext); }
            it.base=phone?it.cover:it.inner;
            MediaImport.savePrepared(c, it);
            complete=true;
            if(prog!=null)prog.on(100);
            return it;
        } finally {
            a.delete(); b.delete();
            if(!complete) Lib.purge(c,it);
        }
    }

    private Collection() { }
}
