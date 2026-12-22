package com.george.w27wall;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;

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

    private Net() { }
}
