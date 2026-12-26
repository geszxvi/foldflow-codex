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
    private TextView resultCount;

    boolean matches(Lib.Item it, String f) {
        Lib.Slot a = it.any();
        boolean video = a != null && a.video();
        switch (f) {
            case "pairs": return it.kept && it.pair();
            case "video": return it.kept && video;
            case "image": return it.kept && a != null && !video;
            case "fav": return it.kept && it.fav;
            case "ai": return it.kept && "ai".equals(it.tag);
            case "surprise": return "surprise".equals(it.tag);
            default: return it.kept;
        }
    }

    /** col — шапка, подборки и место; main — фильтры и сетка (на широком экране это правая колонка). */
    void buildLibrary(LinearLayout col, LinearLayout main, boolean inner) {
        boolean wide = main != col || libFill;
        List<Lib.Item> items = Lib.all(this);
        // Search, sort and filters belong to this list only.
        if(!Store.foldable(this)&&"pairs".equals(prefs.getString("lib_filter","all")))prefs.edit().putString("lib_filter","all").apply();
        String f = prefs.getString("lib_filter", "all"), so = prefs.getString("lib_sort", "new");
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        View find = Glass.circle(this, R.drawable.ic_search, 38);
        View sortB = Glass.circle(this, R.drawable.ic_sort, 38);
        sortB.setOnClickListener(v -> {
            Filters.Set_ sort = new Filters.Set_("lib_");
            sort.add(new Filters.Group("sort", "", "new", LIB_S_L, LIB_S_V));
            sort.load(this);
            Filters.show(this, L.t("Сортировка"), sort, this::refreshLibrary);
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
        boolean folder=sub!=null&&sub.startsWith("folder:");
        TextView count=resultCount=Glass.text(this,"",14,Glass.TEXT_2,false);
        count.setSingleLine(true);count.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.addView(count,new LinearLayout.LayoutParams(0,-2,1f));
        FrameLayout filter=Glass.circle(this,R.drawable.ic_sliders,42);
        Glass.RingBorder ring=new Glass.RingBorder(this,dp(21));
        filter.addView(ring,new FrameLayout.LayoutParams(-1,-1));
        ring.setAlpha(!"all".equals(f)||folder?1f:0f);
        filter.setContentDescription(L.t("Фильтры"));
        filter.setOnClickListener(v->{
            List<String> keys=new java.util.ArrayList<>(),labels=new java.util.ArrayList<>();
            for(int i=0;i<LIB_F_V.length;i++){
                String key=LIB_F_V[i];
                if("pairs".equals(key)&&!Store.foldable(this))continue;
                int n=0;for(Lib.Item it:items)if(matches(it,key))n++;
                if(n==0&&!"all".equals(key)&&!key.equals(f))continue;
                keys.add(key);labels.add(LIB_F_L[i]);
            }
            Filters.Set_ filters=new Filters.Set_("lib_");
            filters.add(new Filters.Group("filter",L.t("Тип обоев"),"all",
                    labels.toArray(new String[0]),keys.toArray(new String[0])));
            filters.val.put("filter",f);
            List<String> names=new java.util.ArrayList<>(folders());
            if(!names.isEmpty()||folder){
                names.add(0,"");
                String[] titles=names.toArray(new String[0]);
                titles[0]=L.t("Все");
                filters.add(new Filters.Group("folder",L.t("Папки"),"",titles,names.toArray(new String[0])));
                filters.val.put("folder",folder?sub.substring(7):"");
            }
            Filters.show(this,filters,()->{
                String name=filters.get("folder");
                sub=name.isEmpty()?filters.get("filter"):"folder:"+name;
                build();
            });
        });
        bar.addView(filter);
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
        libGrid = grid;
        libInner = inner;
        fillGrid(items, f, so);
        updateSelectionBar();
    }

    // ---------- «Мои обои»: главная — карточки-секции, как в настройках обоев Samsung ----------

    void buildLibraryHome(LinearLayout col, boolean inner) {
        libGrid=null;
        if(!prefs.getBoolean("sys_hide_daily",false))col.addView(dailyCard(),lp(16));
        boolean any=false,fav=false,ai=false;
        for(Lib.Item x:Lib.all(this))if(x.kept){
            any=true;fav|=x.fav;ai|="ai".equals(x.tag);
        }
        if(any)col.addView(mineSection(inner,"all",L.t("Библиотека")),lp(16));
        else {
            TextView get=Glass.pill(this,L.t("Выбрать из Fold Flow"),true);
            get.setOnClickListener(v->openShowcase());col.addView(get,lp(16));
        }
        if(fav)col.addView(mineSection(inner,"fav",L.t("Избранное")),lp(16));
        col.addView(gallerySection(),lp(16));
        if(ai)col.addView(mineSection(inner,"ai",L.t("Созданные с ИИ")),lp(16));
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
        head.setBaselineAligned(false);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(2), 0, dp(2));
        TextView t = Glass.text(this, title, 17, Glass.WHITE, false);
        t.setIncludeFontPadding(false);
        head.addView(t);
        if (count != null) {
            TextView n = Glass.text(this, count, 14, Glass.TEXT_3, false);
            n.setIncludeFontPadding(false);
            n.setPadding(dp(8), 0, 0, 0);
            head.addView(n);
            // Centre actual glyphs, including digits in a smaller font.
            head.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,or,ob) -> {
                android.graphics.Rect letters = new android.graphics.Rect();
                android.graphics.Rect digits = new android.graphics.Rect();
                t.getPaint().getTextBounds(title,0,title.length(),letters);
                n.getPaint().getTextBounds(count,0,count.length(),digits);
                float mid = t.getTop() + t.getBaseline() + letters.exactCenterY();
                n.setTranslationY(mid - (n.getTop() + n.getBaseline() + digits.exactCenterY()));
            });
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
            case "pairs": return L.t("Пары");
            case "image": return L.t("Картинки");
            case "surprise": return L.t("Находки");
            default: return L.t("Все обои");
        }
    }

    View mineSection(boolean inner,String filter,String title) {
        List<Lib.Item> items = Lib.all(this);
        List<Lib.Item> mine = new java.util.ArrayList<>();
        for (Lib.Item x : items) if (matches(x, filter)) mine.add(x);
        String curC = prefs.getString(Store.activeKey(Store.COVER), null), curI = prefs.getString(Store.activeKey(Store.INNER), null);
        List<String> used=Store.history(this);
        mine.sort((a, b) -> {
            boolean aa = a.id.equals(curC) || a.id.equals(curI), bb = b.id.equals(curC) || b.id.equals(curI);
            if (aa != bb) return aa ? -1 : 1;
            int x=used.indexOf(a.id),y=used.indexOf(b.id);
            if(x!=y)return Integer.compare(x<0?Integer.MAX_VALUE:x,y<0?Integer.MAX_VALUE:y);
            return Long.compare(b.created, a.created);
        });
        LinearLayout c = section(title, String.valueOf(mine.size()), () -> openLibraryList(filter));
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
                openLibraryList(filter);
                return true;
            });
            cells.add(t);
        }
        c.addView(cellRow(cells, perRow), lp(10));

        return c;
    }

    /** «Галерея» — как в настройках обоев Samsung: недавние, избранное, видео и загрузка из галереи телефона. */
    boolean inner() { return Store.INNER.equals(here); }

    View gallerySection() {
        LinearLayout c = section(L.t("Галерея"), null, this::pickFromGallery);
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
    View collectionCell(Collection.Pair p, int tileH) {
        return collectionCell(p,tileH,false);
    }

    private String pairStatus(Collection.Pair p, boolean choosing) {
        boolean phone=Collection.portrait(this,p);
        long bytes=phone?p.phoneBytes:p.coverBytes+p.innerBytes;
        String origin=Collection.origin(this,p);
        String label=bytes>0?mb(bytes):"";
        String size=label;
        if(choosing && !label.isEmpty())label=L.t("Скачать")+" · "+label;
        for(Lib.Item x:cardItems()) {
            if(origin.equals(x.origin) && (x.kept||x.ready)){
                label=x.ready?L.t("Готово к просмотру"):L.t("Сохранено"); break;
            }
            if(x.kept && Collection.sameWork(p,x) && !Collection.otherVariant(this,x))
                label=L.t("Обновить")+" · "+size;
        }
        if(failedDownloads.contains(p.id))label=L.t("Повторить");
        return label;
    }

    View collectionCell(Collection.Pair p, int tileH, boolean compact) {
        if(p.colors.isEmpty())return pairCell(p,tileH,compact);
        FrameLayout host=new FrameLayout(this);
        Runnable bind=()->{
            Collection.Pair selected=p.selected(this);
            if(host.getChildCount()>0 && host.getChildAt(0).getTag()==selected)return;
            host.removeAllViews();
            View cell=pairCell(selected,tileH,compact);
            cell.setTag(selected);
            host.addView(cell,new FrameLayout.LayoutParams(-1,-2));
        };
        bind.run();
        host.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){cardInfo.put(v,bind);bind.run();}
            public void onViewDetachedFromWindow(View v){cardInfo.remove(v);}
        });
        return host;
    }

    private View pairCell(Collection.Pair p,int tileH,boolean compact) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        CollectionFiles.Media th = !Store.foldable(this) && p.phoneThumb != null ? p.phoneThumb : p.thumb;
        FrameLayout t = webTile(null, null, tileH, () -> pickCollection(p));
        Thumbs.collection(this, th, (android.widget.ImageView)t.getChildAt(0), Math.max(1, sectionInnerW() / 2));
        t.setContentDescription(p.colors.isEmpty()?p.cardTitle():p.name+" · "+L.t("Выберите цвет"));
        if(!p.colors.isEmpty()) ColorPicker.badge(this,t,p);
        t.setTag("work:"+p.id);
        if(!Collection.portrait(this,p))((ImageView)t.getChildAt(0)).setScaleType(ImageView.ScaleType.FIT_CENTER);
        DownloadRing.add(t, p);
        cell.addView(t, new LinearLayout.LayoutParams(-1, tileH));
        TextView nm = Glass.text(this, p.cardTitle(), 13, Glass.TEXT_2, false);
        nm.setSingleLine(true);
        nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nm.setPadding(dp(4), dp(8), dp(4), 0);
        cell.addView(nm);
        if(compact)return cell;
        TextView info=Glass.text(this,"",12,Glass.TEXT_3,false);
        info.setPadding(dp(4),dp(1),0,0);
        info.setSingleLine(true);
        Runnable status=()->{
            String label=pairStatus(p,false);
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

    /** Вся коллекция — вложенная страница каталога: выезжает справа, как «Все обои». */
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
    static void refreshAfterTrim() {
        LibraryPart host = foreground.get();
        if (host != null && !host.isFinishing() && !host.isDestroyed()) {
            host.refreshCards();
            if (host.visibleStorage != null) host.visibleStorage.update(false);
        }
    }

    static void forgetTransfer(){latest=null;}
    private void reviewItem(Lib.Item item){
        forgetTransfer();
        if (item.ready && !Lib.openingPreview(this, item.id)) {
            refreshCards();
            Toast.makeText(this, L.t("Нажмите ещё раз для загрузки"), Toast.LENGTH_SHORT).show();
            return;
        }
        Intent x=new Intent(this,ApplyActivity.class);
        x.putExtra("item",item.id).putExtra("fresh",item.ready);
        startActivityForResult(x,REQ_APPLY_ITEM);
    }
    private android.widget.GridView allGrid;
    String allAnchor="",allQuery="";
    boolean sortByName;
    void rememberGrid(){
        if(allGrid==null||!allGrid.isAttachedToWindow())return;
        Object p=allGrid.getItemAtPosition(allGrid.getFirstVisiblePosition());
        if(p instanceof Collection.Pair pair)allAnchor=pair.id;
    }

    View collectionPage(){
        rememberGrid();
        LinearLayout outer=new LinearLayout(this);
        outer.setPadding(0,insetTop,0,insetBottom);
        outer.setOrientation(LinearLayout.VERTICAL);
        int width=getResources().getDisplayMetrics().widthPixels;
        int side=width>=dp(600)?dp(32):dp(16);
        int cols=width>=dp(960)?Math.max(4,width/dp(210)):width>=dp(760)?4:width>=dp(550)?3:2;
        int w=(width-2*side-dp(10)*(cols-1))/cols;
        int h=Math.max(dp(84),Math.round(w*(Store.foldable(this)?.74f:1.75f)));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(side,dp(12),side,0);
        View back=Glass.circle(this,R.drawable.ic_back,44);
        back.setOnClickListener(v->onBackPressed());head.addView(back);
        head.addView(Glass.title(this,L.t("Вся коллекция"),24),new LinearLayout.LayoutParams(0,-2,1));
        View find=Glass.circle(this,R.drawable.ic_search,42);
        View sort=Glass.circle(this,R.drawable.ic_sort,42);
        head.addView(find);head.addView(sort);outer.addView(head);
        android.widget.EditText query=new android.widget.EditText(this);
        query.setHint(L.t("Найти по названию"));query.setSingleLine(true);query.setText(allQuery);
        query.setTextColor(Glass.WHITE);query.setHintTextColor(Glass.TEXT_3);query.setTextSize(15);
        query.setBackground(Glass.chrome(this,dp(24),false));query.setPadding(dp(16),dp(10),dp(12),dp(10));
        query.setVisibility(allQuery.isEmpty()?View.GONE:View.VISIBLE);
        LinearLayout.LayoutParams qlp=lp(10);qlp.leftMargin=qlp.rightMargin=side;outer.addView(query,qlp);
        TextView empty=Glass.text(this,"",15,Glass.TEXT_2,false);
        empty.setGravity(Gravity.CENTER);outer.addView(empty,lp(8));
        android.widget.GridView grid=new android.widget.GridView(this);allGrid=grid;
        grid.setNumColumns(cols);grid.setHorizontalSpacing(dp(10));grid.setVerticalSpacing(dp(14));
        grid.setPadding(side,dp(12),side,dp(115));grid.setClipToPadding(false);
        grid.setVerticalScrollBarEnabled(false);
        outer.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        List<Collection.Pair> rows=new java.util.ArrayList<>();
        android.widget.BaseAdapter adapter=new android.widget.BaseAdapter(){
            public int getCount(){return rows.size();}
            public Object getItem(int i){return rows.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View recycled,android.view.ViewGroup parent){
                Collection.Pair p=rows.get(i);
                if(recycled!=null&&recycled.getTag()==p)return recycled;
                View cell=collectionCell(p,h);cell.setTag(p);return cell;
            }
        };
        grid.setAdapter(adapter);
        Runnable render=()->{
            rows.clear();
            String term=allQuery.trim().toLowerCase(java.util.Locale.ROOT);
            for(Collection.Pair p:Collection.cards(Collection.cached(this)))
                if(p.matches(term))rows.add(p);
            if(sortByName)rows.sort((x,y)->x.cardTitle().compareToIgnoreCase(y.cardTitle()));
            else rows.sort(java.util.Comparator.comparingInt(x->x.order));
            empty.setText(L.t("Ничего не найдено"));empty.setVisibility(rows.isEmpty()?View.VISIBLE:View.GONE);
            adapter.notifyDataSetChanged();
            int index=0;
            for(int i=0;i<rows.size();i++)if(rows.get(i).id.equals(allAnchor)){index=i;break;}
            grid.setSelection(index);
        };
        query.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){allQuery=t.toString();allAnchor="";render.run();}
            public void afterTextChanged(android.text.Editable t){}
        });
        find.setOnClickListener(v->{
            android.view.inputmethod.InputMethodManager im=getSystemService(android.view.inputmethod.InputMethodManager.class);
            if(query.getVisibility()==View.VISIBLE){im.hideSoftInputFromWindow(query.getWindowToken(),0);query.setText("");query.setVisibility(View.GONE);}
            else{query.setVisibility(View.VISIBLE);query.requestFocus();im.showSoftInput(query,0);}
        });
        sort.setOnClickListener(v->{
            Filters.Set_ order=new Filters.Set_("collection_");
            order.add(new Filters.Group("sort","","new",new String[]{L.t("Новые"),L.t("По названию")},new String[]{"new","name"}));
            order.val.put("sort",sortByName?"name":"new");
            Filters.show(this,L.t("Сортировка"),order,()->{
                sortByName="name".equals(order.get("sort"));allAnchor="";render.run();
            });
        });
        if(!Collection.cached(this).isEmpty())render.run();
        else{
            empty.setText(L.t("Загружаем…"));
            Bg.run(()->{Collection.load(this);runOnUiThread(render);});
        }
        return outer;
    }
    void pickCollection(Collection.Pair p) {
        if(p.colors.isEmpty()){openCollection(p);return;}
        forgetTransfer();
        ColorPicker.show(this,p.selected(this),option->pairStatus(option,true),choice->{
            prefs.edit().putString("collection_color_"+choice.group,choice.work).apply();
            refreshCards();
            openCollection(choice);
        });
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
        WallpaperStorage.onResume(this);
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
                boolean noSpace = false;
                try {
                    loaded = Collection.download(app, pair, old==null?"":old.id, pc -> transferUi.post(() -> progress(pc)));
                } catch (Throwable e) {
                    noSpace = e instanceof ImportFiles.Failure failure && failure.reason == ImportFiles.Reason.SPACE;
                    Store.log(app,L.t("коллекция: ") + e.getMessage());
                }
                boolean storage = noSpace;
                Lib.Item item = loaded;
                transferUi.post(() -> {
                    try {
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
                        else Toast.makeText(host,storage ? L.t("Недостаточно свободного места") : L.t("Не удалось загрузить. Нажмите ещё раз."),Toast.LENGTH_LONG).show();
                    } finally {
                        if (item != null) Lib.releasePreview(item.id);
                        WallpaperStorage.schedule(app);
                    }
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

    LinearLayout libGrid;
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

    void fillGrid(List<Lib.Item> items, String f, String so) {
        LinearLayout col = libGrid;
        tileRefs.clear();
        gridOrder.clear();
        boolean inner = libInner;
        List<Lib.Item> shown = new java.util.ArrayList<>();
        String needle = libQuery.toLowerCase();
        for (Lib.Item x : items) if ((sub==null||!sub.startsWith("folder:")||x.folder.equals(sub.substring(7))) && matches(x, f) && (needle.isEmpty() || x.name.toLowerCase().contains(needle) || x.shown(this).toLowerCase().contains(needle))) shown.add(x);
        if(resultCount!=null)resultCount.setText(shown.size()+" "+plural(shown.size()));
        if ("name".equals(so)) shown.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        else if ("used".equals(so)) {
            List<String> h = Store.history(this);
            shown.sort((a, b) -> {
                int ia = h.indexOf(a.id), ib = h.indexOf(b.id);
                if (ia < 0) ia = 999; if (ib < 0) ib = 999;
                return ia != ib ? Integer.compare(ia, ib) : Long.compare(b.created, a.created);
            });
        } else shown.sort((a, b) -> Long.compare(b.created, a.created));

        if (shown.isEmpty()) {
            TextView e = Glass.text(this, busy ? L.t("Готовим встроенные обои…")
                    : !libQuery.isEmpty() ? L.t("Ничего не нашлось по «") + libQuery + "»" : L.t("Здесь пока пусто"), 14, Glass.TEXT_3, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(40), 0, 0);
            col.addView(e);
            return;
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
        if (!Lib.editSelection(this, selected, name)) { Lib.saveError(this); return; }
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
                if (!Lib.editSelection(this, selected, null)) { Lib.saveError(this); return; }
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
    private final android.os.Handler undoTimer = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable purgeNow = () -> purgePending(true);

    /** Пока видно «Вернуть», на диске ещё ничего не удалено. */
    void deleteItems(java.util.List<String> ids) {
        purgePending(false);
        pendingPurge.addAll(Lib.hideForUndo(this, ids));
        if (pendingPurge.size() < ids.size()) {
            boolean active = false;
            for (String id : ids) if (Lib.active(this, id)) active = true;
            Toast.makeText(this, active ? L.t("Установленные обои оставлены. Сначала смените их на экранах.")
                    : L.t("Не удалось удалить обои"), Toast.LENGTH_LONG).show();
        }
        if (pendingPurge.isEmpty()) { if (undoBar != null) undoBar.setVisibility(View.GONE); return; }
        showUndo(pendingPurge.size() == 1 ? "«" + pendingPurge.get(0).name + L.t("» удалены") : L.t("Удалено: ") + pendingPurge.size());
    }

    private void purgePending(boolean hide) {
        undoTimer.removeCallbacks(purgeNow);
        if (hide && undoBar != null)
            undoBar.animate().alpha(0f).setDuration(150).withEndAction(() -> { if (pendingPurge.isEmpty()) undoBar.setVisibility(View.GONE); }).start();
        java.util.List<Lib.Item> list = new java.util.ArrayList<>(pendingPurge);
        pendingPurge.clear();
        if (!list.isEmpty()) Bg.run(() -> {
            if (Lib.finishDelete(this, list)) return;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(this, L.t("Не удалось удалить обои"), Toast.LENGTH_LONG).show();
                refreshLibrary();
            });
        });
    }

    private void undoDelete() {
        undoTimer.removeCallbacks(purgeNow);
        Lib.undo(this, pendingPurge);
        pendingPurge.clear();
        if (undoBar != null) undoBar.animate().alpha(0f).setDuration(150).withEndAction(() -> undoBar.setVisibility(View.GONE)).start();
        refreshLibrary();
    }

    void cancelUndoOnDestroy() {
        undoTimer.removeCallbacks(purgeNow);
        if (!pendingPurge.isEmpty()) Lib.undo(this, pendingPurge);
        pendingPurge.clear();
    }

    void reattachUndo() {
        if (pendingPurge.isEmpty() || undoBar == null) return;
        showUndo(((TextView) undoBar.getChildAt(0)).getText().toString());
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
        undoBar.animate().cancel();
        undoBar.setVisibility(View.VISIBLE);
        undoBar.setAlpha(0f);
        undoBar.setTranslationY(dp(16));
        undoBar.animate().alpha(1f).translationY(0).setDuration(220).start();
        undoTimer.removeCallbacks(purgeNow);
        undoTimer.postDelayed(purgeNow, 5000);
    }

    // ---------- место на телефоне ----------

    private StoragePanel visibleStorage;

    View storageLine() { return new StoragePanel(); }

    private final class StoragePanel extends LinearLayout {
        final TextView installed, saved, previews, thumbs, temporary, auxiliary, available, note, clean;
        boolean working;

        StoragePanel() {
            super(LibraryPart.this);
            setOrientation(VERTICAL);
            installed = row(L.t("Установленные обои"), false);
            saved = row(L.t("Другие сохранённые обои"), false);
            previews = row(L.t("Предпросмотры"), false);
            thumbs = row(L.t("Миниатюры"), false);
            temporary = row(L.t("Временные файлы"), false);
            auxiliary = row(L.t("Вспомогательные видео"), false);
            available = row(L.t("Можно освободить"), true);
            note = Glass.text(getContext(), L.t("Считаем место…"), 12, Glass.TEXT_3, false);
            addView(note, lp(8));
            clean = Glass.pill(getContext(), L.t("Освободить место"), false);
            clean.setEnabled(false);
            clean.setOnClickListener(v -> update(true));
            addView(clean, lp(12));
        }

        private TextView row(String label, boolean total) {
            LinearLayout line = new LinearLayout(getContext());
            line.setGravity(Gravity.CENTER_VERTICAL);
            int color = total ? Glass.WHITE : Glass.TEXT_2;
            line.addView(Glass.text(getContext(), label, total ? 15 : 13, color, false),
                    new LinearLayout.LayoutParams(0, -2, 1));
            TextView value = Glass.text(getContext(), "—", total ? 15 : 13, color, false);
            value.setPadding(dp(8), 0, 0, 0);
            line.addView(value);
            addView(line, lp(total ? 16 : 6));
            return value;
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            visibleStorage = this;
            update(false);
        }

        @Override protected void onDetachedFromWindow() {
            if (visibleStorage == this) visibleStorage = null;
            super.onDetachedFromWindow();
        }

        private String size(long bytes) {
            if (bytes == 0) return "0" + L.t(" МБ");
            if (bytes < 1048576L) return Math.max(1L, bytes / 1024) + L.t(" КБ");
            return String.format(java.util.Locale.getDefault(), "%.1f", bytes / 1048576.0) + L.t(" МБ");
        }

        void update(boolean clear) {
            if (working) return;
            working = true;
            clean.setEnabled(false);
            clean.setAlpha(0.5f);
            if (clear) note.setText(L.t("Освобождаем место…"));
            Bg.run(() -> {
                try {
                    WallpaperStorage.Usage usage = WallpaperStorage.inspect(getApplicationContext(), clear);
                    runOnUiThread(() -> showUsage(usage, clear));
                } catch (Exception failed) {
                    runOnUiThread(() -> showUsage(null, clear));
                }
            });
        }

        void showUsage(WallpaperStorage.Usage usage, boolean clear) {
            working = false;
            if (clear && !isDestroyed() && !isFinishing()) refreshCards();
            if (visibleStorage != this || isFinishing() || isDestroyed()) return;
            if (usage == null) {
                note.setText(L.t("Не удалось проверить хранилище"));
                clean.setText(L.t("Повторить"));
                clean.setOnClickListener(v -> update(false));
            } else {
                installed.setText(size(usage.installed));
                saved.setText(size(usage.saved));
                previews.setText(size(usage.previews));
                thumbs.setText(size(usage.thumbs));
                temporary.setText(size(usage.temporary));
                auxiliary.setText(size(usage.auxiliary));
                available.setText(size(usage.available));
                note.setText(L.t("Установленные и сохранённые обои останутся."));
                clean.setText(L.t("Освободить место"));
                clean.setOnClickListener(v -> update(true));
                if (clear) Toast.makeText(getContext(), L.t("Освобождено ") + size(usage.freed)
                        + (usage.incomplete ? L.t(". Часть файлов осталась.") : ""), Toast.LENGTH_SHORT).show();
            }
            clean.setEnabled(usage == null || usage.available > 0);
            clean.setAlpha(clean.isEnabled() ? 1f : 0.5f);
        }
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
    boolean applyTo(Lib.Item it, String target, String... screens) {
        boolean lockOnly = "lock".equals(target);
        synchronized (Lib.class) {
            if (!Lib.available(this, it.id)) { Lib.saveError(this); return false; }
            SharedPreferences.Editor e = prefs.edit();
            for (String s : screens) {
                String home = Store.activeKey(s), lock = Store.lockKey(s);
                String current = prefs.getString(home, null);
                if (lockOnly) {
                    if (it.id.equals(current)) e.remove(lock);
                    else e.putString(lock, it.id);
                    continue;
                }
                if ("both".equals(target)) e.remove(lock);
                else if ("home".equals(target)) {
                    // Смена только рабочего стола сохраняет прежнюю блокировку.
                    if (prefs.getString(lock, null) == null && current != null && !current.equals(it.id))
                        e.putString(lock, current);
                    if (it.id.equals(prefs.getString(lock, null))) e.remove(lock);
                }
                e.putString(home, it.id);
            }
            if (!lockOnly) lastApplyAt = System.currentTimeMillis();
            e.apply();
            Store.markUsed(this, it.id);
        }
        if (target != null) {
            if (!lockOnly && !skipTone) getWindow().getDecorView().postDelayed(() -> Tone.check(this, this::launchPicker), 900);
            skipTone = false;
        }
        if (lockOnly) {
            Toast.makeText(this, L.t("Поставлены на экран блокировки"), Toast.LENGTH_SHORT).show();
            if ("library".equals(tab)) refreshLibrary(); else build();
            return true;
        }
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
        return true;
    }

    void apply(Lib.Item it, String... screens) {
        applyTo(it, null, screens);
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
        if (!MediaImport.content(first) || (second != null && !MediaImport.content(second))) {
            Toast.makeText(this, L.t("Не удалось открыть файл"), Toast.LENGTH_LONG).show();
            return;
        }
        String org = "u:" + first + (second != null ? "|" + second : "");
        Lib.Item same = Lib.byOrigin(this, org);
        if (same != null) { openExisting(same, true); return; }
        MediaImport job = galleryImport();
        job.item.origin = org;
        Dialog wait = Glass.sheet(this, L.t("Готовим предпросмотр…"), null, new String[]{}, null);
        runImport(job, wait, true, null, () -> {
            Lib.Slot a = job.read(first);
            Lib.Slot b = second == null ? a : job.read(second);
            job.item.base = b;
            job.item.cover = Smart.slotFor(this, job.item, a, Store.COVER);
            job.item.inner = Smart.slotFor(this, job.item, b, Store.INNER);
            return null;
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

    private MediaImport galleryImport() {
        return new MediaImport(this, L.t("Из галереи · ") +
                new java.text.SimpleDateFormat("d MMM", java.util.Locale.getDefault()).format(new java.util.Date()), "gallery");
    }

    void importAndCrop(Uri uri, String target) {
        MediaImport job = galleryImport();
        Dialog wait = Glass.sheet(this, L.t("Добавляем обои…"), L.t("Копируем файл в «Мои обои»"), new String[]{}, null);
        runImport(job, wait, false, target, () -> {
            job.item.base = job.read(uri);
            job.item.cover = Smart.slotFor(this, job.item, job.item.base, Store.COVER);
            job.item.inner = Smart.slotFor(this, job.item, job.item.base, Store.INNER);
            return null;
        });
    }

    /** Обои уже есть: «Применить» — открыть их окно применения, иначе просто сказать, где они. */
    void openExisting(Lib.Item it, boolean applyNow) {
        if (applyNow) {
            Intent x = new Intent(this, ApplyActivity.class);
            x.putExtra("item", it.id);
            startActivityForResult(x, REQ_APPLY_ITEM);
        } else {
            android.widget.Toast.makeText(this, L.t("Эти обои уже есть в «Моих обоях»"), android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    @Override void importFile(String token, boolean applyNow, String name, String tag) {
        if (!applyNow) {
            tab = "library";
            sub = null;
            if (dock != null && dock.getActive() != tabIndex(tab)) switchTab(tab); else build();
        }
        MediaImport job = new MediaImport(this, name != null ? name : L.t("Мои обои ") + (Lib.all(this).size() + 1), tag);
        Dialog wait = Glass.sheet(this, L.t("Добавляем обои…"), null, new String[]{}, null);
        runImport(job, wait, applyNow, null, () -> {
            java.io.File file = MediaImport.files(this).take(token);
            try {
                job.item.origin = Lib.fileKey(file);
                Lib.Item same = Lib.byOrigin(this, job.item.origin);
                if (same != null) return same;
                job.item.base = job.take(file);
                return null;
            } finally { file.delete(); }
        });
    }

    // Work returns an existing item when the download was already saved.
    private interface ImportWork { Lib.Item prepare() throws Exception; }

    private MediaImport activeImport;

    boolean importBusy() {
        return activeImport != null || MediaImport.lookup(pendingImportId) != null;
    }

    private void runImport(MediaImport job, Dialog wait, boolean preview, String target, ImportWork work) {
        activeImport = job;
        wait.setOnCancelListener(d -> job.requestCancel());
        Bg.run(() -> {
            Lib.Item existing = null;
            String error = null;
            try { existing = work.prepare(); }
            catch (Exception | OutOfMemoryError ex) {
                error = job.importError(ex);
                Store.log(this, L.t("импорт не удался: ") + ex.getClass().getSimpleName());
            }
            Lib.Item same = existing;
            String failure = error;
            runOnUiThread(() -> {
                boolean superseded = activeImport != job;
                if (!superseded) activeImport = null;
                boolean stopped = superseded || job.canceled || !wait.isShowing() || isDestroyed() || isFinishing();
                if (!isDestroyed()) wait.dismiss();
                if (stopped || failure != null || same != null) {
                    Bg.run(job::cancel);
                    if (stopped) return;
                    if (failure != null && "url".equals(job.item.tag))
                        Glass.sheet(this, L.t("Не получилось"), failure, new String[]{L.t("Закрыть")}, null);
                    else if (failure != null) Toast.makeText(this, failure, Toast.LENGTH_LONG).show();
                    else openExisting(same, preview);
                    return;
                }
                MediaImport.stage(job.item);
                if (preview) {
                    Intent x = new Intent(this, ApplyActivity.class);
                    x.putExtra("item", job.item.id).putExtra("fresh", true);
                    startActivityForResult(x, REQ_APPLY_ITEM);
                } else afterImport(job.item, target);
            });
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
        TextView t = (TextView) st[1];
        String host = Uri.parse(url).getHost();
        MediaImport job = new MediaImport(this, L.t("По ссылке") +
                (host == null || host.isEmpty() ? "" : " · " + host.replaceFirst("^www[.]", "")), "url");
        runImport(job, (Dialog) st[0], false, null, () -> {
            java.io.File tmp = MediaImport.download(this, url, pct -> runOnUiThread(() -> t.setText(pct + "%")));
            try { job.item.base = job.take(tmp); }
            finally { tmp.delete(); }
            return null;
        });
    }

    /** Добавленные, но ещё не подтверждённые обои (выбор экранов и обрезка не закончены). */
    String pendingImportId;

    void dropPendingImport() {
        if (pendingImportId == null) return;
        MediaImport.drop(pendingImportId);
        pendingImportId = null;
        refreshLibrary();
    }

    void afterImport(Lib.Item it, String target) {
        if ("url".equals(it.tag)) tab = "library";
        Lib.Slot fBase = it.base;
        pendingImportId = it.id;
        applyAfterCrop = target;
        autoCompanion = null;
        if (target != null) {
            openCrop(it.id, new String[]{target});
            return;
        }
        if (!Store.foldable(this)) { openCrop(it.id, new String[]{here}); return; }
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
        pick.setOnDismissListener(d -> {
            if (chosen[0]) return;
            MediaImport.drop(it.id);
            if (it.id.equals(pendingImportId)) pendingImportId = null;
        });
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
