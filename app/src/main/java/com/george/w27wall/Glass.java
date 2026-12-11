package com.george.w27wall;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Дизайн-система «Chrome»: чёрный OLED-фон, хромированные кромки,
 * серебряные иконки и тёмная «сфера» с переливающимся кольцом у активных элементов.
 */
final class Glass {
    static final int WHITE = 0xF2FFFFFF;
    static final int TEXT_2 = 0xFF8E8E93;
    static final int TEXT_3 = 0xFF5C5C61;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static void edgeToEdge(Activity a) {
        Window w = a.getWindow();
        w.setDecorFitsSystemWindows(false);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.getDecorView().setBackgroundColor(Color.BLACK);
    }

    /** Чистый чёрный фон. */
    static FrameLayout backdrop(Context c) {
        FrameLayout root = new FrameLayout(c);
        root.setBackgroundColor(Color.BLACK);
        return root;
    }

    // ---------- поверхности ----------

    /** Хромированная кромка: светлая сверху, темнее снизу; внутри — почти чёрная заливка. */
    static Drawable chrome(Context c, int radius, boolean bright) {
        GradientDrawable rim = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, bright
                ? new int[]{0xFFF2F2F4, 0xFF8A8A8F, 0xFFD8D8DC}
                : new int[]{0xFF3A3A3E, 0xFF1C1C1F, 0xFF2C2C30});
        rim.setCornerRadius(radius);
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF141416, 0xFF0A0A0B});
        int w = dp(c, bright ? 1.4f : 1f);
        fill.setCornerRadius(Math.max(0, radius - w));
        LayerDrawable l = new LayerDrawable(new Drawable[]{rim, fill});
        l.setLayerInset(1, w, w, w, w);
        return l;
    }

    /** Совместимость со старым кодом: любой «surface» теперь хромированный. */
    static Drawable surface(Context c, int radius, int fill, int stroke) {
        return chrome(c, radius, (stroke >>> 24) >= 0x60);
    }

    static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(c, 18), dp(c, 16), dp(c, 18), dp(c, 16));
        l.setBackground(chrome(c, dp(c, 26), false));
        return l;
    }

    static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(0xFF1A1A1C);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1))));
        return v;
    }

    // ---------- кнопки ----------

    /** Обычная кнопка-капсула. primary — с яркой хромированной кромкой. */
    static TextView pill(Context c, String label, boolean primary) {
        TextView t = text(c, label, 15, WHITE, false);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(c, 20), dp(c, 10), dp(c, 20), dp(c, 10));
        t.setMinHeight(dp(c, 44));
        t.setBackground(chrome(c, dp(c, 22), primary));
        t.setClickable(true);
        press(t);
        return t;
    }

    /**
     * Главная кнопка как «Home» в референсе: слева тёмная сфера с иконкой и
     * переливающимся кольцом, справа подпись.
     */
    static LinearLayout orbPill(Context c, int icon, String label) { return orbPill(c, icon, label, true, false); }

    /**
     * Кнопка-капсула со сферой. primary — главное действие (яркий хром, живая сфера),
     * иначе — второстепенное в том же стиле, но спокойнее. compact — для узкого экрана.
     */
    static LinearLayout orbPill(Context c, int icon, String label, boolean primary, boolean compact) {
        LinearLayout p = new LinearLayout(c);
        p.setGravity(Gravity.CENTER_VERTICAL);
        int orbS = compact ? 40 : 48;
        p.setPadding(dp(c, 6), dp(c, 6), dp(c, compact ? 18 : 26), dp(c, 6));
        p.setBackground(chrome(c, dp(c, orbS / 2 + 6), primary));
        OrbView orb = new OrbView(c, icon, primary);
        p.addView(orb, new LinearLayout.LayoutParams(dp(c, orbS), dp(c, orbS)));
        TextView t = text(c, label, compact ? 15 : 17, primary ? WHITE : 0xFFD8D8DC, false);
        t.setSingleLine(true);
        t.setPadding(dp(c, compact ? 10 : 16), 0, 0, 0);
        p.addView(t, new LinearLayout.LayoutParams(-2, -2));
        p.setClickable(true);
        press(p);
        return p;
    }

    /** Круглая кнопка с хромированной кромкой и иконкой (как кнопка «↑» в референсе). */
    /**
     * Кнопка-значок в стиле галереи: серебряная иконка без кружка, нажатие — значок вдавливается
     * и вспыхивает. Размер нажимаемой зоны прежний (sizeDp), чтобы не промахиваться.
     */
    static FrameLayout circle(Context c, int icon, int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        f.setContentDescription(describe(c, icon));        // подпись для озвучки (TalkBack)
        ImageView i = new ImageView(c);
        i.setImageResource(icon);
        i.setAlpha(0.85f);
        int s = dp(c, Math.max(20f, Math.min(26f, sizeDp * 0.55f)));
        f.addView(i, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        f.setClickable(true);
        iconPress(f, i);
        return f;
    }

    /** То же, но поверх фотографии: под значком едва заметная мягкая тень, чтобы он читался на светлом. */
    static FrameLayout circleOnPhoto(Context c, int icon, int sizeDp) {
        FrameLayout f = circle(c, icon, sizeDp);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        g.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        g.setGradientRadius(dp(c, sizeDp * 0.5f));
        g.setColors(new int[]{0x66000000, 0x33000000, 0x00000000});
        f.setBackground(g);
        f.getChildAt(0).setAlpha(1f);
        return f;
    }

    /** Нажатие на значок: вдавливается, светлеет, лёгкий отклик; отпустили — пружинит обратно. */
    static void iconPress(View target, View icon) {
        target.setOnTouchListener((v, ev) -> {
            int am = ev.getActionMasked();
            if (am == MotionEvent.ACTION_DOWN) {
                icon.animate().cancel();
                icon.animate().scaleX(0.82f).scaleY(0.82f).alpha(1f).setDuration(100).start();
                if (v.isClickable()) v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            } else if (am == MotionEvent.ACTION_UP || am == MotionEvent.ACTION_CANCEL) {
                icon.animate().scaleX(1f).scaleY(1f).alpha(v.getBackground() != null ? 1f : 0.85f).setDuration(280)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(2.4f)).start();
            }
            return false;
        });
    }

    /** Что делает кнопка с этой иконкой — для чтения с экрана. */
    static String describe(Context c, int icon) {
        String n;
        try { n = c.getResources().getResourceEntryName(icon); } catch (Throwable e) { return null; }
        switch (n) {
            case "ic_back": return L.t("Назад");
            case "ic_close": return L.t("Закрыть");
            case "ic_plus": return L.t("Добавить");
            case "ic_search": return L.t("Поиск");
            case "ic_sliders": return L.t("Фильтры");
            case "ic_up": return L.t("Наверх");
            case "ic_trash": return L.t("Удалить");
            case "ic_share": return L.t("Поделиться");
            case "ic_edit": return L.t("Переименовать");
            case "ic_heart": case "ic_heart_on": return L.t("Избранное");
            case "ic_play": return L.t("Предпросмотр");
            case "ic_screens": return L.t("На макете");
            case "ic_swap": return L.t("Сменить");
            case "ic_download": return L.t("Скачать");
            case "ic_check": return L.t("Готово");
            default: return null;
        }
    }

    private static final java.util.WeakHashMap<View, ValueAnimator> EXPANDING = new java.util.WeakHashMap<>();

    /** Плавно раскрыть или свернуть блок по высоте (с прозрачностью). */
    static void expand(View v, boolean show, Runnable after) {
        v.animate().cancel();
        ValueAnimator old = EXPANDING.get(v);
        if (old != null) old.cancel();
        int from = v.getVisibility() == View.VISIBLE ? v.getHeight() : 0;
        int w = v.getParent() instanceof View ? ((View) v.getParent()).getWidth() : 0;
        v.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1, w), w > 0 ? View.MeasureSpec.EXACTLY : View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int to = show ? v.getMeasuredHeight() : 0;
        v.setVisibility(View.VISIBLE);
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(260);
        a.setInterpolator(new android.view.animation.PathInterpolator(0.3f, 0f, 0.1f, 1f));
        a.addUpdateListener(x -> { lp.height = (int) x.getAnimatedValue(); v.setLayoutParams(lp); });
        a.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator x) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator x) {
                if (cancelled) return;
                lp.height = show ? ViewGroup.LayoutParams.WRAP_CONTENT : 0;
                v.setLayoutParams(lp);
                if (!show) v.setVisibility(View.GONE);
                if (after != null) after.run();
            }
        });
        EXPANDING.put(v, a);
        v.setAlpha(show ? Math.min(v.getAlpha(), from == 0 ? 0f : 1f) : v.getAlpha());
        v.animate().alpha(show ? 1f : 0f).setDuration(show ? 260 : 160).start();
        a.start();
    }

    static Drawable chromeCircle(Context c) {
        GradientDrawable rim = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFFFFFF, 0xFF6E6E73, 0xFFBFBFC4});
        rim.setShape(GradientDrawable.OVAL);
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(GradientDrawable.OVAL);
        fill.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        fill.setGradientRadius(dp(c, 40));
        fill.setGradientCenter(0.4f, 0.3f);
        fill.setColors(new int[]{0xFF1E1E21, 0xFF050506});
        LayerDrawable l = new LayerDrawable(new Drawable[]{rim, fill});
        int w = dp(c, 1.4f);
        l.setLayerInset(1, w, w, w, w);
        return l;
    }

    /** Включённая круглая кнопка: залитый серебром диск — сразу видно, что она нажата. */
    static Drawable chromeCircleOn(Context c) {
        GradientDrawable rim = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFFFFFFF, 0xFF8E8E93, 0xFFE5E5EA});
        rim.setShape(GradientDrawable.OVAL);
        GradientDrawable fill = new GradientDrawable();
        fill.setShape(GradientDrawable.OVAL);
        fill.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        fill.setGradientRadius(dp(c, 44));
        fill.setGradientCenter(0.38f, 0.28f);
        fill.setColors(new int[]{0xFFFAFAFC, 0xFFB4B4BA});
        LayerDrawable l = new LayerDrawable(new Drawable[]{rim, fill});
        int w = dp(c, 1.4f);
        l.setLayerInset(1, w, w, w, w);
        return l;
    }

    static ImageView icon(Context c, int res, int sizeDp) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return i;
    }

    /** Мягкое нажатие: лёгкое сжатие. */
    static void press(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                    break;
            }
            return false;
        });
    }

    // ---------- текст и мелочи ----------

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        // Крупный шрифт системы уважаем, но не больше чем в 1,3 раза — иначе вёрстка кнопок и карточек ломается
        float scale = Math.min(1.3f, c.getResources().getConfiguration().fontScale);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, sp * scale);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    static TextView title(Context c, String s, float sp) {
        TextView t = text(c, s, sp, WHITE, false);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setLetterSpacing(-0.01f);
        return t;
    }

    static View spacer(Context c, int h) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, h)));
        return v;
    }

    static void roundClip(View v, int r) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline o) {
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        v.setClipToOutline(true);
    }

    // ---------- окна ----------

    static Dialog sheet(Activity a, String title, String message, String[] options,
                        java.util.function.IntConsumer onPick) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = sheetBox(a);
        // Единый вид всех меню: заголовок с крестиком, основное действие — яркое,
        // остальные — спокойные, «Отмена/Закрыть» — тихой текстовой кнопкой внизу.
        boolean hasCancel = false;
        for (String o : options) if (isCancel(o)) hasCancel = true;
        if (title != null) {
            LinearLayout head = new LinearLayout(a);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = title(a, title, 20);
            head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            if (options.length > 0) {
                FrameLayout x = circle(a, R.drawable.ic_close, 34);
                ((LinearLayout.LayoutParams) x.getLayoutParams()).leftMargin = dp(a, 10);
                x.setOnClickListener(v -> d.dismiss());
                head.addView(x);
            }
            box.addView(head);
        }
        if (message != null) {
            TextView m = text(a, message, 14, TEXT_2, false);
            m.setLineSpacing(0, 1.2f);
            m.setPadding(0, dp(a, 8), 0, 0);
            box.addView(m);
        }
        int shown = 0;
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            boolean cancel = isCancel(options[i]);
            if (cancel && title != null) continue;        // крестик в заголовке уже закрывает — «Отмена» не дублируем
            TextView o;
            if (cancel) {
                o = text(a, options[i], 15, TEXT_2, false);
                o.setGravity(Gravity.CENTER);
                o.setPadding(0, dp(a, 12), 0, dp(a, 4));
                press(o);
            } else {
                o = pill(a, options[i], shown == 0);
                shown++;
            }
            o.setOnClickListener(v -> { d.dismiss(); if (onPick != null) onPick.accept(idx); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(a, idx == 0 ? 20 : cancel ? 6 : 10);
            box.addView(o, lp);
        }
        showSheet(a, d, box);
        return d;
    }

    private static boolean isCancel(String s) {
        return L.t("Отмена").equals(s) || L.t("Закрыть").equals(s);
    }

    static LinearLayout sheetBox(Activity a) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(a, 22), dp(a, 22), dp(a, 22), dp(a, 20));
        box.setBackground(chrome(a, dp(a, 30), false));
        return box;
    }

    static void showSheet(Activity a, Dialog d, View box) {
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels - dp(a, 32), dp(a, 460)),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setDimAmount(0.7f);
            // все окна выезжают снизу, ближе к пальцу
            w.setGravity(Gravity.BOTTOM);
            w.getAttributes().y = dp(a, 24);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
            if (Build.VERSION.SDK_INT >= 31) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                w.getAttributes().setBlurBehindRadius(dp(a, 20));
            }
            // Сложили или разложили телефон, а окно открыто — подогнать его ширину под новый экран
            View host = a.getWindow().getDecorView();
            View.OnLayoutChangeListener fit = (v, l, t, r, b, ol, ot, or, ob) -> {
                if (r - l == or - ol || !d.isShowing()) return;
                v.post(() -> {
                    if (!d.isShowing()) return;
                    w.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels - dp(a, 32), dp(a, 460)),
                            ViewGroup.LayoutParams.WRAP_CONTENT);
                });
            };
            host.addOnLayoutChangeListener(fit);
            d.setOnDismissListener(x -> host.removeOnLayoutChangeListener(fit));
        }
        d.show();
    }

    // ---------- переключатель и ползунок ----------

    /** Хромированный переключатель: капсула-дорожка и сфера-ручка; включён — кольцо переливается. */
    static final class Toggle extends FrameLayout {
        interface Listener { void onChange(boolean on); }
        private boolean on;
        private final OrbView knobOn, knobOff;
        private Listener listener;

        Toggle(Context c, boolean initial) {
            super(c);
            on = initial;
            setBackground(chrome(c, dp(c, 18), false));
            setLayoutParams(new LinearLayout.LayoutParams(dp(c, 60), dp(c, 36)));
            knobOff = new OrbView(c, 0, false);
            knobOn = new OrbView(c, 0, true);
            addView(knobOff, new LayoutParams(dp(c, 30), dp(c, 30), Gravity.CENTER_VERTICAL));
            addView(knobOn, new LayoutParams(dp(c, 30), dp(c, 30), Gravity.CENTER_VERTICAL));
            apply(false);
            setClickable(true);
            setOnClickListener(v -> {
                on = !on;
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                apply(true);
                if (listener != null) listener.onChange(on);
            });
        }

        void setListener(Listener l) { listener = l; }

        private void apply(boolean animate) {
            float x = on ? dp(getContext(), 27) : dp(getContext(), 3);
            for (View k : new View[]{knobOn, knobOff}) {
                if (animate) k.animate().translationX(x).setDuration(220)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(1.2f)).start();
                else k.setTranslationX(x);
            }
            knobOn.animate().alpha(on ? 1f : 0f).setDuration(animate ? 220 : 0).start();
            knobOff.animate().alpha(on ? 0f : 1f).setDuration(animate ? 220 : 0).start();
            setBackground(chrome(getContext(), dp(getContext(), 18), on));
        }
    }

    /** Хромированный ползунок 0..100. */
    static final class Slider extends View {
        interface Listener { void onChange(int value, boolean done); }
        private int value;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable knob;
        private Listener listener;

        Slider(Context c, int initial) {
            super(c);
            value = initial;
            track.setColor(0xFF2A2A2E);
            track.setStrokeCap(Paint.Cap.ROUND);
            track.setStrokeWidth(dp(c, 4));
            fill.setStrokeCap(Paint.Cap.ROUND);
            fill.setStrokeWidth(dp(c, 4));
            knob = chromeCircle(c);
            setLayoutParams(new LinearLayout.LayoutParams(-1, dp(c, 40)));
        }

        void setListener(Listener l) { listener = l; }

        /** Режим «от центра», как в фоторедакторах: 50 — без изменений, заливка идёт от середины. */
        boolean centered;

        /** Плавно переставить ползунок (без вызова слушателя). */
        void setValue(int v) {
            ValueAnimator a = ValueAnimator.ofInt(value, v);
            a.setDuration(220);
            a.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
            a.addUpdateListener(x -> { value = (int) x.getAnimatedValue(); invalidate(); });
            a.start();
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            fill.setShader(new LinearGradient(0, 0, w, 0, 0xFF8E8E93, 0xFFF2F2F4, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas c) {
            float r = dp(getContext(), 13), cy = getHeight() / 2f, l = r, rr = getWidth() - r;
            float x = l + (rr - l) * value / 100f;
            c.drawLine(l, cy, rr, cy, track);
            if (centered) {
                float mid = (l + rr) / 2f;
                c.drawLine(mid, cy, x, cy, fill);
                track.setStrokeWidth(dp(getContext(), 2));
                c.drawLine(mid, cy - dp(getContext(), 7), mid, cy + dp(getContext(), 7), track);   // отметка «0»
                track.setStrokeWidth(dp(getContext(), 4));
            } else c.drawLine(l, cy, x, cy, fill);
            knob.setBounds(Math.round(x - r), Math.round(cy - r), Math.round(x + r), Math.round(cy + r));
            knob.draw(c);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float r = dp(getContext(), 13);
            int v = Math.round(Math.max(0, Math.min(1, (e.getX() - r) / (getWidth() - 2 * r))) * 100);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                case MotionEvent.ACTION_MOVE:
                    if (centered && Math.abs(v - 50) <= 2) v = 50;                  // «прилипает» к нулю
                    if (centered && v == 50 && value != 50) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    if (v != value) { value = v; invalidate(); if (listener != null) listener.onChange(v, false); }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (listener != null) listener.onChange(value, true);
                    return true;
            }
            return true;
        }
    }

    // ---------- сфера с переливающимся кольцом ----------

    /** Тёмная сфера с серебряной иконкой; если animated — по краю бежит радужное кольцо. */
    static final class OrbView extends View {
        private Drawable icon;
        private final boolean animated;
        private final Paint orb = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring2 = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix m = new Matrix();
        private SweepGradient sweep, sweep2;
        private long timeMs;
        private final long timeOffset = (long) (Math.random() * 10000);   // кольца у разных сфер не синхронны
        private android.animation.Animator anim;

        OrbView(Context c, int iconRes, boolean animated) {
            super(c);
            this.icon = iconRes != 0 ? c.getDrawable(iconRes) : null;
            this.animated = animated;
            // Без программного слоя и размытия: свечение рисуется мягкими штрихами прямо на видеокарте.
            // Программный слой с BlurMaskFilter перерисовывался процессором 60 раз в секунду для каждой сферы.
            ring.setStyle(Paint.Style.STROKE);
            ring2.setStyle(Paint.Style.STROKE);
            glow.setStyle(Paint.Style.STROKE);
            shine.setStyle(Paint.Style.STROKE);
        }

        void setIcon(int res) {
            icon = res != 0 ? getContext().getDrawable(res) : null;
            // мягкая смена иконки
            setScaleX(0.85f); setScaleY(0.85f);
            animate().scaleX(1f).scaleY(1f).setDuration(260)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            float r = Math.min(w, h) / 2f;
            orb.setShader(new RadialGradient(w * 0.42f, h * 0.34f, r * 1.1f,
                    new int[]{0xFF2A2A2E, 0xFF111113, 0xFF000000}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            int[] cols = {0x00000000, 0xFF3D52FF, 0xFF8A5CFF, 0x00000000, 0x00000000,
                    0xFFFFB46B, 0xFFFFF1D6, 0xFF5EE3FF, 0x00000000, 0x00000000};
            sweep = new SweepGradient(w / 2f, h / 2f, cols, null);
            int[] cols2 = {0x00000000, 0x00000000, 0xFFFFFFFF, 0x00000000, 0xFF3D52FF, 0x00000000, 0x00000000};
            sweep2 = new SweepGradient(w / 2f, h / 2f, cols2, null);
            float sw = r * 0.085f;
            ring.setStrokeWidth(sw);
            ring2.setStrokeWidth(sw * 0.7f);
            glow.setStrokeWidth(sw * 2.6f);
            glowW = sw;
            shine.setStrokeWidth(r * 0.05f);
            shine.setShader(new LinearGradient(0, 0, 0, h, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        private float glowW;

        /** Кольцо крутится только пока сфера реально видна: скрытые, на остановленном экране — не тратят кадры. */
        @Override
        public void onVisibilityAggregated(boolean isVisible) {
            super.onVisibilityAggregated(isVisible);
            if (animated && isVisible && isAttachedToWindow()) startRing();   // показали — точно крутим
        }

        private void stopRing() {
            if (anim != null) { anim.cancel(); anim = null; }
        }

        private void startRing() {
            if (anim != null) return;
            android.animation.TimeAnimator t = new android.animation.TimeAnimator();
            long base = timeMs == 0 ? timeOffset : timeMs;    // продолжаем с того же места, без рывка
            t.setTimeListener((ta, total, delta) -> {
                timeMs = base + total;
                // перерисовываем, только когда сферу реально видно (скрытые и на свёрнутом экране — бесплатно)
                if (getAlpha() > 0f && getWindowVisibility() == VISIBLE && isShown()) invalidate();
            });
            t.start();
            anim = t;
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (animated) startRing();                  // кольцо запускается всегда; лишняя перерисовка отсекается выше
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            stopRing();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) / 2f;
            float ringR = r - ring.getStrokeWidth() * 1.2f;
            c.drawCircle(cx, cy, ringR, orb);
            RectF oval = new RectF(cx - ringR, cy - ringR, cx + ringR, cy + ringR);
            c.drawArc(oval, 200, 120, false, shine);              // блик сверху слева
            if (animated && sweep != null) {
                float a1 = (timeMs % 4200L) * 360f / 4200f;
                float a2 = 360f - (timeMs % 7000L) * 360f / 7000f;
                m.setRotate(a1, cx, cy);
                sweep.setLocalMatrix(m);
                glow.setShader(sweep);
                // мягкое свечение штрихами; ширина не больше запаса до края — иначе свечение обрезалось краем кнопки
                glow.setStrokeWidth(glowW * 2.3f);
                glow.setAlpha(42);
                c.drawCircle(cx, cy, ringR, glow);
                glow.setStrokeWidth(glowW * 1.7f);
                glow.setAlpha(70);
                c.drawCircle(cx, cy, ringR, glow);
                ring.setShader(sweep);
                c.drawCircle(cx, cy, ringR, ring);
                m.setRotate(a2, cx, cy);
                sweep2.setLocalMatrix(m);
                ring2.setShader(sweep2);
                ring2.setAlpha(150);
                c.drawCircle(cx, cy, ringR, ring2);
            }
            if (icon != null) {
                int s = Math.round(r * 0.9f);
                icon.setBounds(Math.round(cx - s / 2f), Math.round(cy - s / 2f), Math.round(cx + s / 2f), Math.round(cy + s / 2f));
                icon.draw(c);
            }
        }
    }

    /**
     * Капсула со значками в стиле панели вкладок: значки без подписей, включённый — хромированная сфера.
     * Нажатие: сфера мягко проявляется, пружинит; подпись показывается через tip (всплывающая надпись).
     */
    static final class IconBar extends LinearLayout {
        private final java.util.List<FrameLayout> slots = new java.util.ArrayList<>();
        private final java.util.List<Boolean> lit = new java.util.ArrayList<>();
        private final int slotW;
        java.util.function.Consumer<String> tip;

        IconBar(Context c, int slotDp) {
            super(c);
            slotW = dp(c, slotDp);
            setGravity(Gravity.CENTER_VERTICAL);
            int p = dp(c, 5);
            setPadding(p, p, p, p);
            setBackground(chrome(c, dp(c, slotDp / 2 + 6), false));
        }

        int add(int icon, String label, Runnable click) {
            Context c = getContext();
            FrameLayout b = new FrameLayout(c);
            ImageView iv = new ImageView(c);
            iv.setImageResource(icon);
            iv.setAlpha(0.8f);
            int is = Math.round(slotW * 0.46f);
            b.addView(iv, new FrameLayout.LayoutParams(is, is, Gravity.CENTER));
            OrbView orb = new OrbView(c, icon, true);
            orb.setVisibility(INVISIBLE);
            orb.setAlpha(0f);
            orb.setScaleX(0.6f);
            orb.setScaleY(0.6f);
            int os = slotW - dp(c, 6);
            b.addView(orb, new FrameLayout.LayoutParams(os, os, Gravity.CENTER));
            b.setContentDescription(label);
            b.setClickable(true);
            int idx = slots.size();
            b.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        show(idx, true, 0.86f, 140);
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                        break;
                    case MotionEvent.ACTION_UP:
                        if (tip != null) tip.accept(label);
                        // fallthrough
                    case MotionEvent.ACTION_CANCEL:
                        orb.animate().cancel();
                        orb.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(300)
                                .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
                        v.postDelayed(() -> { if (!lit.get(idx)) show(idx, false, 0.6f, 260); }, 380);
                        break;
                }
                return false;
            });
            b.setOnClickListener(v -> { if (click != null) click.run(); });
            slots.add(b);
            lit.add(false);
            addView(b, new LinearLayout.LayoutParams(slotW, slotW));
            return idx;
        }

        void setOn(int i, boolean on) {
            if (i < 0 || i >= slots.size() || lit.get(i) == on) { if (i >= 0 && i < slots.size() && on) show(i, true, 1f, 1); return; }
            lit.set(i, on);
            show(i, on, on ? 1f : 0.6f, on ? 320 : 260);
        }

        void setIcon(int i, int res) {
            FrameLayout b = slots.get(i);
            ((ImageView) b.getChildAt(0)).setImageResource(res);
            ((OrbView) b.getChildAt(1)).setIcon(res);
        }

        void setVisible(int i, boolean v) { slots.get(i).setVisibility(v ? VISIBLE : GONE); }

        private void show(int i, boolean on, float scale, long dur) {
            FrameLayout b = slots.get(i);
            View iv = b.getChildAt(0), orb = b.getChildAt(1);
            orb.animate().cancel();
            iv.animate().cancel();
            if (on) {
                orb.setVisibility(VISIBLE);
                orb.animate().alpha(1f).scaleX(scale).scaleY(scale).setDuration(dur)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f)).start();
                iv.animate().alpha(0f).setDuration(Math.min(dur, 120)).start();
            } else {
                orb.animate().alpha(0f).scaleX(scale).scaleY(scale).setDuration(dur)
                        .setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f))
                        .withEndAction(() -> { if (orb.getAlpha() == 0f) orb.setVisibility(INVISIBLE); }).start();
                iv.animate().alpha(0.8f).setDuration(220).start();
            }
        }
    }

    /**
     * Тонкая переливающаяся обводка (как кольцо у активной вкладки, только спокойнее) — показывает, что элемент включён.
     * Рисуется видеокартой, крутится только пока видна; плавно появляется и гаснет.
     */
    static final class RingBorder extends View {
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix m = new Matrix();
        private final float radius;
        private SweepGradient sweep;
        private android.animation.TimeAnimator anim;
        private final RectF box = new RectF();

        RingBorder(Context c, float radiusPx) {
            super(c);
            radius = radiusPx;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(dp(c, 1.4f));
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(dp(c, 3.2f));
            glow.setAlpha(60);
            setAlpha(0f);
        }

        /** Вид, под размер которого кромка подстраивается (соседний в том же FrameLayout, добавлен раньше). */
        View follow;

        @Override protected void onMeasure(int ws, int hs) {
            if (follow != null) setMeasuredDimension(follow.getMeasuredWidth(), follow.getMeasuredHeight());
            else super.onMeasure(ws, hs);
        }

        void setActive(boolean on) {
            animate().cancel();
            animate().alpha(on ? 1f : 0f).setDuration(on ? 320 : 220).start();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            int[] cols = {0x00000000, 0xFF3D52FF, 0xFF8A5CFF, 0x00000000, 0x00000000,
                    0xFFFFB46B, 0xFFFFF1D6, 0xFF5EE3FF, 0x00000000, 0x00000000};
            sweep = new SweepGradient(w / 2f, h / 2f, cols, null);
            stroke.setShader(sweep);
            glow.setShader(sweep);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            anim = new android.animation.TimeAnimator();
            anim.setTimeListener((a, total, d) -> {
                if (getAlpha() > 0f && getWindowVisibility() == VISIBLE && isShown()) {
                    m.setRotate((total % 6000) / 6000f * 360f, getWidth() / 2f, getHeight() / 2f);   // медленнее, чем у вкладки
                    if (sweep != null) sweep.setLocalMatrix(m);
                    invalidate();
                }
            });
            anim.start();
        }

        @Override protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (anim != null) anim.cancel();
            anim = null;
        }

        @Override protected void onDraw(Canvas c) {
            if (sweep == null || getAlpha() == 0f) return;
            float in = dp(getContext(), 1.6f);
            box.set(in, in, getWidth() - in, getHeight() - in);
            c.drawRoundRect(box, radius, radius, glow);
            c.drawRoundRect(box, radius, radius, stroke);
        }
    }

    /** Всплывающая подпись над панелью: показать текст на секунду. */
    static java.util.function.Consumer<String> tipper(TextView tip) {
        Runnable hide = () -> tip.animate().alpha(0f).translationY(dp(tip.getContext(), 6)).setDuration(200).start();
        return text -> {
            tip.setText(text);
            tip.animate().cancel();
            if (tip.getAlpha() == 0f) tip.setTranslationY(dp(tip.getContext(), 6));
            tip.animate().alpha(1f).translationY(0).setDuration(200)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
            tip.removeCallbacks(hide);
            tip.postDelayed(hide, 1300);
        };
    }

    static TextView tipView(Context c) {
        TextView tip = text(c, "", 13, WHITE, false);
        tip.setPadding(dp(c, 14), dp(c, 7), dp(c, 14), dp(c, 7));
        tip.setBackground(chrome(c, dp(c, 16), false));
        tip.setElevation(dp(c, 16));
        tip.setAlpha(0f);
        return tip;
    }

    private Glass() { }
}
