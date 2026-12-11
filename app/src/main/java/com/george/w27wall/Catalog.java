package com.george.w27wall;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Каталог готовых пар на сервере обновлений и скачивание по прямой ссылке. */
final class Catalog {

    static final String BASE = Updater.BASE + "catalog/";

    static final class Entry {
        String id, name, desc, thumb, cover, inner;
    }

    static List<Entry> fetch() throws Exception {
        List<Entry> out = new ArrayList<>();
        HttpURLConnection con = open(BASE + "catalog.json?t=" + System.currentTimeMillis());
        try (InputStream in = con.getInputStream()) {
            JSONArray arr = new JSONObject(Net.readText(in)).getJSONArray("items");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Entry e = new Entry();
                e.id = o.getString("id");
                e.name = o.getString("name");
                e.desc = o.optString("desc", "");
                e.thumb = abs(o.optString("thumb", null));
                e.cover = abs(o.optString("cover", null));
                e.inner = abs(o.optString("inner", null));
                out.add(e);
            }
        } finally {
            con.disconnect();
        }
        return out;
    }

    private static String abs(String u) {
        if (u == null || u.isEmpty()) return null;
        return u.startsWith("http") ? u : BASE + u;
    }

    /** Скачать файл; возвращает тип содержимого (Content-Type). */
    static String download(String url, File out, Updater.Progress p) throws Exception {
        if (url.startsWith("asset://foldflow_beta/")) {
            String asset = url.substring("asset://".length());
            try (InputStream in = W27App.ctx().getAssets().open(asset); OutputStream os = new FileOutputStream(out)) {
                byte[] buffer = new byte[65536]; int n;
                while ((n = in.read(buffer)) != -1) os.write(buffer, 0, n);
            }
            if (p != null) p.on(100);
            return asset.endsWith(".mp4") ? "video/mp4" : "image/jpeg";
        }
        HttpURLConnection con = open(url);
        try (InputStream in = con.getInputStream(); OutputStream os = new FileOutputStream(out)) {
            long total = con.getContentLengthLong(), done = 0;
            byte[] buf = new byte[1 << 16];
            int n, last = -1;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
                done += n;
                if (p != null && total > 0) { int pct = (int) (done * 100 / total); if (pct != last) { last = pct; p.on(pct); } }
            }
            return con.getContentType();
        } finally {
            con.disconnect();
        }
    }

    /** Скачать пару из каталога в «Мои обои». Не из главного потока. */
    static Lib.Item install(Context c, Entry e, Updater.Progress p) throws Exception {
        Lib.Item it = Lib.newItem(e.name);
        File tmp = new File(c.getCacheDir(), "cat.tmp");
        if (e.cover != null) {
            download(e.cover, tmp, pct -> { if (p != null) p.on(pct / 2); });
            try (InputStream in = new java.io.FileInputStream(tmp)) { it.cover = Lib.importStream(c, it, in, isVideo(e.cover), ext(e.cover)); }
        }
        if (e.inner != null) {
            download(e.inner, tmp, pct -> { if (p != null) p.on(50 + pct / 2); });
            try (InputStream in = new java.io.FileInputStream(tmp)) { it.inner = Lib.importStream(c, it, in, isVideo(e.inner), ext(e.inner)); }
        }
        tmp.delete();
        it.base = it.cover != null ? it.cover : it.inner;
        Lib.put(c, it);
        Store.prefs(c).edit().putString("catalog_got_" + e.id, it.id).apply();
        return it;
    }

    static boolean isVideo(String url) {
        String u = url.toLowerCase();
        return u.contains(".mp4") || u.contains(".webm") || u.contains(".mov") || u.contains(".m4v");
    }

    static String ext(String url) {
        String u = url.split("\\?")[0];
        int i = u.lastIndexOf('.');
        return i > 0 && u.length() - i <= 5 ? u.substring(i + 1).toLowerCase() : (isVideo(url) ? "mp4" : "jpg");
    }

    static HttpURLConnection open(String url) throws Exception { return open(url, null, null); }

    /** То же, с одним дополнительным заголовком (например, вежливое «кто спрашивает» для музейного API). */
    static HttpURLConnection open(String url, String hk, String hv) throws Exception {
        HttpURLConnection con = null;
        for (int hop = 0; hop < 5; hop++) {                 // сами идём по переадресациям (в т.ч. http→https)
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(15000);
            con.setReadTimeout(30000);
            con.setInstanceFollowRedirects(false);
            con.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) FoldFlow");
            if (hk != null) con.setRequestProperty(hk, hv);
            int code = con.getResponseCode();
            if (code >= 300 && code < 400 && con.getHeaderField("Location") != null) {
                url = new URL(new URL(url), con.getHeaderField("Location")).toString();
                con.disconnect();
                continue;
            }
            if (code != 200) { con.disconnect(); throw new IllegalStateException("HTTP " + code); }
            return con;
        }
        throw new IllegalStateException("too many redirects");
    }

    private Catalog() { }
}
