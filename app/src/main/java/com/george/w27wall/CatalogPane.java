package com.george.w27wall;

import android.app.Activity;
import android.graphics.Color;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Каталог — вкладка нижней панели: наша подборка, поиск по Wallhaven и Pixabay
 * (бесконечная лента + фильтры) и ИИ-генератор. Создаётся один раз и помнит, где вы остановились.
 */
final class CatalogPane extends FrameLayout {

    /** Что умеет главное окно: принять скачанный файл в «Мои обои» или сразу открыть «Применить». */
    interface Host {
        void importFile(String token, boolean apply, String name, String tag);
        /** Выбрать картинку из галереи (для «Изменить фото» и «Видео из фото»). */
        void pickImage(java.util.function.Consumer<android.net.Uri> done);
        /** Открыть сохранённые обои: apply — сразу экран «Применить», иначе только сообщить, что сохранены. */
        void openItem(String id, boolean apply);
    }

    private final Activity a;
    private final Host host;
    private LinearLayout col;
    private ScrollView scroll;
    private final int side;

    /** Ширина, доступная для ленты: экран минус реальные боковые отступы (на раскрытом они шире). */
    private int gridW() {
        int w = col != null && col.getWidth() > 0 ? col.getWidth() - col.getPaddingLeft() - col.getPaddingRight()
                : getResources().getDisplayMetrics().widthPixels - 2 * side;
        return Math.max(Glass.dp(a, 200), w);
    }

    CatalogPane(Activity act, Host host, int side) {
        super(act);
        this.a = act;
        this.host = host;
        this.side = side;
        root = this;
        // Листание вкладок должно работать и когда палец начинает жест на картинке —
        // поэтому горизонтальный жест перехватываем ещё до того, как его заберёт плитка
        scroll = new ScrollView(act) {
            @Override public boolean onInterceptTouchEvent(android.view.MotionEvent e) {
                int act0 = e.getActionMasked();
                if (act0 == android.view.MotionEvent.ACTION_DOWN || act0 == android.view.MotionEvent.ACTION_MOVE) {
                    if (pageSwipe(e)) return true;
                }
                return super.onInterceptTouchEvent(e);
            }
        };
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(side, Glass.dp(act, 20), side, Glass.dp(act, 130));
        // при перелистывании страница едет через весь экран, а не обрезается у боковых отступов
        col.setClipToPadding(false);
        col.setClipChildren(false);
        scroll.addView(col);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> onScrolled());

        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Glass.title(a, L.t("Каталог"), 34));
        head.addView(titles);
        col.addView(head);

        // Источник: наша подборка, большие библиотеки или ИИ
        LinearLayout tabs = new LinearLayout(a);
        tabs.setPadding(Glass.dp(a, 4), Glass.dp(a, 4), Glass.dp(a, 4), Glass.dp(a, 4));
        // «Подборка» убрана — её роль выполняет «Подборка дня» в «Моих обоях».
        // Wallhaven-каталог — только для разработчика (Диагностика → «Источники для разработчика»):
        // у сайта нет прав на картинки, в версии для всех он открывается как сайт во «В интернете».
        boolean dev = Store.prefs(a).getBoolean(Store.DEV_SOURCES, false);
        java.util.List<String> nl = new java.util.ArrayList<>();
        java.util.List<Integer> il = new java.util.ArrayList<>();
        nl.add("Fold Flow"); il.add(8);
        if (dev) { nl.add("Wallhaven"); il.add(1); }
        nl.add("Pixabay"); il.add(2);
        nl.add(L.t("Интернет")); il.add(7);
        nl.add(L.t("ИИ")); il.add(3);
        String[] names = nl.toArray(new String[0]);
        final int[] ids = new int[il.size()];
        for (int i = 0; i < ids.length; i++) ids[i] = il.get(i);
        tabIds = ids;
        TextView[] tv = new TextView[names.length];
        tabViews = tv;
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = Glass.text(a, names[i], 13, Glass.TEXT_2, false);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(Glass.dp(a, 10), Glass.dp(a, 11), Glass.dp(a, 10), Glass.dp(a, 11));
            t.setOnClickListener(v -> {
                selectTab(ids[idx]);
            });
            tv[i] = t;
            tabs.addView(t, new LinearLayout.LayoutParams(-2, -2, 1f));   // если всё влезает — делят ширину поровну
        }
        tv[0].setTextColor(Glass.WHITE);
        tv[0].setBackground(Glass.chrome(a, Glass.dp(a, 20), true));
        // вкладок много — полоса листается вбок; выбранная подкручивается в видимую часть
        // Капсула — сама полоса (всегда во всю ширину, со скруглением); вкладки листаются внутри неё,
        // у краёв мягко гаснут — видно, что дальше есть ещё
        tabStrip = new android.widget.HorizontalScrollView(a);
        tabStrip.setHorizontalScrollBarEnabled(false);
        tabStrip.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabStrip.setFillViewport(true);
        tabStrip.setBackground(Glass.chrome(a, Glass.dp(a, 24), false));
        Glass.roundClip(tabStrip, Glass.dp(a, 24));
        tabStrip.setHorizontalFadingEdgeEnabled(true);
        tabStrip.setFadingEdgeLength(Glass.dp(a, 28));
        tabStrip.addView(tabs, new FrameLayout.LayoutParams(-2, -2));
        col.addView(tabStrip, lp(18));
        hScrolls.add(tabStrip);

        body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        col.addView(body, lp(4));

        fWh = Filters.wallhaven(); fWh.load(a);
        fPxi = Filters.pixabayPhotos(); fPxi.load(a);
        fPxv = Filters.pixabayVideos(); fPxv.load(a);
        // Кнопка «наверх»: прячется, пока листаем, и появляется через секунду после остановки
        upBtn = Glass.circleOnPhoto(a, R.drawable.ic_up, 48);
        upBtn.setVisibility(View.INVISIBLE);
        upBtn.setAlpha(0f);
        upBtn.setTranslationY(Glass.dp(a, 16));
        upBtn.setOnClickListener(v -> {
            scroll.smoothScrollTo(0, 0);
            setOverlays(false);
        });
        glass(upBtn, true);                                // тёмный полупрозрачный круг, как поле поиска, без обводки
        root.addView(upBtn, new FrameLayout.LayoutParams(Glass.dp(a, 48), Glass.dp(a, 48), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        placeOverlays();

        source = -1;
        setupPullToRefresh();
        // после складывания/раскрытия экран пересоздаётся — возвращаемся в ту же вкладку, а не в первую
        int first = ids[0];
        for (int id : ids) if (id == lastSource) first = id;
        if (first != ids[0]) highlightTab(first);
        showSource(first);
    }

    private FrameLayout root;
    private View upBtn;
    private LinearLayout floatBar;
    private View searchRow;
    private int topInset, bottomInset, prevY;

    /** Отступы под системные панели и нижнюю панель вкладок. */
    void setInsets(int top, int bottom) {
        topInset = top;
        bottomInset = bottom;
        scroll.setPadding(0, top, 0, bottom);
        placeOverlays();
    }

    private void placeOverlays() {
        if (upBtn != null) {
            // По центру, над нижней панелью — на обоих экранах
            FrameLayout.LayoutParams ul = (FrameLayout.LayoutParams) upBtn.getLayoutParams();
            int dockH = Glass.dp(a, 64);
            ul.rightMargin = 0;
            ul.bottomMargin = bottomInset + Glass.dp(a, 14) + dockH + Glass.dp(a, 12);
            upBtn.setLayoutParams(ul);
        }
        if (floatBar != null) {
            FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) floatBar.getLayoutParams();
            l.topMargin = topInset + Glass.dp(a, 8);
            floatBar.setLayoutParams(l);
        }
        if (upBtn != null) upBtn.requestLayout();
    }

    /** Полупрозрачный фон: картинки под кнопками и поиском остаются видны. */
    private void glass(View v, boolean circle) {
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        if (circle) g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        else g.setCornerRadius(Glass.dp(a, 30));
        g.setColor(0xCC111113);
        if (v != upBtn) g.setStroke(Glass.dp(a, 1.2f), 0x8CFFFFFF);   // у кнопки «наверх» — без обводки
        v.setBackground(g);
        if (v == floatBar) v.setElevation(Glass.dp(a, 10));
    }

    /**
     * Кнопка «наверх» и плавающий поиск живут по одному правилу и с одной анимацией:
     * тянешь ленту вверх или останавливаешься — появляются вместе, листаешь вниз — вместе прячутся.
     */
    private boolean overlaysShown;
    private final Runnable idleShow = () -> { if (scroll.getScrollY() > overlayThreshold()) setOverlays(true); };

    private int overlayThreshold() {
        return searchRow != null ? topIn(searchRow) + searchRow.getHeight() : scroll.getHeight() / 2;
    }

    private void setOverlays(boolean show) {
        if (show == overlaysShown) return;
        overlaysShown = show;
        int shift = Glass.dp(a, 16);
        android.view.animation.Interpolator in = new android.view.animation.DecelerateInterpolator(1.6f);
        for (View v : new View[]{upBtn, floatBar}) {
            if (v == null) continue;
            v.animate().cancel();
            int dir = v == upBtn ? 1 : -1;
            if (show) {
                v.setVisibility(View.VISIBLE);
                v.animate().alpha(1f).translationY(0).setDuration(200).setInterpolator(in).start();
            } else {
                v.animate().alpha(0f).translationY(dir * shift).setDuration(200).setInterpolator(in)
                        .withEndAction(() -> { if (!overlaysShown) v.setVisibility(View.INVISIBLE); }).start();
            }
        }
    }

    private LinearLayout body;
    private int source;
    private static int lastSource = -1;          // последняя открытая вкладка — живёт, пока жив процесс
    private TextView[] tabViews;

    /** Открыть вкладку каталога (0 подборка, 1 Wallhaven, 2 Pixabay, 3 ИИ). */
    private int[] tabIds;

    void selectTab(int id) {
        if (tabViews == null || id == source) return;
        if (source < 1 || body == null || getWidth() == 0) { highlightTab(id); showSource(id); return; }
        int from = 0, to = 0;
        for (int j = 0; j < tabIds.length; j++) { if (tabIds[j] == source) from = j; if (tabIds[j] == id) to = j; }
        turnPage(id, to > from ? 1 : -1);                 // нажатие на вкладку — тоже как перелистывание
    }

    private int knownPages = 1;

    // ---------- «потянуть вниз, чтобы обновить» ----------

    private View ptr;                      // кружок с иконкой обновления
    private float ptrStartY = -1, ptrPull;
    private boolean ptrActive;

    private void setupPullToRefresh() {
        FrameLayout ring = Glass.circleOnPhoto(a, R.drawable.ic_refresh, 44);
        ring.setContentDescription(L.t("Обновить"));
        ring.setAlpha(0f);
        root.addView(ring, new FrameLayout.LayoutParams(Glass.dp(a, 44), Glass.dp(a, 44), android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL));
        ptr = ring;
        int max = Glass.dp(a, 120), trigger = Glass.dp(a, 80);
        scroll.setOnTouchListener((v, e) -> {
            if (pageSwipe(e)) return true;                            // листаем вкладки, как страницы
            if (source == 8 || source == 3 || source == 7 || source < 1) return false;   // для ИИ и «В интернете» «обновить» не нужно
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    ptrStartY = scroll.getScrollY() == 0 ? e.getRawY() : -1;
                    ptrPull = 0;
                    ptrActive = false;
                    return false;
                case android.view.MotionEvent.ACTION_MOVE:
                    if (ptrStartY < 0) {
                        if (scroll.getScrollY() == 0) ptrStartY = e.getRawY();
                        return false;
                    }
                    float dy = e.getRawY() - ptrStartY;
                    if (dy <= 0 || scroll.getScrollY() > 0) {
                        if (ptrActive) resetPtr();
                        ptrActive = false;
                        return false;
                    }
                    ptrActive = true;
                    ptrPull = Math.min(max, dy * 0.5f);
                    ptr.setTranslationY(topInset + ptrPull - Glass.dp(a, 30));
                    ptr.setAlpha(Math.min(1f, ptrPull / trigger));
                    ptr.setRotation(ptrPull * 3);
                    float sc = 0.6f + 0.4f * Math.min(1f, ptrPull / trigger);
                    ptr.setScaleX(sc);
                    ptr.setScaleY(sc);
                    return true;                                      // пока тянем — список не прокручиваем
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    boolean go = ptrActive && ptrPull >= trigger;
                    ptrStartY = -1;
                    if (!ptrActive) return false;
                    ptrActive = false;
                    if (go) {
                        v.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM);
                        ptr.animate().translationY(topInset + Glass.dp(a, 40)).rotationBy(360).setDuration(500).start();
                        newSearch(true);
                        ptr.postDelayed(this::resetPtr, 700);
                    } else resetPtr();
                    return true;
            }
            return false;
        });
    }

    // ---------- листание вкладок пальцем ----------

    private float swX, swY;
    private boolean swH, swBlocked;
    private android.view.VelocityTracker swVel;

    /** Горизонтальный жест: лента едет за пальцем; отпустил дальше четверти экрана — соседняя вкладка. */
    /** Ряды, которые сами листаются вбок (вкладки, выбор сайта): свайп по ним не должен перелистывать разделы. */
    private final java.util.List<View> hScrolls = new java.util.ArrayList<>();

    private boolean inHScroll(float x, float y) {
        int[] l = new int[2];
        for (View v : hScrolls) {
            if (!v.isShown() || !(v.canScrollHorizontally(1) || v.canScrollHorizontally(-1))) continue;
            v.getLocationOnScreen(l);
            if (x >= l[0] && x <= l[0] + v.getWidth() && y >= l[1] && y <= l[1] + v.getHeight()) return true;
        }
        return false;
    }

    private boolean pageSwipe(android.view.MotionEvent e) {
        int W = getWidth();
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                swX = e.getRawX(); swY = e.getRawY(); swH = false; swBlocked = inHScroll(e.getRawX(), e.getRawY());
                if (swVel != null) swVel.recycle();
                swVel = android.view.VelocityTracker.obtain();
                swVel.addMovement(e);
                return false;
            case android.view.MotionEvent.ACTION_MOVE: {
                if (swVel != null) swVel.addMovement(e);
                float dx = e.getRawX() - swX, dy = e.getRawY() - swY;
                if (!swH && !swBlocked) {
                    if (Math.abs(dy) > Glass.dp(a, 14) && Math.abs(dy) > Math.abs(dx)) swBlocked = true;    // это прокрутка
                    else if (Math.abs(dx) > Glass.dp(a, 14) && Math.abs(dx) > Math.abs(dy) * 1.2f && neighbour(dx < 0 ? 1 : -1) >= 0) {
                        swH = true;
                        swX = e.getRawX() - (dx > 0 ? Glass.dp(a, 14) : -Glass.dp(a, 14));
                    }
                }
                if (!swH) return false;
                float t = e.getRawX() - swX;
                if (neighbour(t < 0 ? 1 : -1) < 0) t *= 0.25f;                          // у края — упругое сопротивление
                body.setTranslationX(t);              // только сдвиг: прозрачность длинной ленты и давала подтормаживания
                return true;
            }
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL: {
                if (!swH) return false;
                swH = false;
                float t = body.getTranslationX();
                float vx = 0;
                if (swVel != null) { swVel.computeCurrentVelocity(1000); vx = swVel.getXVelocity(); }
                int dir = t < 0 ? 1 : -1;
                int to = neighbour(dir);
                boolean go = to >= 0 && (Math.abs(t) > W * 0.22f || (Math.abs(vx) > 900 && Math.signum(vx) == Math.signum(t)));
                if (go) turnPage(to, dir);
                else body.animate().translationX(0).setDuration(220)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
                return true;
            }
        }
        return false;
    }

    /** Вкладка справа (dir=1) или слева (dir=-1), либо -1, если её нет. */
    private int neighbour(int dir) {
        if (tabIds == null) return -1;
        int pos = 0;
        for (int j = 0; j < tabIds.length; j++) if (tabIds[j] == source) pos = j;
        int to = pos + dir;
        return to < 0 || to >= tabIds.length ? -1 : tabIds[to];
    }

    /** Перелистнуть: текущая уезжает, новая выезжает с другой стороны. */
    private ImageView pageShot;

    /**
     * Перелистывание разделов. Старая страница — её снимок — уезжает, а новая уже собрана и въезжает
     * рядом с ней, одним общим движением (как страницы в книге). Раньше старая сначала уезжала,
     * потом на пустом месте собиралась новая и только потом выезжала — отсюда рывок и пауза.
     */
    private void turnPage(int id, int dir) {
        int W = getWidth();
        scroll.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        highlightTab(id);
        float start = body.getTranslationX();
        body.animate().cancel();
        if (pageShot != null) { pageShot.animate().cancel(); root.removeView(pageShot); pageShot = null; }
        ImageView shot = snapshotBody();
        if (shot != null) {
            shot.setTranslationX(start);
            pageShot = shot;
        }
        showSource(id);                                         // новая страница собирается сразу, за краем экрана
        body.setTranslationX(start + dir * W);
        android.view.animation.Interpolator ip = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
        int dur = 340;
        if (shot != null)
            shot.animate().translationX(-dir * W).setDuration(dur).setInterpolator(ip)
                    .withEndAction(() -> { root.removeView(shot); if (pageShot == shot) pageShot = null; }).start();
        body.animate().translationX(0).setDuration(dur).setInterpolator(ip).start();
    }

    /** Снимок видимой части страницы раздела — он и уезжает при перелистывании. */
    private ImageView snapshotBody() {
        try {
            int bw = body.getWidth();
            if (bw == 0 || scroll.getHeight() == 0) return null;
            int bodyTop = col.getTop() + body.getTop() - scroll.getScrollY();      // верх страницы относительно окна прокрутки
            int y0 = Math.max(0, -bodyTop);                                        // сколько страницы ушло вверх за край
            int vis = Math.min(bodyTop + body.getHeight(), scroll.getHeight()) - Math.max(0, bodyTop);
            if (vis <= 0) return null;
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(bw, vis, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(b);
            c.translate(0, -y0);
            body.draw(c);
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(b);
            FrameLayout.LayoutParams l = new FrameLayout.LayoutParams(bw, vis, Gravity.TOP | Gravity.START);
            l.leftMargin = col.getLeft() + body.getLeft();
            l.topMargin = Math.max(0, bodyTop) + scroll.getTop();
            root.addView(iv, 1, l);                         // над лентой, но под кнопками и поиском
            return iv;
        } catch (Throwable e) { return null; }
    }

    private android.widget.HorizontalScrollView tabStrip;

    private void highlightTab(int id) {
        for (int j = 0; j < tabViews.length; j++) {
            tabViews[j].setTextColor(tabIds[j] == id ? Glass.WHITE : Glass.TEXT_2);
            tabViews[j].setBackground(tabIds[j] == id ? Glass.chrome(a, Glass.dp(a, 20), true) : null);
            if (tabIds[j] == id && tabStrip != null) {
                View t = tabViews[j];
                tabStrip.post(() -> tabStrip.smoothScrollTo(Math.max(0, t.getLeft() - (tabStrip.getWidth() - t.getWidth()) / 2), 0));
            }
        }
    }

    private void resetPtr() {
        if (ptr == null) return;
        ptr.animate().translationY(topInset - Glass.dp(a, 60)).alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(220).start();
    }

    private static final class FeedState {
        String query="", anchor="";
        boolean video=true, more;
        int page,y;
        final List<Sources.Hit> hits=new ArrayList<>();
    }
    private static final java.util.Map<Integer,FeedState> feeds=new java.util.HashMap<>();
    private FeedState memory(){return feeds.computeIfAbsent(source,n->new FeedState());}
    private final List<View> anchorViews=new ArrayList<>();
    private void rememberPosition(){
        if(source<1 || !isAttachedToWindow())return;
        FeedState state=memory();
        state.y=scroll.getScrollY();
        state.anchor="";
        if(state.y<Glass.dp(a,100))return;
        for(View v:anchorViews)if(topIn(v)+v.getHeight()>state.y){
            state.anchor=String.valueOf(v.getTag());break;
        }
    }
    private void restorePosition(){
        int ticket=gen;
        final int y=memory().y;
        final String tag=memory().anchor;
        if(y==0&&tag.isEmpty())return;
        body.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            public void onLayoutChange(View view,int l,int t,int r,int b,int x,int w,int h,int z){
                view.removeOnLayoutChangeListener(this);
                if(ticket!=gen)return;
                View row=tag.isEmpty()?null:body.findViewWithTag(tag);
                scroll.scrollTo(0,row==null?y:Math.max(0,topIn(row)-Glass.dp(a,8)));
            }
        });
    }
    void savePosition(){rememberPosition();}
    private void paintFilters(int count){
        for(Glass.RingBorder ring:new Glass.RingBorder[]{filterRing,floatRing})if(ring!=null){
            ring.setAlpha(count>0?1f:0f);
            if(ring.getParent() instanceof View v){
                v.setSelected(count>0);
                v.setContentDescription(L.t("Фильтры")+(count>0?" · "+count:""));
            }
        }
    }
    private void showCollection(){
        LibraryPart owner=(LibraryPart)a;
        int ticket=gen;
        LinearLayout wrap=new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        body.addView(wrap,lp(14));
        java.util.function.Consumer<List<Collection.Pair>> layout=allPairs->{
            List<Collection.Pair> list=Collection.cards(allPairs);
            if(ticket!=gen||a.isFinishing()||a.isDestroyed())return;
            if(wrap.getChildCount()>0 && !anchorViews.isEmpty())rememberPosition();
            wrap.removeAllViews();anchorViews.clear();
            if(list.isEmpty()){
                wrap.addView(Glass.text(a,Net.online(a)?L.t("Не удалось загрузить"):Net.offlineText(),14,Glass.TEXT_2,false));
                TextView retry=Glass.pill(a,L.t("Повторить"),true);
                retry.setOnClickListener(v->showSource(8));
                wrap.addView(retry,lp(10));return;
            }
            List<Collection.Pair> latest=new ArrayList<>(list);
            latest.sort(java.util.Comparator.comparingInt(p->p.order));
            if(latest.size()>3)latest.subList(3,latest.size()).clear();
            showcaseGroup(wrap,L.t("Новинки"),latest,owner);
            java.util.Set<String> known=new java.util.HashSet<>();
            for(Lib.Item it:Lib.all(a)) if(it.kept||it.ready)known.add(it.origin);
            List<Collection.Pair> suggested=new ArrayList<>();
            for(Collection.Pair p:list)if(!latest.contains(p)&&!known.contains(Collection.origin(a,p))
                    && p.colors.stream().noneMatch(v -> known.contains(Collection.origin(a,v))))suggested.add(p);
            if(!suggested.isEmpty()){
                java.util.Collections.rotate(suggested,java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR));
                showcaseGroup(wrap,L.t("Рекомендуемое"),suggested.subList(0,Math.min(3,suggested.size())),owner);
            }
            LinearLayout all=owner.section(L.t("Вся коллекция"),String.valueOf(list.size()),
                    ()->owner.openSub("catalog_all"));
            int columns=gridW()>=Glass.dp(a,580)?4:2;
            int width=(gridW()-Glass.dp(a,28)-Glass.dp(a,10)*(columns-1))/columns;
            int height=Math.round(width*(Store.foldable(a)?.74f:1.75f));
            List<Collection.Pair> sample=new ArrayList<>(list);
            List<Collection.Pair> shown=suggested.subList(0,Math.min(3,suggested.size()));
            sample.sort(java.util.Comparator.comparingInt(p->latest.contains(p)||shown.contains(p)?1:0));
            List<View> cells=new ArrayList<>();
            for(Collection.Pair pair:sample.subList(0,Math.min(columns,sample.size()))){
                View cell=owner.collectionCell(pair,height,true);
                cell.setTag("all:"+pair.id);
                anchorViews.add(cell);
                cells.add(cell);
            }
            all.addView(owner.cellRow(cells,columns),lp(10));
            wrap.addView(all,lp(16));
            restorePosition();
        };
        List<Collection.Pair> initial=Collection.cached(a);
        if(!initial.isEmpty())layout.accept(initial);
        else wrap.addView(Glass.text(a,L.t("Загружаем…"),14,Glass.TEXT_2,false));
        Bg.run(()->{
            List<Collection.Pair> fresh=Collection.load(a);
            if(initial.isEmpty()||(!fresh.isEmpty()&&fresh!=initial))a.runOnUiThread(()->layout.accept(fresh));
        });
    }
    private void showcaseGroup(LinearLayout wrap,String title,List<Collection.Pair> list,LibraryPart owner){
        boolean single=!Store.foldable(a);
        int width=gridW(),gap=Glass.dp(a,10);
        int n=width>=Glass.dp(a,580)?3:single?2:1;
        wrap.addView(Glass.title(a,title,20),lp(16));
        if(n<3&&list.size()<=3){
            android.widget.HorizontalScrollView strip=new android.widget.HorizontalScrollView(a);
            strip.setHorizontalScrollBarEnabled(false);
            LinearLayout row=new LinearLayout(a);
            int card=Math.round(width*(single?.42f:.76f));
            int h=Math.round(card*(single?1.78f:.75f));
            for(Collection.Pair p:list){
                View v=owner.collectionCell(p,h);
                v.setTag("set:"+title+":"+p.id);
                anchorViews.add(v);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(card,-2);
                lp.rightMargin=gap;row.addView(v,lp);
            }
            strip.addView(row);wrap.addView(strip,lp(12));
            hScrolls.removeIf(v->v!=tabStrip && v.getParent()!=wrap);
            hScrolls.add(strip);return;
        }
        int w=(width-gap*(n-1))/n;
        int h=single?Math.round(w*1.78f):Math.round(w*700f/948f)+Glass.dp(a,6);
        for(int i=0;i<list.size();i+=n){
            List<View> row=new ArrayList<>();
            for(int j=i;j<Math.min(i+n,list.size());j++){
                Collection.Pair p=list.get(j);
                View v=owner.collectionCell(p,h);
                v.setTag("set:"+title.split(" · ")[0]+":"+p.id);
                anchorViews.add(v);row.add(v);
            }
            wrap.addView(owner.cellRow(row,n),lp(12));
        }
    }

    private void showSource(int k) {
        if(k==1&&!Store.prefs(a).getBoolean(Store.DEV_SOURCES,false))k=8;
        displaySource(k);
    }
    private void displaySource(int k) {
        // Switching a visible tab must not move the header to a saved feed offset.
        int headerOffset=source>0 && source!=k && scroll.getScrollY()<body.getTop()
                ? scroll.getScrollY() : -1;
        if(source>=1)LibraryPart.forgetTransfer();
        rememberPosition();
        anchorViews.clear();
        W27App.ev("каталог: раздел " + k);
        source = k;
        lastSource = k;
        gen++;
        body.removeAllViews();
        results = null;
        cells.clear();
        if(headerOffset>=0){
            FeedState target=memory();
            target.y=headerOffset;
            target.anchor="";
        }else scroll.scrollTo(0,0);
        if (floatBar != null) { root.removeView(floatBar); floatBar = null; }
        overlaysShown = true;
        setOverlays(false);
        searchRow = null;
        filterRing=floatRing=null;
        hScrolls.removeIf(v->v!=tabStrip);
        if(k==8){showCollection();return;}
        if (k == 3) { showAi(); return; }
        if (k == 7) { showWeb(); return; }
        if (k == 2 && Store.prefs(a).getString("pixabay_key", "").isEmpty()) { askPixabayKey(); return; }

        // Строка поиска: поле, кнопка «Найти», кнопка «Фильтры» со счётчиком
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        EditText q = new EditText(a);
        q.setSingleLine(true);
        q.setHint(k == 1 ? L.t("Поиск: ocean, space, minimal") : k == 4 ? L.t("Поиск: landscape, flowers, sea, Monet")
                : k == 5 ? L.t("Поиск: nebula, galaxy, Earth, Mars") : k == 6 ? L.t("Поиск: mountains, forest, night sky")
                : L.t("Поиск: ocean, abstract, night city"));
        q.setTextColor(Glass.WHITE);
        q.setHintTextColor(Glass.TEXT_3);
        q.setTextSize(15);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        q.setPadding(Glass.dp(a, 18), Glass.dp(a, 12), Glass.dp(a, 4), Glass.dp(a, 12));
        q.setBackground(null);
        row.setBackground(Glass.chrome(a, Glass.dp(a, 24), false));
        row.setPadding(0, 0, Glass.dp(a, 4), 0);
        row.addView(q, new LinearLayout.LayoutParams(0, -2, 1f));
        View go = Glass.circle(a, R.drawable.ic_search, 44);
        FrameLayout filt = Glass.circle(a, R.drawable.ic_sliders, 44);
        filterRing=new Glass.RingBorder(a,Glass.dp(a,22));
        filt.addView(filterRing,new FrameLayout.LayoutParams(-1,-1));
        row.addView(filt);
        row.addView(go);                                   // поиск — в самом поле, справа
        if (k >= 4) filt.setVisibility(View.GONE);       // у музея, NASA и открытых фото — только поиск
        body.addView(row, lp(14));
        searchRow = row;

        floatBar = new LinearLayout(a);
        floatBar.setGravity(Gravity.CENTER_VERTICAL);
        floatBar.setPadding(Glass.dp(a, 6), Glass.dp(a, 6), Glass.dp(a, 6), Glass.dp(a, 6));
        glass(floatBar, false);
        EditText fq = new EditText(a);
        fq.setSingleLine(true);
        fq.setHint(q.getHint());
        fq.setTextColor(Glass.WHITE);
        fq.setHintTextColor(Glass.TEXT_3);
        fq.setTextSize(15);
        fq.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        fq.setPadding(Glass.dp(a, 14), Glass.dp(a, 10), Glass.dp(a, 14), Glass.dp(a, 10));
        fq.setBackground(null);
        floatBar.addView(fq, new LinearLayout.LayoutParams(0, -2, 1f));
        View fgo = Glass.circle(a, R.drawable.ic_search, 42);
        floatBar.addView(fgo);
        FrameLayout ffilt = Glass.circle(a, R.drawable.ic_sliders, 42);
        ((LinearLayout.LayoutParams) ffilt.getLayoutParams()).leftMargin = Glass.dp(a, 6);
        floatRing=new Glass.RingBorder(a,Glass.dp(a,21));
        ffilt.addView(floatRing,new FrameLayout.LayoutParams(-1,-1));
        floatBar.addView(ffilt);
        if (k >= 4) ffilt.setVisibility(View.GONE);
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        fl.leftMargin = fl.rightMargin = Glass.dp(a, 14);
        root.addView(floatBar, fl);
        floatBar.setVisibility(View.INVISIBLE);
        floatBar.setAlpha(0f);
        floatBar.setTranslationY(-Glass.dp(a, 16));
        placeOverlays();
        // Оба поля поиска показывают одно и то же
        boolean[] sync = {false};
        for (EditText[] pair : new EditText[][]{{q, fq}, {fq, q}}) {
            pair[0].addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
                public void onTextChanged(CharSequence s, int a, int b, int c) { }
                public void afterTextChanged(android.text.Editable e) {
                    if (sync[0]) return;
                    sync[0] = true;
                    if (!pair[1].getText().toString().equals(e.toString())) pair[1].setText(e.toString());
                    sync[0] = false;
                }
            });
        }

        FeedState savedFeed=memory();
        query=savedFeed.query;
        q.setText(query);
        videos=k==2&&savedFeed.video;
        if (k == 2) {
            LinearLayout kind = new LinearLayout(a);
            kind.setPadding(Glass.dp(a, 4), Glass.dp(a, 4), Glass.dp(a, 4), Glass.dp(a, 4));
            kind.setBackground(Glass.chrome(a, Glass.dp(a, 22), false));
            TextView v1 = Glass.text(a, L.t("Видео"), 13, Glass.WHITE, false), v2 = Glass.text(a, L.t("Фото"), 13, Glass.TEXT_2, false);
            for (TextView t : new TextView[]{v1, v2}) {
                t.setGravity(Gravity.CENTER);
                t.setPadding(0, Glass.dp(a, 9), 0, Glass.dp(a, 9));
                kind.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            }
            (videos?v1:v2).setBackground(Glass.chrome(a,Glass.dp(a,18),true));
            v1.setTextColor(videos?Glass.WHITE:Glass.TEXT_2);v2.setTextColor(videos?Glass.TEXT_2:Glass.WHITE);
            v1.setOnClickListener(v -> { if (videos) return; videos = true; v1.setTextColor(Glass.WHITE); v2.setTextColor(Glass.TEXT_2);
                v1.setBackground(Glass.chrome(a, Glass.dp(a, 18), true)); v2.setBackground(null); newSearch(); });
            v2.setOnClickListener(v -> { if (!videos) return; videos = false; v2.setTextColor(Glass.WHITE); v1.setTextColor(Glass.TEXT_2);
                v2.setBackground(Glass.chrome(a, Glass.dp(a, 18), true)); v1.setBackground(null); newSearch(); });
            body.addView(kind, lp(10));
        }
        summary = Glass.text(a, "", 11, Glass.TEXT_3, false);
        summary.setPadding(Glass.dp(a, 4), Glass.dp(a, 8), 0, 0);
        body.addView(summary);
        results = new LinearLayout(a);
        results.setOrientation(LinearLayout.VERTICAL);
        body.addView(results, lp(6));
        footer = new LinearLayout(a);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setGravity(Gravity.CENTER_HORIZONTAL);
        body.addView(footer, lp(16));

        Runnable doSearch = () -> {
            query = q.getText().toString().trim();
            hideKeyboard(q);
            newSearch();
        };
        go.setOnClickListener(v -> doSearch.run());
        q.setOnEditorActionListener((v, a, e) -> { doSearch.run(); return true; });
        filt.setOnClickListener(v -> Filters.show(a, filters(), this::newSearch));
        Runnable floatSearch = () -> { hideKeyboard(fq); doSearch.run(); scroll.scrollTo(0, 0); setOverlays(false); };
        fgo.setOnClickListener(v -> floatSearch.run());
        fq.setOnEditorActionListener((v, a, e) -> { floatSearch.run(); return true; });
        ffilt.setOnClickListener(v -> Filters.show(a, filters(), () -> { newSearch(); scroll.scrollTo(0, 0); setOverlays(false); }));
        if(savedFeed.hits.isEmpty())newSearch();
        else{
            page=savedFeed.page;more=savedFeed.more;loading=false;shown=0;curRow=null;inRow=0;
            Filters.Set_ active=filters();
            summary.setText((source==1?"Wallhaven":"Pixabay")+" · "+active.summary());
            paintFilters(active.active());
            append(new ArrayList<>(savedFeed.hits));
            restorePosition();
        }
    }

    private void hideKeyboard(View v) {
        android.view.inputmethod.InputMethodManager im = a.getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (im != null) im.hideSoftInputFromWindow(v.getWindowToken(), 0);
        v.clearFocus();
    }

    // ---------- бесконечная лента ----------

    private Filters.Set_ fWh, fPxi, fPxv;
    private String query = "";
    private boolean videos;
    private int page, gen;
    private boolean loading, more;
    private LinearLayout results, footer, curRow;
    private TextView summary;
    private Glass.RingBorder filterRing,floatRing;
    private int inRow, shown;
    private int lastCheckY = Integer.MIN_VALUE;

    private static final class Cell {
        ImageView iv;
        View view;
        String url;
        boolean bound;
    }
    private final List<Cell> cells = new ArrayList<>();

    private final Filters.Set_ fNone = new Filters.Set_("flt_none_");

    private Filters.Set_ filters() {
        if (source >= 4) return fNone;
        return source == 1 ? fWh : videos ? fPxv : fPxi;
    }

    private void newSearch() { newSearch(false); }

    /** shuffle — «потянуть, чтобы обновить»: та же выдача, но с другой, случайной страницы. */
    private void newSearch(boolean shuffle) {
        if (results == null) return;
        gen++;
        FeedState state=memory();
        state.query=query;state.video=videos;state.hits.clear();state.y=0;state.anchor="";
        anchorViews.clear();
        page = shuffle && knownPages > 1 ? (int) (Math.random() * Math.min(knownPages, 30)) : 0;
        if (!shuffle) knownPages = 1;
        more = true;
        loading = false;
        shown = 0;
        curRow = null;
        inRow = 0;
        cells.clear();
        results.removeAllViews();
        Filters.Set_ f = filters();
        int n = f.active();
        paintFilters(n);
        String credit = source == 1 ? L.t("Wallhaven · только безопасный контент")
                : source == 4 ? L.t("Art Institute of Chicago · картины в общественном достоянии")
                : source == 5 ? L.t("NASA · снимки космоса и Земли")
                : source == 6 ? L.t("Openverse · фото под открытыми лицензиями, у каждого — автор и лицензия")
                : "Pixabay";
        String s = f.summary();
        summary.setText(s.isEmpty() ? credit : credit + " · " + s);
        loadMore();
    }

    private void loadMore() {
        if (loading || !more || results == null) return;
        loading = true;
        footerText(L.t("Загружаем…"));
        int my = gen, src = source, next = page + 1;
        boolean vid = videos;
        String q = query;
        Filters.Set_ f = filters();
        Bg.run(() -> {
            Sources.Page p = null;
            String err = null;
            try {
                p = src == 1 ? Sources.wallhaven(q, next, f)
                        : src == 4 ? Sources.art(q, next)
                        : src == 5 ? Sources.nasa(q, next)
                        : src == 6 ? Sources.openverse(q, next)
                        : Sources.pixabay(Store.prefs(a).getString("pixabay_key", ""), q, vid, next, f);
            } catch (Throwable e) { err = e.getMessage(); }
            Sources.Page fp = p;
            String fe = err;
            a.runOnUiThread(() -> {
                if (my != gen) return;
                loading = false;
                if (fp == null) { showError(fe, src); return; }
                page = next;
                knownPages = Math.max(knownPages, fp.pages);
                more = fp.more;
                memory().hits.addAll(fp.hits);
                memory().page=page;memory().more=more;
                append(fp.hits);
                if (!more) footerText(shown == 0 ? L.t("Ничего не нашлось. Попробуйте другой запрос или сбросьте фильтры.")
                        : src == 2 ? L.t("Это всё: Pixabay показывает до 500 результатов на запрос. Уточните запрос или фильтры.")
                        : src == 6 ? L.t("Это всё: открытые фото показывают до 240 результатов на запрос. Уточните запрос.")
                        : L.t("Это всё по этому запросу."));
                else footerText("");
                scroll.post(this::checkMore);
            });
        });
    }

    private void footerText(String s) {
        footer.removeAllViews();
        if (s.isEmpty()) return;
        TextView t = Glass.text(a, s, 13, Glass.TEXT_2, false);
        t.setGravity(Gravity.CENTER);
        footer.addView(t);
    }

    private void showError(String e, int src) {
        footerText(!Net.online(a) ? Net.offlineText() : L.t("Не удалось загрузить") + (e == null ? "" : ": " + e));
        TextView again = Glass.pill(a, L.t("Повторить"), false);
        again.setOnClickListener(v -> loadMore());
        footer.addView(again, lp(10));
        if (e != null && e.contains("HTTP 4") && src == 2) {
            TextView key = Glass.pill(a, L.t("Ввести ключ Pixabay заново"), false);
            key.setOnClickListener(v -> { Store.prefs(a).edit().remove("pixabay_key").apply(); showSource(2); });
            footer.addView(key, lp(10));
        }
    }

    private int cols() {
        return gridW() / Glass.dp(a, 170) >= 3 ? 3 : 2;
    }

    private void append(List<Sources.Hit> hits) {
        int cols = cols(), gap = Glass.dp(a, 10);
        // ширина ячейки — от реальной ширины ленты, иначе на раскрытом экране третья картинка обрезалась
        int cellW = (gridW() - gap * (cols - 1)) / cols;
        int cellH = Math.round(cellW * 1.3f);
        for (Sources.Hit h : hits) {
            if (curRow == null || inRow == cols) {
                curRow = new LinearLayout(a);
                results.addView(curRow, lp(10));
                inRow = 0;
            }
            FrameLayout cell = new FrameLayout(a);
            cell.setBackground(Glass.chrome(a, Glass.dp(a, 16), false));
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Glass.roundClip(iv, Glass.dp(a, 16));
            cell.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(cellW, cellH);
            if (inRow > 0) l.leftMargin = gap;
            curRow.addView(cell, l);
            inRow++;
            shown++;
            Cell c = new Cell();
            c.iv = iv; c.view = cell; c.url = h.thumb; c.bound = true;
            cells.add(c);
            Thumbs.load(a, h.thumb, iv, cellW);
            cell.setTag("hit:"+h.id);anchorViews.add(cell);
            cell.setOnClickListener(v -> Viewer.show(a, h, () -> addHit(h), () -> addHit(h, true), h.video ? () -> {
                android.content.Intent x = new android.content.Intent(a, PreviewActivity.class);
                x.putExtra("name", h.credit);
                x.putExtra("cover_url", h.full);
                x.putExtra("inner_url", h.full);
                a.startActivity(x);
            } : null));
        }
    }

    private void onScrolled() {
        checkMore();
        int y = scroll.getScrollY();
        int dy = y - prevY;
        prevY = y;
        ui.removeCallbacks(idleShow);
        if (y <= overlayThreshold()) setOverlays(false);
        else {
            if (dy < -Glass.dp(a, 4)) setOverlays(true);
            else if (dy > Glass.dp(a, 4)) setOverlays(false);
            ui.postDelayed(idleShow, 350);
        }
        if (Math.abs(y - lastCheckY) < Glass.dp(a, 120)) return;
        lastCheckY = y;
        // Картинки далеко за экраном отпускаем, при возврате — берём из кэша. Так лента не разрастается в памяти.
        int hgt = scroll.getHeight();
        for (Cell c : cells) {
            int top = topIn(c.view);
            boolean near = top + c.view.getHeight() > y - 2 * hgt && top < y + 3 * hgt;
            if (near && !c.bound) { Thumbs.load(a, c.url, c.iv, c.view.getWidth()); c.bound = true; }
            else if (!near && c.bound) { c.iv.setTag(null); Thumbs.release(c.iv); c.bound = false; }
        }
    }

    private int topIn(View v) {
        int y = 0;
        while (v != null && v != col) {
            y += v.getTop();
            v = (View) v.getParent();
        }
        return y;
    }

    /** Подгрузить следующую страницу, когда до конца ленты осталось меньше полутора экранов. */
    private void checkMore() {
        if (results == null || loading || !more) return;
        int contentH = col.getHeight(), y = scroll.getScrollY(), h = scroll.getHeight();
        if (y + h > contentH - h * 1.5f) loadMore();
    }

    // ---------- ИИ-генератор ----------

    private final Handler ui = new Handler(Looper.getMainLooper());
    private AiPane aiPane;

    private void showAi() {
        if (aiPane == null) aiPane = new AiPane(a, host, new AiPane.Shell() {
            @Override public void rebuild() { if (source == 3) showSource(3); }
            @Override public void reveal(View v) {
                scroll.post(() -> scroll.smoothScrollTo(0, Math.max(0, topIn(v) - Glass.dp(a, 90))));
            }
            @Override public void horizontal(android.widget.HorizontalScrollView h) {
                hScrolls.removeIf(v -> v != tabStrip && !v.isAttachedToWindow());
                hScrolls.add(h);
            }
            @Override public void hideKeyboard(View v) { CatalogPane.this.hideKeyboard(v); }
        });
        aiPane.build(body);
    }

    private TextView label(String s) {
        TextView t = Glass.text(a, s.toUpperCase(), 11, Glass.TEXT_2, false);
        t.setLetterSpacing(0.16f);
        return t;
    }

    /** Группа чипов с одним выбором; выбор сразу запоминается. */
    private View chips(String[] labels, int[] sel, String pref) {
        Filters.Flow flow = new Filters.Flow(a, Glass.dp(a, 8));
        List<TextView> items = new ArrayList<>();
        if (sel[0] >= labels.length) sel[0] = 0;
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = Filters.chip(a, labels[i]);
            t.setOnClickListener(v -> {
                sel[0] = idx;
                Store.prefs(a).edit().putInt(pref, idx).apply();
                for (int j = 0; j < items.size(); j++) Filters.setOn(a, items.get(j), j == idx);
            });
            items.add(t);
            flow.addView(t);
        }
        for (int j = 0; j < items.size(); j++) Filters.setOn(a, items.get(j), j == sel[0]);
        return flow;
    }


    private void addHit(Sources.Hit h) { addHit(h, false); }

    private void addHit(Sources.Hit h, boolean apply) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout box = Glass.sheetBox(a);
        box.addView(Glass.title(a, L.t("Скачиваем…"), 20));
        TextView pct = Glass.text(a, "0%", 14, Glass.TEXT_2, false);
        pct.setPadding(0, Glass.dp(a, 8), 0, 0);
        box.addView(pct);
        d.setCancelable(false);
        Glass.showSheet(a, d, box);
        Bg.run(() -> {
            java.io.File file = null;
            String error = L.t("Не удалось скачать файл. Попробуйте ещё раз.");
            java.util.function.IntConsumer progress = p -> a.runOnUiThread(() -> pct.setText(p + "%"));
            try {
                try { file = MediaImport.download(a, h.full, progress); }
                catch (Exception ex) {
                    if (ex instanceof ImportFiles.Failure || !h.full.contains("~large.jpg")) throw ex;
                    file = MediaImport.download(a, h.full.replace("~large.jpg", "~orig.jpg"), progress);
                }
            } catch (Exception ex) {
                if (ex instanceof ImportFiles.Failure) error = MediaImport.message(ex);
            }
            java.io.File f = file;
            String failure = error;
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) { if (f != null) f.delete(); return; }
                d.dismiss();
                if (f == null) {
                    Glass.sheet(a, L.t("Не получилось"), failure, new String[]{L.t("Закрыть")}, null);
                    return;
                }
                // Дальше — в главном окне: «Мои обои» или сразу окно «Применить»
                String src = h.id.startsWith("wh_") ? "Wallhaven" : h.id.startsWith("art_") ? "Art"
                        : h.id.startsWith("nasa_") ? "NASA" : h.id.startsWith("ov_") ? "Openverse" : "Pixabay";
                // у музея, NASA и открытых фото в названии — автор/лицензия (так требует открытая лицензия)
                String nm = !src.equals("Wallhaven") && (query.isEmpty() || !src.equals("Pixabay")) ? h.credit
                        : query.isEmpty() ? src : src + " · " + query;
                host.importFile(f.getName(), apply, nm, src.toLowerCase());
            });
        });
    }

    /** Сайт для поиска: название, логотип и как из запроса сделать адрес поиска (ru — русский запрос, en — английский). */
    private static final class Engine {
        final String id, name, logo;
        final java.util.function.BiFunction<String, String, String> url;   // (ru, en) → адрес
        Engine(String id, String name, String logo, java.util.function.BiFunction<String, String, String> url) {
            this.id = id; this.name = name; this.logo = logo; this.url = url;
        }
    }

    private Engine[] engines() {
        // внутренний экран Fold почти квадратный — там не ограничиваем ориентацию, на обычном — вертикальные
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean tall = dm.heightPixels > dm.widthPixels * 1.4f;
        return new Engine[]{
                new Engine("yandex", L.t("Яндекс"), "https://yandex.ru/favicon.ico", (ru, en) ->
                        "https://yandex.ru/images/search?text=" + android.net.Uri.encode(ru + " " + L.t("обои"))
                                + "&isize=large" + (tall ? "&iorient=vertical" : "")),
                new Engine("wallhaven", "Wallhaven", "https://wallhaven.cc/favicon.ico", (ru, en) ->
                        "https://wallhaven.cc/search?q=" + android.net.Uri.encode(en)
                                + "&categories=110&purity=100&sorting=relevance&order=desc" + (tall ? "&ratios=portrait" : "")),
                new Engine("pinterest", "Pinterest", "https://www.pinterest.com/favicon.ico", (ru, en) ->
                        "https://www.pinterest.com/search/pins/?q=" + android.net.Uri.encode(en + " wallpaper")),
                new Engine("unsplash", "Unsplash", "https://unsplash.com/apple-touch-icon.png", (ru, en) ->
                        "https://unsplash.com/s/photos/" + android.net.Uri.encode(en.replace(' ', '-')) + (tall ? "?orientation=portrait" : "")),
                new Engine("reddit", "Reddit", "https://www.redditstatic.com/desktop2x/img/favicon/apple-icon-180x180.png", (ru, en) ->
                        "https://www.reddit.com/r/" + (tall ? "MobileWallpaper" : "wallpaper") + "/search/?restrict_sr=1&q=" + android.net.Uri.encode(en)),
                new Engine("abyss", "Wallpaper Abyss", "https://wall.alphacoders.com/favicon.ico", (ru, en) ->
                        "https://wall.alphacoders.com/search.php?search=" + android.net.Uri.encode(en))};
    }

    /**
     * «Интернет»: поиск обоев на обычных сайтах во встроенном браузере — картинку выбирает и ставит сам человек.
     * Сверху — поле «Какие обои ищем?», под ним выбор сайта, ниже — плитки популярных тем.
     */
    private void showWeb() {
        Engine[] en = engines();
        String saved = Store.prefs(a).getString("web_engine", "yandex");
        int[] cur = {0};
        for (int i = 0; i < en.length; i++) if (en[i].id.equals(saved)) cur[0] = i;

        // поле поиска — как во всех разделах: одно поле во всю ширину, кнопка поиска внутри
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Glass.chrome(a, Glass.dp(a, 24), false));
        row.setPadding(0, 0, Glass.dp(a, 4), 0);
        EditText q = new EditText(a);
        FeedState webState=memory();
        q.setText(webState.query);
        q.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){webState.query=s.toString();}
            public void afterTextChanged(android.text.Editable s){}
        });
        q.setSingleLine(true);
        q.setHint(L.t("Какие обои ищем?"));
        q.setTextColor(Glass.WHITE);
        q.setHintTextColor(Glass.TEXT_3);
        q.setTextSize(15);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        q.setPadding(Glass.dp(a, 18), Glass.dp(a, 12), Glass.dp(a, 4), Glass.dp(a, 12));
        q.setBackground(null);
        row.addView(q, new LinearLayout.LayoutParams(0, -2, 1f));
        View go = Glass.circle(a, R.drawable.ic_search, 44);
        row.addView(go);
        body.addView(row, lp(4));

        // «Искать на»: сайты — маленькие капсулы с логотипом; выбранный запоминается
        LinearLayout eng = new LinearLayout(a);
        eng.setGravity(Gravity.CENTER_VERTICAL);
        TextView[] names = new TextView[en.length];
        LinearLayout[] chips = new LinearLayout[en.length];
        Runnable paint = () -> {
            for (int i = 0; i < en.length; i++) {
                boolean on = i == cur[0];
                chips[i].setBackground(Glass.chrome(a, Glass.dp(a, 18), on));
                names[i].setTextColor(on ? Glass.WHITE : Glass.TEXT_2);
            }
        };
        for (int i = 0; i < en.length; i++) {
            LinearLayout c = new LinearLayout(a);
            c.setGravity(Gravity.CENTER_VERTICAL);
            c.setPadding(Glass.dp(a, 6), Glass.dp(a, 6), Glass.dp(a, 14), Glass.dp(a, 6));
            c.addView(logoDot(en[i].name, en[i].logo, 24));
            TextView n = Glass.text(a, en[i].name, 13, Glass.TEXT_2, false);
            n.setSingleLine(true);
            n.setPadding(Glass.dp(a, 8), 0, 0, 0);
            c.addView(n);
            int idx = i;
            c.setOnClickListener(v -> {
                if (cur[0] == idx) return;
                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                cur[0] = idx;
                Store.prefs(a).edit().putString("web_engine", en[idx].id).apply();
                paint.run();
            });
            chips[i] = c;
            names[i] = n;
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) cl.leftMargin = Glass.dp(a, 8);
            eng.addView(c, cl);
        }
        paint.run();
        android.widget.HorizontalScrollView es = new android.widget.HorizontalScrollView(a);
        es.setHorizontalScrollBarEnabled(false);
        es.setOverScrollMode(View.OVER_SCROLL_NEVER);
        es.setClipToPadding(false);
        es.addView(eng);
        body.addView(es, lp(12));
        hScrolls.removeIf(v -> v != tabStrip);           // прошлый ряд сайтов (страница пересобрана) больше не нужен
        hScrolls.add(es);
        es.post(() -> { View c = chips[cur[0]]; if (c.getRight() > es.getWidth()) es.scrollTo(c.getLeft() - Glass.dp(a, 8), 0); });

        Runnable search = () -> {
            String t = q.getText().toString().trim();
            if (t.isEmpty()) { q.requestFocus(); return; }
            hideKeyboard(q);
            boolean url = t.contains(".") && !t.contains(" ");
            openWeb(url ? (t.startsWith("http") ? t : "https://" + t) : en[cur[0]].url.apply(t, t));
        };
        go.setOnClickListener(v -> search.run());
        q.setOnEditorActionListener((v, ac, e) -> { search.run(); return true; });

        // популярные темы: свой цветной градиент у каждой — без чужих картинок
        TextView cap = Glass.text(a, L.t("ПОПУЛЯРНОЕ"), 11, Glass.TEXT_3, false);
        cap.setLetterSpacing(0.18f);
        cap.setPadding(Glass.dp(a, 4), Glass.dp(a, 24), 0, Glass.dp(a, 10));
        body.addView(cap);
        Object[][] themes = {
                {L.t("Неон"), "neon", new int[]{0xFFFF3D9A, 0xFF5A1BD1, 0xFF0B0612}, true},
                {L.t("Минимализм"), "minimalist", new int[]{0xFFE9E6DF, 0xFFB9B4AA, 0xFF6F6A62}, false},
                {L.t("Космос"), "space", new int[]{0xFF3A6BFF, 0xFF0B1A4D, 0xFF020208}, true},
                {L.t("Закат"), "sunset", new int[]{0xFFFFB36B, 0xFFE5527A, 0xFF3B1650}, true},
                {L.t("Природа"), "nature", new int[]{0xFFA8D79A, 0xFF2F7A4B, 0xFF0F2B1D}, true},
                {L.t("Тёмные"), "dark amoled", new int[]{0xFF6A6A76, 0xFF26262C, 0xFF050506}, true},
                {L.t("Абстракция"), "abstract", new int[]{0xFF19E3C5, 0xFF2B5BE8, 0xFF1A0B3A}, true},
                {L.t("Горы"), "mountains", new int[]{0xFFCFE3F2, 0xFF4E7392, 0xFF15212E}, true},
                {L.t("Город ночью"), "night city", new int[]{0xFFFFC14D, 0xFFB8326B, 0xFF0B0A1E}, true},
                {L.t("Океан"), "ocean", new int[]{0xFF7FE3F0, 0xFF1478A8, 0xFF041B33}, true},
                {L.t("Пастель"), "pastel", new int[]{0xFFFFD6E8, 0xFFC8D6FF, 0xFFB7EBD9}, false},
                {L.t("Аниме-пейзажи"), "anime landscape", new int[]{0xFF9AD0FF, 0xFFFF9EC7, 0xFF3D2A6E}, true}};
        int cols = gridW() / Glass.dp(a, 170) >= 3 ? 3 : 2, gap = Glass.dp(a, 10);
        int cw = (gridW() - gap * (cols - 1)) / cols, ch = Glass.dp(a, 92);
        LinearLayout line = null;
        for (int i = 0; i < themes.length; i++) {
            if (i % cols == 0) {
                line = new LinearLayout(a);
                body.addView(line, lp(i == 0 ? 0 : 10));
            }
            Object[] th = themes[i];
            String ru = (String) th[0], enq = (String) th[1];
            View tile = themeTile(ru, (int[]) th[2], (Boolean) th[3]);
            tile.setOnClickListener(v -> {
                q.setText(ru);
                q.setSelection(ru.length());
                openWeb(en[cur[0]].url.apply(ru, enq));
            });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(cw, ch);
            if (i % cols > 0) l.leftMargin = gap;
            line.addView(tile, l);
        }
        TextView note = Glass.text(a, L.t("Сайты открываются прямо в приложении: откройте картинку и нажмите «Поставить как обои». ")
                + L.t("Картинки принадлежат их авторам — ставьте их для себя."), 11, Glass.TEXT_3, false);
        note.setLineSpacing(0, 1.2f);
        note.setPadding(Glass.dp(a, 4), Glass.dp(a, 16), Glass.dp(a, 4), 0);
        body.addView(note);
    }

    /** Плитка темы: диагональный градиент, мягкий блик сверху, тонкая светлая рамка — как стекло в приложении. */
    private View themeTile(String label, int[] colors, boolean lightText) {
        FrameLayout t = new FrameLayout(a);
        int r = Glass.dp(a, 22);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR, colors);
        g.setCornerRadius(r);
        android.graphics.drawable.GradientDrawable sheen = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x2EFFFFFF, 0x00FFFFFF, 0x33000000});
        sheen.setCornerRadius(r);
        android.graphics.drawable.GradientDrawable rim = new android.graphics.drawable.GradientDrawable();
        rim.setCornerRadius(r);
        rim.setColor(0);
        rim.setStroke(Glass.dp(a, 1), 0x40FFFFFF);
        t.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{g, sheen, rim}));
        Glass.roundClip(t, r);
        TextView n = Glass.text(a, label, 16, lightText ? Glass.WHITE : 0xFF16161A, true);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (lightText) n.setShadowLayer(10, 0, 1, 0x99000000);
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM | Gravity.START);
        nl.setMargins(Glass.dp(a, 16), 0, Glass.dp(a, 12), Glass.dp(a, 14));
        t.addView(n, nl);
        Glass.press(t);
        return t;
    }

    /** Кружок с логотипом сайта; пока логотип не загрузился (или его нет) — первая буква названия. */
    private View logoDot(String name, String logo, int sizeDp) {
        FrameLayout f = new FrameLayout(a);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor(0xF2FFFFFF);
        f.setBackground(bg);
        TextView m = Glass.text(a, name.substring(0, 1), 12, 0xFF111113, true);
        m.setGravity(Gravity.CENTER);
        f.addView(m, new FrameLayout.LayoutParams(-1, -1));
        ImageView iv = new ImageView(a);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int s = Glass.dp(a, sizeDp), pad = Glass.dp(a, 4);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(-1, -1);
        il.setMargins(pad, pad, pad, pad);
        f.addView(iv, il);
        Glass.roundClip(f, s / 2);
        Thumbs.load(a, logo, iv, s);
        f.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return f;
    }

    private void openWeb(String url) {
        android.content.Intent x = new android.content.Intent(a, WebActivity.class).putExtra("url", url);
        a.startActivityForResult(x, WebActivity.REQ);
    }

    private void askPixabayKey() {
        LinearLayout c = Glass.card(a);
        c.addView(Glass.title(a, L.t("Ключ Pixabay"), 18));
        TextView t = Glass.text(a, L.t("Pixabay — миллионы бесплатных фото и видео. Нужен бесплатный ключ: войдите на pixabay.com, ")
                + L.t("откройте pixabay.com/api/docs — ключ будет на странице в разделе «Parameters» (поле key). Скопируйте и вставьте сюда."),
                13, Glass.TEXT_2, false);
        t.setLineSpacing(0, 1.2f);
        t.setPadding(0, Glass.dp(a, 6), 0, 0);
        c.addView(t);
        android.widget.EditText et = new android.widget.EditText(a);
        et.setSingleLine(true);
        et.setHint(L.t("Ключ"));
        et.setTextColor(Glass.WHITE);
        et.setHintTextColor(Glass.TEXT_3);
        et.setPadding(Glass.dp(a, 16), Glass.dp(a, 12), Glass.dp(a, 16), Glass.dp(a, 12));
        et.setBackground(Glass.chrome(a, Glass.dp(a, 20), false));
        c.addView(et, lp(14));
        LinearLayout row = new LinearLayout(a);
        TextView open = Glass.pill(a, L.t("Открыть сайт"), false);
        open.setOnClickListener(v -> a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                android.net.Uri.parse("https://pixabay.com/api/docs/"))));
        TextView save = Glass.pill(a, L.t("Сохранить"), true);
        save.setOnClickListener(v -> {
            String key = et.getText().toString().trim();
            if (key.length() < 10) { et.setError(L.t("Похоже, это не ключ")); return; }
            Store.prefs(a).edit().putString("pixabay_key", key).apply();
            showSource(2);
        });
        row.addView(open, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, -2, 1f);
        sl.leftMargin = Glass.dp(a, 10);
        row.addView(save, sl);
        c.addView(row, lp(12));
        body.addView(c, lp(14));
    }

    private LinearLayout.LayoutParams lp(int top) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
        l.topMargin = Glass.dp(a, top);
        return l;
    }
}
