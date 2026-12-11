package com.george.w27wall;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;

final class Updater {
    static final String BASE = "https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/";

    static final class Info {
        long code;
        String name, notes, apk, sha256;

        boolean valid() {
            return code > 0 && name != null && name.matches("[0-9A-Za-z][0-9A-Za-z._-]*")
                    && (BASE + "FoldFlow-2-" + name + ".apk").equals(apk)
                    && sha256 != null && sha256.matches("[0-9a-fA-F]{64}");
        }
    }

    interface Progress { void on(int percent); }

    static long installedCode(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    static String installedName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "?";
        }
    }

    static Info fetch() throws Exception {
        HttpURLConnection con = open(BASE + "beta-app.json?t=" + System.currentTimeMillis());
        try (InputStream in = con.getInputStream()) {
            JSONObject o = new JSONObject(Net.readText(in));
            Info i = new Info();
            i.code = o.getLong("versionCode");
            i.name = o.getString("versionName");
            i.notes = o.optString("notes", "");
            i.apk = o.getString("apk");
            i.sha256 = o.getString("sha256");
            if (!i.valid()) throw new IOException("Invalid Fold Flow 2 manifest");
            return i;
        } finally {
            con.disconnect();
        }
    }

    static File download(Context c, Info info, Progress p) throws Exception {
        if (!info.valid() || info.code <= installedCode(c)) throw new IOException("Obsolete update");
        File out = File.createTempFile("foldflow2-", ".apk", c.getCacheDir());
        boolean ready = false;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            HttpURLConnection con = open(info.apk);
            try (InputStream in = con.getInputStream(); OutputStream os = new FileOutputStream(out)) {
                long total = con.getContentLengthLong(), done = 0;
                byte[] buf = new byte[65536];
                int n, last = -1;
                while ((n = in.read(buf)) != -1) {
                    os.write(buf, 0, n);
                    digest.update(buf, 0, n);
                    done += n;
                    if (total > 0) {
                        int pct = (int) (done * 100 / total);
                        if (pct != last) { last = pct; p.on(pct); }
                    }
                }
            } finally {
                con.disconnect();
            }
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest.digest()) {
                hex.append(Character.forDigit((b & 255) >>> 4, 16));
                hex.append(Character.forDigit(b & 15, 16));
            }
            if (!info.sha256.equalsIgnoreCase(hex.toString())) throw new IOException("APK SHA-256 mismatch");
            PackageManager pm = c.getPackageManager();
            PackageInfo candidate = pm.getPackageArchiveInfo(out.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
            PackageInfo current = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (candidate == null || !current.packageName.equals(candidate.packageName)
                    || candidate.getLongVersionCode() != info.code || info.code <= current.getLongVersionCode()
                    || !info.name.equals(candidate.versionName) || candidate.signingInfo == null
                    || current.signingInfo == null) throw new IOException("Incompatible APK");
            Signature[] expected = current.signingInfo.getApkContentsSigners();
            Signature[] actual = candidate.signingInfo.getApkContentsSigners();
            if (expected == null || actual == null || expected.length == 0
                    || !new HashSet<>(Arrays.asList(expected)).equals(new HashSet<>(Arrays.asList(actual)))) {
                throw new IOException("APK signer mismatch");
            }
            ready = true;
            return out;
        } finally {
            if (!ready) out.delete();
        }
    }

    static void install(Activity a, File apk) throws Exception {
        PackageInstaller pi = a.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(a.getPackageName());
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        }
        try {
            int id = pi.createSession(params);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream os = s.openWrite("foldflow.apk", 0, apk.length())) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
                    s.fsync(os);
                }
                Intent i = new Intent(a, InstallReceiver.class);
                PendingIntent pend = PendingIntent.getBroadcast(a, id, i,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                s.commit(pend.getIntentSender());
            } catch (Exception e) {
                pi.abandonSession(id);
                throw e;
            }
        } finally {
            apk.delete();
        }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        con.setUseCaches(false);
        con.setInstanceFollowRedirects(false);
        try {
            int code = con.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            return con;
        } catch (IOException e) {
            con.disconnect();
            throw e;
        }
    }

    private Updater() { }
}
