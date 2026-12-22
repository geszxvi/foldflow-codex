package com.george.w27wall;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Раздел «ИИ» каталога: по описанию или «изменить своё фото», результат сразу на макетах экранов.
 * Генерации считает наш сервер; здесь — только экран. Состояние (режим, фото, текст, последний результат)
 * живёт в этом объекте и переживает переходы между вкладками.
 */
final class AiPane {

    interface Shell {
        void rebuild();                       // пересобрать вкладку (после смены режима и т. п.)
        void reveal(View v);                  // прокрутить к виду
        void horizontal(HorizontalScrollView h);   // свайпы по этой ленте не листают вкладки
        void hideKeyboard(View v);
    }

    private final Activity a;
    private final CatalogPane.Host host;
    private final Shell shell;
    private final SharedPreferences p;

    private String mode;                      // "text" | "edit"
    // Всё ниже — static: при складывании/раскрытии телефона экран пересоздаётся вместе с этой панелью,
    // а черновик, результат и идущая генерация должны пережить это (раньше они пропадали).
    private static String draftText = "", draftEdit = "";
    private static Uri photo;
    private static File resInner, resCover;   // последний результат
    private static String resPrompt = "";
    private static String resSavedId;         // уже сохранён в «Мои обои»
    private static boolean busy;
    private static long busySince;
    private static int gen;                   // номер запроса — старый ответ не затирает новый
    private static int busyShape = -1;        // какой формы идёт генерация (для подписи «обычно N секунд»)
    private static String lastError;
    private static Ai.Status status;          // null — ещё не знаем
    static void resetAccount(){status=null;statusAt=0;statusError=null;}
    private static boolean statusLoading;
    private static AiPane live;               // панель, которая сейчас на экране
    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());

    AiPane(Activity a, CatalogPane.Host host, Shell shell) {
        this.a = a;
        this.host = host;
        this.shell = shell;
        this.p = Store.prefs(a);
        mode = p.getString("ai_mode2", "text");
        live = this;
        restoreLast();
    }

    /** После перезапуска приложения — показать последний результат снова (если файлы ещё на месте). */
    private void restoreLast() {
        if (resInner != null || resCover != null || busy) return;
        String d = p.getString("ai_last_dir", null);
        if (d == null) return;
        File dir = new File(d), in = new File(dir, "inner.jpg"), cv = new File(dir, "cover.jpg");
        if (!in.exists() && !cv.exists()) { p.edit().remove("ai_last_dir").apply(); return; }
        resInner = in.exists() ? in : null;
        resCover = cv.exists() ? cv : null;
        resPrompt = p.getString("ai_last_prompt", "");
        resSavedId = p.getString("ai_last_saved", null);
        if (resSavedId != null && Lib.get(a, resSavedId) == null) resSavedId = null;
    }

    /** Пересобрать ту панель, что сейчас на экране (после сгиба это уже другая панель). */
    private static void rebuildLive() { if (live != null) live.shell.rebuild(); }

    private int dp(float v) { return Glass.dp(a, v); }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = dp(top);
        return l;
    }

    private static GradientDrawable soft(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    private boolean pairCapable() { return Store.foldable(a) && !Store.single; }

    /** 0 внутренний, 1 внешний, 2 пара. На обычном телефоне — 1 (его единственный экран). */
    private int shape() { return pairCapable() ? Math.max(0, Math.min(2, p.getInt("ai_shape2", 2))) : 1; }
    private int style() { return Math.max(0, Math.min(Ai.STYLE_L.length - 1, p.getInt("ai_style", 0))); }
    private int cost() { return shape() == 2 ? 2 : 1; }
    private int credits() { return status != null ? status.credits : p.getInt("ai_credits", 0); }

    // ================================================================ сборка

    void build(LinearLayout body) {
        live = this;
        refreshStatus(false);
        if (Ai.ideas(a).isEmpty()) Bg.run(() -> { if (Ai.refreshConfig(a)) a.runOnUiThread(shell::rebuild); });
        else Bg.run(() -> Ai.refreshConfig(a));

        body.addView(modeRow(), lp(14));

        if (status != null && !status.regionOk) { body.addView(stateCard(R.drawable.ic_lock, L.t("Недоступно в вашем регионе"),
                L.t("ИИ-генерация пока не работает в вашей стране. Остальные разделы — как обычно."), null), lp(14)); return; }

        boolean edit = "edit".equals(mode);
        if (edit) body.addView(photoBox(), lp(14));
        body.addView(promptBox(edit), lp(edit ? 12 : 14));

        LinearLayout go = Glass.orbPill(a, R.drawable.ic_sparkle, (edit ? L.t("Изменить") : L.t("Создать")) + "  ·  ✦ " + cost());
        TextView goText = (TextView) go.getChildAt(go.getChildCount() - 1);
        goLabel = () -> goText.setText((edit ? L.t("Изменить") : L.t("Создать")) + "  ·  ✦ " + cost());
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, -2);
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(18);
        body.addView(go, gl);

        TextView note = Glass.text(a, "", 12.5f, Glass.TEXT_2, false);
        note.setGravity(Gravity.CENTER);
        note.setLineSpacing(0, 1.2f);
        note.setPadding(dp(8), dp(8), dp(8), 0);
        body.addView(note, lp(0));
        if (lastError != null) note.setText(lastError);

        FrameLayout result = new FrameLayout(a);
        body.addView(result, lp(10));
        goV = go;
        noteV = note;
        go.setOnClickListener(v -> start(result, note, go));
        if (busy) showProgress(result, note, go);
        else if (resInner != null || resCover != null) showResult(result, false);

        if (edit) body.addView(quickRow(), lp(18));
        else body.addView(ideasRow(), lp(20));
        View recent = recentRow();
        if (recent != null) body.addView(recent, lp(20));
        body.addView(new View(a), new LinearLayout.LayoutParams(-1, dp(110)));   // последний ряд не уходит под нижнюю панель
    }

    // ---------- режим и счётчик

    private View modeRow() {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout seg = new LinearLayout(a);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.setBackground(soft(0xFF0F0F11, dp(24)));
        String[] labels = {L.t("По описанию"), L.t("Своё фото")}, vals = {"text", "edit"};
        int[] icons = {R.drawable.ic_gallery, R.drawable.ic_edit};
        for (int i = 0; i < 2; i++) {
            String v = vals[i];
            boolean on = v.equals(mode);
            LinearLayout o = new LinearLayout(a);
            o.setGravity(Gravity.CENTER);
            o.setMinimumHeight(dp(38));
            ImageView ic = Glass.icon(a, icons[i], 16);
            ic.setAlpha(on ? 1f : 0.6f);
            o.addView(ic);
            TextView t = Glass.text(a, labels[i], 13.5f, on ? Glass.WHITE : Glass.TEXT_2, false);
            t.setSingleLine(true);
            t.setPadding(dp(6), 0, 0, 0);
            o.setPadding(dp(8), 0, dp(10), 0);
            o.addView(t);
            if (on) o.setBackground(Glass.chrome(a, dp(19), true));
            o.setOnClickListener(x -> {
                if (v.equals(mode) || busy) return;
                mode = v;
                lastError = null;
                p.edit().putString("ai_mode2", v).apply();
                shell.rebuild();
            });
            Glass.press(o);
            seg.addView(o, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        row.addView(seg, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout badge = new LinearLayout(a);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(14), 0, dp(16), 0);
        badge.setMinimumHeight(dp(46));
        badge.setBackground(soft(0xFF0F0F11, dp(23)));
        ImageView sp = Glass.icon(a, R.drawable.ic_sparkle, 16);
        badge.addView(sp);
        if (status != null && status.owner) {
            // знак бесконечности — рисованный: у символа «∞» в шрифте другая линия, и он садился ниже звёздочки
            ImageView inf = Glass.icon(a, R.drawable.ic_infinity, 20);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(22), dp(22));
            il.leftMargin = dp(6);
            badge.addView(inf, il);
        } else {
            String bt = status != null ? String.valueOf(credits()) : statusError != null ? "!" : "…";
            TextView n = Glass.text(a, bt, 16, statusError != null && status == null ? 0xFFFFB4A0 : Glass.WHITE, true);
            n.setPadding(dp(6), 0, 0, 0);
            n.setIncludeFontPadding(false);
            badge.addView(n);
        }
        badge.setOnClickListener(v -> creditsSheet());
        Glass.press(badge);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
        bl.leftMargin = dp(10);
        row.addView(badge, bl);
        return row;
    }

    private void creditsSheet() {
        if (status == null) {
            Glass.sheet(a, L.t("Нет связи с сервером ИИ"),
                    (statusError != null ? statusError + "\n\n" : "") + L.t("Проверьте интернет и попробуйте ещё раз."),
                    new String[]{L.t("Повторить"), L.t("Закрыть")}, i -> { if (i == 0) { statusError = null; refreshStatus(true); shell.rebuild(); } });
            return;
        }
        if (status.owner) { spendSheet(); return; }
        Glass.sheet(a, L.t("Генерации: ") + credits(),
                L.t("Одна картинка — одна генерация, пара для двух экранов — две. Если генерация не получилась, она не списывается.\n\nПокупка пакетов появится после выхода в Google Play."),
                new String[]{L.t("Понятно")}, i -> { });
    }

    /** Окно владельца: остаток кредита Google (по последней сверке минус точные траты после неё) и расход месяца. */
    private void spendSheet() {
        Ai.Status s = status;
        double per = s.perImage > 0 ? s.perImage : 0.039;
        StringBuilder m = new StringBuilder();
        double left; double top;
        if (s.balanceEur >= 0) {
            left = Math.max(0, s.balanceEur - s.sinceEur);
            top = Math.max(5, s.balanceEur);
        } else {
            top = s.capEur > 0 ? s.capEur : 5;
            left = Math.max(0, top - s.monthEur);
        }
        int pct = (int) Math.round(Math.min(1, left / top) * 100);
        int fill = (int) Math.round(pct / 5.0);
        for (int i = 0; i < 20; i++) m.append(i < fill ? '▰' : '▱');
        m.append("  ").append(pct).append("%\n")
         .append(L.t("Остаток: ")).append(pct).append(L.t("% от пополнения ")).append(eur(top)).append("\n\n");
        m.append(L.t("Осталось: ")).append(eur(left)).append(L.t(" — примерно ")).append((int) Math.floor(left / per)).append(L.t(" картинок")).append('\n');
        if (s.balanceEur >= 0) {
            String when = new java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault()).format(new java.util.Date(s.balanceAt));
            m.append(L.t("Сверено с Google ")).append(when).append(": ").append(eur(s.balanceEur))
             .append(L.t(", после этого ")).append(s.sinceImages).append(L.t(" карт. на ")).append(eur(s.sinceEur)).append('\n');
        }
        m.append(L.t("В этом месяце через приложение: ")).append(s.monthImages).append(L.t(" карт. на ")).append(eur(s.monthEur)).append('\n');
        if (s.lastEur > 0) m.append(L.t("Последняя картинка: ")).append(eur(s.lastEur)).append('\n');
        m.append('\n').append(L.t("Одна картинка ≈ ")).append(eur(per)).append(L.t(", пара для двух экранов ≈ ")).append(eur(per * 2)).append(".\n");
        m.append(s.balanceEur >= 0
                ? L.t("Траты после сверки сервер считает сам, по токенам из ответа Google. Для точной сверки — остаток из Google Cloud → Billing → How you pay.")
                : L.t("Остаток ещё не сверен с Google — показан расчёт от €5. Сверка: команда balance.sh с остатком из Google Cloud → Billing → How you pay."));
        Glass.sheet(a, L.t("Генерации: без ограничений"), m.toString(), new String[]{L.t("Обновить"), L.t("Закрыть")},
                i -> { if (i == 0) refreshStatus(true); });
    }

    private static String eur(double v) {
        return "€" + String.format(java.util.Locale.US, v < 1 ? "%.3f" : "%.2f", v);
    }

    /** Свой поток для запросов к серверу ИИ: им не мешают загрузки и обработка видео в общем пуле. */
    private static final java.util.concurrent.ExecutorService NET = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ai-net");
        t.setDaemon(true);
        return t;
    });
    private static String statusError;        // не удалось узнать счётчик — почему
    private static long statusAt;

    private void refreshStatus(boolean rebuildAfter) {
        if (statusLoading) return;
        if (!rebuildAfter && status != null && System.currentTimeMillis() - statusAt < 4000) return;
        statusLoading = true;
        NET.execute(() -> {
            Ai.Status s = null;
            String err = null;
            try { s = Ai.status(a); }
            catch (Throwable e) {
                err = e instanceof Ai.AiErr ? Ai.explain(e) + " (" + ((Ai.AiErr) e).code + ")"
                        : e.getClass().getSimpleName() + (e.getMessage() != null ? ": " + e.getMessage() : "");
                Store.log(a, "ИИ статус: " + err);
            }
            Ai.Status fs = s;
            String fe = err;
            MAIN.post(() -> {
                statusLoading = false;
                statusAt = System.currentTimeMillis();
                boolean changed = fs != null
                        ? (status == null || status.regionOk != fs.regionOk || status.credits != fs.credits || status.owner != fs.owner
                            || status.monthImages != fs.monthImages || statusError != null)
                        : !java.util.Objects.equals(statusError, fe) || status == null;
                if (fs != null) { status = fs; statusError = null; } else statusError = fe;
                if ((changed || rebuildAfter) && !busy) rebuildLive();
            });
        });
    }

    // ---------- поле описания и настройки

    /** Счётчик символов под полем: виден только у длинного текста, у самого предела — тёплым цветом. */
    private void countLabel(TextView t, int n) {
        t.setVisibility(n >= 600 ? View.VISIBLE : View.GONE);
        t.setText(n + " / " + Ai.MAX_PROMPT);
        t.setTextColor(n >= Ai.MAX_PROMPT - 200 ? 0xFFFFB86B : Glass.TEXT_3);
    }

    private View promptBox(boolean edit) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(12), dp(12));
        box.setBackground(soft(0xFF111113, dp(24)));
        EditText et = new EditText(a);
        TextView cnt = new TextView(a);
        cnt.setTextSize(12f);
        cnt.setGravity(Gravity.END);
        et.setBackground(null);
        et.setPadding(0, dp(2), 0, dp(2));
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setMinLines(edit ? 2 : 4);
        et.setMaxLines(8);
        et.setFilters(new android.text.InputFilter[]{ new android.text.InputFilter.LengthFilter(Ai.MAX_PROMPT) });
        // длинный текст листается пальцем внутри поля: пока палец в поле и текст не влезает — страница не перехватывает жест
        et.setVerticalScrollBarEnabled(true);
        et.setScrollbarFadingEnabled(true);
        et.setOnTouchListener((v, ev) -> {
            if (v.canScrollVertically(1) || v.canScrollVertically(-1)) {
                v.getParent().requestDisallowInterceptTouchEvent(ev.getActionMasked() != android.view.MotionEvent.ACTION_UP
                        && ev.getActionMasked() != android.view.MotionEvent.ACTION_CANCEL);
            }
            return false;
        });
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setTextColor(Glass.WHITE);
        et.setHintTextColor(Glass.TEXT_3);
        et.setTextSize(16.5f);
        et.setLineSpacing(0, 1.15f);
        et.setHint(edit ? L.t("Что изменить? Например: сделай ночь и огни города") : L.t("Опишите обои, которые хотите увидеть"));
        et.setText(edit ? draftEdit : draftText);
        et.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) {
                if (edit) draftEdit = s.toString(); else draftText = s.toString();
                countLabel(cnt, s.length());
            }
        });
        box.addView(et, new LinearLayout.LayoutParams(-1, -2));
        countLabel(cnt, et.length());
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
        cl.topMargin = dp(2);
        box.addView(cnt, cl);
        prompt = et;

        LinearLayout opts = new LinearLayout(a);
        opts.setGravity(Gravity.CENTER_VERTICAL);
        SmoothBox panel = new SmoothBox(a);
        TextView shapeP = null;
        if (pairCapable()) {
            TextView sp = optPill(shapeIcon(shape()), shapeName(shape()));
            sp.setOnClickListener(v -> panel.swap(panel.isOpen() && panelKind == 0 ? null : shapePanel(sp, panel)));
            opts.addView(sp);
            shapeP = sp;
        }
        TextView styleP = optPill(R.drawable.ic_sparkle, Ai.STYLE_L[style()]);
        styleP.setOnClickListener(v -> panel.swap(panel.isOpen() && panelKind == 1 ? null : stylePanel(styleP, panel)));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.leftMargin = pairCapable() ? dp(10) : 0;
        opts.addView(styleP, sl);
        box.addView(opts, lp(10));
        box.addView(panel, lp(0));
        return box;
    }

    private Runnable goLabel;                 // обновить цену на кнопке «Создать» при смене экрана
    private int panelKind = -1;               // что открыто под полем: 0 — экран, 1 — стиль

    private String shapeName(int s) { return s == 2 ? L.t("Оба экрана") : Ai.SHAPE_L[s]; }

    /** Выбор экрана: три варианта, у каждого значок и подпись. */
    private View shapePanel(TextView pill, SmoothBox panel) {
        panelKind = 0;
        LinearLayout row = new LinearLayout(a);
        row.setPadding(0, dp(12), 0, dp(4));
        int[] icons = {R.drawable.ic_scr_inner, R.drawable.ic_scr_cover, R.drawable.ic_fold};
        String[] sub = {L.t("1 генерация"), L.t("1 генерация"), L.t("2 генерации")};
        List<LinearLayout> cells = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            int k = i;
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(6), dp(12), dp(6), dp(10));
            cell.addView(Glass.icon(a, icons[i], 22));
            TextView t = Glass.text(a, shapeName(i), 13, Glass.WHITE, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(7), 0, 0);
            cell.addView(t);
            TextView c = Glass.text(a, sub[i], 11, Glass.TEXT_2, false);
            c.setGravity(Gravity.CENTER);
            cell.addView(c);
            cell.setOnClickListener(v -> {
                p.edit().putInt("ai_shape2", k).apply();
                for (int j = 0; j < 3; j++) cells.get(j).setBackground(j == k ? Glass.chrome(a, dp(18), true) : soft(0xFF17171A, dp(18)));
                setPill(pill, shapeIcon(k), shapeName(k));
                if (goLabel != null) goLabel.run();
                panel.postDelayed(() -> { panelKind = -1; panel.swap(null); }, 200);
            });
            Glass.press(cell);
            cell.setBackground(i == shape() ? Glass.chrome(a, dp(18), true) : soft(0xFF17171A, dp(18)));
            cells.add(cell);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i > 0) cl.leftMargin = dp(8);
            row.addView(cell, cl);
        }
        return row;
    }

    private void setPill(TextView t, int icon, String label) {
        t.setText(label);
        android.graphics.drawable.Drawable d = a.getDrawable(icon);
        if (d != null) {
            d = d.mutate();
            d.setBounds(0, 0, dp(15), dp(15));
            d.setTint(0xFFD9DBE0);
            t.setCompoundDrawables(d, null, null, null);
        }
    }

    private EditText prompt;

    private int shapeIcon(int s) { return s == 0 ? R.drawable.ic_scr_inner : s == 1 ? R.drawable.ic_scr_cover : R.drawable.ic_fold; }

    private TextView optPill(int icon, String label) {
        TextView t = Glass.text(a, label, 13, 0xFFC9CBD1, false);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(11), dp(8), dp(13), dp(8));
        android.graphics.drawable.Drawable d = a.getDrawable(icon);
        if (d != null) {
            d = d.mutate();
            d.setBounds(0, 0, dp(15), dp(15));
            d.setTint(0xFFD9DBE0);
            t.setCompoundDrawables(d, null, null, null);
            t.setCompoundDrawablePadding(dp(6));
        }
        t.setBackground(soft(0xFF1A1A1D, dp(17)));
        t.setClickable(true);
        Glass.press(t);
        return t;
    }

    /** Стили — одна строка с прокруткой вбок; выбор сразу виден на кнопке и панель закрывается. */
    private View stylePanel(TextView pill, SmoothBox panel) {
        panelKind = 1;
        HorizontalScrollView hs = hScroll();
        LinearLayout row = new LinearLayout(a);
        row.setPadding(0, dp(12), dp(4), dp(4));
        List<TextView> all = new ArrayList<>();
        for (int i = 0; i < Ai.STYLE_L.length; i++) {
            int k = i;
            TextView c = Filters.chip(a, Ai.STYLE_L[i]);
            Filters.setOn(a, c, i == style());
            c.setOnClickListener(v -> {
                p.edit().putInt("ai_style", k).apply();
                for (int j = 0; j < all.size(); j++) Filters.setOn(a, all.get(j), j == k);
                pill.setText(Ai.STYLE_L[k]);
                panel.postDelayed(() -> { panelKind = -1; panel.swap(null); }, 180);
            });
            all.add(c);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.rightMargin = dp(8);
            row.addView(c, cl);
        }
        hs.addView(row);
        return hs;
    }

    // ---------- своё фото

    private View photoBox() {
        FrameLayout f = new FrameLayout(a);
        f.setBackground(soft(0xFF111113, dp(24)));
        int h = Math.min(dp(300), Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.32f));
        ImageView iv = new ImageView(a);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Glass.roundClip(iv, dp(24));
        f.addView(iv, new FrameLayout.LayoutParams(-1, h));
        if (photo != null) {
            Thumbs.local(iv, "aiphoto:" + photo, () -> decodeUri(a, photo, 1200));
            TextView chg = Glass.text(a, L.t("Другое фото"), 12.5f, Color.WHITE, false);
            chg.setPadding(dp(12), dp(7), dp(12), dp(7));
            chg.setBackground(soft(0x8C000000, dp(15)));
            FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
            cl.setMargins(0, dp(12), dp(12), 0);
            f.addView(chg, cl);
        } else {
            LinearLayout empty = new LinearLayout(a);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.addView(Glass.icon(a, R.drawable.ic_gallery, 30));
            TextView t = Glass.text(a, L.t("Выберите фото"), 15, Glass.WHITE, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(10), 0, 0);
            empty.addView(t, new LinearLayout.LayoutParams(-1, -2));
            TextView s = Glass.text(a, L.t("Его можно перерисовать: ночь, зима, неон, акварель…"), 12, Glass.TEXT_2, false);
            s.setGravity(Gravity.CENTER);
            s.setPadding(dp(16), dp(4), dp(16), 0);
            empty.addView(s, new LinearLayout.LayoutParams(-1, -2));
            f.addView(empty, new FrameLayout.LayoutParams(-1, h));
        }
        f.setOnClickListener(v -> { if (!busy) host.pickImage(uri -> { photo = uri; lastError = null; shell.rebuild(); }); });
        Glass.press(f);
        return f;
    }

    private static Bitmap decodeUri(android.content.Context c, Uri u, int max) {
        try {
            android.graphics.ImageDecoder.Source src = android.graphics.ImageDecoder.createSource(c.getContentResolver(), u);
            return android.graphics.ImageDecoder.decodeBitmap(src, (d, info, s) -> {
                int w = info.getSize().getWidth(), hh = info.getSize().getHeight();
                float k = Math.min(1f, max / (float) Math.max(w, hh));
                d.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(hh * k)));
                d.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        } catch (Throwable e) { return null; }
    }

    // ---------- идеи, быстрые идеи, недавние

    private View ideasRow() {
        List<Ai.Idea> ideas = Ai.ideas(a);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        if (ideas.isEmpty()) return wrap;
        wrap.addView(sectionHead(L.t("Идеи"), L.t("нажмите — подставится")));
        HorizontalScrollView hs = hScroll();
        LinearLayout row = new LinearLayout(a);
        int w = dp(96), h = dp(128);
        for (Ai.Idea idea : ideas) {
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(soft(0xFF141416, dp(16)));
            Glass.roundClip(iv, dp(16));
            Thumbs.load(a, idea.img, iv, w);
            cell.addView(iv, new LinearLayout.LayoutParams(w, h));
            TextView t = Glass.text(a, idea.title, 12, 0xFFC3C5CB, false);
            t.setMaxLines(2);
            t.setPadding(dp(2), dp(6), 0, 0);
            cell.addView(t, new LinearLayout.LayoutParams(w, -2));
            cell.setOnClickListener(v -> {
                if (prompt == null) return;
                prompt.setText(idea.prompt);
                prompt.setSelection(prompt.getText().length());
                draftText = idea.prompt;
                shell.reveal(prompt);
            });
            Glass.press(cell);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.rightMargin = dp(10);
            row.addView(cell, cl);
        }
        hs.addView(row);
        wrap.addView(hs, lp(10));
        return wrap;
    }

    private View quickRow() {
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(sectionHead(L.t("Быстрые идеи"), null));
        HorizontalScrollView hs = hScroll();
        LinearLayout row = new LinearLayout(a);
        String[][] q = {
                {L.t("Ночью"), L.t("Сделай ночь: тёмное небо, огни, лёгкая дымка")},
                {L.t("Зимой"), L.t("Сделай зиму: снег, иней, холодный свет")},
                {L.t("В неоне"), L.t("Добавь неоновое свечение: розовый и бирюзовый свет, тёмный фон")},
                {L.t("Акварелью"), L.t("Перерисуй акварелью на бумаге, мягкие размывы")},
                {L.t("Как аниме"), L.t("Перерисуй в стиле аниме, чистые линии, яркие цвета")},
                {L.t("Закат"), L.t("Сделай тёплый закат: золотой свет, длинные тени")},
                {L.t("Убрать людей"), L.t("Убери людей с фото, фон дорисуй естественно")}};
        for (String[] x : q) {
            TextView c = Filters.chip(a, x[0]);
            c.setOnClickListener(v -> {
                if (prompt == null) return;
                prompt.setText(x[1]);
                prompt.setSelection(prompt.getText().length());
                draftEdit = x[1];
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.rightMargin = dp(8);
            row.addView(c, cl);
        }
        hs.addView(row);
        wrap.addView(hs, lp(10));
        return wrap;
    }

    private View recentRow() {
        List<File> rec = Ai.recent(a);
        if (rec.isEmpty()) return null;
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(sectionHead(L.t("Недавние"), null));
        HorizontalScrollView hs = hScroll();
        LinearLayout row = new LinearLayout(a);
        int w = dp(80), h = dp(106);
        for (File d : rec) {
            File in = new File(d, "inner.jpg"), cv = new File(d, "cover.jpg");
            File show = cv.exists() ? cv : in;
            if (!show.exists()) continue;
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(soft(0xFF141416, dp(14)));
            Glass.roundClip(iv, dp(14));
            Thumbs.local(iv, "airecent:" + show.getPath(), () -> Thumbs.decode(show, w));
            iv.setContentDescription(readMeta(d));
            iv.setOnLongClickListener(v->{
                if(busy)return true;
                Glass.sheet(a,L.t("Недавние"),readMeta(d),new String[]{L.t("Удалить из недавних"),L.t("Отмена")},i->{
                    if(i!=0||busy)return;
                    if((resInner!=null&&d.equals(resInner.getParentFile()))||(resCover!=null&&d.equals(resCover.getParentFile()))){
                        resInner=null;resCover=null;resSavedId=null;resPrompt="";lastError=null;
                    }
                    if(d.getAbsolutePath().equals(p.getString("ai_last_dir","")))
                        p.edit().remove("ai_last_dir").remove("ai_last_prompt").remove("ai_last_saved").apply();
                    Ai.deleteDir(d);shell.rebuild();
                });return true;
            });
            iv.setOnClickListener(v -> {
                if (busy) return;
                resInner = in.exists() ? in : null;
                resCover = cv.exists() ? cv : null;
                resPrompt = readMeta(d);
                JSONObject meta=metadata(d);
                draftText=resPrompt;mode="text";
                p.edit().putString("ai_mode2",mode).putInt("ai_style",meta.optInt("style",style()))
                    .putInt("ai_shape2",meta.optInt("shape",shape())).apply();
                resSavedId = null;
                lastError = null;
                shell.rebuild();
                a.getWindow().getDecorView().post(() -> { if (resultView != null) shell.reveal(resultView); });
            });
            Glass.press(iv);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(w, h);
            cl.rightMargin = dp(10);
            row.addView(iv, cl);
        }
        hs.addView(row);
        wrap.addView(hs, lp(10));
        return wrap;
    }

    private static JSONObject metadata(File d){
        try{return new JSONObject(new String(java.nio.file.Files.readAllBytes(new File(d,"meta.json").toPath()),"UTF-8"));}
        catch(Exception ignored){return new JSONObject();}
    }
    private static String readMeta(File d) {
        try {
            byte[] b = java.nio.file.Files.readAllBytes(new File(d, "meta.json").toPath());
            return new JSONObject(new String(b, "UTF-8")).optString("prompt");
        } catch (Throwable e) { return ""; }
    }

    private View sectionHead(String left, String right) {
        LinearLayout r = new LinearLayout(a);
        r.setPadding(dp(2), 0, dp(2), 0);
        r.addView(Glass.text(a, left, 12.5f, 0xFF9FA1A8, false), new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null) r.addView(Glass.text(a, right, 12, 0xFF6F7178, false));
        return r;
    }

    private HorizontalScrollView hScroll() {
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hs.setClipToPadding(false);
        shell.horizontal(hs);
        return hs;
    }

    private View stateCard(int icon, String title, String text, Runnable action) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(dp(18), dp(24), dp(18), dp(22));
        c.setBackground(soft(0xFF0C0C0E, dp(24)));
        c.addView(Glass.icon(a, icon, 28));
        TextView t = Glass.title(a, title, 17);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(12), 0, 0);
        c.addView(t);
        TextView s = Glass.text(a, text, 13, Glass.TEXT_2, false);
        s.setGravity(Gravity.CENTER);
        s.setLineSpacing(0, 1.2f);
        s.setPadding(0, dp(6), 0, 0);
        c.addView(s);
        return c;
    }

    // ================================================================ генерация

    private void retryCover(){
        if(busy||resInner==null||resCover!=null)return;
        if(!Net.online(a)){lastError=Net.offlineText();shell.rebuild();return;}
        if(status!=null&&!status.owner&&credits()<1){lastError=L.t("Генерации закончились.");shell.rebuild();return;}
        File in=resInner,dir=in.getParentFile();
        String full=Ai.withStyle(resPrompt,metadata(dir).optInt("style",style()));
        android.content.Context ctx=a.getApplicationContext();
        int request=++gen;busy=true;busySince=System.currentTimeMillis();busyShape=1;lastError=null;
        shell.rebuild();
        NET.execute(()->{
            File temp=new File(dir,"retry.jpg"),dst=new File(dir,"cover.jpg");
            String issue=null;
            try{
                Bitmap bmp=Thumbs.decodeFit(in,1024);
                String ref=Ai.jpegB64(bmp,1024);bmp.recycle();
                Ai.generate(ctx,full,Ai.aspectFor(ctx,Store.COVER),"pair",ref,temp);
                if(!temp.renameTo(dst))throw new java.io.IOException();
            }catch(Throwable err){issue=Ai.explain(err);temp.delete();}
            String message=issue;
            MAIN.post(()->{
                if(request!=gen)return;
                busy=false;lastError=message;
                if(message==null){
                    resCover=dst;resSavedId=null;
                    Store.prefs(ctx).edit().putString("ai_last_dir",dir.getAbsolutePath())
                        .putString("ai_last_prompt",resPrompt).remove("ai_last_saved").apply();
                }
                AiPane pane=live;if(pane!=null){pane.refreshStatus(true);pane.shell.rebuild();}
            });
        });
    }

    private void start(FrameLayout result, TextView note, View go) {
        if (busy) return;
        boolean edit = "edit".equals(mode);
        String text = prompt != null ? prompt.getText().toString().trim() : "";
        if (edit && photo == null) { note.setText(L.t("Сначала выберите фото.")); return; }
        if (text.isEmpty()) { if (prompt != null) prompt.setError(edit ? L.t("Напишите, что изменить") : L.t("Опишите, что нарисовать")); return; }
        if (!Net.online(a)) { note.setText(Net.offlineText()); return; }
        if (status != null && !status.owner && credits() < cost()) {
            note.setText(credits() == 0 ? L.t("Генерации закончились.") : L.t("Для пары нужно 2 генерации, осталось ") + credits() + ".");
            return;
        }
        if (prompt != null) shell.hideKeyboard(prompt);
        int sh = shape(), st = style();
        String full = Ai.withStyle(text, st);
        Uri ph = photo;
        int my = ++gen;
        busy = true;
        busyShape = sh;
        busySince = System.currentTimeMillis();
        android.content.Context ctx = a.getApplicationContext();
        lastError = null;
        showProgress(result, note, go);
        shell.reveal(result);
        W27App.ev("ИИ: генерация, экран " + sh);

        File dir = new File(Ai.recentDir(a), String.valueOf(System.currentTimeMillis()));
        NET.execute(() -> {
            File in = null, cv = null;
            String err = null;
            try {
                dir.mkdirs();
                String firstScreen = sh == 1 ? Store.COVER : Store.INNER;
                File first = new File(dir, sh == 1 ? "cover.jpg" : "inner.jpg");
                String src = null;
                if (ph != null && edit) {
                    Bitmap b = decodeUri(ctx, ph, 1536);
                    if (b == null) throw new Exception(L.t("Не удалось открыть фото"));
                    src = Ai.jpegB64(b, 1536);
                    b.recycle();
                }
                Ai.generate(ctx, full, Ai.aspectFor(ctx, firstScreen), edit ? "edit" : "text", src, first);
                if (sh == 1) cv = first; else in = first;
                if (sh == 2) {
                    // вторая половина пары — по образцу первой, в том же стиле
                    Bitmap fb = Thumbs.decodeFit(first, 1024);
                    String ref = Ai.jpegB64(fb, 1024);
                    fb.recycle();
                    File second = new File(dir, "cover.jpg");
                    try {
                        Ai.generate(ctx, full, Ai.aspectFor(ctx, Store.COVER), "pair", ref, second);
                        cv = second;
                    } catch (Throwable e2) {
                        err = L.t("Внешний экран не получился: ") + Ai.explain(e2).toLowerCase()
                                + L.t(" Для него взята та же картинка.");
                    }
                }
                try (java.io.FileOutputStream os = new java.io.FileOutputStream(new File(dir, "meta.json"))) {
                    os.write(new JSONObject().put("prompt", text).put("style", st).put("shape", sh).toString().getBytes("UTF-8"));
                }
            } catch (Throwable e) {
                err = Ai.explain(e);
                Store.log(ctx, "ИИ: " + e.getMessage());
                if (in == null && cv == null) Ai.deleteDir(dir);
            }
            File fin = in, fcv = cv;
            String ferr = err;
            MAIN.post(() -> {
                if (my != gen) return;
                busy = false;
                lastError = ferr;
                if (fin != null || fcv != null) {
                    resInner = fin;
                    resCover = fcv;
                    resPrompt = text;
                    resSavedId = null;
                    // запоминаем на диске: результат переживёт и сгиб, и перезапуск приложения
                    Store.prefs(ctx).edit().putString("ai_last_dir", dir.getAbsolutePath())
                            .putString("ai_last_prompt", text).remove("ai_last_saved").apply();
                }
                AiPane cur = live;
                if (cur == null) return;
                cur.refreshStatus(true);
                cur.shell.rebuild();
                if (fin != null || fcv != null) cur.a.getWindow().getDecorView().post(() -> { if (cur.resultView != null) cur.shell.reveal(cur.resultView); });
            });
        });
    }

    private View resultView, goV;
    private TextView noteV;

    /** Сияние на макетах и таймер, пока рисуем. */
    private void showProgress(FrameLayout result, TextView note, View go) {
        result.removeAllViews();
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(devices(null, null, true), new LinearLayout.LayoutParams(-2, -2));
        TextView t = Glass.text(a, "", 19, Glass.WHITE, false);
        t.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(14), 0, 0);
        col.addView(t);
        TextView s = Glass.text(a, (busyShape >= 0 ? busyShape : shape()) == 2 ? L.t("Пара рисуется дважды — обычно 40–80 секунд.") : L.t("Обычно 20–40 секунд."),
                12.5f, Glass.TEXT_2, false);
        s.setGravity(Gravity.CENTER);
        s.setPadding(0, dp(4), 0, 0);
        col.addView(s);
        result.addView(col, new FrameLayout.LayoutParams(-1, -2));
        go.setAlpha(0.55f);
        go.setEnabled(false);
        note.setText("");
        int my = gen;
        Runnable tick = new Runnable() {
            @Override public void run() {
                if (!busy || my != gen || !t.isAttachedToWindow()) return;
                t.setText(L.t("Рисуем · ") + (System.currentTimeMillis() - busySince) / 1000 + L.t(" с"));
                t.postDelayed(this, 1000);
            }
        };
        t.post(tick);
        resultView = result;
    }

    private void showResult(FrameLayout result, boolean scroll) {
        result.removeAllViews();
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        File in = resInner != null ? resInner : resCover, cv = resCover != null ? resCover : resInner;
        col.addView(devices(in, cv, false), new LinearLayout.LayoutParams(-2, -2));
        TextView tip = Glass.text(a, L.t("Нажмите на экран — посмотреть ближе"), 11.5f, Glass.TEXT_3, false);
        tip.setPadding(0, dp(6), 0, 0);
        col.addView(tip);

        LinearLayout btns = new LinearLayout(a);
        String againFull = L.t("Ещё вариант") + " · ✦" + cost(), againShort = L.t("Ещё") + " · ✦" + cost();
        TextView again = Glass.pill(a, againFull, false);
        again.setPadding(dp(10), dp(10), dp(10), dp(10));
        // на узком внешнем экране полная надпись не влезает — цену не теряем, сокращаем слово
        again.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int room = (r - l) - again.getPaddingLeft() - again.getPaddingRight();
            String want = again.getPaint().measureText(againFull) <= room ? againFull : againShort;
            if (room > 0 && !want.contentEquals(again.getText())) again.post(() -> again.setText(want));
        });
        TextView set = Glass.pill(a, L.t("Поставить"), true);
        btns.addView(again, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1f);
        sl.leftMargin = dp(10);
        btns.addView(set, sl);
        col.addView(btns, lp(16));
        if(pairCapable()&&resCover==null&&resInner!=null&&metadata(resInner.getParentFile()).optInt("shape",-1)==2){
            TextView redo=Glass.pill(a,L.t("Повторить внешний экран")+" · ✦1",false);
            redo.setOnClickListener(v->retryCover());
            col.addView(redo,lp(10));
        }
        // маленькая аккуратная кнопка на полупрозрачном фоне, без обводки
        boolean saved = resSavedId != null;
        LinearLayout save = new LinearLayout(a);
        save.setGravity(Gravity.CENTER_VERTICAL);
        save.setPadding(dp(14), dp(9), dp(16), dp(9));
        // фон как у кнопки «наверх» в каталоге: тёмное полупрозрачное стекло, без обводки
        android.graphics.drawable.GradientDrawable sg = new android.graphics.drawable.GradientDrawable();
        sg.setCornerRadius(dp(19));
        sg.setColor(0xCC111113);
        save.setBackground(sg);
        ImageView sic = Glass.icon(a, saved ? R.drawable.ic_check : R.drawable.ic_download, 15);
        sic.setAlpha(saved ? 0.7f : 1f);
        save.addView(sic);
        TextView stx = Glass.text(a, saved ? L.t("Сохранено в «Мои обои»") : L.t("Сохранить в «Мои обои»"),
                13.5f, saved ? Glass.TEXT_2 : Glass.WHITE, false);
        stx.setPadding(dp(7), 0, 0, 0);
        save.addView(stx);
        if (!saved) Glass.press(save);
        LinearLayout.LayoutParams svl = new LinearLayout.LayoutParams(-2, -2);
        svl.topMargin = dp(14);
        col.addView(save, svl);
        result.addView(col, new FrameLayout.LayoutParams(-1, -2));
        resultView = result;

        again.setOnClickListener(v -> {
            if (prompt != null && prompt.getText().toString().trim().isEmpty() && !resPrompt.isEmpty()) prompt.setText(resPrompt);
            if (goV != null && noteV != null) start(result, noteV, goV);
        });
        set.setOnClickListener(v -> saveItem(true));
        save.setOnClickListener(v -> { if (resSavedId == null) saveItem(false); });
        if (scroll) shell.reveal(result);
    }

    /** Сохранить результат как обои (пара — две картинки по своим экранам) и, если нужно, сразу открыть «Применить». */
    private void saveItem(boolean apply) {
        if (resSavedId != null) {
            if (apply) host.openItem(resSavedId, true);
            return;
        }
        File in = resInner, cv = resCover;
        String name = L.t("ИИ · ") + (resPrompt.length() > 28 ? resPrompt.substring(0, 28) + "…" : resPrompt);
        Bg.run(() -> {
            String id = null;
            try {
                Lib.Item it = Lib.newItem(name);
                it.tag = "ai";
                it.origin = "ai:" + (in != null ? in : cv).getParentFile().getName();
                Lib.Item same = Lib.byOrigin(a, it.origin);
                if (same != null) id = same.id;
                else {
                    it.staging = MediaImport.files(a).create(true);
                    try {
                        Lib.Slot si = null, sc = null;
                        if (in != null) try (java.io.InputStream s = new java.io.FileInputStream(in)) { si = Lib.importStream(a, it, s, false, "jpg"); }
                        if (cv != null) try (java.io.InputStream s = new java.io.FileInputStream(cv)) { sc = Lib.importStream(a, it, s, false, "jpg"); }
                        Lib.Slot base = si != null ? si : sc;
                        it.base = base;
                        it.inner = Smart.slotFor(a, it, si != null ? si : sc, Store.INNER);
                        it.cover = Smart.slotFor(a, it, sc != null ? sc : si, Store.COVER);
                        MediaImport.savePrepared(a, it);
                        id = it.id;
                    } finally { ImportFiles.discard(it.staging); }
                }
            } catch (Throwable e) { Store.log(a, "ИИ сохранение: " + e.getMessage()); }
            String fid = id;
            MAIN.post(() -> {
                if (fid == null) { android.widget.Toast.makeText(a, L.t("Не удалось сохранить обои"), android.widget.Toast.LENGTH_LONG).show(); return; }
                resSavedId = fid;
                p.edit().putString("ai_last_saved", fid).apply();
                AiPane cur = live != null ? live : this;
                cur.host.openItem(fid, apply);
                if (!apply) cur.shell.rebuild();
            });
        });
    }

    // ================================================================ полноэкранный просмотр

    /**
     * Результат на весь экран, без установки: свайп или переключатель — другой экран пары,
     * щипок — увеличить. Внизу те же действия: сохранить и поставить.
     */
    private void preview(int startIdx) {
        File cvF = resCover != null ? resCover : resInner, inF = resInner != null ? resInner : resCover;
        if (cvF == null) return;
        boolean two = pairCapable() && resInner != null && resCover != null && !resInner.equals(resCover);
        File[] files = two ? new File[]{cvF, inF} : new File[]{cvF};
        String[] names = {L.t("Внешний"), L.t("Внутренний")};
        int[] idx = {two ? Math.max(0, Math.min(1, startIdx)) : 0};

        android.app.Dialog d = new android.app.Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(0xFF000000);
        Viewer.Zoom img = new Viewer.Zoom(a);
        root.addView(img, new FrameLayout.LayoutParams(-1, -1));
        Runnable load = () -> {
            File f = files[idx[0]];
            Bg.run(() -> {
                Bitmap b = Thumbs.decodeFit(f, 2560);
                MAIN.post(() -> { if (b != null && d.isShowing()) img.setImageBitmap(b); });
            });
        };

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        View close = Glass.circleOnPhoto(a, R.drawable.ic_close, 44);
        close.setOnClickListener(v -> d.dismiss());
        top.addView(close);
        top.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView[] segs = new TextView[2];
        if (two) {
            LinearLayout seg = new LinearLayout(a);
            seg.setPadding(dp(4), dp(4), dp(4), dp(4));
            seg.setBackground(soft(0x99000000, dp(20)));
            for (int i = 0; i < 2; i++) {
                int k = i;
                TextView t = Glass.text(a, names[i], 13, Glass.WHITE, false);
                t.setPadding(dp(14), dp(7), dp(14), dp(7));
                t.setOnClickListener(v -> { if (idx[0] != k) { idx[0] = k; paintSegs(segs, k); load.run(); } });
                segs[i] = t;
                seg.addView(t);
            }
            paintSegs(segs, idx[0]);
            top.addView(seg);
        }
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // свайп влево/вправо по картинке без увеличения — другой экран
        if (two) {
            android.view.GestureDetector fling = new android.view.GestureDetector(a, new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onFling(android.view.MotionEvent e1, android.view.MotionEvent e2, float vx, float vy) {
                    if (e1 == null || e1.getPointerCount() > 1 || Math.abs(vx) < Math.abs(vy) * 1.5f || Math.abs(vx) < dp(600)) return false;
                    int k = vx < 0 ? 1 : 0;
                    if (k == idx[0]) return false;
                    idx[0] = k; paintSegs(segs, k); load.run();
                    return true;
                }
            });
            img.setOnTouchListener((v, e) -> { fling.onTouchEvent(e); return false; });
        }

        LinearLayout bottom = new LinearLayout(a);
        bottom.setGravity(Gravity.CENTER);
        if (resSavedId == null) {
            LinearLayout add = Glass.orbPill(a, R.drawable.ic_download, L.t("Сохранить"), false, true);
            add.setOnClickListener(v -> { d.dismiss(); saveItem(false); });
            bottom.addView(add, new LinearLayout.LayoutParams(-2, -2));
        }
        LinearLayout apply = Glass.orbPill(a, R.drawable.ic_check, L.t("Поставить"), true, true);
        apply.setOnClickListener(v -> { d.dismiss(); saveItem(true); });
        LinearLayout.LayoutParams apl = new LinearLayout.LayoutParams(-2, -2);
        apl.leftMargin = dp(10);
        bottom.addView(apply, apl);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        int side = dp(16);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets i = ins.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.displayCutout());
            top.setPadding(side, i.top + dp(10), side, 0);
            bottom.setPadding(side, 0, side, i.bottom + dp(18));
            return ins;
        });
        d.setContentView(root);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0xFF000000));
            w.setLayout(-1, -1);
            w.getAttributes().windowAnimations = android.R.style.Animation_Dialog;
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            w.setDecorFitsSystemWindows(false);
        }
        d.show();
        load.run();
    }

    private void paintSegs(TextView[] segs, int on) {
        for (int i = 0; i < segs.length; i++) {
            if (segs[i] == null) continue;
            segs[i].setBackground(i == on ? Glass.chrome(a, dp(16), true) : null);
            segs[i].setTextColor(i == on ? Glass.WHITE : Glass.TEXT_2);
        }
    }

    // ================================================================ макеты экранов

    /** Макеты экранов одной высоты в правильных пропорциях; на обычном телефоне — один. */
    private View devices(File inner, File cover, boolean shimmer) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        int avail = Math.min(a.getResources().getDisplayMetrics().widthPixels, dp(560)) - dp(48);
        boolean two = pairCapable();
        float ac = Store.aspect(a, Store.COVER), ai = Store.aspect(a, Store.INNER);
        int gap = dp(12);
        int h = two ? Math.round((avail - gap) / (ac + ai)) : Math.round(avail * 0.62f / ac);
        h = Math.min(h, dp(two ? 330 : 420));
        if (two) {
            row.addView(device(Store.COVER, cover, Math.round(h * ac), h, shimmer, L.t("Внешний")));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2);
            l.leftMargin = gap;
            row.addView(device(Store.INNER, inner, Math.round(h * ai), h, shimmer, L.t("Внутренний")), l);
        } else {
            row.addView(device(Store.COVER, cover != null ? cover : inner, Math.round(h * ac), h, shimmer, null));
        }
        return row;
    }

    private View device(String screen, File img, int w, int h, boolean shimmer, String label) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout f = new FrameLayout(a);
        boolean cover = Store.COVER.equals(screen);
        int r = dp(cover ? 20 : 16);
        f.setBackground(Glass.chrome(a, r, false));
        int pad = dp(3);
        f.setPadding(pad, pad, pad, pad);
        if (shimmer) {
            View g = new GlowView(a);
            Glass.roundClip(g, r - pad);
            f.addView(g, new FrameLayout.LayoutParams(-1, -1));
        } else {
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackgroundColor(0xFF0A0A0C);
            Glass.roundClip(iv, r - pad);
            if (img != null) Thumbs.local(iv, "aires:" + screen + img.getPath(), () -> Thumbs.decodeFit(img, Math.max(w, h)));
            f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            PhoneUi ui = new PhoneUi(a);
            ui.setScreen(screen);
            ui.setHome(true);
            Glass.roundClip(ui, r - pad);
            f.addView(ui, new FrameLayout.LayoutParams(-1, -1));
            if (img != null) {
                f.setOnClickListener(v -> preview(cover ? 0 : 1));
                Glass.press(f);
            }
        }
        col.addView(f, new LinearLayout.LayoutParams(w, h));
        if (label != null) {
            TextView t = Glass.text(a, label, 11, Glass.TEXT_2, false);
            t.setPadding(0, dp(6), 0, 0);
            col.addView(t);
        }
        return col;
    }

    /** Мягкое переливающееся сияние на месте будущей картинки. */
    static final class GlowView extends View {
        private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        private float t;
        private static final int[] COLS = {0xFF2B3C8F, 0xFF6A3D9A, 0xFF9A3D78, 0xFF2F6E9A};

        GlowView(android.content.Context c) {
            super(c);
            anim.setDuration(6000);
            anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.setInterpolator(new android.view.animation.LinearInterpolator());
            anim.addUpdateListener(v -> { t = (float) v.getAnimatedValue(); invalidate(); });
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); anim.start(); }
        @Override protected void onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow(); }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0) return;
            c.drawColor(0xFF07080F);
            for (int i = 0; i < 4; i++) {
                double ph = (t + i * 0.25) * Math.PI * 2;
                float cx = w * (0.5f + 0.32f * (float) Math.cos(ph * (i % 2 == 0 ? 1 : -1)));
                float cy = h * (0.5f + 0.30f * (float) Math.sin(ph * 1.3 + i));
                float rad = Math.max(w, h) * 0.55f;
                pt.setShader(new RadialGradient(cx, cy, rad, (COLS[i] & 0x00FFFFFF) | 0xB0000000, 0x00000000, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, pt);
            }
            // блик, медленно проходящий по диагонали
            float x = (t * 2f % 1f) * (w + h) - h;
            pt.setShader(new android.graphics.LinearGradient(x, 0, x + h * 0.6f, h,
                    new int[]{0x00FFFFFF, 0x22FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, pt);
            pt.setShader(null);
        }
    }
}
