package com.george.w27wall;

import android.app.Activity;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import java.util.Locale;

/** Experimental video editor, reachable only through diagnostics. */
public final class PairEditor extends Activity {
    private LinearLayout col;
    private ScrollView scroll;
    private Lib.Item src,draft;
    private boolean fold,working;
    private final int[] time=new int[3];
    private int duration,revision;
    private ImageView image;
    private CropView left,right;
    private boolean alive(){return !isDestroyed()&&!isFinishing();}
    private int dp(int x){return Glass.dp(this,x);}
    private void add(View v,int h){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,h);
        lp.topMargin=dp(12);col.addView(v,lp);
    }
    private void label(String s){add(Glass.text(this,s,15,Glass.TEXT_2,false),-2);}
    private void button(String s,boolean primary,Runnable action){
        TextView v=Glass.pill(this,s,primary);
        v.setOnClickListener(x->{if(!working)action.run();});add(v,-2);
    }
    private void heading(){
        revision++;col.removeAllViews();scroll.scrollTo(0,0);
        View back=Glass.circle(this,R.drawable.ic_back,44);
        back.setOnClickListener(v->onBackPressed());col.addView(back);
        add(Glass.title(this,fold?L.t("Моя пара"):L.t("Мой фрагмент"),28),-2);
        if(src!=null)label(src.shown(this));
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);Glass.edgeToEdge(this);fold=Store.foldable(this);
        FrameLayout root=Glass.backdrop(this);scroll=new ScrollView(this);
        col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);
        int m=dp(18);col.setPadding(m,m,m,m*2);scroll.addView(col);root.addView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars());
            v.setPadding(i.left,i.top,i.right,i.bottom);return in;
        });
        setContentView(root);
        if(b!=null){
            src=Lib.get(this,b.getString("src"));
            draft=Lib.get(this,b.getString("draft"));
            if(draft!=null&&(draft.kept||!"studio".equals(draft.tag)))draft=null;
            if(src!=null&&b.getInt("duration")>0){
                duration=b.getInt("duration");
                for(int i=0;i<3;i++)time[i]=b.getInt("time"+i);
                if(draft!=null){Lib.restoreDraft(b,draft);align();}else timeline();
                return;
            }
        }
        choose();
    }
    private void choose(){
        src=null;heading();
        label(L.t("Выберите своё видео из «Моих обоев». Исходник останется в библиотеке."));
        int count=0;
        for(Lib.Item it:Lib.all(this)){
            if(!it.kept||it.base==null||!it.base.video()||"collection".equals(it.tag)||it.origin.startsWith("col:"))continue;
            count++;
            button(it.shown(this),false,()->{
                working=true;
                Bg.run(()->{
                    try{
                        long ms=Trim.durationUs(Lib.source(this,it,it.base))/1000;
                        if(ms<600||ms>Integer.MAX_VALUE)throw new IllegalArgumentException();
                        runOnUiThread(()->{
                            if(!alive())return;
                            working=false;src=it;duration=(int)ms;
                            time[0]=0;time[1]=duration/2;time[2]=duration;timeline();
                        });
                    }catch(Exception e){failure();}
                });
            });
        }
        if(count==0)label(L.t("Сначала добавьте видео через «Мои обои»."));
    }
    private void failure(){
        runOnUiThread(()->{
            if(!alive())return;
            working=false;
            if(src!=null)timeline();
            Toast.makeText(this,L.t("Не получилось разделить видео"),Toast.LENGTH_LONG).show();
        });
    }
    private void timeline(){
        heading();
        image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);add(image,dp(210));
        slider(0,L.t("Начало"));
        if(fold)slider(1,L.t("Переход"));
        slider(2,L.t("Кадр остановки"));
        frame(fold?time[1]:time[2]);
        button(L.t("Подогнать кадр"),true,()->{
            working=true;heading();label(L.t("Готовим…"));
            Bg.run(()->{
                try{
                    Lib.Item result=Lib.cutCopy(this,src,time[0]*1000L,fold?time[1]*1000L:0,time[2]*1000L);
                    runOnUiThread(()->{
                        if(!alive()){Lib.purge(this,result);return;}
                        working=false;
                        MediaImport.stage(result);
                        draft=result;
                        align();
                    });
                }catch(Exception e){failure();}
            });
        });
    }
    private void slider(int index,String name){
        TextView text=Glass.text(this,"",15,Glass.WHITE,false);add(text,-2);
        SeekBar bar=new SeekBar(this);bar.setMax(duration);bar.setProgress(time[index]);
        bar.setContentDescription(name);add(bar,-2);
        Runnable show=()->text.setText(name+"   "+String.format(Locale.getDefault(),"%.2f",time[index]/1000.0)+" "+L.t("с"));
        show.run();
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar s){}
            public void onStopTrackingTouch(SeekBar s){frame(time[index]);}
            public void onProgressChanged(SeekBar s,int t,boolean user){
                if(!user)return;
                int min=index==0?0:time[fold?index-1:0]+200;
                int max=index==2?duration:time[fold?index+1:2]-200;
                time[index]=Math.max(min,Math.min(max,t));
                if(time[index]!=t)s.setProgress(time[index]);
                show.run();frame(time[index]);
            }
        });
    }
    private void frame(int t){
        int request=++revision;
        java.io.File file=Lib.source(this,src,src.base);
        image.postDelayed(()->{
            if(request!=revision||!alive())return;
            Bg.run(()->{
                MediaMetadataRetriever r=new MediaMetadataRetriever();
                try{
                    r.setDataSource(file.getPath());
                    Bitmap b=r.getScaledFrameAtTime(Math.min(duration-1,t)*1000L,MediaMetadataRetriever.OPTION_CLOSEST,720,720);
                    runOnUiThread(()->{if(request==revision&&alive())image.setImageBitmap(b);});
                }catch(Exception ignored){}finally{try{r.release();}catch(Exception ignored){}}
            });
        },90);
    }
    private CropView crop(LinearLayout row,Lib.Slot slot,String role,String which){
        CropView view=new CropView(this);
        Bitmap b=Lib.decode(Lib.still(this,draft,slot,which),1440);
        if(b==null)return null;
        view.setImage(b,Store.aspect(this,role),slot.crop);
        view.setContentDescription(Store.title(role));
        view.setOnTouchListener((v,event)->{v.getParent().requestDisallowInterceptTouchEvent(true);return false;});
        row.addView(view,new LinearLayout.LayoutParams(0,-1,Store.INNER.equals(role)?1.45f:1f));
        return view;
    }
    private void align(){
        heading();
        if(fold)label(L.t("Совместите конец внешнего кадра слева и начало внутреннего справа."));
        label(L.t("двигайте одним пальцем, масштабируйте двумя"));
        LinearLayout row=new LinearLayout(this);add(row,dp(310));
        left=crop(row,draft.cover,Store.COVER,"end");
        right=fold?crop(row,draft.inner,Store.INNER,"start"):null;
        if(left==null||(fold&&right==null)){discard();failure();return;}
        button(fold?L.t("Посмотреть переход"):L.t("Предпросмотр"),false,()->{
            capture();startActivity(Lib.preview(this,draft).putExtra("sequence",fold));
        });
        button(L.t("Сохранить копию"),true,()->{
            capture();
            draft.kept=true;
            if (!MediaImport.save(this,draft)) { draft.kept=false; return; }
            draft=null;
            Toast.makeText(this,L.t("Сохранено в «Мои обои»"),Toast.LENGTH_SHORT).show();finish();
        });
        button(L.t("Изменить фрагмент"),false,()->{discard();timeline();});
    }
    private void capture(){
        if(draft==null||left==null||left.getWidth()==0)return;
        draft.cover.crop=left.getCrop();
        draft.inner.crop=fold?right.getCrop():draft.cover.crop.clone();
    }
    private void discard(){
        if(draft!=null&&!draft.kept) {
            if (draft.staging != null) MediaImport.drop(draft.id);
            else Lib.delete(this,draft.id);
        }
        draft=null;left=right=null;
    }
    @Override public void onBackPressed(){
        if(working){finish();return;}
        if(draft!=null){discard();timeline();}
        else if(src!=null)choose();else finish();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        if(src!=null){
            b.putString("src",src.id);b.putInt("duration",duration);
            for(int i=0;i<3;i++)b.putInt("time"+i,time[i]);
        }
        if(draft!=null){capture();b.putString("draft",draft.id);Lib.draft(b,draft);}
    }
    @Override protected void onDestroy(){
        if(isFinishing())discard();
        super.onDestroy();
    }
}
