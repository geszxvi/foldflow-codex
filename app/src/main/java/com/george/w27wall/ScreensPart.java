package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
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

    // Let children (including the quick effects pager) own gestures when the page fits.
    ScrollView screensScroll() {
        ScrollView page = new ScrollView(this) {
            private boolean overflow() {
                return canScrollVertically(-1) || canScrollVertically(1);
            }
            @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
                return overflow() && super.onInterceptTouchEvent(e);
            }
            @Override public boolean onTouchEvent(android.view.MotionEvent e) {
                return overflow() && super.onTouchEvent(e);
            }
        };
        page.setOverScrollMode(View.OVER_SCROLL_NEVER);
        return page;
    }

    void fitScreens(ScrollView scroll, LinearLayout col) {
        // Use the dock's actual top. A fixed spacer created scrollable blank space.
        android.view.ViewTreeObserver.OnPreDrawListener fit = new android.view.ViewTreeObserver.OnPreDrawListener() {
            int lastWidth, lastHeight, tries;
            @Override public boolean onPreDraw() {
                if (scroll != currentPage || dock == null || dock.getHeight() == 0) return true;
                int view = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
                if (view <= 0 || col.getHeight() <= 0) return true;
                int dockSpace = Math.max(0, scroll.getHeight() - scroll.getPaddingBottom() - dock.getTop());
                int content = col.getHeight() - col.getPaddingBottom();
                int free = view - dockSpace - content;
                int gap = free < 0 ? dp(12) : Math.min(dp(12), free);
                if (col.getPaddingBottom() != dockSpace + gap) {
                    col.setPadding(col.getPaddingLeft(), col.getPaddingTop(), col.getPaddingRight(), dockSpace + gap);
                    return false;
                }
                if (free >= 0 && scroll.getScrollY() != 0) scroll.scrollTo(0, 0);
                if (!wideLayout() || lastMockH <= 0) return true;
                // Keep the existing wide-screen fit, with a minimum readable preview height.
                if (lastWidth != scroll.getWidth() || lastHeight != view - dockSpace) {
                    lastWidth = scroll.getWidth(); lastHeight = view - dockSpace; tries = 0;
                }
                int want = Math.max(dp(150), Math.min(dp(560), lastMockH + free - dp(12)));
                if (want == lastMockH || tries >= 2 || want == mockFitH) return true;
                tries++;
                mockFitH = want;
                refreshMock();
                return false;
            }
        };
        scroll.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                v.getViewTreeObserver().addOnPreDrawListener(fit);
            }
            @Override public void onViewDetachedFromWindow(View v) {
                v.getViewTreeObserver().removeOnPreDrawListener(fit);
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
    private ScreenPreview preview;

    void stopOpening(){
        if(preview!=null)preview.pause();
    }

    private void openScreenPreview(String screen){
        if(preview!=null)return;
        preview=new ScreenPreview(this,null,prefs.getBoolean("mock_icons",false),null,null,null);
        preview.show(screen,false);
    }
    boolean backFromPreview(){
        if(preview==null)return false;
        preview.back();
        return true;
    }
    void releasePreview(){
        if(preview!=null)preview.close();
    }
    void previewClosed(){
        preview=null;
        // Applying a wallpaper refreshes the mock separately. Closing a preview keeps its live views.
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


    FrameLayout mockHolder;

    /** Обновить только макет (после смены обоев) — без пересборки всей страницы. */
    void refreshMock() {
        if (mockHolder == null || !mockHolder.isAttachedToWindow()) { build(); return; }
        View fresh = foldMock();
        mockHolder.removeAllViews();
        mockHolder.addView(fresh);
    }

    Lib.Item stepWallpaper(int dir,String screen,String id){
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
        return effectPager(pages,prefs.getInt("qfx_page",0),6,
                page->prefs.edit().putInt("qfx_page",page).apply());
    }

    View effectPager(java.util.List<View> pages, int initial, int dotGap, java.util.function.IntConsumer onPage) {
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
            if (i > 0) l.topMargin = dp(dotGap);
            dots.addView(d, l);
            dv[i] = d;
        }
        if (n > 1) wrap.addView(dots, new LinearLayout.LayoutParams(dp(10), -2));
        int[] cur = {Math.max(0, Math.min(n - 1, initial))};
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
                    onPage.accept(cur[0]);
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
