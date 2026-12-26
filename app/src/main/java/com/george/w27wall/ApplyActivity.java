package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * «Применить» из каталога: обои сразу видны на макете внешнего и внутреннего экрана.
 * Для каждого экрана — включить/выключить, «Заполнить» (обрезка) или «Целиком» (с размытыми полями),
 * «Подогнать» вручную. Результат — id обоев и выбранные экраны.
 */
public class ApplyActivity extends Activity {

    private static final int REQ_CROP = 1;
    private Lib.Item item;
    private final String[] SCREENS = {Store.COVER, Store.INNER};
    private final boolean[] on = {true, true};
    private final ImageView[] shots = new ImageView[2];
    private final android.view.TextureView[] plays = new android.view.TextureView[2];
    private android.media.MediaPlayer playMp;
    private final java.util.List<Runnable> refreshers = new java.util.ArrayList<>();
    private boolean done, fresh;
    private String target = "both";
    private final boolean[] derived = {true, true};    // экран показывает исходную картинку (или её «целиком»)

    private final WallpaperStorage.Review review = new WallpaperStorage.Review();

    @Override protected void onDestroy() {
        review.close();
        super.onDestroy();
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Glass.edgeToEdge(this);
        item = review.open(this, getIntent().getStringExtra("item"));
        if (item == null) { finish(); return; }
        fresh = getIntent().getBooleanExtra("fresh", false);
        boolean changed = item.base == null;
        if (item.base == null) item.base = item.any();
        if (item.base == null) { finish(); return; }
        // Новые: на оба экрана. Свои обои: включены те экраны, для которых у них уже есть половинка.
        if (!fresh && (item.cover != null || item.inner != null)) { on[0] = item.cover != null; on[1] = item.inner != null; }
        // «Заполнить/Целиком» имеют смысл только для половинки, сделанной из исходной картинки.
        // У пар из двух разных файлов (W27, сюрпризы-пары) эти кнопки испортили бы вторую половинку.
        Lib.Slot[] was = {item.cover, item.inner};
        for (int i = 0; i < 2; i++)
            derived[i] = was[i] == null || was[i].src.equals(item.base.src) || was[i].src.startsWith("auto_")
                    || (was[i].video() && !item.base.video());     // «живое фото» из этой же картинки
        // умная обрезка: главное в кадре (лицо, объект) остаётся видно на каждом экране
        if (item.cover == null) { item.cover = Smart.slotFor(this, item, item.base, Store.COVER); changed = true; }
        if (item.inner == null) { item.inner = Smart.slotFor(this, item, item.base, Store.INNER); changed = true; }
        // Сохраняем, только если что-то действительно дополнили: просто открыть обои — не повод
        // переписывать библиотеку и будить живые обои
        Lib.restoreDraft(state,item);
        if(state!=null){
            built=true;sel=state.getInt("focus",0);target=state.getString("target",target);
            on[0]=state.getBoolean("cover",on[0]);on[1]=state.getBoolean("inner",on[1]);
            showIcons=state.getBoolean("icons",showIcons);darkText=state.getBoolean("dark",darkText);
            toneTouched=state.getBoolean("manual",toneTouched);
        }
        Store.log(this, "открыты обои «" + item.name + "»" + (changed ? " (дополнены)" : ""));
        setResult(RESULT_CANCELED, new Intent().putExtra("item", item.id).putExtra("fresh", fresh));
        lastDpi = getResources().getConfiguration().densityDpi;
        buildUi();
    }

    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);if(item==null)return;
        Lib.draft(b,item);b.putInt("focus",sel);b.putString("target",target);
        b.putBoolean("cover",on[0]);b.putBoolean("inner",on[1]);
        b.putBoolean("icons",showIcons);b.putBoolean("dark",darkText);b.putBoolean("manual",toneTouched);
    }
    private boolean saveMetadata() {
        synchronized (Lib.class) {
            Lib.Item saved = Lib.get(this, item.id);
            if (saved != null) {
                saved.name = item.name;
                saved.fav = item.fav;
                saved.kept = item.kept;
                if (Lib.put(this, saved)) return true;
            }
        }
        Lib.saveError(this);
        return false;
    }

    private boolean built;
    private int lastDpi;

    /** Сложили или разложили телефон — перестроить страницу под новый экран, ничего не сбрасывая. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration nc) {
        super.onConfigurationChanged(nc);
        if (item == null || isFinishing()) return;
        if (nc.densityDpi != lastDpi) { recreate(); return; }   // сменился масштаб — только честный перезапуск
        buildUi();
    }

    private void buildUi() {
        refreshers.clear();
        for (int i = 0; i < 2; i++) { frames[i] = null; labels[i] = null; uis[i] = null; shots[i] = null; plays[i] = null; }
        boolean first = !built;
        built = true;
        FrameLayout root = Glass.backdrop(this);
        int dp = Glass.dp(this, 1);
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean narrow = dm.widthPixels < Glass.dp(this, 600);       // внешний экран — элементы в столбик
        int side = Glass.dp(this, narrow ? 20 : 40);
        ScrollView scroll = new ScrollView(this);                   // запасной вариант на очень маленьких экранах
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(side, Glass.dp(this, 12), side, Glass.dp(this, 16));
        scroll.addView(col);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        TextView tip = Glass.tipView(this);
        FrameLayout.LayoutParams tipl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tipl.bottomMargin = Glass.dp(this, 96);
        root.addView(tip, tipl);
        java.util.function.Consumer<String> say = Glass.tipper(tip);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars());
            scroll.setPadding(0, i.top, 0, i.bottom);
            tipl.bottomMargin = i.bottom + Glass.dp(this, 84);
            tip.setLayoutParams(tipl);
            return ins;
        });

        // шапка: назад, название; действия — компактная капсула значков (на широком экране — в той же строке)
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        View back = Glass.circle(this, R.drawable.ic_back, 40);
        back.setOnClickListener(v -> finish());
        ((LinearLayout.LayoutParams) back.getLayoutParams()).rightMargin = Glass.dp(this, 12);
        head.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView k = Glass.text(this, fresh ? L.t("КАТАЛОГ") : L.t("МОИ ОБОИ"), 11, Glass.TEXT_2, false);
        k.setLetterSpacing(0.22f);
        titles.addView(k);
        TextView ttl = Glass.title(this, fresh ? L.t("Применить") : item.shown(this), 22);
        ttl.setSingleLine(true);
        ttl.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(ttl);
        col.addView(head);

        Glass.IconBar acts = new Glass.IconBar(this, 40);
        acts.tip = say;
        if (!fresh) {
            int[] favI = {0};
            favI[0] = acts.add(item.fav ? R.drawable.ic_heart_on : R.drawable.ic_heart, L.t("Избранное"), () -> {
                boolean kept = item.kept;
                item.fav = !item.fav;
                if (item.fav) item.kept = true;
                if (!saveMetadata()) { item.fav = !item.fav; item.kept = kept; return; }
                acts.setIcon(favI[0], item.fav ? R.drawable.ic_heart_on : R.drawable.ic_heart);
            });
            acts.add(R.drawable.ic_edit, L.t("Переименовать"), () -> rename(ttl));
            addPreview(acts);
            acts.add(R.drawable.ic_share, L.t("Поделиться"), () -> Share.pair(this, item));
        }
        if(fresh)addPreview(acts);
        if (item.base.video() && Store.foldable(this) && !"collection".equals(item.tag) && !"studio".equals(item.tag))
            acts.add(R.drawable.ic_swap, L.t("Пара-продолжение"), this::makeContinuation);
        if (!fresh) acts.add(R.drawable.ic_trash, L.t("Удалить"), () -> Glass.sheet(this, L.t("Удалить «") + item.shown(this) + "»?", null,
                new String[]{L.t("Удалить"), L.t("Отмена")}, i -> {
                    if (i != 0) return;
                    done = true;
                    setResult(RESULT_OK, new Intent().putExtra("item", item.id).putExtra("deleted", true));
                    finish();
                }));
        boolean hasActs = acts.getChildCount() > 0;
        // Капсула действий всегда справа в строке с кнопкой «назад»; на узком внешнем экране название — строкой ниже
        if (narrow) {
            head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            if (hasActs) head.addView(acts, new LinearLayout.LayoutParams(-2, -2));
            col.addView(titles, lp(10));
        } else {
            head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
            if (hasActs) {
                LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-2, -2);
                al.leftMargin = Glass.dp(this, 12);
                head.addView(acts, al);
            }
        }

        // Макет: два экрана рядом в реальных пропорциях; высота — всё, что остаётся на странице
        int W = dm.widthPixels - 2 * side;
        int gap = Glass.dp(this, 14);
        float ac = Store.aspect(this, Store.COVER), ai = Store.aspect(this, Store.INNER);
        boolean single = !Store.foldable(this);
        String hereS = Store.screenFor(this, getDisplay());
        int only = Store.INNER.equals(hereS) ? 1 : 0;
        if (single) { on[0] = only == 0; on[1] = only == 1; }
        int reserve = Glass.dp(this, 90)                                   // системные панели
                + Glass.dp(this, 12 + 52)                                  // шапка
                + (narrow ? Glass.dp(this, 10 + 44) : 0)                   // название строкой ниже
                + Glass.dp(this, 14 + 26)                                  // подписи экранов
                + Glass.dp(this, 14 + 50 + 22) * (narrow ? 2 : 1) + (narrow ? Glass.dp(this, 10) : 0)   // подписи, настройки и «куда»
                + Glass.dp(this, 16 + 56 + 16);                            // «Применить»
        int H = single ? Math.round(W / (only == 1 ? ai : ac)) : Math.round((W - gap) / (ac + ai));
        H = Math.max(Glass.dp(this, 180), Math.min(H, dm.heightPixels - reserve));
        LinearLayout mock = new LinearLayout(this);
        mock.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        for (int i = 0; i < 2; i++) {
            if (single && i != only) continue;
            LinearLayout part = new LinearLayout(this);
            part.setOrientation(LinearLayout.VERTICAL);
            part.setGravity(Gravity.CENTER_HORIZONTAL);
            int w = Math.round(H * (i == 0 ? ac : ai));
            part.addView(screenFrame(i, w, H), new LinearLayout.LayoutParams(w, H));
            TextView name = Glass.text(this, i == 0 ? L.t("Внешний") : L.t("Внутренний"), 13, Glass.TEXT_2, false);
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, Glass.dp(this, 8), 0, 0);
            if (single) name.setVisibility(View.GONE);      // один экран — подпись «внешний» не нужна
            part.addView(name, new LinearLayout.LayoutParams(w, -2));
            labels[i] = name;
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(w, -2);
            if (i == 1 && !single) pl.leftMargin = gap;
            mock.addView(part, pl);
        }
        if (single) sel = only;
        else if (first) sel = on[1] || !on[0] ? 1 : 0;
        col.addView(mock, lp(14));

        // Настройки выбранного экрана (нажмите на макет, чтобы выбрать) и «куда» — две капсулы значков
        Glass.IconBar screenBar = new Glass.IconBar(this, 44);
        screenBar.tip = say;
        int iUse = Store.foldable(this) ? screenBar.add(R.drawable.ic_check, L.t("Ставить на этот экран"), () -> {
            if (on[sel] && !on[1 - sel]) { say.accept(L.t("Хотя бы один экран остаётся")); return; }
            on[sel] = !on[sel];
            refreshAll();
        }) : -1;
        int iFill = screenBar.add(R.drawable.ic_fill, L.t("Заполнить — обрезать по экрану"), () -> { if (modeOk()) setMode(sel, false); });
        int iWhole = screenBar.add(R.drawable.ic_fit, L.t("Целиком — с размытыми полями"), () -> { if (modeOk()) setMode(sel, true); });
        int iLive = screenBar.add(R.drawable.ic_sparkle, L.t("Оживить картинку"), () -> { if (modeOk()) askLiving(sel); });
        screenBar.add(R.drawable.ic_crop, L.t("Подогнать кадр"), () -> crop(sel));
        Glass.IconBar whereBar = new Glass.IconBar(this, 44);
        whereBar.tip = say;
        String[] tv = {"both", "home", "lock"};
        int[] wi = new int[3];
        wi[0] = whereBar.add(R.drawable.ic_layers, L.t("Рабочий стол и блокировка"), () -> setTarget(whereBar, wi, tv, 0));
        wi[1] = whereBar.add(R.drawable.ic_home, L.t("Только рабочий стол"), () -> setTarget(whereBar, wi, tv, 1));
        wi[2] = whereBar.add(R.drawable.ic_lock, L.t("Только блокировка"), () -> setTarget(whereBar, wi, tv, 2));
        whereBar.setOn(wi[java.util.Arrays.asList(tv).indexOf(target) < 0 ? 0 : java.util.Arrays.asList(tv).indexOf(target)], true);
        // Вид: значки приложений и цвет текста — посмотреть заранее, как будет читаться
        Glass.IconBar viewBar = new Glass.IconBar(this, 44);
        viewBar.tip = say;
        int[] vi = new int[3];
        Runnable paintView = () -> {
            viewBar.setOn(vi[0], showIcons);
            viewBar.setOn(vi[1], !darkText);
            viewBar.setOn(vi[2], darkText);
            for (PhoneUi u : uis) if (u != null) { u.setHome(showIcons); u.setDarkText(darkText); }
        };
        tonePainter = paintView;
        vi[0] = viewBar.add(R.drawable.ic_apps, L.t("Значки приложений"), () -> { showIcons = !showIcons; paintView.run(); });
        vi[1] = viewBar.add(R.drawable.ic_text_light, L.t("Светлый текст"), () -> { darkText = false; toneTouched = true; paintView.run(); });
        vi[2] = viewBar.add(R.drawable.ic_text_dark, L.t("Тёмный текст"), () -> { darkText = true; toneTouched = true; paintView.run(); });
        if (first) {
            Boolean curTone = Tone.activeLight(this);
            darkText = curTone != null && curTone;
        }
        paintView.run();
        // подсказать цвет по яркости картинки (пока не выбран вручную)
        if (first) Bg.run(() -> {
            boolean light = true, any = false;
            for (int j = 0; j < 2; j++) {
                if (!on[j] || item.slot(SCREENS[j]) == null) continue;
                Boolean l = Tone.lightOf(this, item, SCREENS[j]);
                if (l == null) continue;
                any = true;
                light &= l;
            }
            boolean fl = light, fa = any;
            runOnUiThread(() -> { if (fa && !toneTouched && !isFinishing()) { darkText = fl; paintTone(); } });
        });
        // каждая капсула — с короткой подписью сверху, чтобы было понятно, что она меняет
        LinearLayout bars = new LinearLayout(this);
        bars.setOrientation(narrow ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        bars.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView screenCap = caption("");
        LinearLayout g1 = group(screenCap, screenBar);
        LinearLayout g2 = group(caption(L.t("Куда ставить")), whereBar);
        LinearLayout g3 = group(caption(L.t("Вид")), viewBar);
        // «Анимация»: проиграть анимацию выбранного экрана прямо на макете
        Glass.IconBar playBar = new Glass.IconBar(this, 44);
        int[] playIdx = {0};
        playIdx[0] = playBar.add(R.drawable.ic_play, L.t("Анимация"), () -> playPreview(sel, playBar, playIdx[0]));
        LinearLayout g4 = group(caption(L.t("Анимация")), playBar);
        if (narrow) {
            // узкий экран: «Анимация» — в первом ряду рядом с кнопками экрана, там есть место
            LinearLayout row1 = new LinearLayout(this);
            row1.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
            row1.addView(g1, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(-2, -2);
            p1.leftMargin = Glass.dp(this, 14);
            row1.addView(g4, p1);
            bars.addView(row1, new LinearLayout.LayoutParams(-2, -2));
        } else bars.addView(g1, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-2, -2);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-2, -2);
        vl.leftMargin = Glass.dp(this, 18);
        if (narrow) {
            // узкий экран: «Куда ставить» и «Вид» — второй строкой рядом
            LinearLayout row2 = new LinearLayout(this);
            row2.setGravity(Gravity.CENTER_HORIZONTAL);
            row2.addView(g2, new LinearLayout.LayoutParams(-2, -2));
            row2.addView(g3, vl);
            wl.topMargin = Glass.dp(this, 10);
            bars.addView(row2, wl);
        } else {
            wl.leftMargin = Glass.dp(this, 18);
            bars.addView(g2, wl);
            bars.addView(g3, vl);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-2, -2);
            pl.leftMargin = Glass.dp(this, 18);
            bars.addView(g4, pl);
        }
        LinearLayout.LayoutParams bsl = new LinearLayout.LayoutParams(-2, -2);
        bsl.gravity = Gravity.CENTER_HORIZONTAL;
        bsl.topMargin = Glass.dp(this, 12);
        col.addView(bars, bsl);
        refreshers.add(() -> {
            if (iUse >= 0) screenBar.setOn(iUse, on[sel]);
            Lib.Slot cur = item.slot(SCREENS[sel]);
            boolean image = !item.base.video() && derived[sel];
            boolean isLive = cur != null && cur.video() && !item.base.video();
            boolean isWhole = !isLive && isWhole(sel);
            screenBar.setVisible(iFill, image);
            screenBar.setVisible(iWhole, image);
            screenBar.setVisible(iLive, image);
            screenBar.setOn(iFill, image && !isWhole && !isLive);
            screenBar.setOn(iWhole, image && isWhole);
            screenBar.setOn(iLive, image && isLive);
            screenCap.setText(single ? L.t("Экран") : (sel == 0 ? L.t("Внешний экран") : L.t("Внутренний экран")));
            for (int i = 0; i < 2; i++) {
                if (frames[i] != null) frames[i].setBackground(Glass.chrome(this, Glass.dp(this, i == 0 ? 20 : 16), i == sel));
                if (labels[i] != null) labels[i].setTextColor(i == sel ? Glass.WHITE : Glass.TEXT_3);
            }
        });

        // «Применить» — компактная кнопка по центру; рядом — «сохранить», если обои ещё не в «Моих обоях»
        View spacer = new View(this);
        col.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));
        LinearLayout goRow = new LinearLayout(this);
        goRow.setGravity(Gravity.CENTER);
        if (fresh || !item.kept) {
            LinearLayout later = Glass.orbPill(this, R.drawable.ic_download, fresh ? L.t("Сохранить") : L.t("Оставить"), false, narrow);
            later.setOnClickListener(v -> {
                item.kept = true;
                if (!MediaImport.save(this, item)) return;
                done = true;
                setResult(RESULT_FIRST_USER, new Intent().putExtra("item", item.id));
                finish();
            });
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
            ll.rightMargin = Glass.dp(this, 12);
            goRow.addView(later, ll);
        }
        LinearLayout go = Glass.orbPill(this, R.drawable.ic_check, L.t("Применить"), true, narrow);
        go.setOnClickListener(v -> finishApply());
        goRow.addView(go, new LinearLayout.LayoutParams(-2, -2));
        col.addView(goRow, lp(16));

        setContentView(root);
        refreshAll();
    }

    private void addPreview(Glass.IconBar actions){
        actions.add(R.drawable.ic_play,L.t("Предпросмотр"),()->{
            stopPreview();
            startActivity(Lib.preview(this,item).putExtra("screen",SCREENS[sel])
                    .putExtra("icons",showIcons).putExtra("dark_text",darkText));
        });
    }

    private int sel;
    private Runnable tonePainter;

    /** Перекрасить «Вид» — через текущую страницу (после перестройки старая уже не на экране). */
    private void paintTone() { if (tonePainter != null) tonePainter.run(); }

    private TextView caption(String t) {
        TextView c = Glass.text(this, t, 11, Glass.TEXT_2, false);
        c.setLetterSpacing(0.06f);
        c.setGravity(Gravity.CENTER);
        c.setPadding(0, 0, 0, Glass.dp(this, 6));
        return c;
    }

    private LinearLayout group(TextView cap, View bar) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setGravity(Gravity.CENTER_HORIZONTAL);
        g.addView(cap, new LinearLayout.LayoutParams(-2, -2));
        g.addView(bar, new LinearLayout.LayoutParams(-2, -2));
        return g;
    }
    private final View[] frames = new View[2];
    private final PhoneUi[] uis = new PhoneUi[2];
    private boolean showIcons, darkText;
    private boolean toneTouched;                                  // цвет текста выбран вручную
    private final TextView[] labels = new TextView[2];

    /** «Заполнить/Целиком/Оживить» есть только у картинок, сделанных из исходника. */
    private boolean modeOk() { return !item.base.video() && derived[sel]; }

    private void setTarget(Glass.IconBar bar, int[] idx, String[] tv, int k) {
        target = tv[k];
        for (int j = 0; j < 3; j++) bar.setOn(idx[j], j == k);
    }

    private void rename(TextView title) {
        android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = Glass.sheetBox(this);
        box.addView(Glass.title(this, L.t("Название"), 20));
        android.widget.EditText et = new android.widget.EditText(this);
        et.setSingleLine(true);
        et.setText(item.shown(this));
        et.setSelectAllOnFocus(true);
        et.setTextColor(Glass.WHITE);
        et.setPadding(Glass.dp(this, 16), Glass.dp(this, 12), Glass.dp(this, 16), Glass.dp(this, 12));
        et.setBackground(Glass.chrome(this, Glass.dp(this, 20), false));
        box.addView(et, lp(14));
        TextView ok = Glass.pill(this, L.t("Сохранить"), true);
        ok.setOnClickListener(v -> {
            String n = et.getText().toString().trim();
            if (!n.isEmpty()) {
                String old = item.name;
                boolean kept = item.kept;
                item.name = n;
                item.kept = true;
                if (!saveMetadata()) { item.name = old; item.kept = kept; return; }
                title.setText(n);
            }
            d.dismiss();
        });
        box.addView(ok, lp(14));
        Glass.showSheet(this, d, box);
        et.requestFocus();
    }

    private View screenFrame(int i, int w, int h) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(Glass.chrome(this, Glass.dp(this, i == 0 ? 20 : 16), true));
        int pad = Glass.dp(this, 3);
        f.setPadding(pad, pad, pad, pad);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(0xFF0A0A0C);
        Glass.roundClip(iv, Glass.dp(this, i == 0 ? 17 : 13));
        f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        // Интерфейс телефона поверх картинки: часы и строка состояния, по кнопке — значки приложений
        PhoneUi ui = new PhoneUi(this);
        ui.setScreen(SCREENS[i]);
        Glass.roundClip(ui, Glass.dp(this, i == 0 ? 17 : 13));
        f.addView(ui, new FrameLayout.LayoutParams(-1, -1));
        uis[i] = ui;
        View dim = new View(this);
        dim.setBackgroundColor(0xB0000000);
        dim.setVisibility(View.GONE);
        f.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        TextView off = Glass.text(this, L.t("Не менять"), 13, Glass.WHITE, false);
        off.setVisibility(View.GONE);
        f.addView(off, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        shots[i] = iv;
        android.view.TextureView vv = new android.view.TextureView(this);
        vv.setVisibility(View.GONE);
        Glass.roundClip(vv, Glass.dp(this, i == 0 ? 17 : 13));
        f.addView(vv, 1, new FrameLayout.LayoutParams(-1, -1));
        plays[i] = vv;
        refreshers.add(() -> {
            dim.setVisibility(on[i] ? View.GONE : View.VISIBLE); off.setVisibility(dim.getVisibility());
            // что-то поменяли — убрать застывший кадр показа, чтобы был виден актуальный вид
            boolean playing = false;
            try { playing = playMp != null && playMp.isPlaying(); } catch (Throwable ignored) { }
            if (!playing) vv.setVisibility(View.GONE);
        });
        frames[i] = f;
        f.setOnClickListener(v -> {                     // нажатие выбирает экран; второе нажатие — подогнать кадр
            if (sel == i) crop(i); else { sel = i; refreshAll(); }
        });
        return f;
    }

    /**
     * Проиграть на макете анимацию выбранного экрана — как она пойдёт на телефоне: видео с начала
     * до финального кадра, картинка — мягкое приближение (как в самих обоях). Кнопка светится, пока идёт показ.
     */
    /** Видео в макете — «как по центру с обрезкой», как на экране телефона. */
    private static void fitCenterCrop(android.view.TextureView tv, int vw, int vh) {
        int w = tv.getWidth(), h = tv.getHeight();
        if (vw <= 0 || vh <= 0 || w <= 0 || h <= 0) return;
        float sc = Math.max(w / (float) vw, h / (float) vh);
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(vw * sc / w, vh * sc / h, w / 2f, h / 2f);
        tv.setTransform(m);
    }

    private void stopPreview() {
        if (playMp != null) { try { playMp.release(); } catch (Throwable ignored) { } playMp = null; }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopPreview();
        for (android.view.TextureView t : plays) if (t != null) t.setVisibility(View.GONE);
    }

    private void playPreview(int i, Glass.IconBar bar, int idx) {
        Lib.Slot s = item.slot(SCREENS[i]);
        if (s == null || shots[i] == null || !on[i]) return;
        bar.setOn(idx, true);
        Runnable done = () -> bar.setOn(idx, false);
        if (s.video() && plays[i] != null) {
            android.view.TextureView tv = plays[i];
            stopPreview();
            Runnable go = () -> {
                try {
                    android.media.MediaPlayer mp = new android.media.MediaPlayer();
                    playMp = mp;
                    mp.setDataSource(Lib.source(this, item, s).getAbsolutePath());
                    mp.setSurface(new android.view.Surface(tv.getSurfaceTexture()));
                    mp.setVolume(0f, 0f);
                    mp.setOnVideoSizeChangedListener((m, vw, vh) -> fitCenterCrop(tv, vw, vh));
                    mp.setOnPreparedListener(m -> { tv.setAlpha(1f); m.start(); });
                    mp.setOnCompletionListener(m -> done.run());     // остаётся последний кадр — как на телефоне
                    mp.setOnErrorListener((m, w, e) -> { stopPreview(); done.run(); return true; });
                    mp.prepareAsync();
                } catch (Throwable e) { stopPreview(); done.run(); }
            };
            tv.setAlpha(0f);
            tv.setVisibility(View.VISIBLE);
            if (tv.isAvailable()) go.run();
            else tv.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener() {
                @Override public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture st, int w, int h) { go.run(); }
                @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture st, int w, int h) { }
                @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture st) { stopPreview(); return true; }
                @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture st) { }
            });
        } else {
            ImageView iv = shots[i];
            iv.animate().cancel();
            iv.setScaleX(1.08f); iv.setScaleY(1.08f);
            iv.animate().scaleX(1f).scaleY(1f).setDuration(900)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f))
                    .withEndAction(done).start();
        }
    }

    /** «Оживить»: короткий ролик из картинки, который заканчивается на ней же. */
    private void askLiving(int i) {
        Glass.sheet(this, L.t("Оживить картинку"), Store.foldable(this)?L.t("При раскрытии картинка оживёт и остановится на исходном кадре, как фирменные живые обои."):L.t("Картинка оживёт и плавно остановится."),
                new String[]{Living.EFFECT_L[0], Living.EFFECT_L[1], Living.EFFECT_L[2], Living.EFFECT_L[3], L.t("Отмена")}, k -> {
                    if (k < 4) makeLiving(i, k);
                });
    }

    private void makeLiving(int i, int effect) {
        String screen = SCREENS[i];
        android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        d.setCancelable(false);
        LinearLayout box = Glass.sheetBox(this);
        box.addView(Glass.title(this, L.t("Оживляем…"), 20));
        TextView pct = Glass.text(this, "0%", 14, Glass.TEXT_2, false);
        pct.setPadding(0, Glass.dp(this, 8), 0, 0);
        box.addView(pct);
        Glass.showSheet(this, d, box);
        Bg.run(() -> {
            String err = null;
            java.io.File out = null;
            try {
                out = MediaImport.files(this).create(false);
                // исходник — та же обрезка, что сейчас (заполнение или «целиком»)
                Lib.Slot from = item.slot(screen);
                if (from == null || from.video()) from = item.base.copy();
                float aspect = Store.aspect(this, screen);
                int h = 2400, w = Math.round(h * aspect);
                Bitmap src = Lib.preview(this, item, from, screen, 2400);
                if (src == null) throw new IllegalStateException(L.t("картинка не открылась"));
                Living.make(src, effect, w, h, out, p -> runOnUiThread(() -> pct.setText(p + "%")));
                src.recycle();
                Lib.Slot v;
                try (java.io.InputStream in = new java.io.FileInputStream(out)) { v = Lib.importStream(this, item, in, true, "mp4"); }
                item.setSlot(screen, v);
            } catch (Throwable e) { err = e.getClass().getSimpleName() + ": " + e.getMessage(); Store.log(this, L.t("оживить: ") + err); }
            finally { if (out != null) out.delete(); }
            String fe = err;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                try { d.dismiss(); } catch (Throwable ignored) { }
                if (fe != null) android.widget.Toast.makeText(this, L.t("Не получилось оживить"), android.widget.Toast.LENGTH_SHORT).show();
                else android.widget.Toast.makeText(this, L.t("Готово — проиграйте в «Экранах» или в предпросмотре"), android.widget.Toast.LENGTH_SHORT).show();
                refreshAll();
            });
        });
    }

    private void makeContinuation() {
        android.app.Dialog wait = Glass.sheet(this, L.t("Готовим…"), L.t("Делим ролик на две части"), new String[]{}, null);
        wait.setCancelable(false);
        Lib.Item src=item;
        Bg.run(()->{
            try{
                long duration=Trim.durationUs(Lib.source(this,src,src.base));
                Lib.Item copy=Lib.cutCopy(this,src,0,duration/2,duration);
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing()){Lib.purge(this,copy);return;}
                    wait.dismiss();
                    MediaImport.stage(copy);
                    MediaImport.drop(src.id);
                    item=copy;fresh=true;
                    getIntent().putExtra("item",copy.id).putExtra("fresh",true);
                    setResult(RESULT_CANCELED,new Intent().putExtra("item",copy.id).putExtra("fresh",true));
                    derived[0]=derived[1]=false;
                    on[0]=on[1]=true;
                    buildUi();
                });
            }catch(Exception ex){
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    wait.dismiss();
                    android.widget.Toast.makeText(this,L.t("Не получилось разделить видео"),android.widget.Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private boolean isWhole(int i) {
        Lib.Slot s = item.slot(SCREENS[i]);
        return s != null && !s.src.equals(item.base.src) && !(s.video() && !item.base.video());
    }

    private void setMode(int i, boolean whole) {
        if (whole == isWhole(i)) return;
        String screen = SCREENS[i];
        if (!whole) {
            // поиск главного в кадре — в фоне, чтобы интерфейс не замирал
            Bg.run(() -> {
                Lib.Slot made = Smart.slotFor(this, item, item.base, screen);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    item.setSlot(screen, made);
                    refreshAll();
                });
            });
            return;
        }
        Dialog wait = Glass.sheet(this, L.t("Готовим…"), L.t("Вписываем картинку целиком"), new String[]{}, null);
        Bg.run(() -> {
            String err = null;
            try {
                Lib.Slot made = Lib.companion(this, item, item.base, screen);
                item.setSlot(screen, made);
            } catch (Throwable e) { err = e.getClass().getSimpleName(); Store.log(this, L.t("целиком: ") + e); }
            String fe = err;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                try { wait.dismiss(); } catch (Throwable ignored) { }
                if (fe != null) android.widget.Toast.makeText(this, L.t("Не получилось вписать целиком"), android.widget.Toast.LENGTH_SHORT).show();
                refreshAll();
            });
        });
    }

    private void crop(int i) {
        Intent x = new Intent(this, CropActivity.class);
        x.putExtra("item", item.id);
        x.putExtra("screens", new String[]{SCREENS[i]}).putExtra("draft",true);
        Bundle data=new Bundle();Lib.draft(data,item);x.putExtras(data);
        startActivityForResult(x, REQ_CROP);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_CROP) {
            if(res==RESULT_OK&&data!=null)Lib.restoreDraft(data.getExtras(),item);
            refreshAll();
        }
    }

    private void refreshAll() {
        for (Runnable r : refreshers) r.run();
        for (int i = 0; i < 2; i++) {
            int idx = i;
            Lib.Slot s = item.slot(SCREENS[i]);
            if (s == null || shots[idx] == null) continue;
            Thumbs.local(shots[idx], Thumbs.key(item, s, SCREENS[idx], 1000), () -> Lib.preview(this, item, s, SCREENS[idx], 1000));
        }
    }

    private void finishApply() {
        java.util.List<String> sc = new java.util.ArrayList<>();
        for (int i = 0; i < 2; i++) if (on[i]) sc.add(SCREENS[i]);
        item.kept=true;
        if (!MediaImport.save(this, item)) return;
        done = true;
        setResult(RESULT_OK, new Intent().putExtra("item", item.id).putExtra("screens", sc.toArray(new String[0]))
                .putExtra("target", target).putExtra("tone_light", darkText));
        finish();
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Glass.dp(this, top);
        return l;
    }
}
