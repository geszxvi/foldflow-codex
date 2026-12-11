package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.util.List;

/** «Мои обои», верхняя часть: расписание, «Недавно стояли», «Удиви меня», подборка дня. */
abstract class DiscoverPart extends ScreensPart {

    // ---------- «Экраны»: расписание ----------

    View rotateCard() {
        // одна строка: что дальше и когда + круглая кнопка «сменить сейчас»
        LinearLayout c = Glass.card(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(14), dp(10), dp(10), dp(10));
        long every = Long.parseLong(prefs.getString(Store.SYS_ROTATE_EVERY, "24")) * 3600_000L;
        long left = Math.max(0, prefs.getLong(Store.KEY_ROTATED_AT, System.currentTimeMillis()) + every - System.currentTimeMillis());
        long h = left / 3600_000L, m = left / 60_000L % 60;
        Lib.Item nx = peekNext();
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView k = caps(L.t("СМЕНА ПО РАСПИСАНИЮ"));
        k.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 10);
        tx.addView(k);
        TextView t = Glass.text(this, (nx == null ? L.t("Добавьте ещё обои") : L.t("Дальше: ") + nx.shown(this))
                + " · " + (h > 0 ? h + L.t(" ч ") : "") + m + L.t(" мин"), 13, Glass.WHITE, false);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setPadding(0, dp(3), 0, 0);
        tx.addView(t);
        c.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        View now = Glass.circle(this, R.drawable.ic_refresh, 40);
        now.setContentDescription(L.t("Сменить сейчас"));
        now.setOnClickListener(v -> {
            Lib.Item it = Store.next(this);
            if (it != null) Toast.makeText(this, L.t("Поставлены «") + it.shown(this) + "»", Toast.LENGTH_SHORT).show();
            build();
        });
        c.addView(now);
        return c;
    }

    /** Те же правила, что у Store.next, но без смены — только узнать, что будет дальше. */
    Lib.Item peekNext() {
        List<Lib.Item> all = Lib.all(this);
        if (all.size() < 2) return null;
        String cur = prefs.getString(Store.activeKey(Store.INNER), prefs.getString(Store.activeKey(Store.COVER), null));
        int i = 0;
        for (int k = 0; k < all.size(); k++) if (all.get(k).id.equals(cur)) i = k;
        for (int step = 1; step <= all.size(); step++) {
            Lib.Item it = all.get((i + step) % all.size());
            if (it.pair() || step == all.size()) return it;
        }
        return null;
    }

    // ---------- «Экраны»: недавние и «Удиви меня» ----------

    View recentStrip() {
        List<Lib.Item> lib = Lib.all(this);
        List<Lib.Item> all = new java.util.ArrayList<>();
        for (String id : Store.history(this)) for (Lib.Item x : lib) if (x.id.equals(id) && (x.cover != null || x.inner != null)) all.add(x);
        if (all.isEmpty()) {                   // истории ещё нет — покажем последние добавленные
            for (Lib.Item x : lib) if (x.kept && (x.cover != null || x.inner != null)) all.add(x);
            all.sort((a, b) -> Long.compare(b.created, a.created));
        }
        if (all.isEmpty()) return null;
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = caps(L.t("НЕДАВНО"));
        t.setPadding(dp(4), 0, 0, 0);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        {
            LinearLayout surprise = new LinearLayout(this);
            surprise.setGravity(Gravity.CENTER_VERTICAL);
            surprise.setPadding(dp(10), dp(5), dp(12), dp(5));
            surprise.setBackground(Glass.chrome(this, dp(18), false));
            surprise.addView(Glass.icon(this, R.drawable.ic_shuffle, 16));
            TextView st = Glass.text(this, L.t("Удиви меня"), 12, Glass.WHITE, false);
            st.setPadding(dp(8), 0, 0, 0);
            surprise.addView(st);
            surprise.setClickable(true);
            Glass.press(surprise);
            surprise.setOnClickListener(v -> surpriseMe());
            head.addView(surprise);
        }
        c.addView(head);
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        LinearLayout strip = new LinearLayout(this);
        int th = dp(64);
        String curC = prefs.getString(Store.activeKey(Store.COVER), null), curI = prefs.getString(Store.activeKey(Store.INNER), null);
        for (int i = 0; i < Math.min(8, all.size()); i++) {
            Lib.Item it = all.get(i);
            boolean active = it.id.equals(curC) || it.id.equals(curI);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(6), dp(6), dp(6), dp(6));
            card.setBackground(Glass.chrome(this, dp(16), active));
            LinearLayout pics = new LinearLayout(this);
            if (it.cover != null) {
                int tw = Math.round(th * Store.aspect(this, Store.COVER));
                pics.addView(thumb(it, it.cover, Store.COVER, tw, th), new LinearLayout.LayoutParams(tw, th));
            }
            if (it.inner != null) {
                int tw = Math.round(th * Store.aspect(this, Store.INNER));
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(tw, th);
                if (it.cover != null) l.leftMargin = dp(3);
                pics.addView(thumb(it, it.inner, Store.INNER, tw, th), l);
            }
            card.addView(pics);
            card.setClickable(true);
            Glass.press(card);
            card.setOnClickListener(v -> applyAny(it));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) cl.leftMargin = dp(8);
            card.setContentDescription(it.shown(this));
            card.setOnLongClickListener(v -> { Toast.makeText(this, it.shown(this), Toast.LENGTH_SHORT).show(); return true; });
            strip.addView(card, cl);
        }
        hs.addView(strip);
        c.addView(hs, lp(10));
        return c;
    }

    /** Окно «Применить» для обоев из «Моих обоев». */
    void openApply(String id) {
        Intent x = new Intent(this, ApplyActivity.class);
        x.putExtra("item", id);
        startActivityForResult(x, REQ_APPLY_ITEM);
    }

    void applyAny(Lib.Item it) {
        if (it.pair()) apply(it, Store.COVER, Store.INNER);
        else apply(it, it.cover != null ? Store.COVER : Store.INNER);
    }

    /** Красивые «обойные» темы — из них «Удиви меня» выбирает случайную. */
    static final String[] SURPRISE = {"aurora", "nebula", "ocean waves", "mountains fog", "abstract fluid",
            "minimalist", "night city", "forest mist", "liquid gradient", "dark abstract", "space planet", "desert dunes",
            "waterfall", "northern lights", "ink in water", "glass 3d", "neon", "clouds sunset", "macro water drops", "galaxy"};

    /**
     * «Удиви меня»: случайная красивая тема → Wallhaven (или видео Pixabay, если есть ключ).
     * Иногда одна картинка на оба экрана, чаще — пара разных, но из одной темы и с общими цветами.
     */
    void surpriseMe() {
        if (!Net.online(this)) { Toast.makeText(this, Net.offlineText(), Toast.LENGTH_LONG).show(); return; }
        SurpriseDeck.open(this);                         // карточки со свайпом: вправо — оставить, влево — мимо
    }

    /** Найти и скачать сюрприз (в фоне). Ещё не применён и не оставлен — исчезнет, если не сохранить. */
    Lib.Item findSurprise() throws Exception { return findSurprise(true); }

    /** clean = false — для карточек: показанные сюрпризы удалять нельзя, колода чистит сама. */
    Lib.Item findSurprise(boolean clean) throws Exception {
        String topic = SURPRISE[(int) (Math.random() * SURPRISE.length)];
        String key = prefs.getString("pixabay_key", "");
        boolean video = !key.isEmpty() && Math.random() < 0.5;
        boolean pair = Math.random() < 0.65;
        java.util.List<Sources.Hit> hits;
        if (video) {
            Filters.Set_ f = Filters.pixabayVideos();
            f.val.put("editors", "true");
            f.val.put("res", "1920");
            hits = Sources.pixabay(key, topic, true, 1, f).hits;
            if (hits.size() < 2) { f.val.put("editors", ""); hits = Sources.pixabay(key, topic, true, 1, f).hits; }
        } else {
            Filters.Set_ f = Filters.wallhaven();
            f.val.put("sort", "relevance");
            f.val.put("res", "2560");
            f.val.put("cats", "g");
            hits = Sources.wallhaven(topic, 1 + (int) (Math.random() * 2), f).hits;
            if (hits.size() < 2) hits = Sources.wallhaven(topic, 1, f).hits;
        }
        if (hits.isEmpty()) throw new IllegalStateException(L.t("ничего не нашлось"));
        java.util.List<Sources.Hit> top = new java.util.ArrayList<>(hits.subList(0, Math.min(16, hits.size())));
        Sources.Hit a = top.remove((int) (Math.random() * top.size()));
        Sources.Hit b = null;
        if (pair && !top.isEmpty()) {
            // вторая — с общими основными цветами, чтобы пара смотрелась вместе
            java.util.List<Sources.Hit> match = new java.util.ArrayList<>();
            for (Sources.Hit x : top) {
                int common = 0;
                for (String c1 : a.colors) for (String c2 : x.colors) if (c1.equalsIgnoreCase(c2)) common++;
                if (common >= 2 || (a.colors.length == 0 && x.colors.length == 0)) match.add(x);
            }
            if (match.isEmpty()) for (Sources.Hit x : top) {
                for (String c1 : a.colors) for (String c2 : x.colors) if (c1.equalsIgnoreCase(c2) && !match.contains(x)) match.add(x);
            }
            if (!match.isEmpty()) b = match.get((int) (Math.random() * match.size()));
        }
        Lib.Item it = Lib.newItem(L.t("Находка · ") + topic);
        it.tag = "surprise";
        it.kept = false;
        Lib.Slot sa = importHit(it, a), sb = b != null ? importHit(it, b) : null;
        it.base = sa;
        if (sb == null) { it.cover = Smart.slotFor(this, it, sa, Store.COVER); it.inner = Smart.slotFor(this, it, sa, Store.INNER); }
        else {
            // более вытянутая по высоте — на узкий внешний экран
            boolean aTaller = sa.h / (float) Math.max(1, sa.w) >= sb.h / (float) Math.max(1, sb.w);
            it.cover = Smart.slotFor(this, it, aTaller ? sa : sb, Store.COVER);
            it.inner = Smart.slotFor(this, it, aTaller ? sb : sa, Store.INNER);
        }
        Lib.put(this, it);
        if (clean) cleanSurprises(it.id);
        return it;
    }

    /** Неоставленные сюрпризы не копятся: хранятся три последних, стоящие на экранах не трогаем. */
    void cleanSurprises(String keepId) {
        String c = prefs.getString(Store.activeKey(Store.COVER), ""), in = prefs.getString(Store.activeKey(Store.INNER), "");
        int n = 0;
        for (Lib.Item x : Lib.all(this)) {
            if (x.kept || x.id.equals(keepId)) continue;
            if (++n > 2 && !x.id.equals(c) && !x.id.equals(in)) Lib.delete(this, x.id);
        }
    }

    Lib.Slot importHit(Lib.Item it, Sources.Hit h) throws Exception {
        java.io.File f = new java.io.File(getCacheDir(), "surprise_" + Math.abs(h.id.hashCode()) + (h.video ? ".mp4" : ".jpg"));
        Catalog.download(h.full, f, null);
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            return Lib.importStream(this, it, in, h.video, h.video ? "mp4" : "jpg");
        } finally { f.delete(); }
    }

    // ---------- «Экраны»: подборка дня ----------

    static java.util.List<Catalog.Entry> dailyCache;
    static Sources.Hit dailyHit;
    static String dailyHitKey;
    static long dailyAt;

    /**
     * Подборка дня: по дням чередуются источники — наш каталог, лучшее за сутки на Wallhaven
     * и видео «выбор редакции» Pixabay (если есть ключ). Выбор стабилен в течение дня.
     */
    View dailyCard() {
        // Крупная карточка: превью на всю ширину (видео играет без звука), название, автор, тип и размер, две кнопки
        boolean innerHere = Store.INNER.equals(here);
        LinearLayout c = Glass.card(this);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        int today = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR);
        // ↻ сдвигает подборку: другой источник и другой выбор, до конца дня
        int shift = prefs.getInt("daily_shift_" + today, 0);
        int day = today + shift * 7;
        String pxKey = prefs.getString("pixabay_key", "");
        int kind = (today + shift) % 3;                      // 0 — наш каталог, 1 — Wallhaven, 2 — Pixabay
        if (kind == 2 && pxKey.isEmpty()) kind = 1;
        if (kind == 1 && !prefs.getBoolean(Store.DEV_SOURCES, false)) kind = pxKey.isEmpty() ? 0 : 2;   // Wallhaven — только в версии разработчика

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView k = Glass.text(this, L.t("Подборка дня"), 17, Glass.WHITE, false);
        head.addView(k, new LinearLayout.LayoutParams(0, -2, 1f));
        // маленькая ↻ слева от названия источника — следующая подборка
        android.widget.ImageView rf = Glass.icon(this, R.drawable.ic_refresh, 18);
        rf.setAlpha(0.8f);
        FrameLayout rfBox = new FrameLayout(this);
        rfBox.addView(rf, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        rfBox.setClickable(true);
        rfBox.setContentDescription(L.t("Обновить"));
        rfBox.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            rf.animate().rotationBy(360f).setDuration(600).setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
            prefs.edit().putInt("daily_shift_" + today, shift + 1).apply();
            dailyHit = null;
            dailyHitKey = null;
            android.view.ViewGroup parent = (android.view.ViewGroup) c.getParent();
            if (parent == null) return;
            int at = parent.indexOfChild(c);
            View fresh = dailyCard();
            fresh.setAlpha(0f);
            fresh.setLayoutParams(c.getLayoutParams());
            c.animate().alpha(0f).setDuration(160).withEndAction(() -> {
                parent.removeView(c);
                parent.addView(fresh, at);
                fresh.animate().alpha(1f).setDuration(260).start();
            }).start();
        });
        head.addView(rfBox, new LinearLayout.LayoutParams(dp(36), dp(36)));
        TextView src = Glass.text(this, kind == 0 ? "Fold Flow 2" : kind == 1 ? "Wallhaven" : "Pixabay", 12, Glass.TEXT_3, false);
        head.addView(src);
        c.addView(head);

        int side = dp(innerHere ? 48 : 20);
        int pw = getResources().getDisplayMetrics().widthPixels - 2 * side - dp(28);
        int ph = Math.min(Math.round(pw * 0.5f), dp(innerHere ? 240 : 200));
        FrameLayout pv = new FrameLayout(this);
        pv.setBackground(Glass.chrome(this, dp(18), false));
        Glass.roundClip(pv, dp(18));
        android.widget.ImageView img = new android.widget.ImageView(this);
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        pv.addView(img, new FrameLayout.LayoutParams(-1, -1));
        TextView badge = Glass.text(this, "", 11, Glass.WHITE, false);
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(0x99000000);
        bg.setStroke(dp(1), 0x40FFFFFF);
        badge.setBackground(bg);
        badge.setVisibility(View.GONE);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        bl.leftMargin = bl.bottomMargin = dp(10);
        pv.addView(badge, bl);
        c.addView(pv, new LinearLayout.LayoutParams(-1, ph));
        ((LinearLayout.LayoutParams) pv.getLayoutParams()).topMargin = dp(12);

        LinearLayout foot = new LinearLayout(this);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView name = Glass.text(this, L.t("Загружаем…"), 15, Glass.WHITE, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        txt.addView(name);
        TextView meta = Glass.text(this, "", 12, Glass.TEXT_2, false);
        meta.setSingleLine(true);
        meta.setEllipsize(android.text.TextUtils.TruncateAt.END);
        meta.setPadding(0, dp(2), 0, 0);
        txt.addView(meta);
        // на узком внешнем экране кнопки — отдельной строкой во всю ширину
        boolean narrow = !innerHere;
        if (narrow) foot.setOrientation(LinearLayout.VERTICAL);
        foot.addView(txt, narrow ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout row = new LinearLayout(this);
        TextView look = Filters.chip(this, L.t("Посмотреть"));
        TextView go = Filters.chip(this, L.t("Применить"));
        Filters.setOn(this, go, true);
        row.addView(look, narrow ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams gl = narrow ? new LinearLayout.LayoutParams(0, -2, 1f) : new LinearLayout.LayoutParams(-2, -2);
        gl.leftMargin = dp(8);
        row.addView(go, gl);
        row.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams rwl = new LinearLayout.LayoutParams(narrow ? -1 : -2, -2);
        if (narrow) rwl.topMargin = dp(12);
        // кнопок нет: нажатие на картинку открывает её целиком, там — «Применить»
        c.addView(foot, lp(12));
        Glass.press(pv);

        if (kind == 0) {
            java.util.function.Consumer<java.util.List<Catalog.Entry>> show = list -> {
                if (list == null || list.isEmpty()) { name.setText(Net.online(this) ? L.t("Нет связи с каталогом") : Net.offlineText()); return; }
                Catalog.Entry e = list.get(day % list.size());
                name.setText(e.name);
                meta.setText(e.desc != null && !e.desc.isEmpty() ? e.desc : L.t("Пара для двух экранов"));
                badge.setText(L.t("Пара"));
                badge.setVisibility(View.VISIBLE);
                if (e.thumb != null) Thumbs.load(this, e.thumb, img, pw);
                // нажатие: скачать пару и открыть окно «Применить» (предпросмотр на двух экранах)
                boolean[] busy = {false};
                pv.setOnClickListener(v -> {
                    if (busy[0]) return;
                    String got = prefs.getString("catalog_got_" + e.id, null);
                    if (got != null && Lib.get(this, got) != null) { openApply(got); return; }
                    busy[0] = true;
                    String was = badge.getText().toString();
                    badge.setText("0%");
                    Bg.run(() -> {
                        Lib.Item it = null;
                        try { it = Catalog.install(this, e, p -> runOnUiThread(() -> badge.setText(p + "%"))); }
                        catch (Throwable ex) { Store.log(this, L.t("подборка дня: ") + ex.getMessage()); }
                        Lib.Item fit = it;
                        runOnUiThread(() -> {
                            busy[0] = false;
                            badge.setText(was);
                            if (fit == null) { Toast.makeText(this, L.t("Не удалось скачать — попробуйте ещё раз"), Toast.LENGTH_SHORT).show(); return; }
                            fit.tag = "catalog";
                            Lib.put(this, fit);
                            prefs.edit().putString("catalog_got_" + e.id, fit.id).apply();
                            openApply(fit.id);
                        });
                    });
                });
            };
            if (dailyCache != null && System.currentTimeMillis() - dailyAt < 3600_000L) show.accept(dailyCache);
            else Bg.run(() -> {
                java.util.List<Catalog.Entry> l = null;
                try { l = Catalog.fetch(); } catch (Throwable ignored) { }
                java.util.List<Catalog.Entry> fl = l;
                if (fl != null) { dailyCache = fl; dailyAt = System.currentTimeMillis(); }
                runOnUiThread(() -> show.accept(fl));
            });
            return c;
        }

        boolean video = kind == 2;
        String dayKey = day + ":" + kind;
        java.util.function.Consumer<Sources.Hit> showHit = h -> {
            if (h == null) { name.setText(Net.online(this) ? L.t("Нет связи с ") + (video ? "Pixabay" : "Wallhaven") : Net.offlineText()); return; }
            name.setText(video ? L.t("Видео дня") : L.t("Лучшее за сутки"));
            String who = h.credit == null ? "" : h.credit.replace("Pixabay · ", "").replace("Wallhaven · ", "");
            String size = h.w > 0 && h.h > 0 ? h.w + "×" + h.h : "";
            meta.setText((who.isEmpty() ? "" : who + (size.isEmpty() ? "" : " · ")) + size);
            badge.setText(video ? L.t("Видео") + (h.h >= 2160 || h.w >= 3840 ? " · 4K" : h.h >= 1440 || h.w >= 2560 ? " · 2K" : " · HD")
                    : L.t("Картинка") + (h.w >= 3840 ? " · 4K" : h.w >= 2560 ? " · 2K" : ""));
            badge.setVisibility(View.VISIBLE);
            Thumbs.load(this, h.thumb, img, pw);
            if (video && h.preview != null && !h.preview.isEmpty()) livePreview(pv, img, h.preview);
            // прогресс скачивания — на значке карточки
            Runnable apply = () -> downloadAndOpen(h, badge, video ? L.t("Pixabay · видео дня") : L.t("Wallhaven · лучшее за сутки"),
                    video ? "pixabay" : "wallhaven", true);
            pv.setOnClickListener(v -> Viewer.show(this, h,
                    () -> downloadAndOpen(h, badge, video ? L.t("Pixabay · видео дня") : L.t("Wallhaven · лучшее за сутки"),
                            video ? "pixabay" : "wallhaven", false), apply, null));
        };
        if (dayKey.equals(dailyHitKey) && dailyHit != null) { showHit.accept(dailyHit); return c; }
        Bg.run(() -> {
            Sources.Hit hit = null;
            try {
                java.util.List<Sources.Hit> hits;
                if (video) {
                    Filters.Set_ f = Filters.pixabayVideos();
                    f.val.put("editors", "true");
                    f.val.put("order", "latest");
                    f.val.put("res", "1920");
                    hits = Sources.pixabay(pxKey, "", true, 1, f).hits;
                } else {
                    Filters.Set_ f = Filters.wallhaven();
                    f.val.put("sort", "toplist");
                    f.val.put("range", shift == 0 ? "1d" : "1w");   // при обновлении — шире выбор
                    f.val.put("res", "2560");
                    f.val.put("cats", "g");
                    hits = Sources.wallhaven("", 1, f).hits;
                }
                if (!hits.isEmpty()) hit = hits.get(Math.floorMod(day, Math.min(shift == 0 ? 8 : 24, hits.size())));
            } catch (Throwable e) { Store.log(this, L.t("подборка дня: ") + e.getMessage()); }
            Sources.Hit h = hit;
            if (h != null) { dailyHit = h; dailyHitKey = dayKey; if (h.video) prefetchPreview(h.preview); }
            runOnUiThread(() -> showHit.accept(h));
        });
        return c;
    }

    /** Живое превью: маленький ролик без звука по кругу поверх картинки; останавливается, когда карточка уходит с экрана. */
    /** Когда последний раз меняли обои: живые обои в этот момент перезапускают свои видеоплееры. */
    static long lastApplyAt;
    volatile boolean uiResumed;
    /** Один фоновый поток для превью: плеер создаётся, готовится и освобождается только в нём, по очереди. */
    static android.os.Handler previewH;

    static android.os.Handler previewHandler() {
        if (previewH == null) {
            android.os.HandlerThread t = new android.os.HandlerThread("daily-preview");
            t.start();
            previewH = new android.os.Handler(t.getLooper());
        }
        return previewH;
    }

    /** Маленький ролик превью хранится в кэше: со второго раза (и после подгрузки заранее) стартует мгновенно. */
    java.io.File previewFile(String url) {
        return new java.io.File(getCacheDir(), "daily_prev_" + Integer.toHexString(url.hashCode()) + ".mp4");
    }

    /** Подгрузить ролик превью заранее, в фоне, пока страница строится. */
    void prefetchPreview(String url) {
        if (url == null || url.isEmpty()) return;
        java.io.File f = previewFile(url);
        if (f.exists() && f.length() > 0) return;
        previewHandler().post(() -> {
            if (f.exists() && f.length() > 0) return;
            java.io.File tmp = new java.io.File(f.getPath() + ".part");
            try { Catalog.download(url, tmp, null); if (!tmp.renameTo(f)) tmp.delete(); } catch (Throwable e) { tmp.delete(); }
        });
    }

    void livePreview(FrameLayout box, android.widget.ImageView still, String url) {
        // Всё, что касается сети и плеера (подготовка и освобождение), — только в фоне:
        // release() во время загрузки ролика может надолго заблокировать поток, и приложение «не отвечает»
        android.view.TextureView tv = new android.view.TextureView(this);
        tv.setAlpha(0f);
        box.addView(tv, 1, new FrameLayout.LayoutParams(-1, -1));
        Object lock = new Object();
        android.media.MediaPlayer[] mp = {null};
        boolean[] gone = {false};
        tv.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture st, int w, int h) {
                gone[0] = false;
                android.view.Surface surf = new android.view.Surface(st);
                // Запускаем не сразу: сначала дать обоям спокойно перезапустить свои плееры после «Применить»,
                // и только пока приложение на экране
                long since = System.currentTimeMillis() - lastApplyAt;
                long wait = since < 3000 ? 3000 - since : 0;          // сразу; только сразу после «Применить» — чуть позже
                Runnable job = () -> {
                    if (!uiResumed) { synchronized (lock) { gone[0] = true; } return; }
                    android.media.MediaPlayer m = new android.media.MediaPlayer();
                    synchronized (lock) { if (gone[0]) { m.release(); return; } mp[0] = m; }
                    try {
                        m.setSurface(surf);
                        java.io.File local = previewFile(url);
                        m.setDataSource(local.exists() && local.length() > 0 ? local.getAbsolutePath() : url);
                        m.setLooping(true);
                        m.setVolume(0f, 0f);
                        m.prepare();
                        int vw = m.getVideoWidth(), vh = m.getVideoHeight();
                        boolean late;
                        synchronized (lock) { late = gone[0]; if (!late) m.start(); }
                        if (late) { try { m.release(); } catch (Throwable ignored) { } return; }   // страницу уже закрыли
                        runOnUiThread(() -> {
                            if (vw > 0 && vh > 0 && tv.getWidth() > 0) {        // обрезка по центру, как у картинки
                                float sc = Math.max(tv.getWidth() / (float) vw, tv.getHeight() / (float) vh);
                                android.graphics.Matrix mx = new android.graphics.Matrix();
                                mx.setScale(vw * sc / tv.getWidth(), vh * sc / tv.getHeight(), tv.getWidth() / 2f, tv.getHeight() / 2f);
                                tv.setTransform(mx);
                            }
                            tv.animate().alpha(1f).setDuration(400).start();
                        });
                    } catch (Throwable e) {
                        synchronized (lock) { if (mp[0] == m) mp[0] = null; }
                        try { m.release(); } catch (Throwable ignored) { }
                    }
                };
                if (wait == 0) previewHandler().post(job);
                else tv.postDelayed(() -> { synchronized (lock) { if (gone[0]) return; } previewHandler().post(job); }, wait);
            }
            @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture st, int w, int h) { }
            @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture st) {
                android.media.MediaPlayer m;
                synchronized (lock) { gone[0] = true; m = mp[0]; mp[0] = null; }
                tv.setAlpha(0f);
                // Сначала плеер отпускает поверхность, и только потом она уничтожается — в фоне и строго по очереди.
                // Раньше поверхность уничтожалась сразу, пока плеер ещё в неё писал: это могло подвесить отрисовку.
                previewHandler().post(() -> {
                    if (m != null) { try { m.setSurface(null); } catch (Throwable ignored) { } try { m.release(); } catch (Throwable ignored) { } }
                    try { st.release(); } catch (Throwable ignored) { }
                });
                return false;
            }
            @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture st) { }
        });
    }

    /** Скачать находку и открыть окно «Применить» (или обычное добавление в «Мои обои»). */
    void downloadAndOpen(Sources.Hit h, TextView progress, String name, String tag, boolean applyNow) {
        progress.setEnabled(false);
        String was = progress.getText().toString();
        Bg.run(() -> {
            java.io.File f = new java.io.File(getCacheDir(), "daily_" + Math.abs(h.id.hashCode()) + (h.video ? ".mp4" : ".jpg"));
            boolean ok;
            try { Catalog.download(h.full, f, p -> runOnUiThread(() -> progress.setText(p + "%"))); ok = true; }
            catch (Throwable e) { ok = false; Store.log(this, L.t("подборка дня: ") + e.getMessage()); }
            boolean fok = ok;
            runOnUiThread(() -> {
                progress.setEnabled(true);
                progress.setText(fok ? was : L.t("Повторить"));
                if (fok) importFile(f.getAbsolutePath(), h.video, applyNow, name, tag);
            });
        });
    }
}
