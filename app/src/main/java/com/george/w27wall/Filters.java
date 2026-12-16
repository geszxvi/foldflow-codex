package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Фильтры каталога: набор групп (сортировка, ориентация, цвет…), окно настройки
 * с чипами и цветными кружками, кнопки «Сбросить» / «Показать», сохранение выбора.
 */
final class Filters {

    /** Одна группа фильтра. values[i] — значение для API, labels[i] — подпись. */
    static final class Group {
        final String key, title, def;
        final String[] labels, values;
        boolean multi;
        int[] swatches;          // если задано — группа рисуется цветными кружками
        String hint;             // мелкая подсказка под заголовком
        Group(String key, String title, String def, String[] labels, String[] values) {
            this.key = key; this.title = title; this.def = def; this.labels = labels; this.values = values;
        }
        Group multi() { multi = true; return this; }
        Group colors(int... c) { swatches = c; return this; }
        Group hint(String h) { hint = h; return this; }
    }

    /** Набор групп + текущие значения, хранятся в настройках с префиксом. */
    static final class Set_ {
        final String prefix;
        final List<Group> groups = new ArrayList<>();
        final Map<String, String> val = new HashMap<>();
        Set_(String prefix) { this.prefix = prefix; }
        Set_ add(Group g) { groups.add(g); return this; }

        String get(String key) {
            String v = val.get(key);
            if (v != null) return v;
            for (Group g : groups) if (g.key.equals(key)) return g.def;
            return "";
        }
        Set<String> getMulti(String key) {
            String v = get(key);
            return v.isEmpty() ? new LinkedHashSet<>() : new LinkedHashSet<>(Arrays.asList(v.split(",")));
        }
        void load(Context c) {
            SharedPreferences p = Store.prefs(c);
            for (Group g : groups) val.put(g.key, p.getString(prefix + g.key, g.def));
        }
        void save(Context c) {
            SharedPreferences.Editor e = Store.prefs(c).edit();
            for (Group g : groups) e.putString(prefix + g.key, get(g.key));
            e.apply();
        }
        /** Сколько групп отличается от значения по умолчанию — для значка на кнопке. */
        int active() {
            int n = 0;
            for (Group g : groups) if (!get(g.key).equals(g.def)) n++;
            return n;
        }
        /** Короткая строка «Новое · Вертикальные · 4K» под поиском. */
        String summary() {
            List<String> parts = new ArrayList<>();
            for (Group g : groups) {
                String v = get(g.key);
                if (v.equals(g.def)) continue;
                if (g.multi) {
                    List<String> ls = new ArrayList<>();
                    for (String s : getMulti(g.key)) { int i = idx(g, s); if (i >= 0) ls.add(g.labels[i]); }
                    if (!ls.isEmpty()) parts.add(String.join(", ", ls));
                } else {
                    int i = idx(g, v);
                    if (i >= 0) parts.add(g.swatches != null ? L.t("цвет: ") + g.labels[i].toLowerCase() : g.labels[i]);
                }
            }
            return String.join(" · ", parts);
        }
        Set_ copy() {
            Set_ s = new Set_(prefix);
            s.groups.addAll(groups);
            for (Group g : groups) s.val.put(g.key, get(g.key));
            return s;
        }
    }

    static int idx(Group g, String v) {
        for (int i = 0; i < g.values.length; i++) if (g.values[i].equals(v)) return i;
        return -1;
    }

    // ---------- наборы для источников ----------

    private static final int[] WH_HEX = {0x660000, 0x990000, 0xcc0000, 0xcc3333, 0xea4c88, 0x993399, 0x663399, 0x333399,
            0x0066cc, 0x0099cc, 0x66cccc, 0x77cc33, 0x669900, 0x336600, 0x666600, 0x999900, 0xcccc33, 0xffff00,
            0xffcc33, 0xff9900, 0xff6600, 0xcc6633, 0x996633, 0x663300, 0x000000, 0x999999, 0xcccccc, 0xffffff, 0x424153};

    static Set_ wallhaven() {
        String[] cl = new String[WH_HEX.length + 1], cv = new String[WH_HEX.length + 1];
        int[] sw = new int[WH_HEX.length + 1];
        cl[0] = L.t("Любой"); cv[0] = ""; sw[0] = 0;
        for (int i = 0; i < WH_HEX.length; i++) {
            cv[i + 1] = String.format("%06x", WH_HEX[i]);
            cl[i + 1] = "#" + cv[i + 1];
            sw[i + 1] = 0xFF000000 | WH_HEX[i];
        }
        return new Set_("flt_wh_")
                .add(new Group("sort", L.t("Сортировка"), "auto",
                        new String[]{L.t("Авто"), L.t("Популярное"), L.t("Новое"), L.t("Просмотры"), L.t("В избранном"), L.t("Случайно")},
                        new String[]{"auto", "toplist", "date_added", "views", "favorites", "random"})
                        .hint(L.t("«Авто»: популярное без запроса, по совпадению — с запросом")))
                .add(new Group("range", L.t("Период популярности"), "1M",
                        new String[]{L.t("День"), L.t("3 дня"), L.t("Неделя"), L.t("Месяц"), L.t("3 месяца"), L.t("Полгода"), L.t("Год")},
                        new String[]{"1d", "3d", "1w", "1M", "3M", "6M", "1y"})
                        .hint(L.t("Для сортировки «Популярное» и «Авто»")))
                .add(new Group("orient", L.t("Ориентация"), "",
                        new String[]{L.t("Любая"), L.t("Вертикальные"), L.t("Горизонтальные"), L.t("Квадратные")},
                        new String[]{"", "portrait", "landscape", "1x1"}))
                .add(new Group("res", L.t("Качество не ниже"), "1920",
                        new String[]{L.t("Любое"), "Full HD", "2K", "4K", "5K+"},
                        new String[]{"", "1920", "2560", "3840", "5120"}))
                .add(new Group("cats", L.t("Категории"), "g,a",
                        new String[]{L.t("Общие"), L.t("Аниме"), L.t("Люди")}, new String[]{"g", "a", "p"}).multi())
                .add(new Group("color", L.t("Основной цвет"), "", cl, cv).colors(sw));
    }

    private static final String[] PX_CAT_L = {L.t("Любая"), L.t("Фоны"), L.t("Природа"), L.t("Пейзажи и места"), L.t("Путешествия"), L.t("Животные"),
            L.t("Наука"), L.t("Компьютер"), L.t("Здания"), L.t("Транспорт"), L.t("Музыка"), L.t("Спорт"), L.t("Еда"), L.t("Мода"), L.t("Люди"), L.t("Чувства"),
            L.t("Промышленность"), L.t("Бизнес"), L.t("Образование"), L.t("Здоровье"), L.t("Религия")};
    private static final String[] PX_CAT_V = {"", "backgrounds", "nature", "places", "travel", "animals",
            "science", "computer", "buildings", "transportation", "music", "sports", "food", "fashion", "people", "feelings",
            "industry", "business", "education", "health", "religion"};
    private static final String[] PX_COL_L = {L.t("Любой"), L.t("Ч/Б"), L.t("Красный"), L.t("Оранжевый"), L.t("Жёлтый"), L.t("Зелёный"), L.t("Бирюзовый"),
            L.t("Синий"), L.t("Сиреневый"), L.t("Розовый"), L.t("Белый"), L.t("Серый"), L.t("Чёрный"), L.t("Коричневый")};
    private static final String[] PX_COL_V = {"", "grayscale", "red", "orange", "yellow", "green", "turquoise",
            "blue", "lilac", "pink", "white", "gray", "black", "brown"};
    private static final int[] PX_COL_SW = {0, 1, 0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF26C6DA,
            0xFF1E88E5, 0xFFB39DDB, 0xFFF48FB1, 0xFFFFFFFF, 0xFF9E9E9E, 0xFF000000, 0xFF795548};

    static Set_ pixabayPhotos() {
        return new Set_("flt_pxi_")
                .add(new Group("type", L.t("Тип"), "photo",
                        new String[]{L.t("Все"), L.t("Фото"), L.t("Иллюстрации"), L.t("Векторы")},
                        new String[]{"all", "photo", "illustration", "vector"}))
                .add(new Group("order", L.t("Сортировка"), "popular",
                        new String[]{L.t("Популярные"), L.t("Новые")}, new String[]{"popular", "latest"}))
                .add(new Group("orient", L.t("Ориентация"), "all",
                        new String[]{L.t("Любая"), L.t("Вертикальные"), L.t("Горизонтальные")},
                        new String[]{"all", "vertical", "horizontal"}))
                .add(new Group("res", L.t("Оригинал не меньше"), "1280",
                        new String[]{L.t("Любой"), "HD", "Full HD", "4K"}, new String[]{"", "1280", "1920", "3840"})
                        .hint(L.t("Pixabay отдаёт бесплатно копию до 1280 px по ширине")))
                .add(new Group("editors", L.t("Подборка"), "",
                        new String[]{L.t("Все"), L.t("Выбор редакции")}, new String[]{"", "true"}))
                .add(new Group("cat", L.t("Категория"), "", PX_CAT_L, PX_CAT_V))
                .add(new Group("color", L.t("Цвет"), "", PX_COL_L, PX_COL_V).colors(PX_COL_SW));
    }

    static Set_ pixabayVideos() {
        return new Set_("flt_pxv_")
                .add(new Group("type", L.t("Тип"), "all",
                        new String[]{L.t("Все"), L.t("Съёмка"), L.t("Анимация")}, new String[]{"all", "film", "animation"}))
                .add(new Group("order", L.t("Сортировка"), "popular",
                        new String[]{L.t("Популярные"), L.t("Новые")}, new String[]{"popular", "latest"}))
                .add(new Group("orient", L.t("Ориентация"), "",
                        new String[]{L.t("Любая"), L.t("Вертикальные"), L.t("Горизонтальные")}, new String[]{"", "v", "h"})
                        .hint(L.t("Вертикальных видео на Pixabay немного — лента подгружается дольше")))
                .add(new Group("res", L.t("Качество не ниже"), "",
                        new String[]{L.t("Любое"), "Full HD", "4K"}, new String[]{"", "1920", "3840"}))
                .add(new Group("editors", L.t("Подборка"), "",
                        new String[]{L.t("Все"), L.t("Выбор редакции")}, new String[]{"", "true"}))
                .add(new Group("cat", L.t("Категория"), "", PX_CAT_L, PX_CAT_V));
    }

    // ---------- окно фильтров ----------

    /** Открыть окно; onApply вызывается после «Показать» (выбор уже сохранён). */
    static void show(Activity a, Set_ live, Runnable onApply) {
        show(a, L.t("Фильтры"), live, onApply);
    }

    static void show(Activity a, String caption, Set_ live, Runnable onApply) {
        Set_ s = live.copy();
        Dialog d = new Dialog(a);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = Glass.sheetBox(a);

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Glass.title(a, caption, 22), new LinearLayout.LayoutParams(0, -2, 1f));
        View close = Glass.circle(a, R.drawable.ic_close, 38);
        close.setOnClickListener(v -> d.dismiss());
        head.addView(close);
        box.addView(head);

        ScrollView sc = new ScrollView(a) {
            @Override protected void onMeasure(int w, int h) {
                int max = (int) (a.getResources().getDisplayMetrics().heightPixels * 0.62f);
                super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(max, View.MeasureSpec.AT_MOST));
            }
        };
        sc.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        sc.addView(list);
        box.addView(sc, lp(a, 6));

        List<Runnable> refresh = new ArrayList<>();
        for (Group g : s.groups) {
            TextView t = Glass.text(a, g.title.toUpperCase(), 11, Glass.TEXT_2, false);
            t.setLetterSpacing(0.16f);
            if (!g.title.isEmpty()) list.addView(t, lp(a, 18));
            if (g.hint != null) {
                TextView h = Glass.text(a, g.hint, 11, Glass.TEXT_3, false);
                list.addView(h, lp(a, 2));
            }
            Flow flow = new Flow(a, Glass.dp(a, 8));
            list.addView(flow, lp(a, 10));
            List<View> items = new ArrayList<>();
            for (int i = 0; i < g.values.length; i++) {
                final String v = g.values[i];
                View item = g.swatches != null && i > 0 ? swatch(a, g.swatches[i]) : chip(a, g.labels[i]);
                item.setOnClickListener(x -> {
                    if (g.multi) {
                        Set<String> cur = s.getMulti(g.key);
                        if (cur.contains(v)) { if (cur.size() > 1) cur.remove(v); } else cur.add(v);
                        s.val.put(g.key, String.join(",", cur));
                    } else s.val.put(g.key, v);
                    for (Runnable r : refresh) r.run();
                });
                items.add(item);
                flow.addView(item);
            }
            refresh.add(() -> {
                for (int i = 0; i < items.size(); i++) {
                    boolean on = g.multi ? s.getMulti(g.key).contains(g.values[i]) : s.get(g.key).equals(g.values[i]);
                    setOn(a, items.get(i), on);
                }
            });
        }
        for (Runnable r : refresh) r.run();

        LinearLayout row = new LinearLayout(a);
        TextView reset = Glass.pill(a, L.t("Сбросить"), false);
        reset.setOnClickListener(v -> { s.val.clear(); for (Runnable r : refresh) r.run(); });
        TextView ok = Glass.pill(a, L.t("Показать"), true);
        ok.setOnClickListener(v -> {
            for (Group g : s.groups) live.val.put(g.key, s.get(g.key));
            live.save(a);
            d.dismiss();
            onApply.run();
        });
        row.addView(reset, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(0, -2, 1f);
        ol.leftMargin = Glass.dp(a, 10);
        row.addView(ok, ol);
        box.addView(row, lp(a, 18));
        Glass.showSheet(a, d, box);
    }

    // ---------- элементы ----------

    /** Чип-переключатель в стиле приложения. */
    static TextView chip(Context c, String label) {
        TextView t = Glass.text(c, label, 13, Glass.TEXT_2, false);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Glass.dp(c, 14), Glass.dp(c, 8), Glass.dp(c, 14), Glass.dp(c, 8));
        t.setMinHeight(Glass.dp(c, 36));
        t.setClickable(true);
        Glass.press(t);
        setOn(c, t, false);
        return t;
    }

    private static View swatch(Context c, int color) {
        FrameLayout f = new FrameLayout(c);
        View dot = new View(c);
        GradientDrawable g;
        if (color == 1) g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF000000, 0xFFFFFFFF});
        else { g = new GradientDrawable(); g.setColor(color); }
        g.setShape(GradientDrawable.OVAL);
        g.setStroke(Glass.dp(c, 1), 0x40FFFFFF);
        dot.setBackground(g);
        int s = Glass.dp(c, 26);
        f.addView(dot, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        f.setLayoutParams(new ViewGroup.LayoutParams(Glass.dp(c, 36), Glass.dp(c, 36)));
        f.setClickable(true);
        Glass.press(f);
        return f;
    }

    static void setOn(Context c, View v, boolean on) {
        if (v instanceof TextView) {
            ((TextView) v).setTextColor(on ? Glass.WHITE : Glass.TEXT_2);
            v.setBackground(on ? Glass.chrome(c, Glass.dp(c, 18), true)
                    : Glass.surface(c, Glass.dp(c, 18), 0x00000000, 0x33FFFFFF));
        } else {
            if (on) {
                GradientDrawable ring = new GradientDrawable();
                ring.setShape(GradientDrawable.OVAL);
                ring.setStroke(Glass.dp(c, 2), 0xF2FFFFFF);
                v.setForeground(ring);
            } else v.setForeground(null);
        }
    }

    /** Простой перенос чипов по строкам. */
    static final class Flow extends ViewGroup {
        private final int gap;
        Flow(Context c, int gap) { super(c); this.gap = gap; }

        @Override protected void onMeasure(int ws, int hs) {
            int maxW = MeasureSpec.getSize(ws);
            int x = 0, y = 0, rowH = 0, used = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View ch = getChildAt(i);
                ViewGroup.LayoutParams p = ch.getLayoutParams();
                ch.measure(p != null && p.width > 0 ? MeasureSpec.makeMeasureSpec(p.width, MeasureSpec.EXACTLY)
                                : MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST),
                        p != null && p.height > 0 ? MeasureSpec.makeMeasureSpec(p.height, MeasureSpec.EXACTLY)
                                : MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                if (x > 0 && x + ch.getMeasuredWidth() > maxW) { x = 0; y += rowH + gap; rowH = 0; }
                x += ch.getMeasuredWidth() + gap;
                used = Math.max(used, x - gap);
                rowH = Math.max(rowH, ch.getMeasuredHeight());
            }
            // «по содержимому» — ширина по самой длинной строке, чтобы ряд можно было поставить по центру
            int w = MeasureSpec.getMode(ws) == MeasureSpec.EXACTLY ? maxW : Math.min(maxW, used);
            setMeasuredDimension(w, y + rowH);
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int maxW = r - l, x = 0, y = 0, rowH = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View ch = getChildAt(i);
                int w = ch.getMeasuredWidth(), h = ch.getMeasuredHeight();
                if (x > 0 && x + w > maxW) { x = 0; y += rowH + gap; rowH = 0; }
                ch.layout(x, y, x + w, y + h);
                x += w + gap;
                rowH = Math.max(rowH, h);
            }
        }
    }

    private static LinearLayout.LayoutParams lp(Context c, int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Glass.dp(c, top);
        return l;
    }

    private Filters() { }
}
