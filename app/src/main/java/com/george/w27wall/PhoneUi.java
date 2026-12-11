package com.george.w27wall;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Интерфейс телефона поверх обоев на макетах — как в One UI:
 * строка состояния с настоящими временем, зарядом, Wi‑Fi и сетью;
 * в режиме «Блокировка» — большие часы, дата и две кнопки быстрого доступа;
 * в режиме «Рабочий стол» — настоящие значки установленных приложений и док.
 * Всё рисуется в «точках экрана» (u), поэтому на маленьком макете пропорции те же, что на телефоне.
 */
final class PhoneUi extends View {

    private String screen = Store.COVER;
    private boolean home, darkText;

    /** Тёмный текст (для светлых обоев) — время, строка состояния, подписи. */
    private static boolean dark;
    private static int col(int c) { return dark ? (c & 0xFF000000) | 0x141416 : c; }

    void setDarkText(boolean d) { if (d != darkText) { darkText = d; invalidate(); } }

    PhoneUi(Context c) {
        super(c);
        Apps.load(c);
        Apps.watch(this);
    }

    void setScreen(String s) { if (s != null && !s.equals(screen)) { screen = s; invalidate(); } }
    void setHome(boolean h) { if (h != home) { home = h; invalidate(); } }
    boolean home() { return home; }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            invalidate();
            long now = System.currentTimeMillis();
            postDelayed(this, 60_000 - now % 60_000 + 50);        // ровно на смену минуты
        }
    };

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(tick);
        post(tick);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas c) {
        if (getWidth() <= 0) return;
        draw(c, getContext(), getWidth(), getHeight(), screen, home, darkText, Status.get(getContext()));
    }

    // ================= рисование (можно вызывать и вне экрана — для кадров «раскрытия») =================

    private static final Paint P = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    private static final Typeface REG = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    /** Ширина экрана в dp у настоящего телефона: по ней считается масштаб макета. */
    private static float realDp(Context c, String screen) {
        return Store.INNER.equals(screen) && Store.foldable(c) ? 700f : 411f;
    }

    static void draw(Canvas c, Context ctx, int w, int h, String screen, boolean home, Status st) {
        draw(c, ctx, w, h, screen, home, false, st);
    }

    static synchronized void draw(Canvas c, Context ctx, int w, int h, String screen, boolean home, boolean darkText, Status st) {
        dark = darkText;
        float u = w / realDp(ctx, screen);
        boolean inner = Store.INNER.equals(screen) && Store.foldable(ctx);
        P.setShadowLayer(Math.max(0.5f, 3 * u), 0, Math.max(0.3f, u), dark ? 0x40FFFFFF : 0x66000000);
        statusBar(c, ctx, w, u, !home, st);
        if (home) homeScreen(c, w, h, u, inner);
        else lockScreen(c, ctx, w, h, u, inner);
        P.clearShadowLayer();
    }

    private static void statusBar(Canvas c, Context ctx, int w, float u, boolean lock, Status st) {
        float pad = 18 * u, cy = 17 * u;
        P.setStyle(Paint.Style.FILL);
        P.setColor(col(0xFFFFFFFF));
        P.setTypeface(MED);
        P.setTextSize(13.5f * u);
        P.setTextAlign(Paint.Align.LEFT);
        float base = cy + 4.8f * u;
        if (!lock) c.drawText(timeText(ctx), pad, base, P);              // на экране блокировки время — большие часы

        // справа налево: заряд %, батарейка, сеть, Wi‑Fi
        float x = w - pad;
        // батарейка (как в One UI — горизонтальная, заполнение по заряду)
        float bw = 21 * u, bh = 10.5f * u;
        RectF b = new RectF(x - bw, cy - bh / 2, x, cy + bh / 2);
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(1.1f * u);
        P.setColor(col(0xCCFFFFFF));
        c.drawRoundRect(b, 2.6f * u, 2.6f * u, P);
        P.setStyle(Paint.Style.FILL);
        c.drawRoundRect(new RectF(x + 0.8f * u, cy - 2.2f * u, x + 2f * u, cy + 2.2f * u), 0.6f * u, 0.6f * u, P);
        float lv = Math.max(0.06f, st.battery / 100f);
        P.setColor(st.battery <= 15 && !st.charging ? 0xFFFF5A4F : col(0xFFFFFFFF));
        c.drawRoundRect(new RectF(b.left + 1.8f * u, b.top + 1.8f * u, b.left + 1.8f * u + (bw - 3.6f * u) * lv, b.bottom - 1.8f * u), 1.4f * u, 1.4f * u, P);
        if (st.charging) {
            P.setColor(dark ? 0xFFFFFFFF : 0xFF000000);
            Path bolt = new Path();
            float bx = b.centerX(), by = cy;
            bolt.moveTo(bx + 1.2f * u, by - 4.2f * u);
            bolt.lineTo(bx - 2.6f * u, by + 0.6f * u);
            bolt.lineTo(bx - 0.2f * u, by + 0.6f * u);
            bolt.lineTo(bx - 1.2f * u, by + 4.2f * u);
            bolt.lineTo(bx + 2.6f * u, by - 0.6f * u);
            bolt.lineTo(bx + 0.2f * u, by - 0.6f * u);
            bolt.close();
            c.drawPath(bolt, P);
        }
        x = b.left - 3.5f * u;
        P.setColor(col(0xFFFFFFFF));
        P.setTypeface(MED);
        P.setTextSize(12.5f * u);
        P.setTextAlign(Paint.Align.RIGHT);
        c.drawText(st.battery + "%", x, base - 0.3f * u, P);
        x -= P.measureText(st.battery + "%") + 7 * u;

        // сеть: четыре столбика
        if (st.cell >= 0) {
            float bwid = 2.6f * u, gap = 1.4f * u, top = cy - 6 * u, bot = cy + 6 * u;
            for (int i = 3; i >= 0; i--) {
                float hgt = (bot - top) * (i + 1) / 4f;
                P.setColor(i < Math.max(1, st.cell) ? col(0xFFFFFFFF) : col(0x55FFFFFF));
                c.drawRoundRect(new RectF(x - bwid, bot - hgt, x, bot), 0.6f * u, 0.6f * u, P);
                x -= bwid + gap;
            }
            x -= 5 * u;
        }
        // Wi‑Fi: веер, заполненный по уровню
        if (st.wifi >= 0) {
            float r = 8.6f * u, cxw = x - r, by = cy + 6.2f * u;
            RectF o = new RectF(cxw - r * 1.25f, by - r * 1.25f, cxw + r * 1.25f, by + r * 1.25f);
            P.setColor(col(0x55FFFFFF));
            c.drawArc(o, 225, 90, true, P);
            float f = (Math.max(1, st.wifi) + 0.4f) / 4.4f;
            RectF in = new RectF(cxw - r * 1.25f * f, by - r * 1.25f * f, cxw + r * 1.25f * f, by + r * 1.25f * f);
            P.setColor(col(0xFFFFFFFF));
            c.drawArc(in, 225, 90, true, P);
        }
    }

    private static void lockScreen(Canvas c, Context ctx, int w, int h, float u, boolean inner) {
        java.util.Date now = new java.util.Date();
        String t = timeText(ctx);
        String date = new java.text.SimpleDateFormat("EEE, d MMMM", java.util.Locale.getDefault()).format(now);
        P.setStyle(Paint.Style.FILL);
        P.setColor(col(0xFFFFFFFF));
        // часы: на внешнем — по центру, на внутреннем — слева вверху, как в One UI на Fold
        P.setTypeface(LIGHT);
        P.setTextSize((inner ? 92 : 86) * u);
        float tw = P.measureText(t);
        float cx, base;
        if (inner) { P.setTextAlign(Paint.Align.LEFT); cx = 40 * u; base = h * 0.06f + 108 * u; }
        else { P.setTextAlign(Paint.Align.CENTER); cx = w / 2f; base = h * 0.10f + 82 * u; }
        c.drawText(t, cx, base, P);
        P.setTypeface(REG);
        P.setTextSize(16 * u);
        c.drawText(date, cx + (inner ? 4 * u : 0), base + 30 * u, P);

        // кнопки быстрого доступа: фонарик слева, камера справа
        float r = 24 * u, y = h - 46 * u, xl = 52 * u, xr = w - 52 * u;
        P.setColor(dark ? 0x33FFFFFF : 0x33000000);
        P.clearShadowLayer();
        c.drawCircle(xl, y, r, P);
        c.drawCircle(xr, y, r, P);
        P.setShadowLayer(Math.max(0.5f, 3 * u), 0, Math.max(0.3f, u), dark ? 0x40FFFFFF : 0x66000000);
        P.setColor(col(0xFFFFFFFF));
        P.setStyle(Paint.Style.STROKE);
        P.setStrokeWidth(1.7f * u);
        P.setStrokeJoin(Paint.Join.ROUND);
        // фонарик
        Path fl = new Path();
        fl.moveTo(xl - 6 * u, y - 10 * u);
        fl.lineTo(xl + 6 * u, y - 10 * u);
        fl.lineTo(xl + 6 * u, y - 6 * u);
        fl.lineTo(xl + 3 * u, y - 1 * u);
        fl.lineTo(xl + 3 * u, y + 10 * u);
        fl.lineTo(xl - 3 * u, y + 10 * u);
        fl.lineTo(xl - 3 * u, y - 1 * u);
        fl.lineTo(xl - 6 * u, y - 6 * u);
        fl.close();
        c.drawPath(fl, P);
        c.drawLine(xl - 6 * u, y - 6 * u, xl + 6 * u, y - 6 * u, P);
        // камера
        Path cam = new Path();
        cam.addRoundRect(new RectF(xr - 10 * u, y - 6.5f * u, xr + 10 * u, y + 8 * u), 3 * u, 3 * u, Path.Direction.CW);
        c.drawPath(cam, P);
        c.drawLine(xr - 4 * u, y - 6.5f * u, xr - 2.5f * u, y - 9.5f * u, P);
        c.drawLine(xr - 2.5f * u, y - 9.5f * u, xr + 2.5f * u, y - 9.5f * u, P);
        c.drawLine(xr + 2.5f * u, y - 9.5f * u, xr + 4 * u, y - 6.5f * u, P);
        c.drawCircle(xr, y + 0.8f * u, 4 * u, P);
        P.setStyle(Paint.Style.FILL);
        P.setTextAlign(Paint.Align.LEFT);
    }

    private static void homeScreen(Canvas c, int w, int h, float u, boolean inner) {
        List<Apps.App> grid = Apps.grid(), dock = Apps.dock();
        int cols = inner ? 6 : 4;
        float side = (inner ? 30 : 14) * u;
        float cell = (w - 2 * side) / cols;
        float s = 54 * u, ty = 13 * u;
        // док
        float dy = h - 62 * u;
        int dn = Math.min(cols, Math.max(4, dock.size()));
        float dcell = (w - 2 * side) / dn;
        for (int i = 0; i < dn; i++) icon(c, i < dock.size() ? dock.get(i) : null, side + dcell * (i + 0.5f), dy, s, u, false);
        // точки страниц
        float pdY = dy - s / 2 - 22 * u;
        P.setStyle(Paint.Style.FILL);
        P.clearShadowLayer();
        for (int i = 0; i < 3; i++) {
            P.setColor(i == 0 ? col(0xFFFFFFFF) : col(0x80FFFFFF));
            c.drawCircle(w / 2f + (i - 1) * 12 * u, pdY, 3 * u, P);
        }
        P.setShadowLayer(Math.max(0.5f, 3 * u), 0, Math.max(0.3f, u), dark ? 0x40FFFFFF : 0x66000000);
        // два ряда значков над доком
        float rowH = s + ty + 22 * u;
        int k = 0;
        for (int row = 1; row >= 0; row--) {
            float cy = pdY - 24 * u - s / 2 - ty - row * rowH;
            for (int col = 0; col < cols; col++, k++)
                icon(c, k < grid.size() ? grid.get(k) : null, side + cell * (col + 0.5f), cy, s, u, true);
        }
    }

    private static void icon(Canvas c, Apps.App a, float cx, float cy, float s, float u, boolean label) {
        RectF r = new RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2);
        if (a == null || a.icon == null) {
            P.setStyle(Paint.Style.FILL);
            P.setColor(col(0x40FFFFFF));
            c.drawRoundRect(r, s * 0.3f, s * 0.3f, P);
            return;
        }
        c.drawBitmap(a.icon, null, r, P);
        if (label && a.label != null) {
            P.setColor(col(0xFFFFFFFF));
            P.setTypeface(REG);
            P.setTextSize(11.5f * u);
            P.setTextAlign(Paint.Align.CENTER);
            String l = a.label;
            float max = s * 1.45f;
            if (P.measureText(l) > max) {
                while (l.length() > 1 && P.measureText(l + "…") > max) l = l.substring(0, l.length() - 1);
                l = l + "…";
            }
            c.drawText(l, cx, r.bottom + 16 * u, P);
        }
    }

    static String timeText(Context ctx) {
        boolean h24 = android.text.format.DateFormat.is24HourFormat(ctx);
        return new java.text.SimpleDateFormat(h24 ? "HH:mm" : "h:mm", java.util.Locale.getDefault()).format(new java.util.Date());
    }

    // ================= строка состояния: настоящие данные телефона =================

    static final class Status {
        int battery = 80;
        boolean charging;
        int wifi = -1;      // -1 — Wi‑Fi не подключён, 0..4 — уровень
        int cell = -1;      // -1 — нет SIM/сети, 0..4 — уровень
        private long at;
        private static Status last;

        static synchronized Status get(Context c) {
            long now = android.os.SystemClock.uptimeMillis();
            if (last != null && now - last.at < 15_000) return last;
            Status s = new Status();
            s.at = now;
            Context a = c.getApplicationContext();
            try {
                Intent bi = a.registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (bi != null) {
                    int lv = bi.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1), sc = bi.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
                    if (lv >= 0 && sc > 0) s.battery = Math.round(lv * 100f / sc);
                    int ps = bi.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
                    s.charging = ps == android.os.BatteryManager.BATTERY_STATUS_CHARGING || ps == android.os.BatteryManager.BATTERY_STATUS_FULL;
                }
            } catch (Throwable ignored) { }
            try {
                android.net.ConnectivityManager cm = (android.net.ConnectivityManager) a.getSystemService(Context.CONNECTIVITY_SERVICE);
                for (android.net.Network n : cm.getAllNetworks()) {
                    android.net.NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                    if (nc == null || !nc.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) continue;
                    int rssi = nc.getSignalStrength();
                    s.wifi = rssi == Integer.MIN_VALUE ? 4 : rssiLevel(rssi);
                }
            } catch (Throwable ignored) { }
            try {
                android.telephony.TelephonyManager tm = (android.telephony.TelephonyManager) a.getSystemService(Context.TELEPHONY_SERVICE);
                if (tm != null && tm.getSimState() == android.telephony.TelephonyManager.SIM_STATE_READY) {
                    android.telephony.SignalStrength ss = tm.getSignalStrength();
                    s.cell = ss != null ? ss.getLevel() : 0;
                }
            } catch (Throwable ignored) { }
            last = s;
            return s;
        }

        private static int rssiLevel(int rssi) {
            if (rssi >= -55) return 4;
            if (rssi >= -66) return 3;
            if (rssi >= -77) return 2;
            if (rssi >= -88) return 1;
            return 0;
        }
    }

    // ================= значки установленных приложений =================

    static final class Apps {
        static final class App { final String label; final Bitmap icon; App(String l, Bitmap b) { label = l; icon = b; } }

        private static volatile List<App> grid = new ArrayList<>(), dock = new ArrayList<>();
        private static boolean started;
        private static final List<WeakReference<View>> watchers = new ArrayList<>();

        static List<App> grid() { return grid; }
        static List<App> dock() { return dock; }

        static synchronized void watch(View v) { watchers.add(new WeakReference<>(v)); }

        /** Популярные приложения — ставим их первыми, как обычно бывает на главном экране. */
        private static final String[] FIRST = {
                "com.sec.android.gallery3d", "com.samsung.android.calendar", "com.sec.android.app.clockpackage",
                "com.android.vending", "com.google.android.youtube", "org.telegram.messenger", "com.whatsapp",
                "com.google.android.gm", "com.google.android.apps.maps", "com.samsung.android.app.notes",
                "com.android.settings", "com.sec.android.app.myfiles", "com.google.android.apps.photos",
                "com.spotify.music", "com.instagram.android", "ru.yandex.yandexmaps", "ru.yandex.searchplugin"};

        static synchronized void load(Context c) {
            if (started) return;
            started = true;
            Context a = c.getApplicationContext();
            Bg.run(() -> {
                try { build(a); } catch (Throwable e) { Store.log(a, "apps icons: " + e); }
                Handler h = new Handler(Looper.getMainLooper());
                h.post(() -> {
                    synchronized (Apps.class) {
                        for (WeakReference<View> w : watchers) { View v = w.get(); if (v != null) v.invalidate(); }
                        watchers.clear();
                    }
                });
            });
        }

        private static void build(Context a) {
            PackageManager pm = a.getPackageManager();
            int px = Math.round(a.getResources().getDisplayMetrics().density * 48);
            // док: телефон, сообщения, браузер, камера — те, что выбраны у вас по умолчанию
            Intent[] di = {
                    new Intent(Intent.ACTION_DIAL),
                    new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")),
                    new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE),
                    new Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)};
            List<App> d = new ArrayList<>();
            java.util.Set<String> used = new java.util.HashSet<>();
            used.add(a.getPackageName());
            for (Intent i : di) {
                try {
                    ResolveInfo ri = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
                    String pkg = ri == null || ri.activityInfo == null ? null : ri.activityInfo.packageName;
                    if (pkg == null || "android".equals(pkg) || used.contains(pkg)) {
                        // выбор не сделан — берём первое подходящее
                        List<ResolveInfo> all = pm.queryIntentActivities(i, 0);
                        ri = null;
                        for (ResolveInfo x : all) if (!used.contains(x.activityInfo.packageName)) { ri = x; break; }
                        if (ri == null) continue;
                        pkg = ri.activityInfo.packageName;
                    }
                    Intent li = pm.getLaunchIntentForPackage(pkg);
                    ResolveInfo lr = li == null ? null : pm.resolveActivity(li, 0);
                    ResolveInfo use = lr != null ? lr : ri;
                    d.add(new App(String.valueOf(use.loadLabel(pm)), bmp(use.loadIcon(pm), px)));
                    used.add(pkg);
                } catch (Throwable ignored) { }
            }
            dock = d;

            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> all = pm.queryIntentActivities(main, 0);
            List<ResolveInfo> first = new ArrayList<>(), rest = new ArrayList<>();
            for (String f : FIRST)
                for (ResolveInfo r : all)
                    if (r.activityInfo.packageName.equals(f) && !used.contains(f)) { first.add(r); used.add(f); break; }
            for (ResolveInfo r : all) if (!used.contains(r.activityInfo.packageName)) rest.add(r);
            java.text.Collator col = java.text.Collator.getInstance();
            java.util.Map<ResolveInfo, String> labels = new java.util.HashMap<>();
            for (ResolveInfo r : rest) labels.put(r, String.valueOf(r.loadLabel(pm)));
            rest.sort((x, y) -> col.compare(labels.get(x), labels.get(y)));
            first.addAll(rest);
            List<App> g = new ArrayList<>();
            for (ResolveInfo r : first) {
                if (g.size() >= 12) break;
                try { g.add(new App(labels.containsKey(r) ? labels.get(r) : String.valueOf(r.loadLabel(pm)), bmp(r.loadIcon(pm), px))); }
                catch (Throwable ignored) { }
            }
            grid = g;
        }

        private static Bitmap bmp(Drawable d, int px) {
            Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            d.setBounds(0, 0, px, px);
            d.draw(c);
            return b;
        }
    }
}
