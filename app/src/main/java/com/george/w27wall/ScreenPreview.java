package com.george.w27wall;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared full-screen mock-up. Browsing an item never changes the active wallpaper. */
final class ScreenPreview {
    private final Activity host;
    private final ScreensPart owner;
    private final SharedPreferences prefs;
    private final Lib.Item draftItem;
    private final String coverUrl,innerUrl;
    private boolean iconsOn;
    private final Boolean darkText;
    private LiveShot current;
    private Dialog dialog;

    ScreenPreview(Activity activity,Lib.Item item,boolean icons,Boolean dark,String coverUrl,String innerUrl){
        host=activity;
        owner=activity instanceof ScreensPart?(ScreensPart)activity:null;
        draftItem=item;
        iconsOn=icons;
        darkText=dark;
        this.coverUrl=coverUrl;
        this.innerUrl=innerUrl;
        prefs=Store.prefs(host);
    }
    private int dp(float d){return Glass.dp(host,d);}
    private void refreshMockFx(){if(owner!=null)owner.refreshMockFx();}
    boolean iconsVisible(){return iconsOn;}
    void resume(){if(current!=null&&current.canPlay())current.play();}
    void pause(){
        stopOpening();
        if(current!=null)current.stop();
    }
    void close(){
        if(dialog!=null)dialog.dismiss();else host.finish();
    }

    final java.util.WeakHashMap<View, Boolean> toolLit = new java.util.WeakHashMap<>();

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

    private Runnable dismissOpening;

    void stopOpening(){
        Runnable clear=dismissOpening;
        dismissOpening=null;
        if(clear!=null)clear.run();
    }

    private Lib.Item openingItem(String role,Lib.Item draft,boolean lock){
        if(owner==null||(draft!=null&&draft.slot(role)!=null))return draft;
        String id=prefs.getString(Store.activeKey(role),null);
        if(lock)id=prefs.getString(Store.lockKey(role),id);
        return Lib.get(host,id);
    }

    /** Keep the existing dialog, toolbar, draft and tone controls in place. */
    private void previewOpening(FrameLayout root,View frame,LiveShot shot,String screen,
                                Lib.Item draft,boolean lock,float[] adjustments,int bottom){
        if(dismissOpening!=null){stopOpening();return;}
        Lib.Item a=openingItem(Store.COVER,draft,lock),b=openingItem(Store.INNER,draft,lock);
        if(((a==null||a.cover==null)&&coverUrl==null)||((b==null||b.inner==null)&&innerUrl==null)){
            shot.play();return;
        }
        shot.freeze();
        FoldPlayer model=new FoldPlayer(host,a,b,coverUrl,innerUrl,adjustments.clone(),shot.homeUi()?2:1,shot);
        model.originalRole=screen;
        View stage=model.stage;
        float scale=frame.getScaleX();
        int width=root.getWidth()-dp(32);
        int height=Math.max(2,Math.min(root.getHeight()-dp(90)-bottom,Math.round(width/model.inner.aspect)));
        int top=dp(90)+(root.getHeight()-dp(90)-bottom-height)/2;
        // Room for perspective outside the flat panel. No rescaling on each frame.
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(width,height+2*dp(12),Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        lp.topMargin=top-dp(12);
        root.addView(stage,root.indexOfChild(frame)+1,lp);
        stage.setPivotX(width*.5f);stage.setPivotY(dp(12));
        stage.setScaleX(scale);stage.setScaleY(scale);
        stage.setOnClickListener(v->stopOpening());
        dismissOpening=()->{
            model.pause();
            stage.animate().cancel();frame.animate().cancel();
            root.removeView(stage);
            frame.setAlpha(1f);
        };
        model.onEnter=()->frame.animate().alpha(0).setDuration(260)
                .setInterpolator(new android.view.animation.PathInterpolator(.2f,0,0,1))
                .withEndAction(()->{if(coverUrl==null&&innerUrl==null)shot.stop();}).start();
        model.onError=()->{stopOpening();shot.play();};
        model.onEnd=()->{
            frame.animate().alpha(1).setDuration(300).start();
            stage.animate().alpha(0).setDuration(300).withEndAction(this::stopOpening).start();
        };
        model.play();
    }
    void show(String screen,boolean autoFold) {
        final boolean pair=Store.foldable(host)&&(owner!=null||
                (draftItem!=null&&draftItem.cover!=null&&draftItem.inner!=null)||
                (coverUrl!=null&&innerUrl!=null));
        final boolean arrows=owner!=null||pair;
        final boolean extras=owner!=null||draftItem!=null;
        SharedPreferences effects=new FxPrefs(prefs,()->screen);
        FrameLayout root = new FrameLayout(host);
        root.setBackgroundColor(0xFF000000);
        int W = host.getResources().getDisplayMetrics().widthPixels, H = host.getResources().getDisplayMetrics().heightPixels;
        int barH = dp(118), topH = dp(90);
        float asp = Store.aspect(host, screen);
        int fh = Math.max(2,H - barH - topH), fw = Math.round(fh * asp);
        if (fw > W - dp(32)) { fw = W - dp(32); fh = Math.round(fw / asp); }

        // экран в настоящих пропорциях
        FrameLayout frame = pair ? new FoldShell(host,screen) : new FrameLayout(host);
        LiveShot shot = current = new LiveShot(host);
        shot.setBackgroundColor(0xFF0A0A0C);
        if(!pair){
            frame.setBackground(Glass.chrome(host, dp(26), true));
            frame.setPadding(dp(3), dp(3), dp(3), dp(3));
            Glass.roundClip(shot, dp(23));
        }
        frame.addView(shot, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(fw, fh, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        fl.topMargin = topH+Math.max(0,H-barH-topH-fh)/2;
        root.addView(frame, fl);
        root.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,or,ob)->{
            int available=Math.max(2,b-t-topH-barH);
            int h=Math.max(2,Math.min(available,Math.round((r-l-dp(32))/asp)));
            int w=Math.round(h*asp), y=topH+(available-h)/2;
            if(fl.width!=w||fl.height!=h||fl.topMargin!=y){
                stopOpening();
                fl.width=w;fl.height=h;fl.topMargin=y;frame.setLayoutParams(fl);
            }
        });
        final Lib.Item[] trial={draftItem};
        final float[] values=Store.adjust(prefs);
        final boolean[] dirty={false};
        TextView use=Filters.chip(host,L.t("Применить"));
        use.setVisibility(View.GONE);
        boolean[] lockView = {owner!=null && owner.mockLock && prefs.contains(Store.lockKey(screen))};
        Runnable bind = () -> {
            stopOpening();
            String lockId = prefs.getString(Store.lockKey(screen), null);
            Lib.Item it=trial[0];
            if(owner!=null&&it==null)it=Lib.get(host,lockView[0]&&lockId!=null?lockId:prefs.getString(Store.activeKey(screen),null));
            if(autoFold&&it!=null)shot.bind(it,it.slot(screen),screen);
            else shot.open(it,screen,Store.COVER.equals(screen)?coverUrl:innerUrl);
            shot.applyFx(effects,iconsOn&&!lockView[0]);
            if(darkText!=null)shot.setDarkText(darkText);
            shot.setAdjust(values.clone());
        };
        bind.run();
        shot.setGestures(new LiveShot.Gestures() {
            @Override public void tap() { shot.play(); }
            @Override public void longPress() { }
        });

        // верх: закрыть, название экрана, «Рабочий стол / Блокировка»
        LinearLayout top = new LinearLayout(host);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(28), dp(16), 0);
        View close = Glass.circle(host, R.drawable.ic_close, 40);
        close.setOnClickListener(v -> {
            if (dialog != null) dialog.cancel(); else close();
        });
        top.addView(close);
        TextView title = Glass.text(host, Store.title(screen), 15, Glass.WHITE, false);
        title.setPadding(dp(12), 0, 0, 0);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(use);
        Runnable confirmDraft=()->{
            if(owner!=null&&dirty[0]){
                SharedPreferences.Editor ed=prefs.edit();
                for(int i=0;i<values.length;i++)ed.putInt(Store.ADJ_KEYS[i],Math.round(values[i]*100));
                ed.apply();
            }
            close();
            refreshMockFx();
        };
        if(owner!=null)use.setOnClickListener(v->{
            Lib.Item picked=trial[0];
            if(picked!=null){
                String target=lockView[0]?"lock":prefs.contains(Store.lockKey(screen))?"home":"both";
                if(picked.pair()&&Store.foldable(host)&&!lockView[0]){
                    Glass.sheet(host,picked.shown(host),null,new String[]{
                        Store.INNER.equals(screen)?L.t("Только внутренний"):L.t("Только внешний"),
                        L.t("Применить пару"),L.t("Отмена")},choice->{
                        if(choice!=0&&choice!=1)return;
                        confirmDraft.run();
                        if(choice==0)owner.applyTo(picked,target,screen);
                        else if(choice==1)owner.apply(picked,Store.COVER,Store.INNER);
                    });
                }else {confirmDraft.run();owner.applyTo(picked,target,screen);}
            }else confirmDraft.run();
        });
        if (owner!=null && prefs.getString(Store.lockKey(screen), null) != null) {
            TextView lk = Filters.chip(host, lockView[0] ? L.t("Блокировка") : L.t("Рабочий стол"));
            Filters.setOn(host, lk, lockView[0]);
            lk.setOnClickListener(v -> {
                trial[0]=null;use.setVisibility(dirty[0]?View.VISIBLE:View.GONE);
                lockView[0] = !lockView[0];
                lk.setText(lockView[0] ? L.t("Блокировка") : L.t("Рабочий стол"));
                Filters.setOn(host, lk, lockView[0]);
                bind.run();
            });
            top.addView(lk);
        }
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // панель «Тон» — выезжает над нижней панелью
        // Тон: компактная полупрозрачная панель; экран над ней уменьшается, чтобы всё было видно
        LinearLayout tone = new LinearLayout(host);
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
        LinearLayout th = new LinearLayout(host);
        th.setGravity(Gravity.CENTER_VERTICAL);
        TextView adjName = Glass.text(host, an[cur[0]], 14, Glass.WHITE, false);
        th.addView(adjName);
        TextView adjVal = Glass.text(host, "", 14, Glass.TEXT_2, false);
        adjVal.setPadding(dp(8), 0, 0, 0);
        th.addView(adjVal, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView before = Filters.chip(host, L.t("До"));
        th.addView(before);
        TextView resetAll = Filters.chip(host, L.t("Сбросить"));
        LinearLayout.LayoutParams rl0 = new LinearLayout.LayoutParams(-2, -2);
        rl0.leftMargin = dp(8);
        th.addView(resetAll, rl0);
        tone.addView(th);

        Glass.Slider adjSl = new Glass.Slider(host, 50);
        adjSl.centered = true;
        java.util.function.IntFunction<String> fmt = v -> v == 0 ? "0" : (v > 0 ? "+" + v : String.valueOf(v));
        Runnable push = () -> shot.setAdjust(values.clone());
        float wDp = host.getResources().getDisplayMetrics().widthPixels / host.getResources().getDisplayMetrics().density;
        int slotDp = Math.max(30, Math.min(40, (int) ((wDp - 62) / an.length)));   // все 9 инструментов помещаются без прокрутки
        Glass.IconBar tools = new Glass.IconBar(host, slotDp);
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
                if(owner!=null)prefs.edit().putInt("adj_tool", kk).apply();
                for (int j = 0; j < an.length; j++) tools.setOn(ti[j], j == kk);
                showCur.run();
            });
        }
        tools.setOn(ti[cur[0]], true);
        android.widget.HorizontalScrollView tsc = new android.widget.HorizontalScrollView(host);
        tsc.setHorizontalScrollBarEnabled(false);
        tsc.addView(tools);
        LinearLayout.LayoutParams tsl = new LinearLayout.LayoutParams(-2, -2);
        tsl.gravity = Gravity.CENTER_HORIZONTAL;
        tsl.topMargin = dp(8);
        tone.addView(tsc, tsl);

        adjSl.setListener((v, done) -> {
            int val = (v - 50) * 2;
            values[cur[0]]=val/100f;dirty[0]=true;if(owner!=null)use.setVisibility(View.VISIBLE);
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
                    values[cur[0]]=0;dirty[0]=true;if(owner!=null)use.setVisibility(View.VISIBLE);
                    showCur.run();
                    push.run();
                    refreshMockFx();
                }
                last = now;
            }
        });
        resetAll.setOnClickListener(v -> {
            java.util.Arrays.fill(values,0f);dirty[0]=true;if(owner!=null)use.setVisibility(View.VISIBLE);
            showCur.run();
            push.run();
            refreshMockFx();
        });
        // «До»: пока держите — картинка без настроек
        before.setOnTouchListener((v, ev) -> {
            int am = ev.getActionMasked();
            if (am == android.view.MotionEvent.ACTION_DOWN) { shot.setAdjust(new float[Store.ADJ_KEYS.length]); Filters.setOn(host, before, true); }
            else if (am == android.view.MotionEvent.ACTION_UP || am == android.view.MotionEvent.ACTION_CANCEL) { push.run(); Filters.setOn(host, before, false); }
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
        LinearLayout bar = new LinearLayout(host);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        bar.setBackground(Glass.chrome(host, dp(34), false));
        bar.setElevation(dp(14));
        TextView tip = Glass.text(host, "", 13, Glass.WHITE, false);   // подпись нажатого инструмента
        tip.setPadding(dp(14), dp(7), dp(14), dp(7));
        tip.setBackground(Glass.chrome(host, dp(16), false));
        tip.setElevation(dp(16));
        tip.setAlpha(0f);
        FrameLayout.LayoutParams tipl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tipl.bottomMargin = dp(26 + 64 + 10);
        Runnable hideTip = () -> tip.animate().alpha(0f).translationY(dp(6)).setDuration(200).start();
        int nTools=3+(arrows?2:0)+(pair?1:0)+(extras?1:0);
        int slotW = Math.min(dp(52), (W - dp(36)) / nTools);
        java.util.function.BiFunction<Integer, String, View> tool = (icon, label) -> {
            FrameLayout b = new FrameLayout(host);
            android.widget.ImageView iv = new android.widget.ImageView(host);
            iv.setImageResource(icon);
            iv.setAlpha(0.75f);
            b.addView(iv, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            b.setTag(icon);
            b.setClickable(true);
            b.setContentDescription(label);
            // сфера создаётся заранее и только показывается — без создания и вёрстки в момент нажатия
            Glass.OrbView orbV = new Glass.OrbView(host, icon, true);
            int os = Math.min(dp(44), slotW - dp(8));
            orbV.setVisibility(View.INVISIBLE);
            orbV.setAlpha(0f);
            orbV.setScaleX(0.6f);
            orbV.setScaleY(0.6f);
            b.addView(orbV, new FrameLayout.LayoutParams(os, os, Gravity.CENTER));
            b.setOnTouchListener((vv, ev) -> {
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        if(icon!=R.drawable.ic_fold)stopOpening();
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
        View prev = arrows?tool.apply(R.drawable.ic_back,owner==null?Store.title(Store.other(screen)):L.t("Назад")):null;
        View play = tool.apply(R.drawable.ic_play, L.t("Анимация"));
        View unfold = pair?tool.apply(R.drawable.ic_fold,L.t("Раскрытие")):null;
        View icons = tool.apply(R.drawable.ic_apps, L.t("Рабочий стол"));
        View toneB = tool.apply(R.drawable.ic_sliders, L.t("Настройка"));
        View more = extras?tool.apply(R.drawable.ic_plus,L.t("Ещё")):null;
        View next = arrows?tool.apply(R.drawable.ic_back,owner==null?Store.title(Store.other(screen)):L.t("Дальше")):null;
        if(next!=null)next.setRotation(180);
        java.util.function.BiConsumer<View, Boolean> lit = (b, on) -> {
            toolLit.put(b, on);
            paintTool(b, on);
        };
        lit.accept(icons, iconsOn);
        lit.accept(toneB, false);                      // «Тон» светится только пока открыта панель
        FrameLayout.LayoutParams bpl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        bpl.bottomMargin = dp(26);
        root.addView(bar, bpl);
        root.addView(tip, tipl);

        play.setOnClickListener(v -> shot.play());
        if(unfold!=null)unfold.setOnClickListener(v->{
            tip.removeCallbacks(hideTip);
            tip.animate().cancel();
            tip.setAlpha(0);
            previewOpening(root,frame,shot,screen,trial[0],lockView[0],values,barH);
        });
        icons.setOnClickListener(v -> {
            boolean on=iconsOn=!iconsOn;
            if(owner!=null)prefs.edit().putBoolean("mock_icons",on).apply();
            lit.accept(icons,on);
            shot.applyFx(effects,on&&!lockView[0]);shot.setAdjust(values.clone());
            if(darkText!=null)shot.setDarkText(darkText);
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
        if(more!=null)more.setOnClickListener(v -> {
            if(owner==null){
                Glass.sheet(host,draftItem.shown(host),null,new String[]{L.t("Поделиться"),L.t("Отмена")},
                        i->{if(i==0)Share.pair(host,draftItem);});
                return;
            }
            Lib.Item it = trial[0]!=null?trial[0]:Lib.get(host, prefs.getString(lockView[0]?Store.lockKey(screen):Store.activeKey(screen), null));
            Glass.sheet(host, Store.title(screen), it == null ? null : it.shown(host),
                    new String[]{L.t("Сменить"), L.t("Подогнать кадр"), Store.foldable(host)?L.t("Поделиться парой"):L.t("Поделиться"), L.t("Все эффекты"), L.t("Отмена")}, i -> {
                        if (i == 0) { close(); owner.chooseFor(screen); }
                        else if (i == 1 && it != null) { close(); owner.openCrop(it.id, new String[]{screen}); }
                        else if (i == 2) {
                            if(it!=null&&(trial[0]!=null||lockView[0]||!Store.foldable(host)))Share.pair(host,it);
                            else Share.current(host, Lib.get(host, prefs.getString(Store.activeKey(Store.COVER), null)),
                                    Lib.get(host, prefs.getString(Store.activeKey(Store.INNER), null)), it == null ? "" : it.shown(host));
                        } else if (i == 3) { close(); owner.switchTabTo("settings", "effects"); }
                    });
        });
        java.util.function.IntConsumer browse=dir->{
            if(owner==null){
                ((PreviewActivity)host).switchScreen(Store.other(screen),iconsOn);
                return;
            }
            String id=trial[0]!=null?trial[0].id:prefs.getString(lockView[0]?Store.lockKey(screen):Store.activeKey(screen),null);
            Lib.Item picked=owner.stepWallpaper(dir,screen,id);
            if(picked==null)return;
            trial[0]=picked;
            title.setText(picked.shown(host));title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            use.setVisibility(View.VISIBLE);
            bind.run();
        };
        if(arrows){
            prev.setOnClickListener(v->browse.accept(-1));
            next.setOnClickListener(v->browse.accept(1));
        }
        if(owner==null){
            host.setContentView(root);
            if(autoFold&&unfold!=null)root.post(()->{
                if(root.isAttachedToWindow()&&!host.isFinishing())unfold.performClick();
            });
            return;
        }
        // Keep Screens visible through the window while the preview fades in.
        // Prepare the video immediately. Only the chrome follows the content.
        android.graphics.drawable.ColorDrawable shade=new android.graphics.drawable.ColorDrawable(0xff000000);
        shade.setAlpha(0);
        root.setBackground(shade);
        frame.setAlpha(.01f);
        top.setAlpha(0); bar.setAlpha(0);
        top.setTranslationY(-dp(6)); bar.setTranslationY(dp(12));
        android.animation.ObjectAnimator dim=android.animation.ObjectAnimator.ofInt(shade,"alpha",0,255);
        android.view.animation.PathInterpolator ease=new android.view.animation.PathInterpolator(.32f,0,.18f,1);
        dim.setInterpolator(ease);
        dim.setDuration(270);
        Dialog d=dialog=new Dialog(host,android.R.style.Theme_Translucent_NoTitleBar_Fullscreen){
            boolean leaving;
            @Override public void cancel(){
                if(leaving)return;
                leaving=true;
                if(!root.isAttachedToWindow() || host.isFinishing()){dismiss();return;}
                dim.cancel();
                frame.animate().cancel(); top.animate().cancel(); bar.animate().cancel();
                root.animate().alpha(0).setDuration(210).setInterpolator(ease).withEndAction(this::dismiss).start();
            }
            @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){
                return leaving || super.dispatchTouchEvent(e);
            }
        };
        d.setContentView(root);
        android.view.Window window=d.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setLayout(-1,-1);
            window.setWindowAnimations(0);
        }
        d.setOnDismissListener(x->{
            dim.cancel(); root.animate().cancel();
            pause();dialog=null;owner.previewClosed();
        });
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){
            @Override public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){
                root.removeOnLayoutChangeListener(this);
                dim.start();
                frame.animate().alpha(1).setDuration(310).setInterpolator(ease).start();
                top.animate().alpha(1).translationY(0).setStartDelay(55).setDuration(270).setInterpolator(ease).start();
                bar.animate().alpha(1).translationY(0).setStartDelay(75).setDuration(285).setInterpolator(ease).start();
            }
        });
        d.show();
    }
}
