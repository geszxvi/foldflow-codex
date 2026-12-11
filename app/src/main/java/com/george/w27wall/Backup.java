package com.george.w27wall;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Резервная копия «Моих обоев» и настроек в один ZIP-файл. */
final class Backup {

    private static boolean settingKey(String k) {
        return k.startsWith("fx_") || k.startsWith("sys_") || k.startsWith("active_")
                || k.equals("ai_uid") || k.equals("pixabay_key") || k.equals("app_lang") || k.equals(Store.KEY_MODE) || k.equals(Store.KEY_HOLD) || k.equals(Store.KEY_SPEED);
    }

    static void export(Context c, OutputStream os) throws Exception {
        try (ZipOutputStream z = new ZipOutputStream(os)) {
            File root = Lib.root(c);
            byte[] buf = new byte[1 << 16];
            File[] dirs = root.listFiles();
            if (dirs != null) for (File d : dirs) {
                if (d.isDirectory()) {
                    File[] fs = d.listFiles();
                    if (fs == null) continue;
                    for (File f : fs) {
                        if (f.getName().endsWith("_rev.mp4")) continue;     // обратные видео пересоздадутся сами
                        z.putNextEntry(new ZipEntry("library/" + d.getName() + "/" + f.getName()));
                        try (InputStream in = new FileInputStream(f)) { int n; while ((n = in.read(buf)) > 0) z.write(buf, 0, n); }
                        z.closeEntry();
                    }
                } else if (d.getName().equals("index.json")) {
                    z.putNextEntry(new ZipEntry("library/index.json"));
                    try (InputStream in = new FileInputStream(d)) { int n; while ((n = in.read(buf)) > 0) z.write(buf, 0, n); }
                    z.closeEntry();
                }
            }
            JSONObject p = new JSONObject();
            for (Map.Entry<String, ?> e : Store.prefs(c).getAll().entrySet()) {
                if (!settingKey(e.getKey())) continue;
                Object v = e.getValue();
                JSONObject o = new JSONObject();
                o.put("t", v instanceof Boolean ? "b" : v instanceof Integer ? "i" : v instanceof Long ? "l" : "s");
                o.put("v", v);
                p.put(e.getKey(), o);
            }
            z.putNextEntry(new ZipEntry("settings.json"));
            z.write(p.toString().getBytes("UTF-8"));
            z.closeEntry();
        }
    }

    /** Восстановить: добавляет обои, которых ещё нет, и возвращает настройки. Возвращает число добавленных обоев. */
    static int restore(Context c, InputStream is) throws Exception {
        File tmp = new File(c.getCacheDir(), "restore");
        deleteTree(tmp);
        tmp.mkdirs();
        JSONObject settings = null;
        byte[] buf = new byte[1 << 16];
        try (ZipInputStream z = new ZipInputStream(is)) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                String name = e.getName();
                if (name.contains("..") || e.isDirectory()) continue;
                if (name.equals("settings.json")) {
                    settings = new JSONObject(new String(z.readAllBytes(), "UTF-8"));
                    continue;
                }
                File out = new File(tmp, name);
                out.getParentFile().mkdirs();
                try (OutputStream os = new FileOutputStream(out)) { int n; while ((n = z.read(buf)) > 0) os.write(buf, 0, n); }
            }
        }
        int added = 0;
        File idx = new File(tmp, "library/index.json");
        if (idx.exists()) {
            JSONArray arr = new JSONArray(new String(java.nio.file.Files.readAllBytes(idx.toPath()), "UTF-8"));
            Set<String> have = new HashSet<>();
            for (Lib.Item it : Lib.all(c)) have.add(it.id);
            File libTmpIndex = new File(Lib.root(c), "index.json");
            // копируем папки новых обоев и дописываем их в список
            List<Lib.Item> items = Lib.all(c);
            for (int i = 0; i < arr.length(); i++) {
                String id = arr.getJSONObject(i).getString("id");
                if (have.contains(id)) continue;
                File src = new File(tmp, "library/" + id), dst = new File(Lib.root(c), id);
                if (!src.isDirectory()) continue;
                dst.mkdirs();
                File[] fs = src.listFiles();
                if (fs != null) for (File f : fs) f.renameTo(new File(dst, f.getName()));
                added++;
            }
            if (added > 0) {
                // перечитываем объединённый список: старые + из копии
                JSONArray merged = new JSONArray(libTmpIndex.exists()
                        ? new String(java.nio.file.Files.readAllBytes(libTmpIndex.toPath()), "UTF-8") : "[]");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    if (!have.contains(o.getString("id"))) merged.put(o);
                }
                try (OutputStream os = new FileOutputStream(libTmpIndex)) { os.write(merged.toString().getBytes("UTF-8")); }
                Store.prefs(c).edit().putLong("library_rev", System.currentTimeMillis()).apply();
            }
        }
        if (settings != null) {
            SharedPreferences.Editor ed = Store.prefs(c).edit();
            java.util.Iterator<String> keys = settings.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                if (!settingKey(k)) continue;
                JSONObject o = settings.getJSONObject(k);
                switch (o.getString("t")) {
                    case "b": ed.putBoolean(k, o.getBoolean("v")); break;
                    case "i": ed.putInt(k, o.getInt("v")); break;
                    case "l": ed.putLong(k, o.getLong("v")); break;
                    default: ed.putString(k, o.getString("v"));
                }
            }
            ed.apply();
        }
        deleteTree(tmp);
        return added;
    }

    private static void deleteTree(File f) {
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) deleteTree(x);
        f.delete();
    }

    private Backup() { }
}
