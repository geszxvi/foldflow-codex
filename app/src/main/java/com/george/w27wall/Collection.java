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
        String id, name, thumb, cover, inner;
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
        addBetaPairs(out, !L.t("Затмение").equals("Затмение"));
        pin(out);
        return out;
    }

    // Only the beta package contains these generated videos. Production collection stays remote and unchanged.
    private static void addBetaPairs(List<Pair> out, boolean en) {
        String[][] defs = {
            {"beta_liquid_chrome_2", "Жидкий иридиевый хром", "Liquid Chrome Blobs"},
            {"beta_silk_flow_2", "Иридесцентный шёлк", "Iridescent Silk Flow"},
            {"beta_ribbon_bloom_2", "Хромовые ленты", "Chrome Ribbon Bloom"}
        };
        for (String[] d : defs) {
            boolean exists = false;
            for (Pair old : out) if (d[0].equals(old.id)) { exists = true; break; }
            if (exists) continue;
            Pair p = new Pair();
            p.id = d[0]; p.name = en ? d[2] : d[1];
            NAMES.put(d[1], d[2]); NAMES.put(d[2], d[1]); EN.put(d[2], Boolean.TRUE);
            String base = "asset://foldflow_beta/" + p.id;
            p.thumb = base + "_thumb.jpg";
            p.cover = base + "_cover.mp4";
            p.inner = base + "_inner.mp4";
            p.phone = base + "_phone.mp4";
            p.phoneThumb = base + "_phone.jpg";
            out.add(p);
        }
    }

    /** Лучшие пары — всегда первыми, в этом порядке (по началу id, чтобы новые версии тех же обоев тоже вставали вперёд). */
    private static final String[] TOP = {"metal_", "flower_", "orbits_"};

    private static void pin(List<Pair> list) {
        List<Pair> top = new ArrayList<>();
        for (String pre : TOP)
            for (Pair p : list)
                if (p.id.startsWith(pre) && !top.contains(p)) { top.add(p); break; }
        list.removeAll(top);
        list.addAll(0, top);
    }

    /** Метка «откуда»: у склейки для обычного телефона — своя, чтобы не путать с парой для Fold. */
    static String origin(Context c, Pair p) {
        return "col:" + p.id + (p.phone != null && p.scene.isEmpty() && !Store.foldable(c) ? ":phone2" : "");
    }

    private static String abs(String u) { return u.startsWith("http") ? u : BASE + u; }

    /** Скачать пару и собрать обои (ещё не сохранённые — сохранятся, если применить или нажать «Сохранить»). Не из главного потока. */
    static Lib.Item download(Context c, Pair p, Updater.Progress prog) throws Exception {
        Lib.Item it = Lib.newItem("Fold Flow 2 · " + p.name);
        it.tag = "collection";
        it.origin = origin(c, p);
        it.scene = p.scene;
        boolean live = !p.scene.isEmpty();
        String ext = live ? "jpg" : "mp4";
        java.io.File a = new java.io.File(c.getCacheDir(), "col_" + p.id + "_c." + ext);
        java.io.File b = new java.io.File(c.getCacheDir(), "col_" + p.id + "_i." + ext);
        try {
            // Обычный телефон (не Fold): на «внешний» экран — склеенное видео, вся история целиком
            boolean phone = !live && p.phone != null && !Store.foldable(c);
            Catalog.download(phone ? p.phone : p.cover, a, prog == null ? null : x -> prog.on(x / 4));
            Catalog.download(p.inner, b, prog == null ? null : x -> prog.on(25 + x * 3 / 4));
            try (java.io.InputStream in = new java.io.FileInputStream(a)) { it.cover = Lib.importStream(c, it, in, !live, ext); }
            try (java.io.InputStream in = new java.io.FileInputStream(b)) { it.inner = Lib.importStream(c, it, in, !live, ext); }
        } finally { a.delete(); b.delete(); }
        it.base = it.inner;
        Lib.put(c, it);
        return it;
    }

    private Collection() { }
}
