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

/** Вкладка «Экраны»: состояние, живой макет Fold, быстрые эффекты, режим анимации. */
abstract class ScreensPart extends HostBase {

    int mockBoxW, mockBoxH, libGridW;

    /** Широкий экран (раскрытый Fold, планшет, альбомная ориентация) — страницы в две колонки. */
    boolean wideLayout() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        return m.widthPixels >= dp(600) && m.widthPixels > m.heightPixels * 0.75f;
    }

    int mockFitH, lastMockH;
    boolean libFill;

    /**
     * Подогнать «Экраны» под высоту окна: перед первым кадром меряем, сколько не влезает (или сколько
     * остаётся пустого места), и меняем только высоту макета. Порядок блоков не меняется.
     */
    void fitScreens(ScrollView scroll, LinearLayout col) {
        scroll.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            int tries;
            @Override public boolean onPreDraw() {
                int view = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
                if (view <= 0 || col.getHeight() <= 0 || lastMockH <= 0) return true;
                int diff = col.getHeight() - view;           // > 0 — не влезает, < 0 — есть свободное место
                if (Math.abs(diff) <= dp(4) || ++tries > 2) {
                    scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                    return true;
                }
                int want = Math.max(dp(150), Math.min(dp(560), lastMockH - diff));
                if (want == lastMockH) { scroll.getViewTreeObserver().removeOnPreDrawListener(this); return true; }
                mockFitH = want;
                refreshMock();
                return false;                                 // этот кадр пропускаем — покажем уже подогнанный
            }
        });
    }

    void buildScreens(LinearLayout col) {
        boolean single = !Store.foldable(this);
        boolean hereOk = installed(here), otherOk = single || installed(Store.other(here));
        if (prefs.getString(Store.activeKey(here),null)==null) {
            TextView get=Glass.pill(this,L.t("Выбрать из Fold Flow"),true);
            get.setOnClickListener(v->{switchTab("catalog"); if(catalogPane!=null)catalogPane.selectTab(8);});
            col.addView(get,lp(14));
        }
        String pause=Store.savingReason(this,prefs);
        if(pause!=null)col.addView(Glass.text(this,L.t("Анимация на паузе · ")+pause,13,Glass.TEXT_2,false),lp(10));
        if (!hereOk || !otherOk) {
            LinearLayout inst = Glass.card(this);
            inst.addView(caps(L.t("УСТАНОВКА")));
            inst.addView(Glass.spacer(this, 6));
            inst.addView(Glass.title(this, L.t("Живые обои"), 20));
            String msg;
            if (single) {
                msg = L.t("Поставьте живые обои один раз — дальше приложение само меняет их и эффекты.");
            } else if (!hereOk) {
                msg = otherOk?L.t("Осталось настроить этот экран."):L.t("Один раз для каждого экрана. Сначала этот, затем — когда вы ")
                        + (Store.INNER.equals(here) ? L.t("закроете") : L.t("раскроете")) + L.t(" телефон — второй откроется сам.");
            } else {
                msg = L.t("Этот экран готов. ") + (Store.INNER.equals(here) ? L.t("Закройте") : L.t("Раскройте"))
                        + L.t(" телефон и откройте Fold Flow 2 — установка продолжится сама.");
            }
            TextView m = Glass.text(this, msg, 14, Glass.TEXT_2, false);
            m.setLineSpacing(0, 1.2f);
            m.setPadding(0, dp(6), 0, 0);
            inst.addView(m);
            if (!hereOk) {
                LinearLayout go = Glass.orbPill(this, R.drawable.ic_download, L.t("Установить на этот экран"));
                go.setOnClickListener(v -> launchPicker());
                inst.addView(go, lp(16));
            } else if (!single) {
                prefs.edit().putString(Store.KEY_PENDING_APPLY, Store.other(here)).apply();
            }
            col.addView(inst, lp(20));
        }

        if (hereOk && otherOk && !Store.lockIsOurs(this)) {
            LinearLayout lk = Glass.card(this);
            lk.addView(caps(L.t("ЭКРАН БЛОКИРОВКИ")));
            TextView m = Glass.text(this, L.t("Рабочий стол · Fold Flow. На блокировке другие обои."), 14, Glass.TEXT_2, false);
            m.setLineSpacing(0, 1.2f);
            m.setPadding(0, dp(6), 0, 0);
            lk.addView(m);
            LinearLayout go = Glass.orbPill(this, R.drawable.ic_lock, L.t("Поставить на блокировку"));
            go.setOnClickListener(v -> launchPicker());
            lk.addView(go, lp(14));
            col.addView(lk, lp(20));
        }

        boolean tight = wideLayout();                      // раскрытый телефон — плотнее, чтобы всё влезло
        mockHolder = new FrameLayout(this);
        mockHolder.addView(foldMock());
        col.addView(mockHolder, lp(tight ? 12 : 16));
        col.addView(quickFx(), lp(tight ? 10 : 16));
        col.addView(presetsCard(), lp(tight ? 10 : 16));
    }

    // ---------- «Экраны»: состояние ----------

    /** Компактное состояние в правом верхнем углу; подробности — по нажатию. */
    View statusChip() {
        boolean lockOk = Store.lockIsOurs(this);
        boolean ok = installed(here)&&(!Store.foldable(this)||installed(Store.other(here)));
        String state=ok?(lockOk?L.t("Работают"):L.t("Рабочий стол")):
            Store.foldable(this)&&(installed(Store.COVER)||installed(Store.INNER))?"1 / 2":L.t("Не установлены");
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(12), dp(7), dp(14), dp(7));
        c.setBackground(Glass.chrome(this, dp(18), false));
        View dot = new View(this);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        if (ok) g.setColor(0xFFFFFFFF); else { g.setColor(0x00000000); g.setStroke(dp(1.5f), 0xFFFFFFFF); }
        dot.setBackground(g);
        c.addView(dot, new LinearLayout.LayoutParams(dp(7), dp(7)));
        TextView t = Glass.text(this, state, 12, Glass.WHITE, false);
        t.setPadding(dp(7), 0, 0, 0);
        c.addView(t);
        c.setClickable(true);
        Glass.press(c);
        c.setOnClickListener(v -> {
            String inst = !Store.foldable(this)
                    ? (ok ? L.t("Живые обои работают.") : L.t("Живые обои не установлены."))
                    + (lockOk ? "" : L.t("\nЭкран блокировки: стоят другие обои"))
                    : ok ? L.t("Живые обои работают на обоих экранах.")
                    : L.t("Внешний: ") + (installed(Store.COVER) ? L.t("работают") : L.t("не установлены"))
                    + L.t("\nВнутренний: ") + (installed(Store.INNER) ? L.t("работают") : L.t("не установлены"))
                    + (lockOk ? "" : L.t("\nЭкран блокировки: стоят другие обои"));
            if(ok&&Store.foldable(this)&&!lockOk)inst+=L.t("\nЭкран блокировки: стоят другие обои");
            Glass.sheet(this, L.t("Состояние"), inst + L.t("\n\nАнимация: ") + animationSummary().toLowerCase()
                            + L.t("\nЭффекты: ") + effectsSummary().toLowerCase(),
                    new String[]{L.t("Анимация"), L.t("Эффекты"), L.t("Закрыть")}, i -> {
                        if (i == 0) switchTabTo("settings", "animation");
                        else if (i == 1) switchTabTo("settings", "effects");
                    });
        });
        c.setLayoutParams(new LinearLayout.LayoutParams(-2, -2));
        return c;
    }

    void updateFxLine() { }

    void switchTabTo(String t, String subPage) {
        switchTab(t);
        if (subPage != null) openSub(subPage);
    }

    // ---------- «Экраны»: макет Fold ----------

    final LiveShot[] mockShots = new LiveShot[2];

    View foldMock() {
        LinearLayout c = Glass.card(this);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        boolean innerHere = Store.INNER.equals(here);
        int side = dp(innerHere ? 48 : 20);
        int W = mockBoxW > 0 ? mockBoxW : getResources().getDisplayMetrics().widthPixels - 2 * side - dp(32);
        int gap = dp(14);
        float ac = Store.aspect(this, Store.COVER), ai = Store.aspect(this, Store.INNER);
        boolean single = !Store.foldable(this);
        float ah = Store.INNER.equals(here) ? ai : ac;
        int H = single ? Math.round(W / ah) : Math.round((W - gap) / (ac + ai));
        // На большом внутреннем экране макет не должен занимать всю страницу
        H = Math.min(H, Math.round(getResources().getDisplayMetrics().heightPixels * (innerHere ? 0.34f : 0.42f)));
        H = Math.min(H, dp(innerHere ? 330 : 420));
        if (mockFitH > 0) {                                   // подогнано под высоту окна
            H = single ? Math.round(W / ah) : Math.round((W - gap) / (ac + ai));
            H = Math.min(H, mockFitH);
        }
        lastMockH = H;
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        String[] sc = {Store.COVER, Store.INNER};
        for (int i = 0; i < 2; i++) {
            String screen = sc[i];
            if (single && !screen.equals(here)) continue;        // обычный телефон — один экран
            String lockId = prefs.getString(Store.lockKey(screen), null);
            Lib.Item it = Lib.get(this, mockLock && lockId != null ? lockId : prefs.getString(Store.activeKey(screen), null));
            Lib.Slot s = it == null ? null : it.slot(screen);
            int w = Math.round(H * (i == 0 ? ac : ai));
            LinearLayout part = new LinearLayout(this);
            part.setOrientation(LinearLayout.VERTICAL);
            part.setGravity(Gravity.CENTER_HORIZONTAL);

            FrameLayout f = new FrameLayout(this);
            f.setBackground(Glass.chrome(this, dp(i == 0 ? 20 : 16), screen.equals(here)));
            int pad = dp(3);
            f.setPadding(pad, pad, pad, pad);
            LiveShot shot = new LiveShot(this);
            shot.setBackgroundColor(0xFF0A0A0C);
            Glass.roundClip(shot, dp(i == 0 ? 17 : 13));
            f.addView(shot, new FrameLayout.LayoutParams(-1, -1));
            shot.bind(it, s, screen);
            mockShots[i] = shot;
            if (s == null) {
                TextView e = Glass.text(this, L.t("Не выбраны"), 12, Glass.TEXT_2, false);
                f.addView(e, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            }
            shot.setGestures(new LiveShot.Gestures() {
                @Override public void tap() { if (s == null) chooseFor(screen); else openScreenPreview(screen); }
                @Override public void longPress() { if (s == null) chooseFor(screen); else screenMenu(screen, it, s); }
            });
            shot.applyFx(prefs, prefs.getBoolean("mock_icons", false) && !mockLock);
            mockFrames[i] = f;
            part.addView(f, new LinearLayout.LayoutParams(w, H));

            TextView lbl = Glass.text(this, i == 0 ? L.t("Внешний") : L.t("Внутренний"), 13, Glass.WHITE, false);
            lbl.setPadding(0, dp(8), 0, 0);
            if (single) lbl.setVisibility(View.GONE);       // обычный телефон — один экран, без «внешний»
            lbl.setGravity(Gravity.CENTER);
            part.addView(lbl, new LinearLayout.LayoutParams(w, -2));
            Lib.Item lockIt = Lib.get(this, prefs.getString(Store.lockKey(screen), null));
            TextView nm = Glass.text(this, (s == null ? "—" : it.shown(this)) + (lockIt != null ? L.t("\nБлокировка: ") + lockIt.shown(this) : ""), 11, Glass.TEXT_2, false);
            nm.setMaxLines(2);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.setGravity(Gravity.CENTER);
            part.addView(nm, new LinearLayout.LayoutParams(w, -2));
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(w, -2);
            if (i == 1) pl.leftMargin = gap;
            row.addView(part, pl);
        }
        c.addView(row);

        TextView hint = Glass.text(this, L.t("Нажмите на экран — предпросмотр и настройки"), 11, Glass.TEXT_3, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(12), 0, 0);
        c.addView(hint);
        return c;
    }

    boolean mockLock, tintOpen;
    final java.util.WeakHashMap<View, Boolean> toolLit = new java.util.WeakHashMap<>();
    boolean unfolding;

    /** Вид инструмента как у вкладок: включён — хромированная сфера с кольцом, выключен — просто значок. */
    void paintTool(View v, boolean on) {
        FrameLayout b = (FrameLayout) v;
        View iv = b.getChildAt(0), orb = b.getChildAt(1);
        android.view.animation.PathInterpolator ease = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
        orb.animate().cancel();
        iv.animate().cancel();
        if (on) {
            orb.setVisibility(View.VISIBLE);
            orb.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(320)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.4f)).start();
            iv.animate().alpha(0f).setDuration(140).start();
        } else {
            orb.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(260).setInterpolator(ease)
                    .withEndAction(() -> { if (orb.getAlpha() == 0f) orb.setVisibility(View.INVISIBLE); }).start();
            iv.animate().alpha(0.75f).setDuration(220).setStartDelay(60).start();
        }
    }

    /** Нажатие: сфера мягко проявляется и чуть вдавлена; отпустили — пружинит и, если инструмент не включён, гаснет. */
    void toolPress(View v, boolean down) {
        FrameLayout b = (FrameLayout) v;
        View iv = b.getChildAt(0), orb = b.getChildAt(1);
        Boolean lit = toolLit.get(v);
        boolean on = lit != null && lit;
        b.removeCallbacks(toolRelease(b));
        orb.animate().cancel();
        iv.animate().cancel();
        if (down) {
            orb.setVisibility(View.VISIBLE);
            orb.animate().alpha(1f).scaleX(0.86f).scaleY(0.86f).setDuration(140)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f)).start();
            iv.animate().alpha(0f).setDuration(100).start();
        } else {
            orb.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(300)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
            b.postDelayed(toolRelease(b), 380);
        }
    }

    private final java.util.WeakHashMap<View, Runnable> releases = new java.util.WeakHashMap<>();

    private Runnable toolRelease(View b) {
        Runnable r = releases.get(b);
        if (r == null) {
            r = () -> { Boolean l = toolLit.get(b); if (l == null || !l) paintTool(b, false); };
            releases.put(b, r);
        }
        return r;
    }

    /**
     * «Раскрытие» как у настоящего Fold: экран сменяется моделью сложенного телефона с обоями внешнего экрана,
     * затем передняя половина поворачивается на петле, раскрывая внутренний экран, и играет его анимация.
     */
    void playUnfold(FrameLayout root, View frame, LiveShot shot, int fw, int fh, int topH, Lib.Item draft) {
        if (unfolding) return;
        unfolding = true;
        Lib.Item ci = draft!=null&&draft.cover!=null?draft:Lib.get(this, prefs.getString(Store.activeKey(Store.COVER), null));
        Lib.Item ii = draft!=null?draft:Lib.get(this, prefs.getString(Store.activeKey(Store.INNER), null));
        // Слой поверх обоев (время, значки, затемнение) снимаем сейчас — в модели телефона он будет сразу,
        // а не «доезжать» отдельным кадром после раскрытия
        android.graphics.Bitmap over = null;
        try {
            over = android.graphics.Bitmap.createBitmap(Math.max(1, shot.getWidth()), Math.max(1, shot.getHeight()), android.graphics.Bitmap.Config.ARGB_8888);
            shot.drawOverlays(new android.graphics.Canvas(over));
        } catch (Throwable ignored) { }
        android.graphics.Bitmap fOver = over;
        boolean homeUi = shot.homeUi();
        PhoneUi.Status st = PhoneUi.Status.get(this);
        Bg.run(() -> {
            android.graphics.Bitmap cov = null, inn = null;
            try {
                if (ci != null && ci.cover != null) cov = Lib.preview(this, ci, ci.cover, Store.COVER, 900);
                if (ii != null && ii.inner != null) inn = ii.inner.video()
                        ? cropTo(Lib.decode(Lib.still(this, ii, ii.inner, "start"), 1400), ii.inner, Store.INNER)
                        : Lib.preview(this, ii, ii.inner, Store.INNER, 1400);
            } catch (Throwable ignored) { }
            // внутренний: обои + слой (время, значки); внешний: обои + время на том же уровне
            if (inn != null && fOver != null) {
                android.graphics.Bitmap comp = android.graphics.Bitmap.createBitmap(fOver.getWidth(), fOver.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas cc = new android.graphics.Canvas(comp);
                cc.drawBitmap(inn, null, new android.graphics.Rect(0, 0, comp.getWidth(), comp.getHeight()), new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
                cc.drawBitmap(fOver, 0, 0, null);
                inn = comp;
            }
            if (cov != null) {                       // внешний экран в модели — с тем же интерфейсом телефона
                android.graphics.Bitmap cc2 = cov.copy(android.graphics.Bitmap.Config.ARGB_8888, true);
                PhoneUi.draw(new android.graphics.Canvas(cc2), this, cc2.getWidth(), cc2.getHeight(), Store.COVER, homeUi, st);
                cov = cc2;
            }
            android.graphics.Bitmap fc = cov, fi = inn;
            runOnUiThread(() -> {
                if (fi == null || !root.isAttachedToWindow()) { unfolding = false; shot.play(); return; }
                runUnfold(root, frame, shot, fw, fh, topH, fc, fi);
            });
        });
    }

    private android.graphics.Bitmap cropTo(android.graphics.Bitmap full, Lib.Slot s, String screen) {
        if (full == null) return null;
        float[] k = Lib.effectiveCrop(s, Store.aspect(this, screen));
        int l = Math.round(k[0] * full.getWidth()), t = Math.round(k[1] * full.getHeight());
        int r = Math.max(l + 2, Math.round(k[2] * full.getWidth())), b = Math.max(t + 2, Math.round(k[3] * full.getHeight()));
        return android.graphics.Bitmap.createBitmap(full, l, t, Math.min(r, full.getWidth()) - l, Math.min(b, full.getHeight()) - t);
    }

    private void runUnfold(FrameLayout root, View frame, LiveShot shot, int fw, int fh, int topH,
                           android.graphics.Bitmap cover, android.graphics.Bitmap inner) {
        float dens = getResources().getDisplayMetrics().density;
        int half = fw / 2, rad = dp(26), pad = dp(3);
        float fs = frame.getScaleX();                      // если открыт «Тон», экран уменьшен — модель того же размера

        FrameLayout phone = new FrameLayout(this);          // весь телефон; в сложенном виде — только правая половина
        phone.setClipChildren(false);
        phone.setClipToPadding(false);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(fw, fh, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        pl.topMargin = topH;
        root.setClipChildren(false);
        root.addView(phone, root.indexOfChild(frame) + 1, pl);

        // внутренний экран — две половины в хромированной рамке, внешние углы скруглены
        int bw = inner.getWidth() / 2;
        View right = halfPanel(roundPart(inner, new android.graphics.Rect(bw, 0, inner.getWidth(), inner.getHeight()),
                fw - half - pad, fh - 2 * pad, rad - pad, false), false, rad);
        FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(fw - half, fh);
        rl.leftMargin = half;
        phone.addView(right, rl);
        View rightDark = new View(this);                    // экран ещё «спит» и загорается при раскрытии
        rightDark.setBackgroundColor(0xFF000000);
        rightDark.setAlpha(0.92f);
        phone.addView(rightDark, new FrameLayout.LayoutParams(rl));

        FrameLayout left = new FrameLayout(this);
        left.addView(halfPanel(roundPart(inner, new android.graphics.Rect(0, 0, bw, inner.getHeight()),
                half - pad, fh - 2 * pad, rad - pad, true), true, rad), new FrameLayout.LayoutParams(-1, -1));
        View leftDark = new View(this);
        leftDark.setBackgroundColor(0xFF000000);
        left.addView(leftDark, new FrameLayout.LayoutParams(-1, -1));
        left.setPivotX(half);
        left.setPivotY(fh / 2f);
        left.setCameraDistance(7000 * dens);
        left.setRotationY(90);
        left.setVisibility(View.INVISIBLE);
        phone.addView(left, new FrameLayout.LayoutParams(half, fh));

        // сложенный телефон: корпус, внешний экран с обоями, камера
        FrameLayout body = new FrameLayout(this);
        body.setBackground(Glass.chrome(this, rad, true));
        body.setPadding(pad, pad, pad, pad);
        android.widget.ImageView cv = new android.widget.ImageView(this);
        cv.setImageBitmap(roundAll(cover, fw - half - 2 * pad, fh - 2 * pad, rad - pad));
        body.addView(cv, new FrameLayout.LayoutParams(-1, -1));
        View cam = new View(this);
        android.graphics.drawable.GradientDrawable cg = new android.graphics.drawable.GradientDrawable();
        cg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        cg.setColor(0xFF000000);
        cg.setStroke(dp(1), 0x33FFFFFF);
        cam.setBackground(cg);
        FrameLayout.LayoutParams caml = new FrameLayout.LayoutParams(dp(8), dp(8), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        caml.topMargin = dp(10);
        body.addView(cam, caml);
        View bodyShade = new View(this);                     // корпус темнеет, отворачиваясь от света
        bodyShade.setBackgroundColor(0xFF000000);
        bodyShade.setAlpha(0f);
        body.addView(bodyShade, new FrameLayout.LayoutParams(-1, -1));
        View glint = new View(this);                         // блик, пробегающий по стеклу
        glint.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF}));
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(Math.max(1, half / 2), -1);
        body.addView(glint, gl);
        glint.setTranslationX(-half);
        body.setPivotX(0);
        body.setPivotY(fh / 2f);
        body.setCameraDistance(7000 * dens);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(fw - half, fh);
        bl.leftMargin = half;
        phone.addView(body, bl);

        View spine = new View(this);                         // петля на сгибе
        android.graphics.drawable.GradientDrawable sg = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xFF3A3A3E, 0xFFE6E6EA, 0xFF6E6E73});
        sg.setCornerRadius(dp(3));
        spine.setBackground(sg);
        FrameLayout.LayoutParams spl = new FrameLayout.LayoutParams(dp(5), fh - dp(36));
        spl.leftMargin = half - dp(4);
        spl.topMargin = dp(18);
        phone.addView(spine, spl);

        phone.setPivotX(fw / 2f);
        phone.setPivotY(fh / 2f);
        phone.setCameraDistance(9000 * dens);
        phone.setAlpha(0f);

        android.view.animation.PathInterpolator outE = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
        android.view.animation.PathInterpolator inOut = new android.view.animation.PathInterpolator(0.45f, 0f, 0.15f, 1f);
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 2600f);
        va.setDuration(2600);
        va.setInterpolator(new android.view.animation.LinearInterpolator());
        boolean[] played = {false};
        va.addUpdateListener(x -> {
            float t = (float) x.getAnimatedValue();
            // 1) живой экран уходит
            float a = seg(t, 0, 300);
            frame.setAlpha(t < 2150 ? 1f - a : seg(t, 2150, 2450));
            float fsK = t < 2150 ? 1f - 0.06f * outE.getInterpolation(a) : 0.94f + 0.06f * outE.getInterpolation(seg(t, 2150, 2450));
            frame.setScaleX(fs * fsK);
            frame.setScaleY(fs * fsK);
            // 2) появляется сложенный телефон, слегка повёрнутый
            float b = outE.getInterpolation(seg(t, 150, 700));
            float p = inOut.getInterpolation(seg(t, 850, 2150));
            float s = fs * (0.86f + 0.14f * b);
            phone.setScaleX(s);
            phone.setScaleY(s);
            phone.setTranslationY(dp(30) * (1f - b));
            phone.setTranslationX(-half / 2f * (1f - p) * fs);
            phone.setRotationY((-26f + 12f * b) * (1f - p));
            phone.setAlpha(t < 2150 ? b : 1f - seg(t, 2200, 2500));
            spine.setAlpha(1f - seg(p, 0.6f, 1f));
            // 3) раскрытие на петле
            if (p < 0.5f) {
                body.setVisibility(View.VISIBLE);
                left.setVisibility(View.INVISIBLE);
                body.setRotationY(-180f * p);
                bodyShade.setAlpha(Math.min(0.7f, p * 1.5f));
            } else {
                body.setVisibility(View.INVISIBLE);
                left.setVisibility(View.VISIBLE);
                float q = (p - 0.5f) * 2f;
                left.setRotationY(90f * (1f - q));
                leftDark.setAlpha(0.75f * (1f - q));
            }
            glint.setTranslationX(-half + (half * 2.2f) * seg(t, 300, 1100));
            rightDark.setAlpha(0.92f * (1f - seg(p, 0.15f, 0.95f)));
            if (t >= 2150 && !played[0]) { played[0] = true; shot.play(); }
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) {
                frame.setAlpha(1f);
                frame.setScaleX(fs);
                frame.setScaleY(fs);
                root.removeView(phone);
                unfolding = false;
            }
        });
        va.start();
    }

    private static float seg(float t, float a, float b) {
        return t <= a ? 0f : t >= b ? 1f : (t - a) / (b - a);
    }

    /** Половина внутреннего экрана: хромированная рамка, скруглены только внешние углы. */
    private View halfPanel(android.graphics.Bitmap img, boolean leftSide, int rad) {
        float r = rad;
        float[] radii = leftSide ? new float[]{r, r, 0, 0, 0, 0, r, r} : new float[]{0, 0, r, r, r, r, 0, 0};
        android.graphics.drawable.GradientDrawable rim = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFFF2F2F4, 0xFF8A8A8F, 0xFFD8D8DC});
        rim.setCornerRadii(radii);
        FrameLayout f = new FrameLayout(this);
        f.setBackground(rim);
        int pad = dp(3);
        f.setPadding(leftSide ? pad : 0, pad, leftSide ? 0 : pad, pad);
        android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageBitmap(img);
        f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        return f;
    }

    /** Часть картинки в точный размер (с обрезкой по центру), скруглены только внешние углы. */
    private android.graphics.Bitmap roundPart(android.graphics.Bitmap src, android.graphics.Rect part, int w, int h, float r, boolean leftSide) {
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(out);
        android.graphics.Path path = new android.graphics.Path();
        float[] radii = leftSide ? new float[]{r, r, 0, 0, 0, 0, r, r} : new float[]{0, 0, r, r, r, r, 0, 0};
        path.addRoundRect(new android.graphics.RectF(0, 0, w, h), radii, android.graphics.Path.Direction.CW);
        c.clipPath(path);
        c.drawColor(0xFF0A0A0C);
        c.drawBitmap(src, part, new android.graphics.Rect(0, 0, w, h), new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    private android.graphics.Bitmap roundAll(android.graphics.Bitmap src, int w, int h, float r) {
        android.graphics.Bitmap out = android.graphics.Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(out);
        android.graphics.Path path = new android.graphics.Path();
        path.addRoundRect(new android.graphics.RectF(0, 0, w, h), r, r, android.graphics.Path.Direction.CW);
        c.clipPath(path);
        c.drawColor(0xFF0A0A0C);
        if (src != null) {                                   // по центру, с обрезкой — как обои на экране
            float k = Math.max(w / (float) src.getWidth(), h / (float) src.getHeight());
            float dw = src.getWidth() * k, dh = src.getHeight() * k;
            c.drawBitmap(src, null, new android.graphics.RectF((w - dw) / 2f, (h - dh) / 2f, (w + dw) / 2f, (h + dh) / 2f),
                    new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
        }
        return out;
    }
    java.util.List<Runnable> fxPaints;

    /** Отдельная секция: готовые наборы эффектов. */
    /** Какой набор сейчас включён: сохранённый выбор и при этом эффекты точно как в наборе; иначе −1. */
    int activePreset(String[] fx, String[][] sets) {
        int p = prefs.getInt("fx_preset", -1);
        if (p < 0 || p >= sets.length) return -1;
        java.util.Set<String> want = new java.util.HashSet<>();
        for (int j = 2; j < sets[p].length; j++) want.add(sets[p][j]);
        for (String k : fx) if (prefs.getBoolean(k, false) != want.contains(k)) return -1;   // эффекты поменяли вручную
        return p;
    }

    java.util.List<Runnable> presetPaints;

    View presetsCard() {
        LinearLayout c = Glass.card(this);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        TextView t = caps(L.t("НАБОРЫ"));
        t.setPadding(dp(4), 0, 0, 0);
        c.addView(t);
        String[] fx = {Store.FX_RIPPLE, Store.FX_PARALLAX, Store.FX_SPARKLES, Store.FX_DIM, Store.FX_NIGHT,
                Store.FX_GLARE, Store.FX_TAPSPARK};
        String[][] sets = {
                {"Спокойно", "Без эффектов"},
                {"Живо", "Искры, рябь, параллакс", Store.FX_SPARKLES, Store.FX_RIPPLE, Store.FX_PARALLAX},
                {"Ночь", "Темнее и ночной режим", Store.FX_DIM, Store.FX_NIGHT}};
        LinearLayout row = new LinearLayout(this);
        java.util.List<Glass.RingBorder> rings = new java.util.ArrayList<>();
        Runnable paint = () -> {
            int on = activePreset(fx, sets);
            for (int j = 0; j < rings.size(); j++) rings.get(j).setActive(j == on);
        };
        for (int i = 0; i < sets.length; i++) {
            String[] set = sets[i];
            int idx = i;
            FrameLayout cell = new FrameLayout(this);
            LinearLayout b = new LinearLayout(this);
            b.setOrientation(LinearLayout.VERTICAL);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(8), dp(12), dp(8), dp(12));
            b.setBackground(Glass.surface(this, dp(18), 0x0FFFFFFF, 0x26FFFFFF));
            TextView n = Glass.text(this, L.t(set[0]), 14, Glass.WHITE, false);
            n.setGravity(Gravity.CENTER);
            b.addView(n);
            TextView d = Glass.text(this, L.t(set[1]), 10, Glass.TEXT_2, false);
            d.setGravity(Gravity.CENTER);
            d.setPadding(0, dp(3), 0, 0);
            b.addView(d);
            cell.addView(b, new FrameLayout.LayoutParams(-1, -1));
            Glass.RingBorder ring = new Glass.RingBorder(this, dp(18));
            cell.addView(ring, new FrameLayout.LayoutParams(-1, -1));
            rings.add(ring);
            b.setClickable(true);
            Glass.press(b);
            b.setOnClickListener(v -> {
                boolean wasOn = activePreset(fx, sets) == idx;
                SharedPreferences.Editor e = prefs.edit();
                for (String k : fx) e.putBoolean(k, false);
                if (!wasOn) for (int j = 2; j < set.length; j++) e.putBoolean(set[j], true);
                e.putInt("fx_preset", wasOn ? -1 : idx);   // повторное нажатие — набор выключается
                e.apply();
                v.performHapticFeedback(wasOn ? android.view.HapticFeedbackConstants.CLOCK_TICK : android.view.HapticFeedbackConstants.CONFIRM);
                if (fxPaints != null) for (Runnable r : fxPaints) r.run();
                paint.run();
                refreshMockFx();
            });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -1, 1f);   // все три — одной высоты
            if (i > 0) l.leftMargin = dp(8);
            row.addView(cell, l);
        }
        c.addView(row, lp(12));
        presetPaints = java.util.Collections.singletonList(paint);
        c.post(paint);
        return c;
    }

    // ---------- предпросмотр экрана: все инструменты внутри ----------

    /**
     * Нажатие на экран макета открывает его во весь экран. Внизу — панель:
     * ‹ › — соседние обои, ▶ — анимация, «Раскрытие» (для внутреннего), «Иконки», «Тон», «Ещё».
     * Сверху — переключатель «Рабочий стол / Блокировка», если блокировка своя.
     */
    void openScreenPreview(String screen) {
        android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        int W = getResources().getDisplayMetrics().widthPixels, H = getResources().getDisplayMetrics().heightPixels;
        int barH = dp(118), topH = dp(90);
        float asp = Store.aspect(this, screen);
        int fh = H - barH - topH, fw = Math.round(fh * asp);
        if (fw > W - dp(32)) { fw = W - dp(32); fh = Math.round(fw / asp); }

        // экран в настоящих пропорциях
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(Glass.chrome(this, dp(26), true));
        frame.setPadding(dp(3), dp(3), dp(3), dp(3));
        LiveShot shot = new LiveShot(this);
        shot.setBackgroundColor(0xFF0A0A0C);
        Glass.roundClip(shot, dp(23));
        frame.addView(shot, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(fw, fh, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        fl.topMargin = topH;
        root.addView(frame, fl);

        final Lib.Item[] trial={null};
        final float[] values=Store.adjust(prefs);
        final boolean[] dirty={false};
        TextView use=Filters.chip(this,L.t("Применить"));
        use.setVisibility(View.GONE);
        boolean[] lockView = {mockLock && prefs.contains(Store.lockKey(screen))};
        Runnable bind = () -> {
            String lockId = prefs.getString(Store.lockKey(screen), null);
            Lib.Item it = Lib.get(this, lockView[0] && lockId != null ? lockId : prefs.getString(Store.activeKey(screen), null));
            if(trial[0]!=null)it=trial[0];
            shot.bind(it, it == null ? null : it.slot(screen), screen);
            shot.applyFx(prefs, prefs.getBoolean("mock_icons", false) && !lockView[0]);
            shot.setAdjust(values.clone());
        };
        bind.run();
        shot.setGestures(new LiveShot.Gestures() {
            @Override public void tap() { shot.play(); }
            @Override public void longPress() { }
        });

        // верх: закрыть, название экрана, «Рабочий стол / Блокировка»
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(28), dp(16), 0);
        View close = Glass.circle(this, R.drawable.ic_close, 40);
        close.setOnClickListener(v -> d.dismiss());
        top.addView(close);
        TextView title = Glass.text(this, Store.title(screen), 15, Glass.WHITE, false);
        title.setPadding(dp(12), 0, 0, 0);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(use);
        Runnable confirmDraft=()->{
            if(dirty[0]){
                SharedPreferences.Editor ed=prefs.edit();
                for(int i=0;i<values.length;i++)ed.putInt(Store.ADJ_KEYS[i],Math.round(values[i]*100));
                ed.apply();
            }
            d.dismiss();
            refreshMockFx();
        };
        use.setOnClickListener(v->{
            Lib.Item picked=trial[0];
            if(picked!=null){
                String target=lockView[0]?"lock":prefs.contains(Store.lockKey(screen))?"home":"both";
                if(picked.pair()&&Store.foldable(this)&&!lockView[0]){
                    Glass.sheet(this,picked.shown(this),null,new String[]{
                        Store.INNER.equals(screen)?L.t("Только внутренний"):L.t("Только внешний"),
                        L.t("Применить пару"),L.t("Отмена")},choice->{
                        if(choice!=0&&choice!=1)return;
                        confirmDraft.run();
                        if(choice==0)applyTo(picked,target,screen);
                        else if(choice==1)apply(picked,Store.COVER,Store.INNER);
                    });
                }else {confirmDraft.run();applyTo(picked,target,screen);}
            }else confirmDraft.run();
        });
        if (prefs.getString(Store.lockKey(screen), null) != null) {
            TextView lk = Filters.chip(this, lockView[0] ? L.t("Блокировка") : L.t("Рабочий стол"));
            Filters.setOn(this, lk, lockView[0]);
            lk.setOnClickListener(v -> {
                trial[0]=null;use.setVisibility(dirty[0]?View.VISIBLE:View.GONE);
                lockView[0] = !lockView[0];
                lk.setText(lockView[0] ? L.t("Блокировка") : L.t("Рабочий стол"));
                Filters.setOn(this, lk, lockView[0]);
                bind.run();
            });
            top.addView(lk);
        }
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // панель «Тон» — выезжает над нижней панелью
        // Тон: компактная полупрозрачная панель; экран над ней уменьшается, чтобы всё было видно
        LinearLayout tone = new LinearLayout(this);
        tone.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable tbg = new android.graphics.drawable.GradientDrawable();
        tbg.setCornerRadius(dp(24));
        tbg.setColor(0xCC111113);
        tbg.setStroke(dp(1), 0x59FFFFFF);
        tone.setBackground(tbg);
        tone.setPadding(dp(16), dp(10), dp(12), dp(10));
        // Панель «Настройка» — как в фоторедакторах: ряд инструментов, выбранный — сфера; один ползунок «от нуля»;
        // значение со знаком; сброс инструмента; «До» (удерживать — показать без настроек); «Сбросить всё».
        String[] an = {L.t("Яркость"), L.t("Контраст"), L.t("Светлые"), L.t("Тени"), L.t("Насыщенность"),
                L.t("Сочность"), L.t("Теплота"), L.t("Оттенок"), L.t("Виньетка")};
        int[] ai = {R.drawable.ic_adj_bright, R.drawable.ic_contrast, R.drawable.ic_adj_high, R.drawable.ic_adj_shadow,
                R.drawable.ic_adj_sat, R.drawable.ic_adj_vib, R.drawable.ic_adj_warm, R.drawable.ic_adj_tint, R.drawable.ic_adj_vig};
        int[] cur = {prefs.getInt("adj_tool", 0)};
        if (cur[0] < 0 || cur[0] >= an.length) cur[0] = 0;
        LinearLayout th = new LinearLayout(this);
        th.setGravity(Gravity.CENTER_VERTICAL);
        TextView adjName = Glass.text(this, an[cur[0]], 14, Glass.WHITE, false);
        th.addView(adjName);
        TextView adjVal = Glass.text(this, "", 14, Glass.TEXT_2, false);
        adjVal.setPadding(dp(8), 0, 0, 0);
        th.addView(adjVal, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView before = Filters.chip(this, L.t("До"));
        th.addView(before);
        TextView resetAll = Filters.chip(this, L.t("Сбросить"));
        LinearLayout.LayoutParams rl0 = new LinearLayout.LayoutParams(-2, -2);
        rl0.leftMargin = dp(8);
        th.addView(resetAll, rl0);
        tone.addView(th);

        Glass.Slider adjSl = new Glass.Slider(this, 50);
        adjSl.centered = true;
        java.util.function.IntFunction<String> fmt = v -> v == 0 ? "0" : (v > 0 ? "+" + v : String.valueOf(v));
        Runnable push = () -> shot.setAdjust(values.clone());
        float wDp = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density;
        int slotDp = Math.max(30, Math.min(40, (int) ((wDp - 62) / an.length)));   // все 9 инструментов помещаются без прокрутки
        Glass.IconBar tools = new Glass.IconBar(this, slotDp);
        int[] ti = new int[an.length];
        Runnable showCur = () -> {
            int v = Math.round(values[cur[0]]*100);
            adjName.setText(an[cur[0]]);
            adjVal.setText(fmt.apply(v));
            adjSl.setValue(v / 2 + 50);
        };
        for (int k = 0; k < an.length; k++) {
            int kk = k;
            ti[k] = tools.add(ai[k], an[k], () -> {
                cur[0] = kk;
                prefs.edit().putInt("adj_tool", kk).apply();
                for (int j = 0; j < an.length; j++) tools.setOn(ti[j], j == kk);
                showCur.run();
            });
        }
        tools.setOn(ti[cur[0]], true);
        android.widget.HorizontalScrollView tsc = new android.widget.HorizontalScrollView(this);
        tsc.setHorizontalScrollBarEnabled(false);
        tsc.addView(tools);
        LinearLayout.LayoutParams tsl = new LinearLayout.LayoutParams(-2, -2);
        tsl.gravity = Gravity.CENTER_HORIZONTAL;
        tsl.topMargin = dp(8);
        tone.addView(tsc, tsl);

        adjSl.setListener((v, done) -> {
            int val = (v - 50) * 2;
            values[cur[0]]=val/100f;dirty[0]=true;use.setVisibility(View.VISIBLE);
            adjVal.setText(fmt.apply(val));
            push.run();
            if (done) refreshMockFx();
        });
        tone.addView(adjSl, new LinearLayout.LayoutParams(-1, dp(40)));
        // двойное касание по названию — сбросить только этот инструмент
        adjName.setOnClickListener(new View.OnClickListener() {
            long last;
            @Override public void onClick(View v) {
                long now = android.os.SystemClock.uptimeMillis();
                if (now - last < 350) {
                    values[cur[0]]=0;dirty[0]=true;use.setVisibility(View.VISIBLE);
                    showCur.run();
                    push.run();
                    refreshMockFx();
                }
                last = now;
            }
        });
        resetAll.setOnClickListener(v -> {
            java.util.Arrays.fill(values,0f);dirty[0]=true;use.setVisibility(View.VISIBLE);
            showCur.run();
            push.run();
            refreshMockFx();
        });
        // «До»: пока держите — картинка без настроек
        before.setOnTouchListener((v, ev) -> {
            int am = ev.getActionMasked();
            if (am == android.view.MotionEvent.ACTION_DOWN) { shot.setAdjust(new float[Store.ADJ_KEYS.length]); Filters.setOn(this, before, true); }
            else if (am == android.view.MotionEvent.ACTION_UP || am == android.view.MotionEvent.ACTION_CANCEL) { push.run(); Filters.setOn(this, before, false); }
            return true;
        });
        showCur.run();
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        tlp.leftMargin = tlp.rightMargin = dp(12);
        tlp.bottomMargin = dp(26 + 64 + 12);
        tone.setVisibility(View.INVISIBLE);                 // заранее разложена — при открытии не тратим кадр на вёрстку
        tone.setAlpha(0f);
        tone.setElevation(dp(12));
        root.addView(tone, tlp);

        // нижняя панель инструментов — в стиле панели вкладок: хромированная капсула, включённое — сфера
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        bar.setBackground(Glass.chrome(this, dp(34), false));
        bar.setElevation(dp(14));
        TextView tip = Glass.text(this, "", 13, Glass.WHITE, false);   // подпись нажатого инструмента
        tip.setPadding(dp(14), dp(7), dp(14), dp(7));
        tip.setBackground(Glass.chrome(this, dp(16), false));
        tip.setElevation(dp(16));
        tip.setAlpha(0f);
        FrameLayout.LayoutParams tipl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tipl.bottomMargin = dp(26 + 64 + 10);
        Runnable hideTip = () -> tip.animate().alpha(0f).translationY(dp(6)).setDuration(200).start();
        int nTools = Store.INNER.equals(screen) && Store.foldable(this) ? 7 : 6;
        int slotW = Math.min(dp(52), (W - dp(36)) / nTools);
        java.util.function.BiFunction<Integer, String, View> tool = (icon, label) -> {
            FrameLayout b = new FrameLayout(this);
            android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setImageResource(icon);
            iv.setAlpha(0.75f);
            b.addView(iv, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            b.setTag(icon);
            b.setClickable(true);
            b.setContentDescription(label);
            // сфера создаётся заранее и только показывается — без создания и вёрстки в момент нажатия
            Glass.OrbView orbV = new Glass.OrbView(this, icon, true);
            int os = Math.min(dp(44), slotW - dp(8));
            orbV.setVisibility(View.INVISIBLE);
            orbV.setAlpha(0f);
            orbV.setScaleX(0.6f);
            orbV.setScaleY(0.6f);
            b.addView(orbV, new FrameLayout.LayoutParams(os, os, Gravity.CENTER));
            b.setOnTouchListener((vv, ev) -> {
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        toolPress(vv, true);
                        vv.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                        tip.setText(label);
                        tip.animate().cancel();
                        if (tip.getAlpha() == 0f) tip.setTranslationY(dp(6));
                        tip.animate().alpha(1f).translationY(0).setDuration(200)
                                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
                        tip.removeCallbacks(hideTip);
                        tip.postDelayed(hideTip, 1100);
                        // fallthrough
                    case android.view.MotionEvent.ACTION_CANCEL:
                        toolPress(vv, false);
                        break;
                }
                return false;
            });
            bar.addView(b, new LinearLayout.LayoutParams(slotW, dp(52)));
            return b;
        };
        View prev = tool.apply(R.drawable.ic_back, L.t("Назад"));
        View play = tool.apply(R.drawable.ic_play, L.t("Анимация"));
        View unfold = Store.INNER.equals(screen) && Store.foldable(this) ? tool.apply(R.drawable.ic_fold, L.t("Раскрытие")) : null;
        View icons = tool.apply(R.drawable.ic_apps, L.t("Рабочий стол"));
        View toneB = tool.apply(R.drawable.ic_sliders, L.t("Настройка"));
        View more = tool.apply(R.drawable.ic_plus, L.t("Ещё"));
        View next = tool.apply(R.drawable.ic_back, L.t("Дальше"));
        next.setRotation(180);
        java.util.function.BiConsumer<View, Boolean> lit = (b, on) -> {
            toolLit.put(b, on);
            paintTool(b, on);
        };
        lit.accept(icons, prefs.getBoolean("mock_icons", false));
        lit.accept(toneB, false);                      // «Тон» светится только пока открыта панель
        FrameLayout.LayoutParams bpl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bpl.bottomMargin = dp(26);
        root.addView(bar, bpl);
        root.addView(tip, tipl);

        play.setOnClickListener(v -> shot.play());
        if (unfold != null) { final int ufw = fw, ufh = fh; unfold.setOnClickListener(v -> playUnfold(root, frame, shot, ufw, ufh, topH, trial[0])); }
        icons.setOnClickListener(v -> {
            boolean on = !prefs.getBoolean("mock_icons", false);
            prefs.edit().putBoolean("mock_icons", on).apply();
            lit.accept(icons, on);
            shot.applyFx(prefs, on && !lockView[0]);shot.setAdjust(values.clone());
            refreshMockFx();
        });
        boolean[] toneOpen = {false};
        float[] toneP = {0f};                                // 0 — закрыто, 1 — открыто
        android.animation.ValueAnimator[] toneAnim = {null};
        toneB.setOnClickListener(v -> {
            boolean show = toneOpen[0] = !toneOpen[0];
            lit.accept(toneB, show);
            if (toneAnim[0] != null) toneAnim[0].cancel();
            frame.setPivotX(frame.getWidth() / 2f);
            frame.setPivotY(0);
            // Экран и панель движутся одним общим ходом: верх панели никогда не заходит на экран —
            // панель поднимается ровно вслед за нижним краем уменьшающегося экрана
            int panelTop = tone.getTop();
            float k = Math.min(1f, (panelTop - frame.getTop() - dp(16)) / (float) frame.getHeight());
            // Путь панели — одна плавная линия без изломов: в начале она ниже края экрана ровно настолько,
            // насколько экран ещё не уменьшился, и дальше сходится с ним в одной точке
            float startGap = Math.max(frame.getTop() + frame.getHeight() + dp(16) - panelTop, dp(70));
            tone.setVisibility(View.VISIBLE);
            tone.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            frame.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(toneP[0], show ? 1f : 0f);
            va.setDuration(Math.round((show ? 520 : 420) * Math.abs((show ? 1f : 0f) - toneP[0])) + 1);
            va.setInterpolator(new android.view.animation.PathInterpolator(0.25f, 0.1f, 0.1f, 1f));
            va.addUpdateListener(x -> {
                float q = (float) x.getAnimatedValue();
                toneP[0] = q;
                float sc = 1f - (1f - k) * q;
                frame.setScaleX(sc);
                frame.setScaleY(sc);
                tone.setTranslationY((1f - q) * startGap);
                float r = 1f - q;
                tone.setAlpha(1f - r * r * r);
            });
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                boolean cancelled;
                @Override public void onAnimationCancel(android.animation.Animator an) { cancelled = true; }
                @Override public void onAnimationEnd(android.animation.Animator an) {
                    tone.setLayerType(View.LAYER_TYPE_NONE, null);
                    frame.setLayerType(View.LAYER_TYPE_NONE, null);
                    if (!cancelled && !toneOpen[0]) tone.setVisibility(View.INVISIBLE);
                }
            });
            toneAnim[0] = va;
            va.start();
        });
        more.setOnClickListener(v -> {
            Lib.Item it = trial[0]!=null?trial[0]:Lib.get(this, prefs.getString(lockView[0]?Store.lockKey(screen):Store.activeKey(screen), null));
            Glass.sheet(this, Store.title(screen), it == null ? null : it.shown(this),
                    new String[]{L.t("Сменить"), L.t("Подогнать кадр"), Store.foldable(this)?L.t("Поделиться парой"):L.t("Поделиться"), L.t("Все эффекты"), L.t("Отмена")}, i -> {
                        if (i == 0) { d.dismiss(); chooseFor(screen); }
                        else if (i == 1 && it != null) { d.dismiss(); openCrop(it.id, new String[]{screen}); }
                        else if (i == 2) {
                            if(it!=null&&(trial[0]!=null||lockView[0]||!Store.foldable(this)))Share.pair(this,it);
                            else Share.current(this, Lib.get(this, prefs.getString(Store.activeKey(Store.COVER), null)),
                                    Lib.get(this, prefs.getString(Store.activeKey(Store.INNER), null)), it == null ? "" : it.shown(this));
                        } else if (i == 3) { d.dismiss(); switchTabTo("settings", "effects"); }
                    });
        });
        java.util.function.IntConsumer browse=dir->{
            String id=trial[0]!=null?trial[0].id:prefs.getString(lockView[0]?Store.lockKey(screen):Store.activeKey(screen),null);
            Lib.Item picked=stepWallpaper(dir,screen,id);
            if(picked==null)return;
            trial[0]=picked;
            title.setText(picked.shown(this));title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            use.setVisibility(View.VISIBLE);
            bind.run();shot.postDelayed(shot::play,250);
        };
        prev.setOnClickListener(v->browse.accept(-1));
        next.setOnClickListener(v->browse.accept(1));

        d.setContentView(root);
        if (d.getWindow() != null) {
            d.getWindow().setLayout(-1, -1);
            d.getWindow().setWindowAnimations(android.R.style.Animation_Dialog);
        }
        d.setOnDismissListener(x -> refreshMock());
        d.show();
        shot.postDelayed(shot::play, 350);
    }
    FrameLayout mockHolder;

    /** Обновить только макет (после смены обоев) — без пересборки всей страницы. */
    void refreshMock() {
        if (mockHolder == null || !mockHolder.isAttachedToWindow()) { build(); return; }
        View fresh = foldMock();
        mockHolder.removeAllViews();
        mockHolder.addView(fresh);
    }

    /** ‹ › — следующие/предыдущие обои: сначала история, потом остальные из «Моих обоев». */
    private Lib.Item stepWallpaper(int dir,String screen,String id){
        List<Lib.Item> list=new java.util.ArrayList<>();
        for(Lib.Item it:Lib.all(this))if(it.kept&&it.slot(screen)!=null&&!Collection.otherVariant(this,it))list.add(it);
        if(list.isEmpty()){ Toast.makeText(this,L.t("Добавьте ещё обои"),Toast.LENGTH_SHORT).show();return null; }
        int index=-1;
        for(int i=0;i<list.size();i++)if(list.get(i).id.equals(id))index=i;
        if(index==0&&list.size()==1){Toast.makeText(this,L.t("Добавьте ещё обои"),Toast.LENGTH_SHORT).show();return null;}
        return list.get(index<0?0:Math.floorMod(index+dir,list.size()));
    }

    final View[] mockFrames = new View[2];

    void refreshMockFx() {
        for (LiveShot sh : mockShots) if (sh != null)
            sh.applyFx(new FxPrefs(Store.prefs(this), sh::screen), prefs.getBoolean("mock_icons", false) && !mockLock);   // у каждого экрана — свои эффекты
    }

    /** Частые настройки анимации — прямо на главном экране. */
    View modeCard() {
        LinearLayout c = Glass.card(this);
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        c.addView(caps(L.t("АНИМАЦИЯ")));
        if (Store.foldable(this)) c.addView(segmentedN(Store.KEY_MODE, new String[]{"unfold", "always"},
                new String[]{L.t("При раскрытии"), L.t("При каждом показе")}, "unfold", v -> { }), lp(10));
        c.addView(segmentedN(Store.KEY_SPEED, new String[]{"0.5", "0.75", "1", "1.5", "2"},
                new String[]{"0,5×", "0,75×", "1×", "1,5×", "2×"}, "1", v -> { }), lp(10));
        return c;
    }

    void screenMenu(String screen, Lib.Item it, Lib.Slot s) {
        if (s == null) { chooseFor(screen); return; }
        if (prefs.getString(Store.lockKey(screen), null) != null) {
            Glass.sheet(this, Store.title(screen), it.shown(this), new String[]{L.t("Сменить"), L.t("Подогнать кадр"), L.t("Предпросмотр"),
                    L.t("Блокировка — как рабочий стол"), L.t("Отмена")}, i -> {
                if (i == 0) chooseFor(screen);
                else if (i == 1) openCrop(it.id, new String[]{screen});
                else if (i == 2) openPreview(it.id);
                else if (i == 3) { prefs.edit().remove(Store.lockKey(screen)).apply(); build(); }
            });
            return;
        }
        Glass.sheet(this, Store.title(screen), it.shown(this), new String[]{L.t("Сменить"), L.t("Подогнать кадр"), L.t("Предпросмотр"), Store.foldable(this)?L.t("Поделиться парой"):L.t("Поделиться"), L.t("Эффекты"), L.t("Отмена")}, i -> {
            if (i == 0) chooseFor(screen);
            else if (i == 1) openCrop(it.id, new String[]{screen});
            else if (i == 2) openPreview(it.id);
            else if (i == 3) {
                Lib.Item c = Lib.get(this, prefs.getString(Store.activeKey(Store.COVER), null));
                Lib.Item n = Lib.get(this, prefs.getString(Store.activeKey(Store.INNER), null));
                // текущие экраны могут быть из разных обоев — рисуем каждый из своего набора
                Share.current(this, c, n, it.shown(this));
            }
            else if (i == 4) switchTabTo("settings", "effects");
        });
    }

    // ---------- «Экраны»: быстрые эффекты ----------

    View quickFx() {
        LinearLayout c = Glass.card(this);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = caps(L.t("БЫСТРЫЕ ЭФФЕКТЫ"));
        t.setPadding(dp(4), 0, 0, 0);
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(head);
        // Страницы быстрых эффектов: свайп вверх/вниз по ряду — следующая/предыдущая, по кругу
        String[][] pk = {
                {Store.FX_RIPPLE, Store.FX_PARALLAX, Store.FX_SPARKLES, Store.FX_DIM, Store.FX_NIGHT},
                {Store.FX_GLARE, Store.FX_TAPSPARK}};
        String[][] pn = {
                {L.t("Рябь"), L.t("Параллакс"), L.t("Искры"), L.t("Темнее"), L.t("Ночью")},
                {L.t("Блик"), L.t("Вспышка")}};
        int[][] pi = {
                {R.drawable.ic_pulse, R.drawable.ic_layers, R.drawable.ic_sparkle, R.drawable.ic_contrast, R.drawable.ic_moon},
                {R.drawable.ic_glare, R.drawable.ic_tapspark}};
        java.util.List<Runnable> paints = new java.util.ArrayList<>();
        java.util.List<View> pages = new java.util.ArrayList<>();
        for (int pg = 0; pg < pk.length; pg++) pages.add(quickFxRow(pk[pg], pn[pg], pi[pg], paints));
        c.addView(quickFxPager(pages), lp(12));
        fxPaints = paints;
        TextView hint = Glass.text(this, L.t("Касание — вкл/выкл · удержание — настройки · свайп вверх — ещё"), 11, Glass.TEXT_3, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(10), 0, 0);
        c.addView(hint);
        return c;
    }

    /** Один ряд значков (страница). Пустые места справа — чтобы значки стояли на тех же местах, что на первой странице. */
    View quickFxRow(String[] keys, String[] names, int[] icons, java.util.List<Runnable> paints) {
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < keys.length; i++) {
            String key = keys[i];
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            // Стиль галереи: значок без кружка; включённый — белый, с точкой под подписью
            FrameLayout orb = new FrameLayout(this);
            android.widget.ImageView ic = Glass.icon(this, icons[i], 24);
            orb.addView(ic, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            int osz = Store.COVER.equals(here) ? 40 : 44;
            item.addView(orb, new LinearLayout.LayoutParams(dp(osz), dp(osz)));
            TextView lb = Glass.text(this, names[i], 11, Glass.TEXT_2, false);
            lb.setPadding(0, dp(2), 0, 0);
            lb.setGravity(Gravity.CENTER);
            lb.setSingleLine(true);
            lb.setEllipsize(android.text.TextUtils.TruncateAt.END);
            item.addView(lb, new LinearLayout.LayoutParams(-1, -2));
            View dot = new View(this);
            android.graphics.drawable.GradientDrawable dg = new android.graphics.drawable.GradientDrawable();
            dg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            dg.setColor(0xFFFFFFFF);
            dot.setBackground(dg);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(4), dp(4));
            dl.topMargin = dp(6);
            item.addView(dot, dl);
            dot.setScaleX(0f); dot.setScaleY(0f);
            // Искры на паузе из-за экономии заряда: значок приглушён, в углу — маленькая батарейка (без кружка)
            View badge = null;
            if (Store.FX_SPARKLES.equals(key)) {
                FrameLayout bd = new FrameLayout(this);
                bd.addView(Glass.icon(this, R.drawable.ic_battery_low, 13), new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.TOP | Gravity.END));
                bd.setPadding(0, dp(2), 0, 0);
                bd.setOnClickListener(v -> sparksPausedHint(false));
                bd.setContentDescription(L.t("Искры на паузе"));
                orb.addView(bd, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.END));
                bd.setAlpha(0f);
                bd.setVisibility(View.GONE);
                badge = bd;
            }
            View fb = badge;
            boolean[] firstPaint = {true};
            Runnable paint = () -> {
                boolean on = prefs.getBoolean(key, false);
                boolean paused = fb != null && on && Store.saving(this, prefs);
                long d = firstPaint[0] ? 0 : 220;
                firstPaint[0] = false;
                ic.animate().alpha(on ? (paused ? 0.55f : 1f) : 0.38f).setDuration(d).start();
                lb.setTextColor(on && !paused ? Glass.WHITE : (on ? Glass.TEXT_2 : Glass.TEXT_3));
                ((android.graphics.drawable.GradientDrawable) dot.getBackground()).setColor(paused ? 0xFF8E8E93 : 0xFFFFFFFF);
                dot.animate().cancel();
                dot.animate().scaleX(on ? 1f : 0f).scaleY(on ? 1f : 0f).setDuration(d == 0 ? 0 : (on ? 300 : 180))
                        .setInterpolator(on ? new android.view.animation.OvershootInterpolator(3f) : new android.view.animation.AccelerateInterpolator()).start();
                if (fb != null) {
                    fb.animate().cancel();
                    if (paused) {
                        if (fb.getVisibility() != View.VISIBLE) { fb.setVisibility(View.VISIBLE); fb.setScaleX(0.6f); fb.setScaleY(0.6f); }
                        fb.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260)
                                .setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
                    } else if (fb.getVisibility() == View.VISIBLE) {
                        fb.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(180)
                                .withEndAction(() -> fb.setVisibility(View.GONE)).start();
                    }
                }
            };
            paints.add(paint);
            paint.run();
            item.setClickable(true);
            item.setContentDescription(names[i]);
            // нажатие — значок вдавливается и пружинит обратно, как в галерее
            item.setOnTouchListener((v, ev) -> {
                int am = ev.getActionMasked();
                if (am == android.view.MotionEvent.ACTION_DOWN) ic.animate().scaleX(0.82f).scaleY(0.82f).setDuration(100).start();
                else if (am == android.view.MotionEvent.ACTION_UP || am == android.view.MotionEvent.ACTION_CANCEL)
                    ic.animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(new android.view.animation.OvershootInterpolator(2.4f)).start();
                return false;
            });
            // касание — вкл/выкл; долгое нажатие — все настройки эффектов
            item.setOnClickListener(v -> {
                prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply();
                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                paint.run();
                if (Store.FX_SPARKLES.equals(key) && prefs.getBoolean(key, false)) sparksPausedHint(true);
                if (presetPaints != null) for (Runnable r : presetPaints) r.run();   // набор больше не совпадает — гасим обводку
                refreshMockFx();
            });
            item.setOnLongClickListener(v -> { switchTabTo("settings", "effects"); return true; });
            row.addView(item, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        for (int i = keys.length; i < 5; i++) row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        return row;
    }

    /**
     * Листание страниц эффектов: вертикальный свайп по ряду — страница уезжает, следующая выезжает;
     * после последней снова первая. Слева — точки страниц (активная — залитая белая).
     * Жест, начатый на ряду, листает эффекты, а не страницу целиком.
     */
    View quickFxPager(java.util.List<View> pages) {
        int n = pages.size();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.VERTICAL);
        dots.setGravity(Gravity.CENTER);
        View[] dv = new View[n];
        for (int i = 0; i < n; i++) {
            View d = new View(this);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(0xFFFFFFFF);
            d.setBackground(g);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(5), dp(5));
            if (i > 0) l.topMargin = dp(6);
            dots.addView(d, l);
            dv[i] = d;
        }
        if (n > 1) wrap.addView(dots, new LinearLayout.LayoutParams(dp(10), -2));
        int[] cur = {Math.max(0, Math.min(n - 1, prefs.getInt("qfx_page", 0)))};
        Runnable paintDots = () -> {
            for (int i = 0; i < n; i++) {
                boolean on = i == cur[0];
                dv[i].animate().alpha(on ? 1f : 0.28f).scaleX(on ? 1.15f : 1f).scaleY(on ? 1.15f : 1f).setDuration(220).start();
            }
        };
        android.view.ViewConfiguration vc = android.view.ViewConfiguration.get(this);
        float slop = vc.getScaledTouchSlop();
        float flingV = dp(500);                                       // быстрый короткий свайп тоже листает
        // Страница едет за пальцем; отпустили — доезжает (далеко или быстро) или возвращается на место
        FrameLayout box = new FrameLayout(this) {
            float sx, sy;
            boolean dragging, decided;
            int dir;                                                  // 1 — следующая (свайп вверх), −1 — предыдущая
            android.view.VelocityTracker vt;
            final android.view.animation.Interpolator ip = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);

            View page(int k) { return pages.get(((k % n) + n) % n); }

            void begin(android.view.MotionEvent e) {
                sx = e.getX(); sy = e.getY(); dragging = false; decided = false; dir = 0;
                if (vt != null) vt.recycle();
                vt = android.view.VelocityTracker.obtain();
                vt.addMovement(e);
                for (View pg : pages) pg.animate().cancel();
                for (int k = 0; k < n; k++) {                         // если прошлая анимация не доехала — сразу на место
                    View pg = pages.get(k);
                    pg.setTranslationY(0f);
                    pg.setAlpha(1f);
                    pg.setVisibility(k == cur[0] ? View.VISIBLE : View.INVISIBLE);
                }
            }

            /** Решить, чей это жест: вертикальный — наш, горизонтальный — отдаём наверх. */
            boolean decide(android.view.MotionEvent e) {
                if (decided) return dragging;
                float dx = e.getX() - sx, dy = e.getY() - sy;
                if (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)) {
                    decided = true; dragging = true; sy = e.getY();
                    getParent().requestDisallowInterceptTouchEvent(true);
                } else if (Math.abs(dx) > slop) {
                    decided = true;
                    getParent().requestDisallowInterceptTouchEvent(false);
                }
                return dragging;
            }

            void follow(float dy) {
                float h = Math.max(getHeight(), 1);
                int d = dy < 0 ? 1 : -1;
                if (d != dir) {                                        // сменили направление — прячем прежнюю соседку
                    if (dir != 0 && n > 2) page(cur[0] + dir).setVisibility(View.INVISIBLE);
                    dir = d;
                }
                float k = Math.min(1f, Math.abs(dy) / h);
                View from = page(cur[0]), to = page(cur[0] + dir);
                from.setTranslationY(dy * 0.7f);
                from.setAlpha(1f - k);
                to.setVisibility(View.VISIBLE);
                to.setTranslationY(dir * h * 0.7f + dy * 0.7f);
                to.setAlpha(k);
            }

            void settle(boolean flip) {
                View from = page(cur[0]);
                if (dir == 0) return;
                View to = page(cur[0] + dir);
                float h = Math.max(getHeight(), 1);
                if (flip) {
                    cur[0] = ((cur[0] + dir) % n + n) % n;
                    prefs.edit().putInt("qfx_page", cur[0]).apply();
                    performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    paintDots.run();
                    from.animate().translationY(-dir * h * 0.7f).alpha(0f).setDuration(260).setInterpolator(ip)
                            .withEndAction(() -> { if (pages.get(cur[0]) != from) { from.setVisibility(View.INVISIBLE); from.setTranslationY(0f); } }).start();
                    to.animate().translationY(0f).alpha(1f).setDuration(300).setInterpolator(ip).start();
                } else {
                    from.animate().translationY(0f).alpha(1f).setDuration(240).setInterpolator(ip).start();
                    to.animate().translationY(dir * h * 0.7f).alpha(0f).setDuration(220).setInterpolator(ip)
                            .withEndAction(() -> { if (pages.get(cur[0]) != to) to.setVisibility(View.INVISIBLE); }).start();
                }
            }

            @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
                if (n < 2) return false;
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        begin(e);
                        getParent().requestDisallowInterceptTouchEvent(true);   // пока не ясно, куда жест, — держим его
                        return false;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (vt != null) vt.addMovement(e);
                        return decide(e);
                }
                return false;
            }

            @Override public boolean onTouchEvent(android.view.MotionEvent e) {
                if (n < 2) return false;
                int am = e.getActionMasked();
                // жест начался между значками (никто из них не взял касание) — он целиком наш
                if (am == android.view.MotionEvent.ACTION_DOWN) { begin(e); getParent().requestDisallowInterceptTouchEvent(true); return true; }
                if (vt != null) vt.addMovement(e);
                if (am == android.view.MotionEvent.ACTION_MOVE) {
                    if (decide(e)) follow(e.getY() - sy);
                    return true;
                }
                if (am == android.view.MotionEvent.ACTION_UP || am == android.view.MotionEvent.ACTION_CANCEL) {
                    if (dragging) {
                        float dy = e.getY() - sy, v = 0f;
                        if (vt != null) { vt.computeCurrentVelocity(1000); v = vt.getYVelocity(); }
                        boolean fast = Math.abs(v) > flingV && Math.signum(v) == Math.signum(dy);
                        boolean far = Math.abs(dy) > getHeight() * 0.3f;
                        if (dir == 0 && Math.abs(v) > flingV) { dir = v < 0 ? 1 : -1; follow(Math.signum(-dir) * 1f); }
                        settle(am == android.view.MotionEvent.ACTION_UP && (fast || far));
                    }
                    dragging = false;
                    if (vt != null) { vt.recycle(); vt = null; }
                    return true;
                }
                return true;
            }
        };
        box.setClipChildren(true);
        for (int i = 0; i < n; i++) {
            View pg = pages.get(i);
            pg.setVisibility(i == cur[0] ? View.VISIBLE : View.INVISIBLE);
            box.addView(pg, new FrameLayout.LayoutParams(-1, -2));
        }
        paintDots.run();
        wrap.addView(box, new LinearLayout.LayoutParams(0, -2, 1f));
        return wrap;
    }



    // ----- вкладка «Мои обои» -----

    void chooseFor(String screen) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = Glass.sheetBox(this);
        box.addView(Glass.text(this, Store.title(screen), 19, Glass.WHITE, true));

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        String active = prefs.getString(Store.activeKey(screen), null);
        int th = dp(76), tw = Math.round(th * Store.aspect(this, screen));
        for (Lib.Item it : Lib.all(this)) {
            Lib.Slot s = it.slot(screen);
            Lib.Slot shown = s != null ? s : it.any();
            if (shown == null) continue;
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(12), dp(8));
            boolean on = it.id.equals(active) && s != null;
            row.setBackground(Glass.surface(this, dp(18), on ? 0x2EFFFFFF : 0x12FFFFFF, on ? 0x66FFFFFF : 0x26FFFFFF));
            row.addView(thumb(it, shown, screen, tw, th), new LinearLayout.LayoutParams(tw, th));
            LinearLayout txt = new LinearLayout(this);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.setPadding(dp(14), 0, 0, 0);
            TextView n = Glass.text(this, it.shown(this), 15, Glass.WHITE, true);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            txt.addView(n);
            String sub = s == null ? L.t("Обрезать под этот экран")
                    : (it.pair() ? L.t("Пара · ") : "") + (s.video() ? L.t("видео") : L.t("картинка"));
            txt.addView(Glass.text(this, sub, 12, Glass.TEXT_2, false));
            row.addView(txt, new LinearLayout.LayoutParams(0, -2, 1f));
            if (on) row.addView(Glass.text(this, "✓", 16, Glass.WHITE, true));
            row.setOnClickListener(v -> {
                d.dismiss();
                if (s != null) apply(it, screen);
                else { applyAfterCrop = screen; openCrop(it.id, new String[]{screen}); }
            });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
            l.topMargin = dp(8);
            list.addView(row, l);
        }
        int maxH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
        box.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        sv.post(() -> {
            if (sv.getHeight() > maxH) {
                sv.getLayoutParams().height = maxH;
                sv.requestLayout();
            }
        });

        TextView add = Glass.pill(this, L.t("+  Новый файл"), false);
        add.setOnClickListener(v -> { d.dismiss(); addFor = screen; pickFile(); });
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(-1, -2);
        la.topMargin = dp(14);
        box.addView(add, la);
        TextView cancel = Glass.pill(this, L.t("Закрыть"), false);
        cancel.setOnClickListener(v -> d.dismiss());
        LinearLayout.LayoutParams lc = new LinearLayout.LayoutParams(-1, -2);
        lc.topMargin = dp(8);
        box.addView(cancel, lc);
        Glass.showSheet(this, d, box);
    }

    // ----- общие элементы -----
}
