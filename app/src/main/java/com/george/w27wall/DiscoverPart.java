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
    Lib.Item peekNext() {return Store.upcoming(this);}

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
        Lib.Item it = Lib.prepareNew(this, L.t("Находка · ") + topic);
        it.tag = "surprise";
        it.kept = false;
        try {
            Lib.Slot sa = importHit(it, a), sb = b != null ? importHit(it, b) : null;
            it.base = sa;
            if (sb == null) { it.cover = Smart.slotFor(this, it, sa, Store.COVER); it.inner = Smart.slotFor(this, it, sa, Store.INNER); }
            else {
                // более вытянутая по высоте — на узкий внешний экран
                boolean aTaller = sa.h / (float) Math.max(1, sa.w) >= sb.h / (float) Math.max(1, sb.w);
                it.cover = Smart.slotFor(this, it, aTaller ? sa : sb, Store.COVER);
                it.inner = Smart.slotFor(this, it, aTaller ? sb : sa, Store.INNER);
            }
            MediaImport.savePrepared(this, it);
            if (clean) cleanSurprises(it.id);
            return it;
        } finally { ImportFiles.discard(it.staging); }
    }

    /** Неоставленные сюрпризы не копятся: хранятся три последних, стоящие на экранах не трогаем. */
    void cleanSurprises(String keepId) {
        String c = prefs.getString(Store.activeKey(Store.COVER), ""), in = prefs.getString(Store.activeKey(Store.INNER), "");
        int n = 0;
        for (Lib.Item x : Lib.all(this)) {
            if (x.kept || !"surprise".equals(x.tag) || x.id.equals(keepId)) continue;
            if (++n > 2 && !x.id.equals(c) && !x.id.equals(in)) Lib.delete(this, x.id);
        }
    }

    Lib.Slot importHit(Lib.Item it, Sources.Hit h) throws Exception {
        java.io.File f = new java.io.File(it.staging, "download.tmp");
        Catalog.download(h.full, f, null);
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            return Lib.importStream(this, it, in, h.video, h.video ? "mp4" : "jpg");
        } finally { f.delete(); }
    }

    // ---------- «Экраны»: подборка дня ----------

    static Sources.Hit dailyHit;
    static String dailyHitKey;

    /**
     * Подборка дня: по дням чередуются источники — наш каталог, лучшее за сутки на Wallhaven
     * и видео «выбор редакции» Pixabay (если есть ключ). Выбор стабилен в течение дня.
     */
    View dailyCard() {
        boolean innerHere = Store.INNER.equals(here);
        LinearLayout c = Glass.card(this);
        int inset = dp(12);
        c.setPadding(inset,0,inset,inset);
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
        head.setPadding(dp(4),dp(4),dp(4),dp(4));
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
            rfBox.setEnabled(false);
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
        head.addView(rfBox, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView src = Glass.text(this, kind == 0 ? "Fold Flow 2" : kind == 1 ? "Wallhaven" : "Pixabay", 12, Glass.TEXT_3, false);
        head.addView(src);
        c.addView(head);

        int side = dp(innerHere ? 48 : 20);
        int pw = getResources().getDisplayMetrics().widthPixels - 2 * (side + inset);
        int ph = Math.min(Math.round(pw * .52f),dp(innerHere?260:212));
        FrameLayout pv = new FrameLayout(this);
        pv.setBackgroundColor(0xFF0D0E11);
        // Keep the photo, scrim and controls inside one rounded viewport.
        Glass.roundClip(pv,dp(16));
        android.widget.ImageView img = new android.widget.ImageView(this);
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        pv.addView(img, new FrameLayout.LayoutParams(-1, -1));
        View shadow=new View(this);
        shadow.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0,0x77000000}));
        pv.addView(shadow,new FrameLayout.LayoutParams(-1,dp(76),Gravity.BOTTOM));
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
        TextView name=Glass.text(this,L.t("Загружаем…"),14,Glass.TEXT_2,false);
        name.setGravity(Gravity.CENTER);pv.addView(name,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
        Glass.press(pv);
        if(kind==0){
            LibraryPart host=(LibraryPart)this;
            java.util.function.Consumer<java.util.List<Collection.Pair>> show=allPairs->{
                java.util.List<Collection.Pair> list=Collection.cards(allPairs);
                if(isDestroyed()||isFinishing())return;
                if(list.isEmpty()){name.setText(Net.online(this)?L.t("Не удалось загрузить"):Net.offlineText());return;}
                Collection.Pair p=list.get(Math.floorMod(today+shift,list.size())).selected(this);
                boolean solo=Collection.portrait(this,p);
                name.setVisibility(View.GONE);badge.setVisibility(View.VISIBLE);
                badge.setText(p.cardTitle());badge.setSingleLine(true);badge.setMaxWidth(pw-dp(24));
                badge.setEllipsize(android.text.TextUtils.TruncateAt.END);
                Thumbs.collection(this,solo&&p.phoneThumb!=null?p.phoneThumb:p.thumb,img,pw);
                if(!solo)img.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                DownloadRing.add(pv,p);
                pv.setContentDescription(p.cardTitle());pv.setOnClickListener(v->host.pickCollection(p));
            };
            java.util.List<Collection.Pair> known=Collection.cached(this);
            if(!known.isEmpty())show.accept(known);
            else Bg.run(()->{
                java.util.List<Collection.Pair> fresh=Collection.load(this);
                runOnUiThread(()->show.accept(fresh));
            });
            return c;
        }

        FrameLayout play=Glass.circleOnPhoto(this,R.drawable.ic_play,44);
        android.graphics.drawable.GradientDrawable disc=new android.graphics.drawable.GradientDrawable();
        disc.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        disc.setColor(0x663E454C);disc.setStroke(dp(1),0x88FFFFFF);play.setBackground(disc);
        play.setContentDescription(L.t("Предпросмотр"));
        FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.BOTTOM|Gravity.END);
        pp.rightMargin=pp.bottomMargin=dp(12);pv.addView(play,pp);
        play.setVisibility(View.GONE);
        play.setOnClickListener(v->pv.performClick());
        boolean video = kind == 2;
        String dayKey = day + ":" + kind;
        java.util.function.Consumer<Sources.Hit> showHit = h -> {
            if (h == null) { name.setText(Net.online(this) ? L.t("Нет связи с ") + (video ? "Pixabay" : "Wallhaven") : Net.offlineText()); return; }
            name.setVisibility(View.GONE);
            pv.setContentDescription((h.credit==null?"":h.credit)+" "+h.w+"×"+h.h);
            play.setVisibility(video?View.VISIBLE:View.GONE);
            badge.setText(video ? L.t("Видео") + (h.h >= 2160 || h.w >= 3840 ? " · 4K" : h.h >= 1440 || h.w >= 2560 ? " · 2K" : " · HD")
                    : L.t("Картинка") + (h.w >= 3840 ? " · 4K" : h.w >= 2560 ? " · 2K" : ""));
            badge.setVisibility(View.VISIBLE);
            Thumbs.load(this, h.thumb, img, pw);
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
            if (h != null) { dailyHit = h; dailyHitKey = dayKey; }
            runOnUiThread(() -> showHit.accept(h));
        });
        return c;
    }

    /** Когда последний раз меняли обои: живые обои в этот момент перезапускают свои видеоплееры. */
    static long lastApplyAt;
    volatile boolean uiResumed;
    /** Скачать находку и открыть окно «Применить» (или обычное добавление в «Мои обои»). */
    void downloadAndOpen(Sources.Hit h, TextView progress, String name, String tag, boolean applyNow) {
        progress.setEnabled(false);
        String was = progress.getText().toString();
        Bg.run(() -> {
            java.io.File file = null;
            String error = null;
            try { file = MediaImport.download(this, h.full, p -> runOnUiThread(() -> progress.setText(p + "%"))); }
            catch (Exception ex) { if (ex instanceof ImportFiles.Failure) error = MediaImport.message(ex); }
            java.io.File f = file;
            String failure = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) { if (f != null) f.delete(); return; }
                progress.setEnabled(true);
                progress.setText(f != null ? was : L.t("Повторить"));
                if (f != null) importFile(f.getName(), applyNow, name, tag);
                else if (failure != null) Toast.makeText(this, failure, Toast.LENGTH_LONG).show();
            });
        });
    }
}
