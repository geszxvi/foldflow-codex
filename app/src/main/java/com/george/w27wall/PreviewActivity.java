package com.george.w27wall;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** One read-only playback path for the catalog, library, editor and screen mock-ups. */
public class PreviewActivity extends Activity {
    private FoldPlayer player;
    private View dial,indicator;
    private TextView first,last,error;
    private boolean inside,both;
    private int dp(int n){return Glass.dp(this,n);}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        Glass.edgeToEdge(this);
        Intent data=getIntent();
        String pair=data.getStringExtra("pair_id");
        Lib.Item it=Lib.get(this,data.getStringExtra("item"));
        Lib.restoreDraft(data.getExtras(),it);
        Lib.Item a=it!=null?it:Lib.get(this,data.getStringExtra("cover_id"));
        Lib.Item b=it!=null?it:Lib.get(this,data.getStringExtra("inner_id"));
        String u=data.getStringExtra("cover_url"),v=data.getStringExtra("inner_url");
        boolean foldable=Store.foldable(this);
        if(!foldable&&a!=null&&a.cover==null)a.cover=a.any();
        if(a!=null&&a.cover==null)a=null;
        if(b!=null&&b.inner==null)b=null;
        boolean hasA=a!=null||u!=null,hasB=b!=null||v!=null;
        if(!hasA&&!hasB){finish();return;}
        boolean fold=foldable&&hasA&&hasB;
        float[] adjustments=data.getFloatArrayExtra("adjust");
        if(adjustments==null)adjustments=Store.adjust(Store.prefs(this));
        int overlay=state!=null?state.getInt("overlay"):data.getBooleanExtra("icons",false)?2:data.getBooleanExtra("clock",false)?1:0;
        both=fold&&(state!=null?state.getBoolean("sequence"):data.getBooleanExtra("sequence",true));
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.BLACK);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        View close=Glass.circle(this,R.drawable.ic_close,44);
        close.setOnClickListener(x->finish());head.addView(close);
        String title=it!=null?it.shown(this):data.getStringExtra("name");
        if(title==null)title=L.t("Предпросмотр");
        TextView name=Glass.title(this,title,20);name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(dp(8),0,0,0);
        head.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        page.addView(head);
        player=new FoldPlayer(this,a,b,u,v,pair,adjustments,overlay,null);
        inside=state!=null&&state.getBoolean("inner")&&!both;
        if(fold){
            FrameLayout track=new FrameLayout(this);
            track.setPadding(dp(4),dp(4),dp(4),dp(4));
            track.setBackground(Glass.chrome(this,dp(26),false));
            indicator=new View(this);
            indicator.setBackground(Glass.chrome(this,dp(22),true));
            track.addView(indicator,new FrameLayout.LayoutParams(0,-1,Gravity.LEFT));
            LinearLayout options=new LinearLayout(this);
            options.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            first=segment(options,L.t("Внешний"),false);
            last=segment(options,L.t("Внутренний"),true);
            track.addView(options,new FrameLayout.LayoutParams(-1,-2));
            options.addOnLayoutChangeListener((row,l,t,r,bottom,ol,ot,or,ob)->{
                if(indicator.getLayoutParams().width!=first.getWidth()){
                    indicator.getLayoutParams().width=first.getWidth();
                    indicator.requestLayout();
                }
                progress(player.stage.open);
            });
            player.onProgress=this::progress;
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);
            page.addView(track,lp);
        }
        page.addView(player.stage,new LinearLayout.LayoutParams(-1,0,1));
        error=Glass.text(this,"",13,Glass.TEXT_2,false);
        error.setGravity(Gravity.CENTER);error.setPadding(0,dp(4),0,dp(4));
        error.setVisibility(View.GONE);
        error.setOnClickListener(x->choose(inside,both));
        page.addView(error);
        player.onError=this::showError;
        LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER);
        if(fold){
            dial=Glass.circle(this,R.drawable.ic_fold,52);
            dial.setContentDescription(L.t("Посмотреть переход"));
            dial.setOnClickListener(x->choose(false,true));actions.addView(dial);
        }
        View ui=Glass.circle(this,R.drawable.ic_apps,52);
        ui.setContentDescription(L.t("Часы и значки"));
        ui.setSelected(overlay!=0);
        ui.setOnClickListener(x->{player.cycleUi();ui.setSelected(player.overlay!=0);});
        LinearLayout.LayoutParams gap=new LinearLayout.LayoutParams(dp(52),dp(52));
        gap.leftMargin=gap.rightMargin=dp(10);
        actions.addView(ui,gap);
        View replay=Glass.circle(this,R.drawable.ic_refresh,52);
        replay.setContentDescription(L.t("Повторить"));
        replay.setOnClickListener(x->choose(inside,both));actions.addView(replay);
        page.addView(actions,new LinearLayout.LayoutParams(-1,dp(56)));
        if(pair!=null){
            TextView get=Glass.pill(this,data.getStringExtra("action_label"),true);
            get.setOnClickListener(x->{setResult(RESULT_OK,new Intent().putExtra("pair_id",pair));finish();});
            FrameLayout footer=new FrameLayout(this);
            footer.addView(get,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));
            footer.addOnLayoutChangeListener((v1,l,t,r,b1,ol,ot,or,ob)->{
                int side=Math.max(0,(r-l-dp(440))/2);
                if(footer.getPaddingLeft()!=side)footer.setPadding(side,0,side,0);
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin=dp(16);
            page.addView(footer,lp);
        }
        page.setOnApplyWindowInsetsListener((view,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            page.setPadding(i.left+dp(18),i.top+dp(10),i.right+dp(18),i.bottom+dp(14));return in;
        });
        setContentView(page);
    }

    private TextView segment(LinearLayout row,String title,boolean inside){
        TextView t=Glass.text(this,title,14,Glass.WHITE,false);
        t.setGravity(Gravity.CENTER);t.setPadding(0,dp(10),0,dp(10));
        t.setOnClickListener(v->choose(inside,false));row.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        return t;
    }

    private void progress(float p){
        indicator.setTranslationX(first.getWidth()*p);
        first.setTextColor(blend(1-p));
        last.setTextColor(blend(p));
        first.setSelected(p<.5f);last.setSelected(p>=.5f);
    }
    private final android.animation.ArgbEvaluator colors=new android.animation.ArgbEvaluator();
    private int blend(float amount){
        return (int)colors.evaluate(amount,Glass.TEXT_2,Glass.WHITE);
    }
    private void choose(boolean inside,boolean both){
        this.inside=inside;this.both=both;
        if(dial!=null){
            dial.setSelected(both);
            dial.setBackground(both?Glass.chrome(this,dp(26),true):null);
        }
        error.setVisibility(View.GONE);
        player.play(inside,both);
    }
    private void showError(){
        error.setText(L.t("Не удалось загрузить. Нажмите ещё раз."));
        error.setVisibility(View.VISIBLE);
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        if(player==null)return;
        b.putBoolean("inner",inside);b.putBoolean("sequence",both);b.putInt("overlay",player.overlay);
    }
    @Override protected void onResume(){
        super.onResume();
        if(player!=null)choose(inside,both);
    }
    @Override protected void onPause(){
        if(player!=null)player.pause();
        super.onPause();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c){
        super.onConfigurationChanged(c);
        if(player!=null){player.stage.requestLayout();player.stage.requestApplyInsets();}
    }
    @Override protected void onDestroy(){
        if(player!=null)player.dispose();
        super.onDestroy();
    }
}
