package com.george.w27wall;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Генерация обоев через наш сервер (Google Cloud Run → Nano Banana).
 * Ключа в приложении нет: сервер сам считает генерации устройства и проверяет страну.
 * Адрес сервера и список «Идей» лежат на сервере обновлений — их можно менять без нового APK.
 */
final class Ai {

    static final String DEFAULT_SERVER = "https://foldflow-afrdll2d7q-ew.a.run.app";
    static final String CONFIG_URL = Updater.BASE + "ai_ideas/ideas.json";

    static final String[] STYLE_L = {L.t("Без стиля"), L.t("Фото"), L.t("Арт"), L.t("Аниме"), "3D", L.t("Минимализм"), L.t("Неон"), L.t("Акварель"), L.t("Космос")};
    static final String[] STYLE_V = {"",
            "photorealistic, professional photography, natural light, high detail",
            "digital painting, concept art, rich colors, painterly",
            "anime style illustration, clean lineart, vibrant",
            "3d render, soft studio lighting, glossy materials",
            "minimalist, clean composition, lots of negative space, soft gradients",
            "neon glow, cyberpunk, dark background, vivid neon lights",
            "watercolor painting, soft paper texture, delicate washes",
            "deep space, nebula, stars, cinematic cosmic scene"};

    /** Под какой экран: 0 внутренний, 1 внешний, 2 пара (две генерации). На обычном телефоне — всегда «экран». */
    static final String[] SHAPE_L = {L.t("Внутренний"), L.t("Внешний"), L.t("Пара")};

    static String withStyle(String user, int style) {
        String s = user.trim();
        return style > 0 && style < STYLE_V.length ? s + ". Style: " + STYLE_V[style] : s;
    }

    /** Ближайшая к экрану пропорция из тех, что понимает модель. */
    static String aspectFor(Context c, String screen) {
        float r = Store.aspect(c, screen);                       // ширина / высота
        String[] names = {"9:16", "2:3", "3:4", "4:5", "1:1", "5:4", "4:3"};
        float[] vals = {9 / 16f, 2 / 3f, 3 / 4f, 4 / 5f, 1f, 5 / 4f, 4 / 3f};
        int best = 0;
        for (int i = 1; i < vals.length; i++)
            if (Math.abs(Math.log(vals[i] / r)) < Math.abs(Math.log(vals[best] / r))) best = i;
        return names[best];
    }

    // ---------------------------------------------------------------- устройство и настройки

    static String uid(Context c) {
        SharedPreferences p = Store.prefs(c);
        String u = p.getString("ai_uid", "");
        if (u.length() >= 16) return u;
        String abc = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        java.security.SecureRandom r = new java.security.SecureRandom();
        StringBuilder b = new StringBuilder("ff_");
        for (int i = 0; i < 21; i++) b.append(abc.charAt(r.nextInt(abc.length())));
        u = b.toString();
        p.edit().putString("ai_uid", u).apply();
        return u;
    }

    static String server(Context c) {
        String s = Store.prefs(c).getString("ai_server", "");
        return s.startsWith("https://") ? s : DEFAULT_SERVER;
    }

    static final class Idea {
        final String title, prompt, img;
        Idea(String t, String p, String i) { title = t; prompt = p; img = i; }
    }

    /** Идеи и адрес сервера. Сначала из памяти, обновляются в фоне. */
    static List<Idea> ideas(Context c) {
        List<Idea> out = new ArrayList<>();
        try {
            JSONObject o = new JSONObject(Store.prefs(c).getString("ff2_ai_config", "{}"));
            JSONArray a = o.optJSONArray("ideas");
            for (int i = 0; a != null && i < a.length(); i++) {
                JSONObject x = a.getJSONObject(i);
                String img = x.optString("img");
                boolean ru = L.russian();
                String title = ru ? x.optString("title") : x.optString("title_en", x.optString("title"));
                String prompt = ru ? x.optString("prompt") : x.optString("prompt_en", x.optString("prompt"));
                out.add(new Idea(title, prompt, img.startsWith("http") ? img : Updater.BASE + img));
            }
        } catch (Throwable ignored) { }
        return out;
    }

    /** Скачать свежие идеи/адрес. true — что-то поменялось. */
    static boolean refreshConfig(Context c) {
        try {
            HttpURLConnection con = (HttpURLConnection) new URL(CONFIG_URL + "?t=" + System.currentTimeMillis() / 600_000).openConnection();
            con.setConnectTimeout(10_000);
            con.setReadTimeout(15_000);
            if (con.getResponseCode() != 200) return false;
            String body = readAll(con.getInputStream());
            JSONObject o = new JSONObject(body);
            SharedPreferences p = Store.prefs(c);
            boolean changed = !body.equals(p.getString("ff2_ai_config", ""));
            SharedPreferences.Editor e = p.edit().putString("ff2_ai_config", body);
            String srv = o.optString("server", "");
            if (srv.startsWith("https://")) e.putString("ai_server", srv);
            e.apply();
            return changed;
        } catch (Throwable e) { return false; }
    }

    // ---------------------------------------------------------------- запросы

    static final class Status {
        final boolean regionOk; final int credits;
        boolean owner;                        // режим владельца: без списаний, видны траты месяца
        int monthImages; double monthEur, lastEur, capEur, perImage; String month = "";
        double balanceEur = -1, sinceEur; long balanceAt; int sinceImages;   // сверка с остатком кредита Google
        Status(boolean r, int c) { regionOk = r; credits = c; }
    }

    /** Ошибка сервера: code — HTTP-код, reason — короткое слово из ответа (region, no_credits, blocked…). */
    static final class AiErr extends Exception {
        final int code; final String reason; final int credits;
        AiErr(int code, String reason, int credits) { super(reason); this.code = code; this.reason = reason; this.credits = credits; }
    }

    /** Запасные варианты адреса (на случай опечатки l/1 в адресе по умолчанию): первый ответивший запоминается. */
    private static final String[] FALLBACK = {
            "https://foldflow-afrdll2d7q-ew.a.run.app", "https://foldflow-afrd112d7q-ew.a.run.app",
            "https://foldflow-afrdl12d7q-ew.a.run.app", "https://foldflow-afrd1l2d7q-ew.a.run.app"};

    static Status status(Context c) throws Exception {
        HttpURLConnection con = open(server(c) + "/v1/status?uid=" + uid(c));
        int code = con.getResponseCode();
        if (code == 404 && !Store.prefs(c).contains("ai_server")) {
            for (String f : FALLBACK) {
                HttpURLConnection t = open(f + "/v1/status?uid=" + uid(c));
                if (t.getResponseCode() == 200) {
                    Store.prefs(c).edit().putString("ai_server", f).apply();
                    con = t; code = 200;
                    break;
                }
            }
        }
        if (code != 200) throw new AiErr(code, "server", -1);
        JSONObject o = new JSONObject(readAll(con.getInputStream()));
        Status s = new Status(o.optBoolean("region_ok", true), o.optInt("credits", 0));
        s.owner = o.optBoolean("owner", false);
        JSONObject sp = o.optJSONObject("spend");
        if (sp != null) {
            s.month = sp.optString("month", "");
            s.monthImages = sp.optInt("images", 0);
            s.monthEur = sp.optDouble("eur", 0);
            s.lastEur = sp.optDouble("last", 0);
            s.capEur = sp.optDouble("cap", 5);
            s.perImage = sp.optDouble("per_image", 0.039);
            org.json.JSONObject b = sp.optJSONObject("balance");
            if (b != null) {
                s.balanceEur = b.optDouble("eur", -1);
                s.balanceAt = b.optLong("at", 0);
                s.sinceEur = b.optDouble("since", 0);
                s.sinceImages = b.optInt("since_images", 0);
            }
        }
        Store.prefs(c).edit().putInt("ai_credits", s.credits).apply();
        return s;
    }

    /**
     * Одна генерация. mode: "text" — по описанию, "edit" — изменить фото, "pair" — вторая половина пары по образцу.
     * Возвращает остаток генераций; картинка — в out.
     */
    static int generate(Context c, String prompt, String aspect, String mode, String imageB64, File out) throws Exception {
        JSONObject body = new JSONObject();
        body.put("uid", uid(c));
        body.put("prompt", prompt);
        body.put("aspect", aspect);
        body.put("size", "2K");
        body.put("mode", mode);
        if (imageB64 != null) body.put("image", imageB64);
        HttpURLConnection con = open(server(c) + "/v1/generate");
        con.setRequestMethod("POST");
        con.setDoOutput(true);
        con.setReadTimeout(180_000);
        con.setRequestProperty("Content-Type", "application/json");
        byte[] raw = body.toString().getBytes("UTF-8");
        con.setFixedLengthStreamingMode(raw.length);
        try (OutputStream os = con.getOutputStream()) { os.write(raw); }
        int code = con.getResponseCode();
        if (code != 200) {
            String reason = "server"; int credits = -1;
            try {
                JSONObject e = new JSONObject(readAll(con.getErrorStream()));
                reason = e.optString("error", reason);
                credits = e.optInt("credits", -1);
            } catch (Throwable ignored) { }
            if (credits >= 0) Store.prefs(c).edit().putInt("ai_credits", credits).apply();
            throw new AiErr(code, reason, credits);
        }
        File tmp = new File(out.getPath() + ".part");
        try (InputStream in = con.getInputStream(); OutputStream os = new FileOutputStream(tmp)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        }
        if (!tmp.renameTo(out)) throw new Exception(L.t("не удалось сохранить файл"));
        int left = -1;
        try { left = Integer.parseInt(con.getHeaderField("X-Credits")); } catch (Throwable ignored) { }
        if (left >= 0) Store.prefs(c).edit().putInt("ai_credits", left).apply();
        return left;
    }

    /** Понятный текст ошибки. */
    /** Предел длины описания; на сервере тот же (server/index.js). */
    static final int MAX_PROMPT = 5000;

    static String explain(Throwable t) {
        if (!(t instanceof AiErr)) return L.t("Нет связи с сервером. Проверьте интернет и попробуйте ещё раз.");
        AiErr e = (AiErr) t;
        switch (e.reason) {
            case "region": return L.t("ИИ-генерация недоступна в вашем регионе.");
            case "no_credits": return L.t("Генерации закончились.");
            case "daily_cap": return L.t("Сервис сегодня перегружен. Попробуйте завтра — генерация не списана.");
            case "blocked": return L.t("Google не стал рисовать по этому описанию. Сформулируйте иначе — генерация не списана.");
            case "busy": return L.t("Сервис занят. Подождите минуту — генерация не списана.");
            case "too_fast": return L.t("Слишком часто. Подождите пару секунд.");
            case "gen_failed": return L.t("Не получилось нарисовать. Попробуйте ещё раз — генерация не списана.");
            case "not_configured": return L.t("Сервер ещё не настроен.");
            case "bad_prompt": return L.t("Описание слишком длинное для сервера. Сократите его — генерация не списана.");
            default: return L.t("Ошибка сервера (") + e.code + L.t("). Попробуйте позже.");
        }
    }

    /** Картинка → base64 JPEG не больше maxSide по длинной стороне (для отправки на сервер). */
    static String jpegB64(Bitmap b, int maxSide) {
        float k = Math.min(1f, maxSide / (float) Math.max(b.getWidth(), b.getHeight()));
        Bitmap s = k < 1f ? Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true) : b;
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        s.compress(Bitmap.CompressFormat.JPEG, 88, bo);
        if (s != b) s.recycle();
        return android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(15_000);
        con.setReadTimeout(30_000);
        return con;
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    // ---------------------------------------------------------------- недавние

    /** Папка недавних результатов: в каждой — inner.jpg и/или cover.jpg и meta.json. Хранятся 12 последних. */
    static File recentDir(Context c) { File d = new File(c.getFilesDir(), "ai_recent"); d.mkdirs(); return d; }

    static List<File> recent(Context c) {
        File[] fs = recentDir(c).listFiles(File::isDirectory);
        List<File> out = new ArrayList<>();
        if (fs == null) return out;
        java.util.Arrays.sort(fs, (x, y) -> y.getName().compareTo(x.getName()));
        for (int i = 0; i < fs.length; i++) {
            if (i < 12) out.add(fs[i]);
            else deleteDir(fs[i]);
        }
        return out;
    }

    static void deleteDir(File d) {
        File[] fs = d.listFiles();
        if (fs != null) for (File f : fs) f.delete();
        d.delete();
    }

    private Ai() { }
}
