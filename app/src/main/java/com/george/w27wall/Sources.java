package com.george.w27wall;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Поиск обоев во внешних библиотеках, постранично: Wallhaven, Pixabay, а также источники, где права на картинки
 * открыты: музей Art Institute of Chicago (общественное достояние, CC0), NASA (без авторского права)
 * и Openverse (фото под открытыми лицензиями Creative Commons — с автором и лицензией у каждой).
 */
final class Sources {

    static final class Hit {
        String id, thumb, full, credit, preview;   // preview — маленький ролик для живого превью
        String link;                       // страница оригинала (автор, лицензия) — открывается из просмотра
        boolean video;
        int w, h;
        String[] colors = new String[0];   // основные цвета (Wallhaven) — для подбора пары
    }

    static final class Page {
        final List<Hit> hits = new ArrayList<>();
        boolean more;
        int pages = 1;                     // сколько всего страниц по запросу (для «потянуть — обновить»)
    }

    private static final String[][] RES = {{"1920", "1080"}, {"2560", "1440"}, {"3840", "2160"}, {"5120", "2880"}};

    private static String[] res(String v) {
        for (String[] r : RES) if (r[0].equals(v)) return r;
        return null;
    }

    /** Wallhaven: только безопасный контент (purity=100). */
    static Page wallhaven(String query, int page, Filters.Set_ f) throws Exception {
        boolean hasQ = query != null && !query.isEmpty();
        String sort = f.get("sort");
        if (sort.equals("auto")) sort = hasQ ? "relevance" : "toplist";
        StringBuilder cats = new StringBuilder();
        java.util.Set<String> cs = f.getMulti("cats");
        cats.append(cs.contains("g") ? '1' : '0').append(cs.contains("a") ? '1' : '0').append(cs.contains("p") ? '1' : '0');
        StringBuilder url = new StringBuilder("https://wallhaven.cc/api/v1/search?q=")
                .append(URLEncoder.encode(hasQ ? query : "", "UTF-8"))
                .append("&categories=").append(cats).append("&purity=100&sorting=").append(sort)
                .append("&order=desc&page=").append(page);
        if (sort.equals("toplist")) url.append("&topRange=").append(f.get("range"));
        String orient = f.get("orient");
        if (!orient.isEmpty()) url.append("&ratios=").append(orient);
        String[] r = res(f.get("res"));
        if (r != null) {
            if (orient.equals("portrait")) url.append("&atleast=").append(r[1]).append('x').append(r[0]);
            else if (orient.equals("landscape")) url.append("&atleast=").append(r[0]).append('x').append(r[1]);
            else url.append("&atleast=").append(r[1]).append('x').append(r[1]);
        }
        String color = f.get("color");
        if (!color.isEmpty()) url.append("&colors=").append(color);
        if (sort.equals("random")) url.append("&seed=ff").append(System.currentTimeMillis() / 3_600_000L % 100000);

        JSONObject root = new JSONObject(get(url.toString()));
        JSONArray arr = root.getJSONArray("data");
        Page p = new Page();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Hit h = new Hit();
            h.id = "wh_" + o.getString("id");
            h.thumb = o.getJSONObject("thumbs").getString("large");
            h.full = o.getString("path");
            h.w = o.optInt("dimension_x");
            h.h = o.optInt("dimension_y");
            h.credit = "Wallhaven";
            JSONArray col = o.optJSONArray("colors");
            if (col != null) {
                h.colors = new String[col.length()];
                for (int k = 0; k < col.length(); k++) h.colors[k] = col.optString(k);
            }
            p.hits.add(h);
        }
        JSONObject meta = root.optJSONObject("meta");
        p.more = meta != null ? meta.optInt("current_page", page) < meta.optInt("last_page", page) : arr.length() > 0;
        if (meta != null) p.pages = Math.max(1, meta.optInt("last_page", 1));
        return p;
    }

    // ---------- «Искусство»: Art Institute of Chicago, только общественное достояние ----------

    static final int ART_PER_PAGE = 20;

    static Page art(String query, int page) throws Exception {
        String q = query == null || query.isEmpty() ? "landscape" : query;
        String url = "https://api.artic.edu/api/v1/artworks/search?q=" + URLEncoder.encode(q, "UTF-8")
                + "&query[term][is_public_domain]=true&limit=" + ART_PER_PAGE + "&page=" + page
                + "&fields=id,title,artist_title,date_display,image_id,thumbnail";
        JSONObject root = new JSONObject(get(url, "AIC-User-Agent", "FoldFlow (Android wallpaper app)"));
        String iiif = root.optJSONObject("config") != null ? root.getJSONObject("config").optString("iiif_url", "https://www.artic.edu/iiif/2")
                : "https://www.artic.edu/iiif/2";
        JSONArray arr = root.getJSONArray("data");
        Page p = new Page();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            String img = o.optString("image_id", "");
            if (img.isEmpty() || "null".equals(img)) continue;
            JSONObject th = o.optJSONObject("thumbnail");
            Hit h = new Hit();
            h.id = "art_" + o.optLong("id");
            h.thumb = iiif + "/" + img + "/full/400,/0/default.jpg";
            h.full = iiif + "/" + img + "/full/1686,/0/default.jpg";       // наибольший размер, который музей отдаёт для общественного достояния
            if (th != null) { h.w = th.optInt("width"); h.h = th.optInt("height"); }
            String artist = o.optString("artist_title", "");
            if ("null".equals(artist)) artist = "";
            h.credit = (artist.isEmpty() ? "" : artist + ". ") + o.optString("title", "") + " · Art Institute of Chicago";
            h.link = "https://www.artic.edu/artworks/" + o.optLong("id");
            p.hits.add(h);
        }
        JSONObject pg = root.optJSONObject("pagination");
        int total = pg != null ? Math.min(pg.optInt("total", 0), 10000) : 0;
        p.pages = Math.max(1, (total + ART_PER_PAGE - 1) / ART_PER_PAGE);
        p.more = arr.length() > 0 && page < p.pages;
        return p;
    }

    // ---------- «Космос»: архив NASA ----------

    static final int NASA_PER_PAGE = 40;

    static Page nasa(String query, int page) throws Exception {
        String q = query == null || query.isEmpty() ? "nebula" : query;
        String url = "https://images-api.nasa.gov/search?media_type=image&page_size=" + NASA_PER_PAGE + "&page=" + page
                + "&q=" + URLEncoder.encode(q, "UTF-8");
        JSONObject col = new JSONObject(get(url)).getJSONObject("collection");
        JSONArray arr = col.optJSONArray("items");
        Page p = new Page();
        if (arr != null) for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            JSONArray data = o.optJSONArray("data"), links = o.optJSONArray("links");
            if (data == null || links == null || links.length() == 0) continue;
            JSONObject d = data.getJSONObject(0);
            String thumb = links.getJSONObject(0).optString("href", "");
            if (thumb.isEmpty()) continue;
            String id = d.optString("nasa_id", "");
            Hit h = new Hit();
            h.id = "nasa_" + id.replaceAll("[^A-Za-z0-9_-]", "_");
            h.thumb = thumb;
            // крупный вариант того же снимка; если его нет — при скачивании возьмём оригинал
            h.full = thumb.replaceAll("~(thumb|small|medium)\\.jpg$", "~large.jpg");
            String center = d.optString("center", "");
            h.credit = "NASA" + (center.isEmpty() ? "" : " / " + center) + " · " + d.optString("title", "");
            h.link = "https://images.nasa.gov/details/" + id;
            p.hits.add(h);
        }
        int total = col.optJSONObject("metadata") != null ? col.getJSONObject("metadata").optInt("total_hits", 0) : 0;
        total = Math.min(total, 10000);
        p.pages = Math.max(1, (total + NASA_PER_PAGE - 1) / NASA_PER_PAGE);
        p.more = arr != null && arr.length() > 0 && page < p.pages;
        return p;
    }

    // ---------- «Открытые фото»: Openverse, лицензии Creative Commons, можно использовать в т.ч. коммерчески ----------

    static final int OV_PER_PAGE = 20;                 // без ключа Openverse отдаёт по 20 и не дальше 240 результатов

    static Page openverse(String query, int page) throws Exception {
        String q = query == null || query.isEmpty() ? "mountain landscape" : query;
        String url = "https://api.openverse.org/v1/images/?q=" + URLEncoder.encode(q, "UTF-8")
                + "&license_type=commercial&size=large&mature=false&source=flickr,wikimedia&page_size=" + OV_PER_PAGE + "&page=" + page;
        JSONObject root = new JSONObject(get(url));
        JSONArray arr = root.getJSONArray("results");
        Page p = new Page();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Hit h = new Hit();
            h.id = "ov_" + o.optString("id").replaceAll("[^A-Za-z0-9_-]", "_");
            h.full = o.optString("url", "");
            if (h.full.isEmpty()) continue;
            h.w = o.optInt("width");
            h.h = o.optInt("height");
            // Превью — прямо с Flickr/Википедии нужного размера: через прокси Openverse оно грузилось очень долго
            h.thumb = fastThumb(h.full, o.optString("thumbnail", h.full));
            h.full = sizedFull(h.full, h.w);
            String creator = o.optString("creator", "");
            if ("null".equals(creator)) creator = "";
            String lic = o.optString("license", "").toUpperCase();
            String ver = o.optString("license_version", "");
            if ("null".equals(ver)) ver = "";
            String licName = lic.equals("CC0") || lic.equals("PDM") ? lic : "CC " + lic + (ver.isEmpty() ? "" : " " + ver);
            h.credit = (creator.isEmpty() ? L.t("Автор не указан") : creator) + " · " + licName;
            h.link = o.optString("foreign_landing_url", "");
            p.hits.add(h);
        }
        int total = Math.min(root.optInt("result_count", 0), 240);
        p.pages = Math.max(1, Math.min(root.optInt("page_count", 1), (total + OV_PER_PAGE - 1) / OV_PER_PAGE));
        p.more = arr.length() > 0 && page < p.pages;
        return p;
    }

    /** Маленькое превью без прокси: у Flickr — вариант «_z» (640 px), у Википедии — уменьшенная копия 500 px. */
    static String fastThumb(String url, String fallback) {
        try {
            if (url.contains("staticflickr.com/")) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(.*/\\d+_[0-9a-f]+)(_[bcmnzwhq])?\\.jpg$").matcher(url);
                if (m.matches()) return m.group(1) + "_z.jpg";
            }
            if (url.startsWith("https://upload.wikimedia.org/wikipedia/commons/") && !url.contains("/thumb/")) {
                String rest = url.substring("https://upload.wikimedia.org/wikipedia/commons/".length());
                String name = rest.substring(rest.lastIndexOf('/') + 1);
                if (name.toLowerCase().matches(".*\\.(jpe?g|png)$"))
                    return "https://upload.wikimedia.org/wikipedia/commons/thumb/" + rest + "/500px-" + name;
            }
        } catch (Throwable ignored) { }
        return fallback;
    }

    /** У Википедии оригиналы бывают по 8000 px и десятки мегабайт — для обоев берём копию 2560 px. */
    static String sizedFull(String url, int w) {
        if (w > 2560 && url.startsWith("https://upload.wikimedia.org/wikipedia/commons/") && !url.contains("/thumb/")) {
            String rest = url.substring("https://upload.wikimedia.org/wikipedia/commons/".length());
            String name = rest.substring(rest.lastIndexOf('/') + 1);
            if (name.toLowerCase().matches(".*\\.(jpe?g|png)$"))
                return "https://upload.wikimedia.org/wikipedia/commons/thumb/" + rest + "/2560px-" + name;
        }
        return url;
    }

    static final int PX_PER_PAGE = 40;

    /** Pixabay: видео (подходят для живых обоев) и фото. API отдаёт максимум 500 результатов на запрос. */
    static Page pixabay(String key, String query, boolean videos, int page, Filters.Set_ f) throws Exception {
        String q = URLEncoder.encode(query == null ? "" : query, "UTF-8");
        StringBuilder url = new StringBuilder(videos ? "https://pixabay.com/api/videos/?key=" : "https://pixabay.com/api/?key=")
                .append(key).append("&q=").append(q).append("&safesearch=true&per_page=").append(PX_PER_PAGE)
                .append("&page=").append(page).append("&order=").append(f.get("order"));
        if (!f.get("cat").isEmpty()) url.append("&category=").append(f.get("cat"));
        if (!f.get("editors").isEmpty()) url.append("&editors_choice=true");
        String orient = f.get("orient");
        String res = f.get("res");
        if (videos) {
            url.append("&video_type=").append(f.get("type"));
            if (!res.isEmpty()) {
                String[] r = res(res);
                String big = r != null ? r[0] : res, small = r != null ? r[1] : res;
                if (orient.equals("v")) url.append("&min_width=").append(small).append("&min_height=").append(big);
                else url.append("&min_width=").append(big);
            }
        } else {
            url.append("&image_type=").append(f.get("type")).append("&orientation=").append(orient);
            if (!f.get("color").isEmpty()) url.append("&colors=").append(f.get("color"));
            if (!res.isEmpty()) {
                if (orient.equals("vertical")) url.append("&min_height=").append(res);
                else url.append("&min_width=").append(res);
            }
        }
        JSONObject root = new JSONObject(get(url.toString()));
        JSONArray arr = root.getJSONArray("hits");
        Page p = new Page();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.getJSONObject(i);
            Hit h = new Hit();
            h.id = "px_" + o.getLong("id");
            h.credit = "Pixabay · " + o.optString("user", "");
            if (videos) {
                JSONObject v = o.getJSONObject("videos");
                JSONObject best = pickVideo(v);
                if (best == null) continue;
                h.full = best.getString("url");
                h.w = best.optInt("width");
                h.h = best.optInt("height");
                // Превью берём маленькое: «large»-кадр 1920×1080 и тормозил ленту
                h.thumb = thumbOf(v, "small", "tiny", "medium");
                for (String k : new String[]{"tiny", "small"}) {
                    JSONObject o2 = v.optJSONObject(k);
                    if (o2 != null && !o2.optString("url").isEmpty()) { h.preview = o2.optString("url"); break; }
                }
                h.video = true;
                if (orient.equals("v") && h.h <= h.w) continue;
                if (orient.equals("h") && h.w <= h.h) continue;
            } else {
                h.full = o.getString("largeImageURL");
                h.thumb = o.getString("webformatURL");
                h.w = o.optInt("imageWidth");
                h.h = o.optInt("imageHeight");
            }
            p.hits.add(h);
        }
        int total = Math.min(root.optInt("totalHits", 0), 500);
        p.more = arr.length() > 0 && page * PX_PER_PAGE < total;
        p.pages = Math.max(1, (total + PX_PER_PAGE - 1) / PX_PER_PAGE);
        return p;
    }

    /** Самое крупное видео, у которого длинная сторона не больше 2560 — иначе 4K грузится долго и тяжело для обоев. */
    private static JSONObject pickVideo(JSONObject v) {
        JSONObject best = null, any = null;
        for (String k : new String[]{"large", "medium", "small", "tiny"}) {
            JSONObject o = v.optJSONObject(k);
            if (o == null || o.optString("url").isEmpty()) continue;
            if (any == null) any = o;
            if (Math.max(o.optInt("width"), o.optInt("height")) <= 2560) { best = o; break; }
        }
        return best != null ? best : any;
    }

    private static String thumbOf(JSONObject v, String... keys) {
        for (String k : keys) {
            JSONObject o = v.optJSONObject(k);
            if (o != null && !o.optString("thumbnail").isEmpty()) return o.optString("thumbnail");
        }
        return "";
    }

    private static String get(String url) throws Exception { return get(url, null, null); }

    private static String get(String url, String hk, String hv) throws Exception {
        HttpURLConnection con = Catalog.open(url, hk, hv);
        try (InputStream in = con.getInputStream()) {
            return Net.readText(in);
        } finally {
            con.disconnect();
        }
    }

    private Sources() { }
}
