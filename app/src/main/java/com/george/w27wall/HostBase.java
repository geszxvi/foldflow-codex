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

/** Общее для главного окна: состояние, панель вкладок, мелкие элементы интерфейса. */
abstract class HostBase extends Activity {

    static final int REQ_ADD = 1;
    static final int REQ_APPLY = 2;
    static final int REQ_CROP = 3;
    static final int REQ_BACKUP_SAVE = 4;
    static final int REQ_BACKUP_OPEN = 5;
    static final int REQ_TRANSFER = 6;

    SharedPreferences prefs;
    String here;
    String tab = "screens";
    String addFor;           // новый файл добавляется сразу под этот экран
    String applyAfterCrop;   // после обрезки поставить на этот экран
    String autoCompanion;    // после обрезки сделать версию для второго экрана автоматически
    boolean busy;

    // ---------- интерфейс ----------

    FrameLayout root, pages;
    DockView dock;
    View currentPage;
    String builtFor;               // экран, для которого собран корень
    int insetTop, insetBottom;
    static final String[] TABS = {"screens", "library", "catalog", "settings"};
    CatalogPane catalogPane;
    String sub;                    // открытая подстраница настроек: null | "animation" | "effects"

    TextView caps(String s) {
        TextView t = Glass.text(this, s, 11, Glass.TEXT_2, false);
        t.setLetterSpacing(0.18f);
        return t;
    }

    // ----- вкладка «Экраны» -----

    View liveSlider(String title, String key, int def) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout lab = new LinearLayout(this);
        lab.addView(Glass.text(this, title, 13, Glass.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1f));
        TextView val = Glass.text(this, prefs.getInt(key, def) + "%", 13, Glass.TEXT_2, false);
        lab.addView(val);
        box.addView(lab);
        Glass.Slider sl = new Glass.Slider(this, prefs.getInt(key, def));
        sl.setListener((v, done) -> { val.setText(v + "%"); prefs.edit().putInt(key, v).apply(); });
        box.addView(sl);
        box.setPadding(0, 0, 0, dp(6));
        return box;
    }

    /** Карточка функции: название, переключатель, описание и (если включено) дополнительные настройки. */
    private TextView hintView;

    /**
     * Короткая подсказка-капсула над нижней панелью: появляется плавно, держится пару секунд и гаснет.
     * Живёт поверх страницы, поэтому переживает её перестройку.
     */
    void hint(String text) {
        android.view.ViewGroup content = findViewById(android.R.id.content);
        if (content == null) return;
        if (hintView == null || hintView.getParent() != content) {
            if (hintView != null && hintView.getParent() instanceof android.view.ViewGroup)
                ((android.view.ViewGroup) hintView.getParent()).removeView(hintView);
            hintView = Glass.tipView(this);
            hintView.setGravity(Gravity.CENTER);
            hintView.setMaxWidth(Glass.dp(this, 320));
            android.widget.FrameLayout.LayoutParams l = new android.widget.FrameLayout.LayoutParams(-2, -2,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            android.view.WindowInsets wi = content.getRootWindowInsets();
            int bottom = wi == null ? 0 : wi.getInsets(android.view.WindowInsets.Type.systemBars()).bottom;
            l.bottomMargin = bottom + Glass.dp(this, 112);       // над нижней панелью
            l.leftMargin = l.rightMargin = Glass.dp(this, 24);
            content.addView(hintView, l);
        }
        TextView tv = hintView;
        Runnable hide = () -> tv.animate().alpha(0f).translationY(Glass.dp(this, 8)).setDuration(240).start();
        tv.setText(text);
        tv.animate().cancel();
        if (tv.getAlpha() == 0f) tv.setTranslationY(Glass.dp(this, 8));
        tv.animate().alpha(1f).translationY(0).setDuration(260)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        tv.removeCallbacks(hintHide);
        hintHide = hide;
        tv.postDelayed(hide, 2600);
    }
    private Runnable hintHide;

    /** Искры включены, но экономия заряда держит их на паузе — объяснить. */
    void sparksPausedHint(boolean justTurnedOn) {
        String why = Store.savingReason(this, prefs);
        if (why == null) return;
        boolean saver = why.equals(L.t("включено энергосбережение"));
        hint((justTurnedOn ? L.t("Искры включены, но пока на паузе: ") : L.t("Искры на паузе: ")) + why
                + (saver ? L.t(" · вернутся, когда выключите энергосбережение") : L.t(" · вернутся после зарядки")));
    }

    View featureCard(String title, String desc, String key,
                             java.util.function.Consumer<Boolean> onChange, View extra) {
        return featureCard(title, desc, key, false, onChange, extra);
    }

    View featureCard(String title, String desc, String key, boolean def,
                             java.util.function.Consumer<Boolean> onChange, View extra) {
        LinearLayout card = Glass.card(this);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Glass.text(this, title, 16, Glass.WHITE, false), new LinearLayout.LayoutParams(0, -2, 1f));
        Glass.Toggle tg = new Glass.Toggle(this, prefs.getBoolean(key, def));
        head.addView(tg);
        card.addView(head);
        TextView d = Glass.text(this, desc, 13, Glass.TEXT_2, false);
        d.setLineSpacing(0, 1.2f);
        d.setPadding(0, dp(6), dp(70), 0);
        card.addView(d);
        if (extra != null) {
            extra.setPadding(0, dp(14), 0, 0);
            extra.setVisibility(prefs.getBoolean(key, def) ? View.VISIBLE : View.GONE);
            card.addView(extra);
        }
        card.setLayoutTransition(new android.animation.LayoutTransition());
        tg.setListener(on -> {
            prefs.edit().putBoolean(key, on).apply();
            if (extra != null) extra.setVisibility(on ? View.VISIBLE : View.GONE);
            if (onChange != null) onChange.accept(on);
        });
        return card;
    }

    View settingsRow(int icon, String title, String sub, Runnable action) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(12), 0, dp(12));
        // Просто значок, без круга — как в капсуле действий на экране обоев
        android.widget.ImageView ic = new android.widget.ImageView(this);
        ic.setImageResource(icon);
        ic.setAlpha(0.85f);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(24), dp(24));
        il.leftMargin = dp(6); il.rightMargin = dp(8);
        r.addView(ic, il);
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(14), 0, 0, 0);
        tx.addView(Glass.text(this, title, 16, Glass.WHITE, false));
        tx.addView(Glass.text(this, sub, 12, Glass.TEXT_2, false));
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.ImageView chev = Glass.icon(this, R.drawable.ic_back, 18);
        chev.setRotation(180);
        chev.setAlpha(0.5f);
        r.addView(chev);
        r.setClickable(true);
        Glass.press(r);
        r.setOnClickListener(v -> action.run());
        return r;
    }


    ImageView thumb(Lib.Item it, Lib.Slot s, String screen, int tw, int th) {
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setBackground(Glass.surface(this, dp(12), 0x12FFFFFF, 0x2EFFFFFF));
        Glass.roundClip(v, dp(12));
        if (it != null && s != null) {
            int size = Math.max(tw, th) * 2;
            Thumbs.local(v, Thumbs.key(it, s, screen, size), () -> Lib.preview(this, it, s, screen, size));
        }
        return v;
    }

    View segmented(String key, String a, String b, String la, String lb) {
        return segmentedN(key, new String[]{a, b}, new String[]{la, lb}, a, null);
    }

    View segmentedN(String key, String[] vals, String[] labels, String def) {
        return segmentedN(key, vals, labels, def, null);
    }

    /** Переключатель вариантов. Меняется на месте — страница не перерисовывается. */
    View segmentedN(String key, String[] vals, String[] labels, String def,
                            java.util.function.Consumer<String> onChange) {
        LinearLayout seg = new LinearLayout(this);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.setBackground(Glass.chrome(this, dp(24), false));
        TextView[] items = new TextView[vals.length];
        Runnable[] paint = new Runnable[1];
        paint[0] = () -> {
            String cur = prefs.getString(key, def);
            for (int i = 0; i < vals.length; i++) {
                boolean sel = vals[i].equals(cur);
                items[i].setTextColor(sel ? Glass.WHITE : Glass.TEXT_2);
                items[i].setBackground(sel ? Glass.chrome(this, dp(20), true) : null);
            }
        };
        for (int i = 0; i < vals.length; i++) {
            String val = vals[i];
            TextView t = Glass.text(this, labels[i], vals.length > 3 ? 13 : 14, Glass.TEXT_2, false);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(dp(4), dp(11), dp(4), dp(11));
            t.setOnClickListener(v -> {
                if (val.equals(prefs.getString(key, def))) return;
                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                prefs.edit().putString(key, val).apply();
                paint[0].run();
                if (onChange != null) onChange.accept(val);
            });
            items[i] = t;
            seg.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        paint[0].run();
        return seg;
    }

    TextView countBadge(String s) {
        TextView b = Glass.text(this, s, 12, 0xFF000000, true);
        b.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setColor(0xFFFFFFFF);
        b.setBackground(g);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(22), dp(22)));
        return b;
    }

    /** Окно с одной строкой, которую можно менять (прогресс). */
    Object[] statusSheet(String title, String text) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = Glass.sheetBox(this);
        box.addView(Glass.text(this, title, 19, Glass.WHITE, true));
        TextView t = Glass.text(this, text, 14, Glass.TEXT_2, false);
        t.setPadding(0, dp(8), 0, dp(4));
        box.addView(t);
        d.setCancelable(false);
        Glass.showSheet(this, d, box);
        return new Object[]{d, t};
    }

    LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = dp(top);
        return l;
    }

    int dp(float v) { return Glass.dp(this, v); }

    // ---------- реализуются в частях и в SettingsActivity ----------
    static final int REQ_APPLY_ITEM = 41;
    abstract void build();
    abstract void switchTab(String t);
    abstract void openSub(String key);
    abstract int tabIndex(String t);
    abstract boolean installed(String screen);
    abstract void launchPicker();
    /** Открытое окно, которое надо перестроить при складывании/раскладывании (например, «Находки»). */
    Runnable onScreenChange;
    /** Цвет текста уже выбран в окне «Применить» — не спрашивать повторно. */
    boolean skipTone;
    abstract void askLockReinstall();
    abstract void apply(Lib.Item it, String... screens);
    abstract void applyTo(Lib.Item it, String target, String... screens);
    abstract void openCrop(String id, String[] screens);
    abstract void openPreview(String id);
    abstract void pickFile();
    abstract void importFile(String path, boolean video, boolean applyNow, String name, String tag);
    abstract String animationSummary();
    abstract String effectsSummary();
}
