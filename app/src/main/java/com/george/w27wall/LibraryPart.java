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
import android.view.MotionEvent;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.util.List;

/** Вкладка «Мои обои»: история, подборка дня, «Удиви меня», фильтры, выбор, импорт. */
abstract class LibraryPart extends DiscoverPart {

    // ---------- «Мои обои» ----------

    static final String[] LIB_F_V = {"all", "pairs", "video", "image", "fav", "ai", "surprise"};
    static final String[] LIB_F_L = {L.t("Все"), L.t("Пары"), L.t("Видео"), L.t("Картинки"), L.t("Избранное"), L.t("ИИ"), L.t("Находки")};
    static final String[] LIB_S_V = {"new", "used", "name"};
    static final String[] LIB_S_L = {L.t("Новые"), L.t("Недавно стояли"), L.t("По названию")};
    final java.util.Set<String> selected = new java.util.LinkedHashSet<>();
    boolean selecting;

    boolean matches(Lib.Item it, String f) {
        Lib.Slot a = it.any();
        boolean video = a != null && a.video();
        switch (f) {
            case "pairs": return it.kept && it.pair();
            case "video": return it.kept && video;
            case "image": return it.kept && a != null && !video;
            case "fav": return it.fav;
            case "ai": return "ai".equals(it.tag);
            case "surprise": return "surprise".equals(it.tag);
            default: return it.kept;
        }
    }

    /** col — шапка, подборки и место; main — фильтры и сетка (на широком экране это правая колонка). */
    void buildLibrary(LinearLayout col, LinearLayout main, boolean inner) {
        boolean wide = main != col || libFill;
        List<Lib.Item> items = Lib.all(this);
        int kept = 0;
        for (Lib.Item x : items) if (x.kept) kept++;
        TextView sub = Glass.text(this, kept == 0 ? "" : kept + " " + plural(kept), 14, Glass.TEXT_2, false);
        sub.setPadding(0, dp(2), 0, 0);
        col.addView(sub);
        // Одна строка управления: фильтры слева, поиск и сортировка справа
        if(!Store.foldable(this)&&"pairs".equals(prefs.getString("lib_filter","all")))prefs.edit().putString("lib_filter","all").apply();
        String f = prefs.getString("lib_filter", "all"), so = prefs.getString("lib_sort", "new");
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        View find = Glass.circle(this, R.drawable.ic_search, 38);
        View sortB = Glass.circle(this, R.drawable.ic_sort, 38);
        sortB.setOnClickListener(v -> {
            String cur = prefs.getString("lib_sort", "new");
            String[] opts = new String[4];
            for (int i = 0; i < 3; i++) opts[i] = (LIB_S_V[i].equals(cur) ? "✓  " : "") + LIB_S_L[i];
            opts[3] = L.t("Отмена");
            Glass.sheet(this, L.t("Сортировка"), null, opts, i -> { if (i < 3) setLibFilter("lib_sort", LIB_S_V[i]); });
        });

        // Поиск по названию
        android.widget.EditText q = new android.widget.EditText(this);
        q.setSingleLine(true);
        q.setHint(L.t("Найти по названию"));
        q.setText(libQuery);
        q.setTextColor(Glass.WHITE);
        q.setHintTextColor(Glass.TEXT_3);
        q.setTextSize(15);
        q.setPadding(dp(16), dp(11), dp(16), dp(11));
        q.setBackground(Glass.chrome(this, dp(22), false));
        q.setVisibility(libQuery.isEmpty() ? View.GONE : View.VISIBLE);
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence x, int a, int b, int c) { }
            public void onTextChanged(CharSequence x, int a, int b, int c) { }
            public void afterTextChanged(android.text.Editable e) {
                libQuery = e.toString().trim();
                if (libGrid != null) { libGrid.removeAllViews(); fillGrid(Lib.all(LibraryPart.this),
                        prefs.getString("lib_filter", "all"), prefs.getString("lib_sort", "new")); }
            }
        });
        find.setOnClickListener(v -> {
            android.view.inputmethod.InputMethodManager im = getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (q.getVisibility() == View.VISIBLE) {
                q.setText("");
                q.setVisibility(View.GONE);
                im.hideSoftInputFromWindow(q.getWindowToken(), 0);
            } else {
                q.setVisibility(View.VISIBLE);
                q.requestFocus();
                im.showSoftInput(q, 0);
            }
        });
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        int total = 0;
        for (Lib.Item x : items) if (matches(x, "all")) total++;
        for (int i = 0; i < LIB_F_V.length; i++) {
            String v = LIB_F_V[i];
            if ("pairs".equals(v) && !Store.foldable(this)) continue;
            int n = 0;
            for (Lib.Item x : items) if (matches(x, v)) n++;
            // фильтр, где нечего выбирать (пусто или то же, что «Все»), не показываем
            if (!v.equals("all") && !v.equals(f) && (n == 0 || n == total)) continue;
            TextView ch = Filters.chip(this, LIB_F_L[i]);
            Filters.setOn(this, ch, v.equals(f));
            ch.setTag(v);
            ch.setOnClickListener(x -> setLibFilter("lib_filter", v));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            if (chips.getChildCount() > 0) cl.leftMargin = dp(8);
            chips.addView(ch, cl);
        }
        hs.addView(chips);
        if (chips.getChildCount() <= 1) hs.setVisibility(View.INVISIBLE);   // только «Все» — фильтры не нужны
        bar.addView(hs, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams fl = (LinearLayout.LayoutParams) find.getLayoutParams();
        fl.leftMargin = dp(10);
        bar.addView(find);
        LinearLayout.LayoutParams sl = (LinearLayout.LayoutParams) sortB.getLayoutParams();
        sl.leftMargin = dp(8);
        bar.addView(sortB);
        main.addView(bar, lp(wide ? 12 : 16));
        main.addView(q, lp(10));
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout gridWrap = null;
        if (wide) {                                   // прокручивается только сетка, всё остальное на месте
            ScrollView gs = new ScrollView(this);
            gs.setVerticalScrollBarEnabled(false);
            gridWrap = new LinearLayout(this);
            gridWrap.setOrientation(LinearLayout.VERTICAL);
            gridWrap.setPadding(0, 0, 0, dp(12));
            gridWrap.addView(grid);
            gs.addView(gridWrap);
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-1, 0, 1f);
            gl.topMargin = dp(2);
            main.addView(gs, gl);
        } else main.addView(grid);
        libChips = chips;
        libGrid = grid;
        libInner = inner;
        fillGrid(items, f, so);
        updateSelectionBar();
    }

    // ---------- «Мои обои»: главная — карточки-секции, как в настройках обоев Samsung ----------

    /** Главная «Моих обоев»: подборка дня, мои обои с быстрыми кнопками, рекомендуемое, создание с ИИ. */
    void buildLibraryHome(LinearLayout col, boolean inner) {
        libGrid = null;
        boolean any=false;
        for (Lib.Item x:Lib.all(this)) if(x.kept){any=true; break;}
        if (any) col.addView(mineSection(inner),lp(16));
        else {
            TextView get=Glass.pill(this,L.t("Выбрать из Fold Flow"),true);
            get.setOnClickListener(v->openShowcase());
            col.addView(get,lp(16));
        }
        TextView add=Glass.pill(this,L.t("Добавить своё"),false);
        add.setOnClickListener(v->showAddSheet());
        col.addView(add,lp(10));
        if (any) {
            android.widget.HorizontalScrollView hs=new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout strip=new LinearLayout(this);
            for (String id:new String[]{"all","recent","fav","video","ai"}) {
                TextView chip=Filters.chip(this,libListTitle(id));
                chip.setOnClickListener(v->openLibraryList(id));
                LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,-2);
                cp.rightMargin=dp(8);strip.addView(chip,cp);
            }
            for(String folder:folders()){
                TextView chip=Filters.chip(this,"▱  "+folder);
                chip.setOnClickListener(v->{ openLibraryList("folder:"+folder); });
                strip.addView(chip);
            }
            hs.addView(strip);
            col.addView(hs,lp(12));
        }
        if (prefs.getBoolean(Store.SYS_ROTATE, false)) col.addView(rotateCard(), lp(14));
        col.addView(collectionSection(inner),lp(16));
        col.addView(gallerySection(), lp(14));
        col.addView(aiSection(inner), lp(14));
    }

    void openShowcase(){
        switchTab("catalog");
        if(catalogPane!=null) catalogPane.selectTab(8);
    }

    java.util.Set<String> folders(){
        java.util.Set<String> out=new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(Lib.Item it:Lib.all(this))if(it.kept&&!it.folder.isEmpty())out.add(it.folder);
        return out;
    }

    /** Карточка-секция: заголовок, счётчик и «›» (весь заголовок нажимается). */
    LinearLayout section(String title, String count, Runnable more) {
        LinearLayout c = Glass.card(this);
        c.setPadding(dp(14), dp(10), dp(14), dp(14));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(2), 0, dp(2));
        TextView t = Glass.text(this, title, 17, Glass.WHITE, false);
        head.addView(t);
        if (count != null) {
            TextView n = Glass.text(this, count, 14, Glass.TEXT_3, false);
            n.setPadding(dp(8), 0, 0, 0);
            head.addView(n);
        }
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        if (more != null) {
            android.widget.ImageView ch = Glass.icon(this, R.drawable.ic_back, 20);
            ch.setRotation(180);
            ch.setAlpha(0.8f);
            head.addView(ch);
            head.setMinimumHeight(dp(40));
            head.setClickable(true);
            Glass.press(head);
            head.setOnClickListener(v -> more.run());
        }
        c.addView(head);
        return c;
    }

    int sectionInnerW() {
        int side = dp(Store.INNER.equals(here) ? 48 : 20);
        return getResources().getDisplayMetrics().widthPixels - 2 * side - dp(28);
    }

    /** Ряд одинаковых ячеек на всю ширину карточки. */
    LinearLayout cellRow(List<View> cells, int perRow) {
        LinearLayout row = new LinearLayout(this);
        row.setBaselineAligned(false);
        for (int i = 0; i < perRow; i++) {
            View v = i < cells.size() ? cells.get(i) : new View(this);
            int hh = v.getLayoutParams() != null ? v.getLayoutParams().height : -2;   // заданная высота плитки сохраняется
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, hh == 0 ? -2 : hh, 1f);
            if (i > 0) l.leftMargin = dp(10);
            row.addView(v, l);
        }
        return row;
    }

    void openLibraryList(String key) {
        if ("recent".equals(key)) prefs.edit().putString("lib_filter", "all").putString("lib_sort", "used").apply();
        else if ("fav".equals(key)) prefs.edit().putString("lib_filter", "fav").apply();
        else if ("video".equals(key)) prefs.edit().putString("lib_filter", "video").apply();
        else if ("ai".equals(key)) prefs.edit().putString("lib_filter", "ai").apply();
        else prefs.edit().putString("lib_filter", "all").apply();
        libQuery = "";
        openSub(key);
    }

    String libListTitle(String key) {
        if(key.startsWith("folder:"))return key.substring(7);
        switch (key) {
            case "recent": return L.t("Недавние");
            case "fav": return L.t("Избранное");
            case "video": return L.t("Видео");
            case "ai": return L.t("Созданные с ИИ");
            case "collection": return L.t("Коллекция Fold Flow 2");
            default: return L.t("Все обои");
        }
    }

    View mineSection(boolean inner) {
        List<Lib.Item> items = Lib.all(this);
        List<Lib.Item> mine = new java.util.ArrayList<>();
        for (Lib.Item x : items) if (matches(x, "all")) mine.add(x);
        String curC = prefs.getString(Store.activeKey(Store.COVER), null), curI = prefs.getString(Store.activeKey(Store.INNER), null);
        List<String> used=Store.history(this);
        mine.sort((a, b) -> {
            boolean aa = a.id.equals(curC) || a.id.equals(curI), bb = b.id.equals(curC) || b.id.equals(curI);
            if (aa != bb) return aa ? -1 : 1;
            int x=used.indexOf(a.id),y=used.indexOf(b.id);
            if(x!=y)return Integer.compare(x<0?Integer.MAX_VALUE:x,y<0?Integer.MAX_VALUE:y);
            return Long.compare(b.created, a.created);
        });
        LinearLayout c = section(L.t("Мои обои"), mine.isEmpty() ? null : String.valueOf(mine.size()), () -> openLibraryList("all"));
        int perRow = inner ? 4 : 2;                       // на внешнем — две плитки пошире
        float ac = Store.aspect(this, Store.COVER), ai = Store.aspect(this, Store.INNER);
        int tileW = (sectionInnerW() - dp(10) * (perRow - 1)) / perRow;
        tileThumbH = Math.round((tileW - dp(10) - dp(3)) / (ac + ai));
        List<View> cells = new java.util.ArrayList<>();
        for (int i = 0; i < Math.min(perRow, mine.size()); i++) {
            Lib.Item it = mine.get(i);
            View t = tile(it);
            t.setOnLongClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                selecting = true;
                selected.add(it.id);
                openLibraryList("all");
                return true;
            });
            cells.add(t);
        }
        if (cells.size() < perRow) cells.add(addWallpaperTile());
        c.addView(cellRow(cells, perRow), lp(10));

        return c;
    }

    /** «Галерея» — как в настройках обоев Samsung: недавние, избранное, видео и загрузка из галереи телефона. */
    boolean inner() { return Store.INNER.equals(here); }

    View gallerySection() {
        LinearLayout c = section(L.t("Галерея"), null, this::pickFromGallery);
        // Кнопки — значки как в панели инструментов (серебряные, без сфер и без капсулы), под фотографиями
        LinearLayout acts = new LinearLayout(this);
        acts.setGravity(Gravity.CENTER_VERTICAL);
        int[] ic = {R.drawable.ic_clock, R.drawable.ic_heart, R.drawable.ic_play, R.drawable.ic_download};
        String[] lb = {L.t("Недавние"), L.t("Избранное"), L.t("Видео"), L.t("Загрузить")};
        Runnable[] go = {() -> openLibraryList("recent"), () -> openLibraryList("fav"), () -> openLibraryList("video"), this::pickFromGallery};
        for (int i = 0; i < 4; i++) {
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER_HORIZONTAL);
            b.setPadding(0, dp(6), 0, dp(6));
            android.widget.ImageView iv = Glass.icon(this, ic[i], 24);
            iv.setAlpha(0.85f);
            b.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView t = Glass.text(this, lb[i], 11, Glass.TEXT_2, false);
            t.setSingleLine(true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(6), 0, 0);
            b.addView(t, new LinearLayout.LayoutParams(-2, -2));
            b.setClickable(true);
            b.setContentDescription(lb[i]);
            // нажатие — значок вдавливается и вспыхивает, как в панели инструментов
            b.setOnTouchListener((v, ev) -> {
                int am = ev.getActionMasked();
                if (am == android.view.MotionEvent.ACTION_DOWN) {
                    iv.animate().scaleX(0.82f).scaleY(0.82f).alpha(1f).setDuration(100).start();
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                } else if (am == android.view.MotionEvent.ACTION_UP || am == android.view.MotionEvent.ACTION_CANCEL) {
                    iv.animate().scaleX(1f).scaleY(1f).alpha(0.85f).setDuration(280)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(2.4f)).start();
                }
                return false;
            });
            Runnable r = go[i];
            b.setOnClickListener(v -> r.run());
            acts.addView(b, new LinearLayout.LayoutParams(0, -2, 1f));
        }

        // Веер последних фото с телефона — как «Рекомендуемые изображения» у Samsung
        FrameLayout fanBox = new FrameLayout(this);
        fanBox.setClipChildren(false);
        c.setClipChildren(false);
        // высота — по размеру карточек веера (как в GalleryFan), без пустых полос сверху и снизу
        int fanCardW = Math.min(dp(200), Math.round(sectionInnerW() * 0.34f));
        int fanH = photosAllowed() ? Math.round(fanCardW * 1.05f * 1.12f) + dp(6) : dp(150);
        c.addView(fanBox, new LinearLayout.LayoutParams(-1, fanH));
        ((LinearLayout.LayoutParams) fanBox.getLayoutParams()).topMargin = dp(4);
        TextView cap = Glass.text(this, L.t("Ваши фото"), 13, Glass.TEXT_2, false);
        cap.setGravity(Gravity.CENTER);
        c.addView(cap, new LinearLayout.LayoutParams(-1, -2));
        if (!photosAllowed()) {
            // нет доступа — аккуратная заглушка с кнопкой, система сама предложит «все фото» или «выбрать»
            LinearLayout ask = new LinearLayout(this);
            ask.setOrientation(LinearLayout.VERTICAL);
            ask.setGravity(Gravity.CENTER);
            FrameLayout stack = new FrameLayout(this);
            for (int i = 0; i < 3; i++) {
                View card = new View(this);
                card.setBackground(Glass.chrome(this, dp(16), false));
                FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(dp(96), dp(96), Gravity.CENTER);
                card.setRotation((i - 1) * 12f);
                card.setTranslationX((i - 1) * dp(46));
                card.setScaleX(i == 1 ? 1f : 0.86f);
                card.setScaleY(i == 1 ? 1f : 0.86f);
                card.setTranslationZ(i == 1 ? dp(4) : 0);
                stack.addView(card, sl);
            }
            android.widget.ImageView gi = Glass.icon(this, R.drawable.ic_gallery, 28);
            gi.setTranslationZ(dp(6));
            stack.addView(gi, new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));
            ask.addView(stack, new LinearLayout.LayoutParams(-1, dp(110)));
            TextView btn = Filters.chip(this, L.t("Показать фото из галереи"));
            Filters.setOn(this, btn, true);
            btn.setOnClickListener(v -> askPhotos());
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.topMargin = dp(10);
            ask.addView(btn, bl);
            fanBox.addView(ask, new FrameLayout.LayoutParams(-1, -1));
            cap.setVisibility(View.GONE);
            c.addView(acts, lp(14));
            return c;
        }
        GalleryFan fan = new GalleryFan(this);
        fan.setListener(new GalleryFan.Listener() {
            @Override public void pick(android.net.Uri u) { previewFromGallery(u, null); }
            @Override public void pair(android.net.Uri a, android.net.Uri b) { previewFromGallery(a, b); }
            @Override public void more() { pickFromGallery(); }
            @Override public void selecting(int n) {
                cap.setText(n == 0 ? (Store.foldable(LibraryPart.this)?L.t("Ваши фото · нажмите — предпросмотр, удерживайте — пара"):L.t("Ваши фото"))
                        : L.t("Выберите второе — для внутреннего экрана"));
            }
        });
        fanBox.addView(fan, new FrameLayout.LayoutParams(-1, -1));
        Bg.run(() -> {
            List<android.net.Uri> us = new java.util.ArrayList<>();
            List<android.graphics.Bitmap> bs = new java.util.ArrayList<>();
            List<Boolean> vids = new java.util.ArrayList<>();
            try {
                // Умный отбор: без скриншотов, записей экрана и картинок из мессенджеров и загрузок;
                // без мелких файлов (на обоях будут мыльными). Сначала избранное, затем снимки камеры, затем новые.
                android.net.Uri files = android.provider.MediaStore.Files.getContentUri("external");
                android.os.Bundle q = new android.os.Bundle();
                q.putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION,
                        android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE + " IN (?, ?)");
                q.putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, new String[]{
                        String.valueOf(android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE),
                        String.valueOf(android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO)});
                q.putStringArray(android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS,
                        new String[]{android.provider.MediaStore.Files.FileColumns.DATE_ADDED});
                q.putInt(android.content.ContentResolver.QUERY_ARG_SORT_DIRECTION, android.content.ContentResolver.QUERY_SORT_DIRECTION_DESCENDING);
                q.putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, 400);
                String[] junk = {"screenshot", "screen record", "screenrecord", "screen_record", "telegram", "whatsapp", "viber",
                        "messenger", "download", "vk/", "instagram", "tiktok", "snapchat", "facebook", "wallpaper", "fold flow"};
                List<long[]> good = new java.util.ArrayList<>(), rest = new java.util.ArrayList<>();   // {id, video, score, order}
                int order = 0;
                try (android.database.Cursor cu = getContentResolver().query(files, new String[]{
                        android.provider.MediaStore.Files.FileColumns._ID, android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE,
                        android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.provider.MediaStore.MediaColumns.WIDTH,
                        android.provider.MediaStore.MediaColumns.HEIGHT, android.provider.MediaStore.MediaColumns.IS_FAVORITE}, q, null)) {
                    while (cu != null && cu.moveToNext()) {
                        String path = cu.getString(2) == null ? "" : cu.getString(2).toLowerCase(java.util.Locale.ROOT);
                        boolean skip = false;
                        for (String j : junk) if (path.contains(j)) { skip = true; break; }
                        if (path.contains("screenshot")) continue;                  // скриншоты — никогда
                        int w = cu.getInt(3), h = cu.getInt(4);
                        boolean small = w > 0 && h > 0 && (Math.max(w, h) < 1400 || Math.min(w, h) < 800);
                        boolean video = cu.getInt(1) == android.provider.MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO;
                        long score = (cu.getInt(5) == 1 ? 3 : 0) + (path.startsWith("dcim/camera") ? 2 : 0);
                        long[] row = {cu.getLong(0), video ? 1 : 0, score, order++};
                        if (skip || small) rest.add(row); else good.add(row);
                    }
                }
                good.sort((x, y) -> x[2] != y[2] ? Long.compare(y[2], x[2]) : Long.compare(x[3], y[3]));
                if (good.size() < 6) good.addAll(rest);                              // мало хороших — добираем остальными
                for (long[] r : good) {
                    if (us.size() >= 14) break;
                    boolean v = r[1] == 1;
                    android.net.Uri base = v ? android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            : android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                    android.net.Uri u = android.content.ContentUris.withAppendedId(base, r[0]);
                    try {
                        bs.add(getContentResolver().loadThumbnail(u, new android.util.Size(dp(200) * 2, dp(200) * 2), null));
                        us.add(u);
                        vids.add(v);
                    } catch (Throwable ignored) { }
                }
            } catch (Throwable e) { Store.log(this, "галерея: " + e.getClass().getSimpleName()); }
            runOnUiThread(() -> {
                if (us.isEmpty()) { cap.setText(L.t("В галерее пока нет фото")); return; }
                fan.setPhotos(us, bs, vids);
                cap.setText((Store.foldable(this)?L.t("Ваши фото · нажмите — предпросмотр, удерживайте — пара"):L.t("Ваши фото")));
            });
        });
        c.addView(acts, lp(14));
        return c;
    }

    /** Есть ли доступ к фото: ко всем или к выбранным (Android 14+). */
    boolean photosAllowed() {
        if (android.os.Build.VERSION.SDK_INT >= 34
                && checkSelfPermission("android.permission.READ_MEDIA_VISUAL_USER_SELECTED") == android.content.pm.PackageManager.PERMISSION_GRANTED)
            return true;
        String p = android.os.Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES" : "android.permission.READ_EXTERNAL_STORAGE";
        return checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    static final int REQ_PHOTOS = 77;

    void askPhotos() {
        String[] ps = android.os.Build.VERSION.SDK_INT >= 34
                ? new String[]{"android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO", "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"}
                : android.os.Build.VERSION.SDK_INT >= 33 ? new String[]{"android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VIDEO"}
                : new String[]{"android.permission.READ_EXTERNAL_STORAGE"};
        // если раньше отказали навсегда — система окно не покажет, открываем настройки приложения
        if (prefs.getBoolean("photos_asked", false) && !shouldShowRequestPermissionRationale(ps[0]) && !photosAllowed()) {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", getPackageName(), null)));
            return;
        }
        prefs.edit().putBoolean("photos_asked", true).apply();
        requestPermissions(ps, REQ_PHOTOS);
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        // страницу пересоберёт onResume (в подписи страницы учтён доступ к фото) — один раз, без двойной пересборки
    }

    /** Превью-плитка для внешних источников: картинка, подпись снизу, нажатие. */
    FrameLayout webTile(String thumb, String label, int h, Runnable click) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Glass.chrome(this, dp(16), false));
        f.setPadding(dp(3), dp(3), dp(3), dp(3));
        android.widget.ImageView img = new android.widget.ImageView(this);
        img.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        img.setBackgroundColor(0xFF0A0A0C);
        Glass.roundClip(img, dp(13));
        f.addView(img, new FrameLayout.LayoutParams(-1, -1));
        if (thumb != null && !thumb.isEmpty()) Thumbs.load(this, thumb, img, Math.max(1, sectionInnerW() / 2));
        if (label != null) {
            TextView t = Glass.text(this, label, 10, Glass.WHITE, false);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(dp(8), dp(3), dp(8), dp(3));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(dp(10));
            g.setColor(0x99000000);
            t.setBackground(g);
            FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
            l.leftMargin = l.bottomMargin = dp(7);
            l.rightMargin = dp(7);
            f.addView(t, l);
        }
        f.setLayoutParams(new LinearLayout.LayoutParams(-1, h));
        f.setClickable(true);
        Glass.press(f);
        if (click != null) f.setOnClickListener(v -> click.run());
        return f;
    }

    /**
     * «Коллекция Fold Flow 2»: наши пары-анимации — начало на внешнем, продолжение на внутреннем.
     * Превью — пара кадров рядом, как у «Моих обоев». Нажатие — скачать и сразу окно «Применить».
     */
    View collectionSection(boolean inner) {
        java.util.List<Collection.Pair>[] all = new java.util.List[]{Collection.cached(this)};
        LinearLayout c = section(L.t("Коллекция Fold Flow 2"), null, () -> openSub("collection"));
        boolean single = !Store.foldable(this);
        TextView sub = Glass.text(this, single ? L.t("Анимации: включаете экран — сцена разворачивается")
                : L.t("Анимации-пары: раскройте телефон — сцена продолжится"), 12, Glass.TEXT_3, false);
        sub.setPadding(0, dp(2), 0, 0);
        c.addView(sub);
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        int W = sectionInnerW();
        // на главной — только три пары; остальные — по стрелке
        // обычный телефон: вертикальные плитки, как сам экран; Fold — оба экрана рядом
        int tileW = inner ? (W - dp(10) * 2) / 3 : Math.round(W * (single ? 0.4f : 0.8f));
        int tileH = single ? Math.round(tileW * 16f / 9f) : Math.round(tileW * 700f / 948f) + dp(6);
        holder.setMinimumHeight(tileH);
        c.addView(holder, lp(12));
        java.util.function.Consumer<java.util.List<Collection.Pair>> show = list -> {
            holder.removeAllViews();
            if (list == null || list.isEmpty()) {
                TextView e = Glass.text(this, Net.online(this) ? L.t("Не удалось загрузить") : Net.offlineText(), 13, Glass.TEXT_3, false);
                e.setPadding(dp(4), dp(10), 0, dp(10));
                holder.addView(e);
                return;
            }
            all[0] = list;
            List<Collection.Pair> newest=new java.util.ArrayList<>(list);
            newest.sort(java.util.Comparator.comparingInt(x->x.order));
            List<View> cells = new java.util.ArrayList<>();
            for (int i = 0; i < Math.min(3, list.size()); i++) cells.add(collectionCell(newest.get(i), tileH));
            if (inner) {
                holder.addView(cellRow(cells, 3), new LinearLayout.LayoutParams(-1, -2));
            } else {
                android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
                hs.setHorizontalScrollBarEnabled(false);
                LinearLayout strip = new LinearLayout(this);
                for (int i = 0; i < cells.size(); i++) {
                    LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(tileW, -2);
                    if (i > 0) l.leftMargin = dp(10);
                    strip.addView(cells.get(i), l);
                }
                hs.addView(strip);
                holder.addView(hs, new LinearLayout.LayoutParams(-1, -2));
            }
        };
        java.util.List<Collection.Pair> have = all[0];
        if (!have.isEmpty()) show.accept(have);
        Bg.run(() -> {
            java.util.List<Collection.Pair> fresh = Collection.load(this);
            if (fresh.isEmpty() && !have.isEmpty()) return;
            runOnUiThread(() -> { if (!isFinishing()) show.accept(fresh); });
        });
        return c;
    }

    /** Плитка пары: превью (оба экрана рядом) и название. */
    View collectionCell(Collection.Pair p, int tileH) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        String th = !Store.foldable(this) && p.phoneThumb != null ? p.phoneThumb : p.thumb;
        FrameLayout t = webTile(th, null, tileH, () -> openCollection(p));
        t.setContentDescription(p.name);
        t.setTag("work:"+p.id);
        boolean phone=Collection.portrait(this,p);
        long bytes=phone?p.phoneBytes:p.coverBytes+p.innerBytes;
        String clip=phone?p.phoneTeaser:p.teaser;
        if(clip!=null) {
            View play=Glass.circle(this,R.drawable.ic_play,40);
            play.setContentDescription(L.t("Предпросмотр")+" · "+p.name);
            play.setOnClickListener(v->{
                forgetTransfer();
                Intent x=new Intent(this,PreviewActivity.class);
                x.putExtra("name",p.name).putExtra("teaser",true).putExtra("cover_url",clip);
                startActivity(x);
            });
            FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(dp(40),dp(40),Gravity.START|Gravity.BOTTOM);
            pp.bottomMargin=pp.leftMargin=dp(6);
            t.addView(play,pp);
        }
        DownloadRing.add(t, p);
        cell.addView(t, new LinearLayout.LayoutParams(-1, tileH));
        TextView nm = Glass.text(this, p.name, 13, Glass.TEXT_2, false);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nm.setPadding(dp(4), dp(8), dp(4), 0);
        cell.addView(nm);
        TextView info=Glass.text(this,"",12,Glass.TEXT_3,false);
        info.setPadding(dp(4),dp(1),0,0);
        info.setSingleLine(true);
        Runnable status=()->{
            String origin=Collection.origin(this,p);
            String label=bytes>0?mb(bytes):"";
            for(Lib.Item x:cardItems()) {
                if(origin.equals(x.origin) && (x.kept||x.ready)){
                    label=x.ready?L.t("Готово к просмотру"):L.t("Сохранено"); break;
                }
                if(x.kept && Collection.sameWork(p,x) && !Collection.otherVariant(this,x))
                    label=L.t("Обновить")+" · "+label;
            }
            if(failedDownloads.contains(p.id))label=L.t("Повторить");
            info.setText(label);
            info.setVisibility(label.isEmpty()?View.GONE:View.VISIBLE);
        };
        info.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){ cardInfo.put(v,status);status.run(); }
            public void onViewDetachedFromWindow(View v){ cardInfo.remove(v); }
        });
        cell.addView(info);
        return cell;
    }

    /** Вся коллекция — вложенная страница «Моих обоев»: выезжает справа, как «Все обои». */
    void buildCollectionPage(LinearLayout col, boolean in) {
        boolean single = !Store.foldable(this);
        TextView sub = Glass.text(this, single ? L.t("Анимации: включаете экран — сцена разворачивается")
                : L.t("Анимации-пары: раскройте телефон — сцена продолжится"), 13, Glass.TEXT_3, false);
        sub.setPadding(dp(4), dp(2), 0, dp(16));
        col.addView(sub);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        col.addView(grid);
        int W = getResources().getDisplayMetrics().widthPixels - col.getPaddingLeft() - col.getPaddingRight();
        int per = in ? 3 : single ? 2 : 1;
        int tileW = (W - dp(10) * (per - 1)) / per;
        int tileH = single ? Math.round(tileW * 16f / 9f) : Math.round(tileW * 700f / 948f) + dp(6);
        java.util.function.Consumer<java.util.List<Collection.Pair>> fill = list -> {
            grid.removeAllViews();
            for (int i = 0; i < list.size(); i += per) {
                List<View> row = new java.util.ArrayList<>();
                for (int k = i; k < Math.min(list.size(), i + per); k++) row.add(collectionCell(list.get(k), tileH));
                grid.addView(cellRow(row, per), i == 0 ? new LinearLayout.LayoutParams(-1, -2) : lp(16));
            }
        };
        java.util.List<Collection.Pair> have = Collection.cached(this);
        if (!have.isEmpty()) fill.accept(have);
        TextView retry=Glass.pill(this,L.t("Загружаем…"),false);
        if(!have.isEmpty()) retry.setVisibility(View.GONE);
        col.addView(retry,lp(8));
        Runnable load=()->{
            retry.setEnabled(false);
            Bg.run(()->{
                java.util.List<Collection.Pair> fresh=Collection.load(this);
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    if(!fresh.isEmpty()){
                        if(fresh!=have)fill.accept(fresh);
                        retry.setVisibility(View.GONE);
                    }else if(have.isEmpty()){
                        retry.setEnabled(true);
                        retry.setText(L.t("Не удалось загрузить")+" · "+L.t("Повторить"));
                    }
                });
            });
        };
        retry.setOnClickListener(v->load.run());load.run();
    }

    private final java.util.Map<View,Runnable> cardInfo=new java.util.IdentityHashMap<>();
    private static final java.util.Set<String> failedDownloads=new java.util.HashSet<>();
    private List<Lib.Item> statusSnapshot;
    private List<Lib.Item> cardItems(){
        if(statusSnapshot==null){
            statusSnapshot=Lib.all(this);
            transferUi.post(()->statusSnapshot=null);
        }
        return statusSnapshot;
    }
    void refreshCards(){statusSnapshot=null;for(Runnable update:new java.util.ArrayList<>(cardInfo.values()))update.run();}
    private static Transfer latest;
    static void forgetTransfer(){latest=null;}
    private void reviewItem(Lib.Item item){
        forgetTransfer();
        Intent x=new Intent(this,ApplyActivity.class);
        x.putExtra("item",item.id).putExtra("fresh",item.ready);
        startActivityForResult(x,REQ_APPLY_ITEM);
    }
    void openCollection(Collection.Pair p) {
        latest=transfers.get(p.id);
        if(latest!=null)return;
        String exact=Collection.origin(this,p);
        Lib.Item old=null;
        for(Lib.Item x:Lib.all(this)){
            if(exact.equals(x.origin) && (x.kept||x.ready)){reviewItem(x);return;}
            if(x.kept && Collection.sameWork(p,x) && !Collection.otherVariant(this,x))old=x;
        }
        if(!Net.online(this)){
            if(old!=null)reviewItem(old);
            else Toast.makeText(this,Net.offlineText(),Toast.LENGTH_LONG).show();
            return;
        }
        failedDownloads.remove(p.id);
        Transfer t=new Transfer(p,old);
        transfers.put(p.id,t);
        latest=t;
        refreshCards();
        DownloadRing.update(p.id,0);
        t.start(getApplicationContext());
    }

    // Main-thread state survives rebuilding the grid or recreating the Activity on unfold.
    private static final java.util.Map<String,Transfer> transfers = new java.util.LinkedHashMap<>();
    private static final android.os.Handler transferUi = new android.os.Handler(android.os.Looper.getMainLooper());
    private static java.lang.ref.WeakReference<LibraryPart> foreground = new java.lang.ref.WeakReference<>(null);

    static int collectionProgress(String key) {
        Transfer t = transfers.get(key);
        return t == null || t.done ? -1 : t.percent;
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        foreground = new java.lang.ref.WeakReference<>(this);
        refreshCards();
    }

    @Override protected void onPause() {
        if (foreground.get() == this) { foreground.clear(); if(!isChangingConfigurations())forgetTransfer(); }
        super.onPause();
    }

    private static final class Transfer {
        final Collection.Pair pair;
        final Lib.Item old;
        int percent;
        boolean done;

        Transfer(Collection.Pair pair, Lib.Item old) {
            this.pair = pair;
            this.old = old;
        }
        void progress(int value) {
            if (done || value <= percent) return;
            percent = Math.min(100,value);
            DownloadRing.update(pair.id,percent);
        }
        void start(android.content.Context app) {
            Bg.run(() -> {
                Lib.Item loaded = null;
                try {
                    loaded = Collection.download(app, pair, old==null?"":old.id, pc -> transferUi.post(() -> progress(pc)));
                } catch (Throwable e) { Store.log(app,L.t("коллекция: ") + e.getMessage()); }
                Lib.Item item = loaded;
                transferUi.post(() -> {
                    done = true;
                    DownloadRing.update(pair.id,-1);
                    LibraryPart host = foreground.get();
                    transfers.remove(pair.id);
                    if (item==null) failedDownloads.add(pair.id);
                    if (host!=null)host.refreshCards();
                    if(latest!=this)return;
                    latest=null;
                    if(host==null||host.isFinishing()||host.isDestroyed())return;
                    if(item!=null)host.reviewItem(item);
                    else Toast.makeText(host,L.t("Не удалось загрузить. Нажмите ещё раз."),Toast.LENGTH_LONG).show();
                });
            });
        }
    }

    static java.util.List<Sources.Hit> recoCache;
    static long recoAt;

    View recommendSection(boolean inner) {
        LinearLayout c = section(L.t("Рекомендуемое"), null, () -> {
            switchTab("catalog");
            if (catalogPane != null) catalogPane.selectTab(prefs.getBoolean(Store.DEV_SOURCES,false)?1:8);
        });
        int perRow = inner ? 4 : 3;
        int tileW = (sectionInnerW() - dp(10) * (perRow - 1)) / perRow;
        int h = Math.round(tileW * 1.25f);
        LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        holder.setMinimumHeight(h);
        c.addView(holder, lp(10));
        java.util.function.Consumer<java.util.List<Sources.Hit>> show = list -> {
            holder.removeAllViews();
            if (list == null || list.isEmpty()) {
                TextView e = Glass.text(this, Net.online(this) ? L.t("Не удалось загрузить") : Net.offlineText(), 13, Glass.TEXT_3, false);
                e.setPadding(dp(4), dp(10), 0, dp(10));
                holder.addView(e);
                return;
            }
            List<View> cells = new java.util.ArrayList<>();
            for (int i = 0; i < Math.min(perRow, list.size()); i++) {
                Sources.Hit hh = list.get(i);
                TextView prog = new TextView(this);           // для процентов загрузки при «Применить»
                Runnable save = () -> downloadAndOpen(hh, prog, L.t("Wallhaven · рекомендуемое"), "wallhaven", false);
                Runnable apply = () -> downloadAndOpen(hh, prog, L.t("Wallhaven · рекомендуемое"), "wallhaven", true);
                cells.add(webTile(hh.thumb, hh.w >= 3840 ? "4K" : hh.w >= 2560 ? "2K" : null, h,
                        () -> Viewer.show(this, hh, save, apply, null)));
            }
            holder.addView(cellRow(cells, perRow));
        };
        // обновляется каждые 30 минут, при каждом запуске приложения и по кнопке ↻ — случайная страница лучшего за месяц
        Runnable fetch = () -> Bg.run(() -> {
            java.util.List<Sources.Hit> hits = null;
            try {
                Filters.Set_ f = Filters.wallhaven();
                f.val.put("sort", "toplist");
                f.val.put("range", "1M");
                f.val.put("res", "2560");
                f.val.put("cats", "g");
                hits = new java.util.ArrayList<>(Sources.wallhaven("", 1 + new java.util.Random().nextInt(5), f).hits);
                java.util.Collections.shuffle(hits);
            } catch (Throwable e) { Store.log(this, L.t("рекомендуемое: ") + e.getMessage()); }
            java.util.List<Sources.Hit> fh = hits;
            if (fh != null && !fh.isEmpty()) { recoCache = fh; recoAt = System.currentTimeMillis(); }
            runOnUiThread(() -> {
                show.accept(fh);
                holder.animate().alpha(1f).setDuration(260).start();
            });
        });
        if (recoCache != null && System.currentTimeMillis() - recoAt < 30 * 60_000L) show.accept(recoCache);
        else fetch.run();
        // ↻ рядом со стрелкой: новая подборка сейчас
        LinearLayout head = (LinearLayout) c.getChildAt(0);
        android.widget.ImageView rf = Glass.icon(this, R.drawable.ic_refresh, 20);
        rf.setAlpha(0.8f);
        FrameLayout rfBox = new FrameLayout(this);
        rfBox.addView(rf, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        rfBox.setClickable(true);
        rfBox.setContentDescription(L.t("Обновить"));
        rfBox.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            rf.animate().rotationBy(360f).setDuration(600)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
            holder.animate().alpha(0.35f).setDuration(200).start();
            recoCache = null;
            fetch.run();
        });
        head.addView(rfBox, head.getChildCount() - 1, new LinearLayout.LayoutParams(dp(40), dp(40)));
        return c;
    }

    View aiSection(boolean inner) {
        Runnable openAi = () -> { switchTab("catalog"); if (catalogPane != null) catalogPane.selectTab(3); };
        LinearLayout c = section(L.t("Создание с помощью ИИ"), null, openAi);
        List<Lib.Item> made = new java.util.ArrayList<>();
        for (Lib.Item x : Lib.all(this)) if (matches(x, "ai")) made.add(x);
        made.sort((a, b) -> Long.compare(b.created, a.created));
        int perRow = inner ? 4 : 3;
        int tileW = (sectionInnerW() - dp(10) * (perRow - 1)) / perRow;
        int h = Math.round(tileW * 1.25f);
        List<View> cells = new java.util.ArrayList<>();
        if (!made.isEmpty()) {
            float ac = Store.aspect(this, Store.COVER), ai = Store.aspect(this, Store.INNER);
            tileThumbH = Math.round((tileW - dp(10) - dp(3)) / (ac + ai));
            for (int i = 0; i < Math.min(perRow - 1, made.size()); i++) cells.add(tile(made.get(i)));
        } else {
            // примеры стилей — красивые градиенты, пока своих ИИ-обоев нет
            int[][] g = {{0xFF0B1A3A, 0xFF3D52FF, 0xFF8A5CFF}, {0xFF1A0B05, 0xFFFF7A3D, 0xFFFFD6A0}, {0xFF02140F, 0xFF1F8A6B, 0xFF9BE8C8}};
            String[] nm = {L.t("Космос"), L.t("Закат"), L.t("Природа")};
            for (int i = 0; i < Math.min(perRow - 1, 3); i++) {
                FrameLayout f = new FrameLayout(this);
                f.setBackground(Glass.chrome(this, dp(16), false));
                f.setPadding(dp(3), dp(3), dp(3), dp(3));
                View art = new View(this);
                android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TL_BR, g[i]);
                gd.setCornerRadius(dp(13));
                art.setBackground(gd);
                f.addView(art, new FrameLayout.LayoutParams(-1, -1));
                android.widget.ImageView sp = Glass.icon(this, R.drawable.ic_sparkle, 22);
                sp.setAlpha(0.85f);
                f.addView(sp, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
                TextView t = Glass.text(this, nm[i], 11, Glass.WHITE, false);
                FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                tl.bottomMargin = dp(10);
                f.addView(t, tl);
                f.setLayoutParams(new LinearLayout.LayoutParams(-1, h));
                f.setClickable(true);
                Glass.press(f);
                f.setOnClickListener(v -> openAi.run());
                cells.add(f);
            }
        }
        // последняя ячейка — «Создать»
        FrameLayout mk = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable dg = new android.graphics.drawable.GradientDrawable();
        dg.setCornerRadius(dp(16));
        dg.setStroke(dp(1.5f), 0x59FFFFFF, dp(7), dp(6));
        mk.setBackground(dg);
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setGravity(Gravity.CENTER);
        FrameLayout orb = Glass.circle(this, R.drawable.ic_sparkle, 40);
        orb.setClickable(false);
        orb.setOnTouchListener(null);
        in.addView(orb);
        TextView ct = Glass.text(this, L.t("Создать"), 12, Glass.TEXT_2, false);
        ct.setGravity(Gravity.CENTER);
        ct.setPadding(0, dp(8), 0, 0);
        in.addView(ct, new LinearLayout.LayoutParams(-2, -2));
        mk.addView(in, new FrameLayout.LayoutParams(-1, -1));
        mk.setLayoutParams(new LinearLayout.LayoutParams(-1, made.isEmpty() ? h : tileThumbH + dp(10)));
        mk.setClickable(true);
        Glass.press(mk);
        mk.setOnClickListener(v -> openAi.run());
        cells.add(mk);
        c.addView(cellRow(cells, perRow), lp(10));
        return c;
    }

    LinearLayout libGrid, libChips;
    int tileThumbH;
    FrameLayout recentHolder;
    String libQuery = "";

    /**
     * Обновить «Мои обои» без пересборки страницы: ленту «Недавно стояли», сетку и панель выбора.
     * Подборка дня, прокрутка и всё остальное остаются на месте — ничего не мигает.
     */
    void refreshLibrary() {
        if (libGrid == null || !libGrid.isAttachedToWindow() || !"library".equals(tab)) { build(); return; }
        libGrid.removeAllViews();
        fillGrid(Lib.all(this), prefs.getString("lib_filter", "all"), prefs.getString("lib_sort", "new"));
        updateSelectionBar();
    }
    boolean libInner;

    /** Смена фильтра или сортировки — перерисовываем только сетку, остальное (подборка дня и т.д.) не трогаем. */
    void setLibFilter(String key, String v) {
        prefs.edit().putString(key, v).apply();
        if (libGrid == null || !libGrid.isAttachedToWindow()) { build(); return; }
        String f = prefs.getString("lib_filter", "all");
        for (int i = 0; i < libChips.getChildCount(); i++) {
            View ch = libChips.getChildAt(i);
            Filters.setOn(this, ch, f.equals(ch.getTag()));
        }
        libGrid.removeAllViews();
        fillGrid(Lib.all(this), f, prefs.getString("lib_sort", "new"));
    }

    void fillGrid(List<Lib.Item> items, String f, String so) {
        LinearLayout col = libGrid;
        tileRefs.clear();
        gridOrder.clear();
        boolean inner = libInner;
        List<Lib.Item> shown = new java.util.ArrayList<>();
        String needle = libQuery.toLowerCase();
        for (Lib.Item x : items) if ((sub==null||!sub.startsWith("folder:")||x.folder.equals(sub.substring(7))) && matches(x, f) && (needle.isEmpty() || x.name.toLowerCase().contains(needle) || x.shown(this).toLowerCase().contains(needle))) shown.add(x);
        if ("name".equals(so)) shown.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        else if ("used".equals(so)) {
            List<String> h = Store.history(this);
            shown.sort((a, b) -> {
                int ia = h.indexOf(a.id), ib = h.indexOf(b.id);
                if (ia < 0) ia = 999; if (ib < 0) ib = 999;
                return ia != ib ? Integer.compare(ia, ib) : Long.compare(b.created, a.created);
            });
        } else shown.sort((a, b) -> Long.compare(b.created, a.created));

        boolean addCell = !selecting && libQuery.isEmpty() && !busy;   // плитка «Добавить» в конце сетки
        if (shown.isEmpty() && !(addCell && items.isEmpty())) {
            TextView e = Glass.text(this, busy ? L.t("Готовим встроенные обои…")
                    : !libQuery.isEmpty() ? L.t("Ничего не нашлось по «") + libQuery + "»" : L.t("Здесь пока пусто"), 14, Glass.TEXT_3, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(40), 0, 0);
            col.addView(e);
            if (!addCell) return;
        }
        {
            // крупные плитки на всю ширину: 2 в ряд на внешнем экране, 4 — на внутреннем
            int perRow = inner ? 4 : 2;
            int gap = dp(12);
            int side = dp(inner ? 48 : 20);
            int areaW = libGridW > 0 ? libGridW : getResources().getDisplayMetrics().widthPixels - 2 * side;
            int tileW = (areaW - gap * (perRow - 1)) / perRow;
            float ac = Store.aspect(this, Store.COVER), ai = Store.aspect(this, Store.INNER);
            tileThumbH = Math.round((tileW - dp(10) - dp(3)) / (ac + ai));
            List<View> cells = new java.util.ArrayList<>();
            for (Lib.Item x : shown) { cells.add(tile(x)); gridOrder.add(x.id); }
            if (addCell) cells.add(addWallpaperTile());
            LinearLayout row = null;
            for (int i = 0; i < cells.size(); i++) {
                if (i % perRow == 0) {
                    row = new LinearLayout(this);
                    row.setBaselineAligned(false);
                    col.addView(row, lp(i == 0 ? 4 : 14));
                }
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1f);
                if (i % perRow != 0) l.leftMargin = gap;
                row.addView(cells.get(i), l);
            }
            for (int k = cells.size() % perRow; k != 0 && k < perRow; k++) {
                LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, 1, 1f);
                l.leftMargin = gap;
                row.addView(new View(this), l);
            }
        }
    }

    // ---------- выбор нескольких ----------

    LinearLayout selBar;
    TextView selCount;

    void toggleSelect(Lib.Item it) {
        if (!selected.remove(it.id)) selected.add(it.id);
        if (selected.isEmpty()) { selecting = false; refreshLibrary(); return; }
        applySelVisual(it.id);
        updateSelectionBar();
    }

    // ---------- выбор протягиванием (как в галерее Samsung) ----------

    final java.util.Map<String, View[]> tileRefs = new java.util.HashMap<>();
    final List<String> gridOrder = new java.util.ArrayList<>();
    boolean dragSel, dragAdd, dragMoved;
    String dragAnchor;
    final java.util.Set<String> dragBase = new java.util.HashSet<>();
    float dragY;
    Runnable dragScroll;

    /** Рамка и отметка плитки — меняются на месте, без перестройки сетки. */
    void applySelVisual(String id) {
        View[] r = tileRefs.get(id);
        if (r == null) return;
        boolean sel = selected.contains(id);
        boolean active = Boolean.TRUE.equals(r[1].getTag());
        r[1].setBackground(Glass.chrome(this, dp(18), active || sel));
        if (r[2] instanceof android.widget.ImageView) {
            ((android.widget.ImageView) r[2]).setImageResource(sel ? R.drawable.ic_check : R.drawable.ic_close);
            r[2].setAlpha(sel ? 1f : 0f);
        }
    }

    void startDragSelect(String id, boolean add) {
        if (libGrid == null || !gridOrder.contains(id)) return;
        dragSel = true;
        dragMoved = false;
        dragAdd = add;
        dragAnchor = id;
        dragBase.clear();
        dragBase.addAll(selected);
    }

    /** Ведём пальцем после долгого нажатия: выбирается всё от первой плитки до плитки под пальцем. */
    boolean dragSelectTouch(MotionEvent ev) {
        if (!dragSel) return false;
        int act = ev.getActionMasked();
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            dragSel = false;
            stopDragScroll();
            if (selected.isEmpty()) { selecting = false; refreshLibrary(); }
            return dragMoved;                              // простое долгое нажатие без движения — обычное отпускание
        }
        if (act != MotionEvent.ACTION_MOVE) return true;
        dragMoved = true;
        dragY = ev.getRawY();
        lastDragX = ev.getRawX();
        dragPick(ev.getRawX(), ev.getRawY());
        ensureDragScroll();
        return true;
    }

    void dragPick(float x, float y) {
        int[] loc = new int[2];
        String hit = null;
        for (String id : gridOrder) {
            View[] r = tileRefs.get(id);
            if (r == null || !r[0].isAttachedToWindow()) continue;
            r[0].getLocationOnScreen(loc);
            if (x >= loc[0] && x <= loc[0] + r[0].getWidth() && y >= loc[1] && y <= loc[1] + r[0].getHeight()) { hit = id; break; }
        }
        if (hit == null) return;
        int a = gridOrder.indexOf(dragAnchor), b = gridOrder.indexOf(hit);
        if (a < 0 || b < 0) return;
        int lo = Math.min(a, b), hi = Math.max(a, b);
        java.util.Set<String> next = new java.util.LinkedHashSet<>(dragBase);
        for (int i = lo; i <= hi; i++) { if (dragAdd) next.add(gridOrder.get(i)); else next.remove(gridOrder.get(i)); }
        if (next.equals(selected)) return;
        java.util.Set<String> changed = new java.util.HashSet<>(selected);
        changed.addAll(next);
        for (String id : next) if (selected.contains(id)) changed.remove(id);
        selected.clear();
        selected.addAll(next);
        for (String id : changed) applySelVisual(id);
        if (libGrid != null) libGrid.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        updateSelectionBar();
    }

    /** У краёв списка — сам прокручивается, пока держим палец. */
    void ensureDragScroll() {
        if (dragScroll != null) return;
        dragScroll = new Runnable() {
            @Override public void run() {
                if (!dragSel || libGrid == null) { dragScroll = null; return; }
                View p = libGrid;
                while (p != null && !(p instanceof ScrollView)) p = p.getParent() instanceof View ? (View) p.getParent() : null;
                if (p != null) {
                    int[] loc = new int[2];
                    p.getLocationOnScreen(loc);
                    float top = loc[1], bot = loc[1] + p.getHeight(), edge = dp(72);
                    int dy = 0;
                    if (dragY < top + edge) dy = -Math.round(dp(14) * (1f - Math.max(0f, dragY - top) / edge));
                    else if (dragY > bot - edge) dy = Math.round(dp(14) * (1f - Math.max(0f, bot - dragY) / edge));
                    if (dy != 0) { p.scrollBy(0, dy); dragPick(lastDragX, dragY); }
                }
                libGrid.postOnAnimation(this);
            }
        };
        libGrid.postOnAnimation(dragScroll);
    }
    float lastDragX;

    void stopDragScroll() {
        if (dragScroll != null && libGrid != null) libGrid.removeCallbacks(dragScroll);
        dragScroll = null;
    }

    private void fileSelection(){
        java.util.List<String> options=new java.util.ArrayList<>(folders());
        int n=options.size();
        options.add(L.t("Новая папка"));options.add(L.t("Убрать из папки"));
        Glass.sheet(this,L.t("Переместить в папку"),null,options.toArray(new String[0]),i->{
            if(i<0)return;
            if(i!=n){assignFolder(i<n?options.get(i):"");return;}
            android.widget.EditText field=new android.widget.EditText(this);
            field.setSingleLine(true);field.setHint(L.t("Название"));
            field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
            new android.app.AlertDialog.Builder(this).setTitle(L.t("Новая папка")).setView(field)
                .setPositiveButton(L.t("Сохранить"),(d,k)->{
                    String name=field.getText().toString().trim();
                    if(!name.isEmpty())assignFolder(name);
                }).setNegativeButton(L.t("Отмена"),null).show();
        });
    }
    private void assignFolder(String name){
        synchronized(Lib.class){
            List<Lib.Item> all=Lib.all(this);
            for(Lib.Item it:all)if(selected.contains(it.id)){it.folder=name;it.kept=true;}
            Lib.saveAll(this,all);
        }
        selected.clear();selecting=false;refreshLibrary();
    }
    void updateSelectionBar() {
        boolean show = selecting && "library".equals(tab);
        if (!show) { if (selBar != null) selBar.setVisibility(View.GONE); return; }
        if (selBar == null || selBar.getParent() != root) {
            // Капсула как наверху экрана обоев: счётчик и простые значки без кругов
            Glass.IconBar bar = new Glass.IconBar(this, 39);
            selCount = Glass.text(this, "", 15, Glass.WHITE, false);
            selCount.setPadding(dp(12), 0, dp(8), 0);
            bar.addView(selCount, 0, new LinearLayout.LayoutParams(-2, -2));
            bar.add(R.drawable.ic_check, L.t("Выбрать все"), () -> {
                boolean all = selected.containsAll(gridOrder);
                java.util.Set<String> was = new java.util.HashSet<>(selected);
                if (all) selected.clear(); else selected.addAll(gridOrder);
                was.addAll(selected);
                for (String id : was) applySelVisual(id);
                if (selected.isEmpty()) { selecting = false; refreshLibrary(); } else updateSelectionBar();
            });
            bar.add(R.drawable.ic_heart, L.t("Избранное"), () -> {
                List<Lib.Item> all = Lib.all(this);
                boolean anyOff = false;
                for (Lib.Item x : all) if (selected.contains(x.id) && !x.fav) anyOff = true;
                for (Lib.Item x : all) if (selected.contains(x.id)) { x.fav = anyOff; if (anyOff) x.kept = true; }
                Lib.saveAll(this, all);
                selecting = false; selected.clear(); refreshLibrary();
            });
            bar.add(R.drawable.ic_gallery,L.t("Переместить в папку"),this::fileSelection);
            bar.add(R.drawable.ic_trash, L.t("Удалить"), () -> Glass.sheet(this, L.t("Удалить ") + selected.size() + " " + plural(selected.size()) + "?", null,
                    new String[]{L.t("Удалить"), L.t("Отмена")}, i -> {
                        if (i != 0) return;
                        deleteItems(new java.util.ArrayList<>(selected));
                        selecting = false; selected.clear(); refreshLibrary();
                    }));
            bar.add(R.drawable.ic_close, L.t("Отмена"), () -> { selecting = false; selected.clear(); refreshLibrary(); });
            bar.setElevation(dp(16));
            selBar = bar;
            FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            l.bottomMargin = insetBottom + dp(92);
            root.addView(selBar, l);
        }
        selCount.setText(L.t("Выбрано: ") + selected.size());
        selBar.setVisibility(View.VISIBLE);
    }

    void deleteItem(String id) { deleteItems(java.util.Collections.singletonList(id)); }

    // ---------- удаление с «Вернуть» ----------

    private LinearLayout undoBar;
    private final java.util.List<Lib.Item> pendingPurge = new java.util.ArrayList<>();
    private final java.util.Map<String, String> pendingActive = new java.util.HashMap<>();
    private final Runnable purgeNow = () -> purgePending(true);

    /** Удалить сразу из списка, а файлы стереть через 5 секунд — пока внизу есть «Вернуть». */
    void deleteItems(java.util.List<String> ids) {
        purgePending(false);                              // прошлое удаление уже не вернуть
        SharedPreferences.Editor e = prefs.edit();
        for (String id : ids) {
            Lib.Item gone = Lib.softDelete(this, id);
            if (gone == null) continue;
            pendingPurge.add(gone);
            for (String s : new String[]{Store.COVER, Store.INNER})
                for(String key:new String[]{Store.activeKey(s),Store.lockKey(s)})
                    if(id.equals(prefs.getString(key,null))){pendingActive.put(key,id);e.remove(key);}
        }
        e.apply();
        if (pendingPurge.isEmpty()) return;
        showUndo(pendingPurge.size() == 1 ? "«" + pendingPurge.get(0).name + L.t("» удалены") : L.t("Удалено: ") + pendingPurge.size());
    }

    private void purgePending(boolean hide) {
        root.removeCallbacks(purgeNow);
        if (hide && undoBar != null)
            undoBar.animate().alpha(0f).setDuration(150).withEndAction(() -> { if (pendingPurge.isEmpty()) undoBar.setVisibility(View.GONE); }).start();
        java.util.List<Lib.Item> list = new java.util.ArrayList<>(pendingPurge);
        pendingPurge.clear();
        pendingActive.clear();
        if (!list.isEmpty()) Bg.run(() -> { for (Lib.Item it : list) Lib.purge(this, it); });
    }

    private void undoDelete() {
        root.removeCallbacks(purgeNow);
        SharedPreferences.Editor e = prefs.edit();
        for (Lib.Item it : pendingPurge) Lib.restore(this, it);
        for (java.util.Map.Entry<String, String> en : pendingActive.entrySet()) if (!prefs.contains(en.getKey())) e.putString(en.getKey(), en.getValue());
        e.apply();
        pendingPurge.clear();
        pendingActive.clear();
        if (undoBar != null) undoBar.animate().alpha(0f).setDuration(150).withEndAction(() -> undoBar.setVisibility(View.GONE)).start();
        refreshLibrary();
    }

    private void showUndo(String text) {
        if (undoBar == null || undoBar.getParent() != root) {
            undoBar = new LinearLayout(this);
            undoBar.setGravity(Gravity.CENTER_VERTICAL);
            undoBar.setPadding(dp(18), dp(6), dp(6), dp(6));
            undoBar.setBackground(Glass.chrome(this, dp(26), false));
            undoBar.setElevation(dp(16));
            TextView t = Glass.text(this, "", 14, Glass.WHITE, false);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            undoBar.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView back = Glass.pill(this, L.t("Вернуть"), true);
            back.setOnClickListener(v -> undoDelete());
            undoBar.addView(back, new LinearLayout.LayoutParams(-2, -2));
            FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            l.leftMargin = l.rightMargin = dp(16);
            l.bottomMargin = insetBottom + dp(88);
            root.addView(undoBar, l);
        }
        ((TextView) undoBar.getChildAt(0)).setText(text);
        undoBar.setVisibility(View.VISIBLE);
        undoBar.setAlpha(0f);
        undoBar.setTranslationY(dp(16));
        undoBar.animate().alpha(1f).translationY(0).setDuration(220).start();
        root.removeCallbacks(purgeNow);
        root.postDelayed(purgeNow, 5000);
    }

    // ---------- место на телефоне ----------

    View storageLine() {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Glass.text(this, L.t("Считаем место…"), 12, Glass.TEXT_3, false);
        t.setPadding(dp(4), 0, 0, 0);
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView clean = Filters.chip(this, L.t("Очистить кэш"));
        r.addView(clean);
        java.io.File previews=new java.io.File(getCacheDir(),"thumbs");
        Runnable count=()->Bg.run(()->{
            long used=dirSize(Lib.root(this)),safe=dirSize(previews);
            runOnUiThread(()->{
                t.setText(L.t("Обои занимают ")+mb(used));
                clean.setText(L.t("Очистить кэш")+" · "+mb(safe));
                clean.setEnabled(safe>0);
            });
        });
        count.run();
        clean.setOnClickListener(v->{
            clean.setEnabled(false);
            Bg.run(()->{
                java.io.File[] files=previews.listFiles();
                if(files!=null)for(java.io.File f:files)if(f.isFile()&&!f.getName().endsWith(".tmp"))f.delete();
                count.run();
            });
        });
        return r;
    }

    static long dirSize(java.io.File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long n = 0;
        java.io.File[] fs = f.listFiles();
        if (fs != null) for (java.io.File x : fs) n += dirSize(x);
        return n;
    }

    static void deleteTree(java.io.File f) {
        java.io.File[] fs = f.listFiles();
        if (fs != null) for (java.io.File x : fs) deleteTree(x);
        f.delete();
    }

    static String mb(long b) {
        return b < 1024 * 1024 ? (b / 1024) + L.t(" КБ") : String.format(java.util.Locale.US, L.t("%.0f МБ"), b / 1048576.0);
    }

    static String plural(int n) {
        int m10 = n % 10, m100 = n % 100;
        return (m10 == 1 && m100 != 11) ? L.t("набор") : (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) ? L.t("набора") : L.t("наборов");
    }

    /** Пунктирная плитка «Добавить» — последняя в сетке. */
    View addWallpaperTile() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        FrameLayout box = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dp(18));
        g.setStroke(dp(1.5f), 0x59FFFFFF, dp(7), dp(6));
        box.setBackground(g);
        LinearLayout in = new LinearLayout(this);
        in.setOrientation(LinearLayout.VERTICAL);
        in.setGravity(Gravity.CENTER);
        View plus = Glass.circle(this, R.drawable.ic_plus, 40);
        plus.setClickable(false);
        plus.setOnTouchListener(null);
        in.addView(plus);
        TextView t = Glass.text(this, L.t("Добавить"), 12, Glass.TEXT_2, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, 0);
        in.addView(t, new LinearLayout.LayoutParams(-2, -2));
        box.addView(in, new FrameLayout.LayoutParams(-1, -1));
        boolean solo=!Store.foldable(this);
        int th = tileThumbH > 0 ? tileThumbH : dp(100);
        if(solo)th=Math.max(th,Math.min(dp(264),Math.round(th*1.93f)));
        card.addView(box, new LinearLayout.LayoutParams(-1, th + dp(10)));
        TextView pad = Glass.text(this, " ", 12, Glass.TEXT_2, false);
        pad.setPadding(dp(4), dp(7), dp(4), 0);
        card.addView(pad);
        card.setClickable(true);
        Glass.press(card);
        card.setOnClickListener(v -> showAddSheet());
        return card;
    }

    void showAddSheet() {
        Glass.sheet(this, L.t("Добавить обои"), null,
                new String[]{L.t("Из галереи"), L.t("По ссылке"), L.t("Создать с ИИ"), L.t("Отмена")}, i -> {
                    if (i == 0) pickFile();
                    else if (i == 1) askUrl();
                    else if (i == 2) { switchTab("catalog"); if (catalogPane != null) catalogPane.selectTab(3); }
                });
    }

    View tile(Lib.Item it) {
        boolean onCover = it.id.equals(prefs.getString(Store.activeKey(Store.COVER), null)) && it.cover != null;
        boolean onInner = it.id.equals(prefs.getString(Store.activeKey(Store.INNER), null)) && it.inner != null;
        boolean active = onCover || onInner;
        boolean sel = selecting && selected.contains(it.id);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        FrameLayout box = new FrameLayout(this);               // рамка только вокруг картинок
        box.setPadding(dp(5), dp(5), dp(5), dp(5));
        box.setBackground(Glass.chrome(this, dp(18), active || sel));

        LinearLayout pics = new LinearLayout(this);
        pics.setGravity(Gravity.CENTER);
        int th = tileThumbH > 0 ? tileThumbH : dp(100);
        if (it.cover == null && it.inner == null) {
            View ph = new View(this);
            ph.setBackground(Glass.chrome(this, dp(14), false));
            pics.addView(ph, new LinearLayout.LayoutParams(Math.round(th * 0.9f), th));
        }
        boolean solo=!Store.foldable(this);
        if(solo)th=Math.max(th,Math.min(dp(264),Math.round(th*1.93f)));
        if(solo && it.any()!=null) {
            Lib.Slot portrait=it.cover!=null?it.cover:it.any();
            int tw=Math.round(th*.57f);
            pics.addView(thumb(it,portrait,Store.COVER,tw,th),new LinearLayout.LayoutParams(tw,th));
        } else if (it.cover != null) {
            int tw = Math.round(th * Store.aspect(this, Store.COVER));
            pics.addView(thumb(it, it.cover, Store.COVER, tw, th), new LinearLayout.LayoutParams(tw, th));
        }
        if (!solo && it.inner != null) {
            int tw = Math.round(th * Store.aspect(this, Store.INNER));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(tw, th);
            if (it.cover != null) l.leftMargin = dp(3);
            pics.addView(thumb(it, it.inner, Store.INNER, tw, th), l);
        }
        box.addView(pics, new FrameLayout.LayoutParams(-1, th));
        if (active && !selecting) {                              // метка «Сейчас» у стоящих обоев
            TextView now = Glass.text(this, L.t("Сейчас"), 10, 0xFF111113, true);
            now.setPadding(dp(8), dp(3), dp(8), dp(3));
            android.graphics.drawable.GradientDrawable ng = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFFAFAFC, 0xFFC4C4CA});
            ng.setCornerRadius(dp(10));
            now.setBackground(ng);
            FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
            nl.leftMargin = nl.topMargin = dp(6);
            box.addView(now, nl);
        }
        android.widget.ImageView mark = null;
        if (it.fav || selecting) {
            mark = Glass.icon(this, selecting ? (sel ? R.drawable.ic_check : R.drawable.ic_close)
                    : R.drawable.ic_heart_on, 18);
            if (selecting && !sel) mark.setAlpha(0f);
            FrameLayout badge = new FrameLayout(this);
            badge.setBackground(Glass.chromeCircle(this));
            badge.addView(mark, new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.CENTER));
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.TOP | Gravity.END);
            bl.rightMargin = bl.topMargin = dp(4);
            box.addView(badge, bl);
        }
        card.addView(box, new LinearLayout.LayoutParams(-1, th + dp(10)));

        // название — под картинкой, без рамки
        TextView name = Glass.text(this, it.shown(this), 12, active ? Glass.WHITE : Glass.TEXT_2, false);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(dp(4), dp(7), dp(4), 0);
        card.addView(name);
        card.setClickable(true);
        Glass.press(card);
        tileRefs.put(it.id, new View[]{card, box, mark});
        box.setTag(active);
        card.setOnClickListener(v -> {
            if (selecting) { toggleSelect(it); return; }
            if(Collection.otherVariant(this,it)){
                for(Collection.Pair p:Collection.cached(this))if(Collection.sameWork(p,it)){
                    Glass.sheet(this,it.shown(this),L.t("Эта копия для другого формата экрана."),
                            new String[]{L.t("Открыть версию для устройства"),L.t("Открыть сохранённую"),L.t("Отмена")},
                            i->{if(i==0)openCollection(p);else if(i==1)reviewItem(it);});
                    return;
                }
            }
            forgetTransfer();
            Intent x = new Intent(this, ApplyActivity.class);
            x.putExtra("item", it.id);
            startActivityForResult(x, REQ_APPLY_ITEM);
        });
        card.setOnLongClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            boolean was = selected.contains(it.id);
            if (!selecting) {
                selecting = true;
                selected.add(it.id);
                refreshLibrary();                          // плитки получают отметки выбора
            } else if (!was) {
                selected.add(it.id);
                applySelVisual(it.id);
                updateSelectionBar();
            }
            startDragSelect(it.id, !was || !selecting);    // дальше можно вести пальцем и выбирать подряд
            return true;
        });
        return card;
    }

    // ----- вкладка «Настройки» -----


    /**
     * Поставить с выбором, куда: "both" — рабочий стол и блокировка, "home" — только рабочий стол
     * (блокировка сохраняет прежние обои), "lock" — только экран блокировки.
     */
    void applyTo(Lib.Item it, String target, String... screens) {
        // цвет текста поверх обоев: светлые или тёмные — при необходимости предложить другой вариант обоев
        if (!"lock".equals(target) && !skipTone) getWindow().getDecorView().postDelayed(() -> Tone.check(this, this::launchPicker), 900);
        skipTone = false;
        if ("both".equals(target)) {
            SharedPreferences.Editor e = prefs.edit();
            for (String s : screens) e.remove(Store.lockKey(s));
            e.apply();
            apply(it, screens);
            return;
        }
        SharedPreferences.Editor e = prefs.edit();
        if ("lock".equals(target)) {
            for (String s : screens) {
                if (it.id.equals(prefs.getString(Store.activeKey(s), null))) e.remove(Store.lockKey(s));
                else e.putString(Store.lockKey(s), it.id);
            }
            e.apply();
            Store.markUsed(this, it.id);
            Toast.makeText(this, L.t("Поставлены на экран блокировки"), Toast.LENGTH_SHORT).show();
            if ("library".equals(tab)) refreshLibrary(); else build();
            return;
        }
        // только рабочий стол: если отдельной блокировки ещё нет — она сохраняет текущие обои
        for (String s : screens) {
            String cur = prefs.getString(Store.activeKey(s), null);
            if (prefs.getString(Store.lockKey(s), null) == null && cur != null && !cur.equals(it.id)) e.putString(Store.lockKey(s), cur);
            if (it.id.equals(prefs.getString(Store.lockKey(s), null))) e.remove(Store.lockKey(s));
        }
        e.apply();
        apply(it, screens);
    }

    void apply(Lib.Item it, String... screens) {
        lastApplyAt = System.currentTimeMillis();
        Store.markUsed(this, it.id);
        SharedPreferences.Editor e = prefs.edit();
        for (String s : screens) e.putString(Store.activeKey(s), it.id);
        e.apply();
        boolean need = false;
        for (String s : screens) if (!installed(s)) need = true;
        if (need) {
            Toast.makeText(this, L.t("Выбрано. Осталось установить живые обои — вкладка «Экраны»"), Toast.LENGTH_SHORT).show();
            switchTab("screens");
        } else if ("library".equals(tab)) {
            refreshLibrary();
        } else if ("screens".equals(tab)) {
            refreshMock();                  // на «Экранах» меняем только макет — без мелькания страницы
        } else {
            build();
        }
    }

    /** Выбор обоев для одного экрана прямо здесь, без перехода в «Мои обои». */
    // ---------- добавление и обрезка ----------

    void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        startActivityForResult(i, REQ_ADD);
    }

    /**
     * Фото (или пара фото) из галереи → сразу предпросмотр на обоих экранах, без вопросов.
     * Кадры подбираются сами; «Применить» ставит и сохраняет, «Назад» — ничего не сохраняет.
     */
    void previewFromGallery(Uri first, Uri second) {
        String org = "u:" + first + (second != null ? "|" + second : "");
        Lib.Item same = Lib.byOrigin(this, org);
        if (same != null) {                              // это фото уже в «Моих обоях»
            Intent x = new Intent(this, ApplyActivity.class);
            x.putExtra("item", same.id);
            startActivityForResult(x, REQ_APPLY_ITEM);
            return;
        }
        Dialog wait = Glass.sheet(this, L.t("Готовим предпросмотр…"), null, new String[]{}, null);
        Bg.run(() -> {
            Lib.Item it = Lib.newItem(L.t("Из галереи · ") + new java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(new java.util.Date()));
            it.tag = "gallery";
            it.origin = org;
            Lib.Slot a = null, b = null;
            try {
                a = Lib.importUri(this, it, first);
                if (second != null) b = Lib.importUri(this, it, second);
                if (b == null) {
                    it.base = a;
                    it.cover = Smart.slotFor(this, it, a, Store.COVER);
                    it.inner = Smart.slotFor(this, it, a, Store.INNER);
                } else {                                 // пара: первое — внешний экран, второе — внутренний
                    it.base = b;
                    it.cover = Smart.slotFor(this, it, a, Store.COVER);
                    it.inner = Smart.slotFor(this, it, b, Store.INNER);
                }
            } catch (Throwable e) { Store.log(this, L.t("импорт не удался: ") + e.getClass().getSimpleName()); a = null; }
            boolean ok = a != null;
            runOnUiThread(() -> {
                wait.dismiss();
                if (!ok) { Toast.makeText(this, L.t("Не удалось открыть файл"), Toast.LENGTH_LONG).show(); return; }
                Lib.put(this, it);
                Intent x = new Intent(this, ApplyActivity.class);
                x.putExtra("item", it.id);
                x.putExtra("fresh", true);               // не применили и не сохранили — удалится
                startActivityForResult(x, REQ_APPLY_ITEM);
            });
        });
    }

    /** Выбор фото или видео прямо в «Галерее» Samsung; если её нет — системный выбор. */
    void pickFromGallery() {
        Intent i = new Intent(Intent.ACTION_PICK);
        i.setType("image/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"image/*", "video/*"});
        i.setPackage("com.sec.android.gallery3d");
        try { startActivityForResult(i, REQ_ADD); return; } catch (Throwable ignored) { }
        i.setPackage(null);
        try { startActivityForResult(i, REQ_ADD); } catch (Throwable e) { pickFile(); }
    }

    void importAndCrop(Uri uri) {
        Dialog wait = Glass.sheet(this, L.t("Добавляем обои…"), L.t("Копируем файл в «Мои обои»"), new String[]{}, null);
        Bg.run(() -> {
            Lib.Item it = Lib.newItem(L.t("Из галереи · ") + new java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(new java.util.Date()));
            it.tag = "gallery";
            Lib.Slot base = null;
            try { base = Lib.importUri(this, it, uri); } catch (Throwable e) {
                Store.log(this, L.t("импорт не удался: ") + e.getClass().getSimpleName());
            }
            // кадры под оба экрана считаем сразу, в фоне — чтобы потом открытие обоев ничего не досчитывало
            // в главном потоке и не переписывало библиотеку
            if (base != null) {
                try {
                    if (it.cover == null) it.cover = Smart.slotFor(this, it, base, Store.COVER);
                    if (it.inner == null) it.inner = Smart.slotFor(this, it, base, Store.INNER);
                } catch (Throwable ignored) { }
            }
            Lib.Slot fBase = base;
            runOnUiThread(() -> { wait.dismiss(); afterImport(it, fBase); });
        });
    }

    /** Добавление по прямой ссылке на картинку или видео. */
    void askUrl() {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = Glass.sheetBox(this);
        box.addView(Glass.title(this, L.t("По ссылке"), 20));
        TextView hint = Glass.text(this, L.t("Вставьте прямую ссылку на картинку или видео (заканчивается на .jpg, .png, .webp, .mp4 и т. п.)."),
                13, Glass.TEXT_2, false);
        hint.setLineSpacing(0, 1.2f);
        hint.setPadding(0, dp(8), 0, 0);
        box.addView(hint);
        android.widget.EditText et = new android.widget.EditText(this);
        et.setSingleLine(true);
        et.setHint("https://…");
        et.setTextColor(Glass.WHITE);
        et.setHintTextColor(Glass.TEXT_3);
        et.setTextSize(15);
        et.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);
        et.setPadding(dp(16), dp(12), dp(16), dp(12));
        et.setBackground(Glass.chrome(this, dp(20), false));
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
            CharSequence clip = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            if (clip != null && clip.toString().trim().startsWith("http")) et.setText(clip.toString().trim());
        }
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-1, -2);
        el.topMargin = dp(16);
        box.addView(et, el);
        TextView go = Glass.pill(this, L.t("Скачать"), true);
        go.setOnClickListener(v -> {
            String url = et.getText().toString().trim();
            if (!url.startsWith("http")) { et.setError(L.t("Нужна ссылка, начинающаяся с http")); return; }
            d.dismiss();
            importFromUrl(url);
        });
        box.addView(go, lp(14));
        TextView cancel = Glass.pill(this, L.t("Отмена"), false);
        cancel.setOnClickListener(v -> d.dismiss());
        box.addView(cancel, lp(10));
        Glass.showSheet(this, d, box);
    }

    void importFromUrl(String url) {
        Object[] st = statusSheet(L.t("Скачиваем…"), "0%");
        Dialog wait = (Dialog) st[0];
        TextView t = (TextView) st[1];
        Bg.run(() -> {
            String host = "";
            try { host = android.net.Uri.parse(url).getHost(); if (host.startsWith("www.")) host = host.substring(4); } catch (Throwable ignored) { }
            Lib.Item it = Lib.newItem(L.t("По ссылке") + (host == null || host.isEmpty() ? "" : " · " + host));
            it.tag = "url";
            Lib.Slot base = null;
            String err = null;
            try {
                java.io.File tmp = new java.io.File(getCacheDir(), "url.tmp");
                String type = Catalog.download(url, tmp, pct -> runOnUiThread(() -> t.setText(pct + "%")));
                boolean video = type != null ? type.startsWith("video/") : Catalog.isVideo(url);
                boolean image = type != null && type.startsWith("image/");
                if (!video && !image && !Catalog.isVideo(url) && !url.toLowerCase().matches(".*\\.(jpe?g|png|webp|heic|gif)(\\?.*)?$")) {
                    throw new IllegalStateException("not media: " + type);
                }
                String ext = video ? "mp4" : Catalog.ext(url);
                try (java.io.InputStream in = new java.io.FileInputStream(tmp)) { base = Lib.importStream(this, it, in, video, ext); }
                tmp.delete();
            } catch (Throwable e) {
                err = e.getMessage();
                Store.log(this, L.t("ссылка: ") + err);
            }
            Lib.Slot fBase = base;
            String fErr = err;
            runOnUiThread(() -> {
                wait.dismiss();
                if (fBase == null) {
                    Glass.sheet(this, L.t("Не получилось"), fErr != null && fErr.startsWith("not media")
                                    ? L.t("По ссылке не картинка и не видео. Нужна прямая ссылка на файл, а не на страницу.")
                                    : L.t("Не удалось скачать файл. Проверьте ссылку и интернет."),
                            new String[]{L.t("Закрыть")}, null);
                    return;
                }
                tab = "library";
                afterImport(it, fBase);
            });
        });
    }

    /** После добавления файла: выбор экранов и обрезка. */
    /** Добавленные, но ещё не подтверждённые обои (выбор экранов и обрезка не закончены). */
    String pendingImportId;

    void dropPendingImport() {
        if (pendingImportId == null) return;
        Lib.delete(this, pendingImportId);
        pendingImportId = null;
        refreshLibrary();
    }

    void afterImport(Lib.Item it, Lib.Slot fBase) {
                if (fBase == null) {
                    Toast.makeText(this, L.t("Не удалось открыть файл"), Toast.LENGTH_LONG).show();
                    return;
                }
                it.base = fBase;
                Lib.put(this, it);
                pendingImportId = it.id;                 // пока не выбрали экраны и не обрезали — это ещё черновик
                if (addFor != null) {
                    applyAfterCrop = addFor;
                    String target = addFor;
                    addFor = null;
                    openCrop(it.id, new String[]{target});
                    return;
                }
                if (!Store.foldable(this)) {openCrop(it.id,new String[]{here});return;}
        boolean image = !fBase.video();
                String[] opts = image
                        ? new String[]{L.t("Пара из одной картинки — авто"), L.t("Пара: обрезать под каждый экран"), L.t("Только внешний"), L.t("Только внутренний")}
                        : new String[]{L.t("Пара: внешний и внутренний"), L.t("Только внешний"), L.t("Только внутренний")};
                boolean[] chosen = {false};
                Dialog pick = Glass.sheet(this, L.t("Для каких экранов?"),
                        image ? L.t("«Авто»: вы обрезаете картинку под один экран, а версию для второго приложение сделает само — с мягко размытыми краями.")
                              : L.t("Обрезка подгонит обои точно под размер каждого экрана."),
                        opts, i -> {
                            chosen[0] = true;
                            int k = image ? i - 1 : i;
                            if (image && i == 0) {
                                // Основной экран — тот, чьи пропорции ближе к картинке
                                float a = fBase.w / (float) Math.max(1, fBase.h);
                                String primary = a < 0.65f ? Store.COVER : Store.INNER;
                                autoCompanion = it.id;
                                openCrop(it.id, new String[]{primary});
                                return;
                            }
                            String[] sc = k == 0 ? new String[]{Store.INNER, Store.COVER}
                                    : k == 1 ? new String[]{Store.COVER} : new String[]{Store.INNER};
                            openCrop(it.id, sc);
                        });
                // закрыли крестиком — ничего не выбрали, значит и в «Мои обои» не добавляем
                if (pick != null) pick.setOnDismissListener(d -> { if (!chosen[0]) dropPendingImport(); });
    }

    void openPreview(String id) {
        Intent i = new Intent(this, PreviewActivity.class);
        i.putExtra("item", id);
        startActivity(i);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    void openCrop(String id, String[] screens) {
        Intent i = new Intent(this, CropActivity.class);
        i.putExtra("item", id);
        i.putExtra("screens", screens);
        startActivityForResult(i, REQ_CROP);
    }
}
