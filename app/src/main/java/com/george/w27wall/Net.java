package com.george.w27wall;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Интернет и кэш: проверка связи и потолок кэша с удалением самого старого. */
final class Net {

    static String readText(java.io.InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream data = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) data.write(buffer, 0, n);
        return data.toString("UTF-8");
    }

    static boolean online(Context c) {
        try {
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Throwable e) { return true; }      // не смогли узнать — не мешаем попытке
    }

    static String offlineText() { return L.t("Нет интернета. Подключитесь и нажмите «Повторить»."); }

    static final long CACHE_MAX = 300L * 1024 * 1024;

    /** Держать кэш в пределах 300 МБ: удаляются файлы, которые дольше всего не открывали. */
    static void trimCache(Context c) {
        try {
            List<File> files = new ArrayList<>();
            collect(c.getCacheDir(), files);
            long total = 0;
            for (File f : files) total += f.length();
            if (total <= CACHE_MAX) return;
            files.sort((a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (File f : files) {
                if (total <= CACHE_MAX * 0.8) break;
                long len = f.length();
                if (f.delete()) total -= len;
            }
        } catch (Throwable ignored) { }
    }

    private static void collect(File d, List<File> out) {
        File[] fs = d.listFiles();
        if (fs == null) return;
        for (File f : fs) if (f.isDirectory()) collect(f, out); else out.add(f);
    }

    private Net() { }
}
