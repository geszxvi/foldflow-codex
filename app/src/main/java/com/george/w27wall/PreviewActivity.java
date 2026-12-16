package com.george.w27wall;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.File;

/** One read-only playback path for the catalog, library, editor and screen mock-ups. */
public class PreviewActivity extends Activity {
    private Panel cover,inner,active;
    private Stage stage;
    private View dial;
    private TextView first,last,error;
    private boolean fold,sequence,resumed;
    private int overlay,epoch;
    private float[] adjustments;
    private PhoneUi.Status status;
    private String pair;
    private int dp(int n){return Glass.dp(this,n);}

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        Glass.edgeToEdge(this);
        Intent data=getIntent();
        pair=data.getStringExtra("pair_id");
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
        fold=foldable&&hasA&&hasB;
        status=PhoneUi.Status.get(this);
        adjustments=data.getFloatArrayExtra("adjust");
        if(adjustments==null)adjustments=Store.adjust(Store.prefs(this));
        overlay=state!=null?state.getInt("overlay"):data.getBooleanExtra("icons",false)?2:data.getBooleanExtra("clock",false)?1:0;
        sequence=fold&&(state!=null?state.getBoolean("sequence"):data.getBooleanExtra("sequence",true));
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
        stage=new Stage();
        if(hasA){cover=new Panel(Store.COVER,a,u);stage.addView(cover);}
        if(fold||!hasA){inner=new Panel(Store.INNER,b,v);stage.addView(inner);}
        active=cover==null||fold&&state!=null&&state.getBoolean("inner")&&!sequence?inner:cover;
        if(fold){
            LinearLayout options=new LinearLayout(this);
            options.setPadding(dp(4),dp(4),dp(4),dp(4));
            options.setBackground(Glass.chrome(this,dp(26),false));
            first=segment(options,L.t("Внешний"),cover);
            last=segment(options,L.t("Внутренний"),inner);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);
            page.addView(options,lp);
        }
        page.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        error=Glass.text(this,"",13,Glass.TEXT_2,false);
        error.setGravity(Gravity.CENTER);error.setPadding(0,dp(4),0,dp(4));
        error.setVisibility(View.GONE);
        error.setOnClickListener(x->choose(sequence?cover:active,sequence));
        page.addView(error);
        LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER);
        if(fold){
            dial=Glass.circle(this,R.drawable.ic_fold,52);
            dial.setContentDescription(L.t("Посмотреть переход"));
            dial.setOnClickListener(x->choose(cover,true));actions.addView(dial);
        }
        View ui=Glass.circle(this,R.drawable.ic_apps,52);
        ui.setContentDescription(L.t("Часы и значки"));
        ui.setOnClickListener(x->{
            overlay=(overlay+1)%3;
            ui.setSelected(overlay!=0);
            if(cover!=null)cover.ui.invalidate();
            if(inner!=null)inner.ui.invalidate();
        });
        actions.addView(ui);
        View replay=Glass.circle(this,R.drawable.ic_refresh,52);
        replay.setContentDescription(L.t("Повторить"));
        replay.setOnClickListener(x->choose(sequence?cover:active,sequence));actions.addView(replay);
        page.addView(actions);
        if(pair!=null){
            TextView get=Glass.pill(this,data.getStringExtra("action_label"),true);
            get.setOnClickListener(x->{setResult(RESULT_OK,new Intent().putExtra("pair_id",pair));finish();});
            page.addView(get,new LinearLayout.LayoutParams(-1,-2));
        }
        page.setOnApplyWindowInsetsListener((view,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            page.setPadding(i.left+dp(18),i.top+dp(10),i.right+dp(18),i.bottom+dp(14));return in;
        });
        setContentView(page);
    }

    private TextView segment(LinearLayout row,String title,Panel p){
        TextView t=Glass.text(this,title,14,Glass.WHITE,false);
        t.setGravity(Gravity.CENTER);t.setPadding(0,dp(10),0,dp(10));
        t.setOnClickListener(v->choose(p,false));row.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        return t;
    }

    private void mark(){
        if(!fold)return;
        for(TextView t:new TextView[]{first,last}){
            boolean on=(t==first)==(active==cover);
            t.setSelected(on);t.setTextColor(on?Glass.WHITE:Glass.TEXT_2);
            t.setBackground(on?Glass.chrome(this,dp(22),true):null);
        }
        dial.setSelected(sequence);
        dial.setBackground(sequence?Glass.chrome(this,dp(26),true):null);
    }

    private void choose(Panel p,boolean both){
        ++epoch;
        active=p;sequence=both&&fold;mark();
        error.setVisibility(View.GONE);
        stage.position(p==inner?1:0);
        if(cover!=null)cover.reset();
        if(inner!=null)inner.reset();
        if(!resumed)return;
        p.prepare();
        if(sequence)inner.prepare();
    }

    private void advance(){
        if(!resumed||active==null||!active.ready||active.started)return;
        if(sequence&&active==cover&&!inner.ready&&!inner.failed){cover.message.setText(L.t("Загружаем…"));return;}
        active.message.setText("");
        active.start();
    }

    private void completed(Panel p){
        if(!resumed||p!=active||!sequence||p!=cover)return;
        if(inner.failed){showError();return;}
        active=inner;mark();
        stage.open();
    }
    private void showError(){
        error.setText(L.t("Не удалось загрузить. Нажмите ещё раз."));
        error.setVisibility(View.VISIBLE);
    }

    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putBoolean("inner",active==inner);b.putBoolean("sequence",sequence);b.putInt("overlay",overlay);
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;
        if(stage!=null)choose(sequence?cover:active,sequence);
    }
    @Override protected void onPause(){
        resumed=false;++epoch;
        if(stage!=null)stage.cancel();
        if(cover!=null)cover.reset();
        if(inner!=null)inner.reset();
        super.onPause();
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c){
        super.onConfigurationChanged(c);
        if(stage!=null){stage.requestLayout();stage.requestApplyInsets();}
    }
    @Override protected void onDestroy(){
        if(cover!=null)cover.dispose();
        if(inner!=null)inner.dispose();
        super.onDestroy();
    }

    // Draw the two halves of the same live inner view. The hinge moves towards
    // the centre while the cover rotates away. Video crop stays fixed throughout.
    private final class Stage extends FrameLayout {
        float open;
        ValueAnimator animation;
        final Matrix project=new Matrix();
        final float[] from=new float[8],to=new float[8];
        Stage(){super(PreviewActivity.this);}
        void cancel(){if(animation!=null)animation.cancel();animation=null;}
        void position(float x){cancel();open=x;invalidate();}
        void open(){
            cancel();
            animation=ValueAnimator.ofFloat(0,1);animation.setDuration(640);
            animation.setInterpolator(new android.view.animation.PathInterpolator(.37f,0,.2f,1));
            animation.addUpdateListener(x->{
                open=(float)x.getAnimatedValue();
                if(open>=.32f)advance();
                invalidate();
            });
            animation.start();
        }
        protected void onMeasure(int ws,int hs){
            int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
            setMeasuredDimension(w,h);
            float max=inner!=null?inner.aspect:cover.aspect;
            int height=Math.max(2,Math.min(h-dp(20),(int)((w-dp(6))/max)));
            for(int i=0;i<getChildCount();i++){
                Panel p=(Panel)getChildAt(i);
                p.measure(MeasureSpec.makeMeasureSpec(Math.max(2,Math.round(height*p.aspect)),MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
            }
        }
        protected void onLayout(boolean change,int l,int t,int r,int b){
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);v.layout(0,0,v.getMeasuredWidth(),v.getMeasuredHeight());
            }
        }
        private void panel(Canvas c,Panel p,float a,float b,float x,float y,float tilt){
            if(y-x<.5f)return;
            float h=p.getHeight();
            from[0]=from[6]=a;from[2]=from[4]=b;from[1]=from[3]=0;from[5]=from[7]=h;
            to[0]=to[6]=x;to[2]=to[4]=y;to[1]=-tilt;to[7]=h+tilt;to[3]=0;to[5]=h;
            project.setPolyToPoly(from,0,to,0,4);
            c.save();c.concat(project);c.clipRect(a,0,b,h);
            drawChild(c,p,getDrawingTime());
            if(tilt>0)c.drawARGB(Math.min(85,(int)(tilt*1550/h)),0,0,0);
            c.restore();
        }
        protected void dispatchDraw(Canvas c){
            Panel p=open==0?cover:inner;
            if(p==null)return;
            float w=p.getWidth(),h=p.getHeight(),cx=getWidth()/2f;
            c.save();c.translate(0,(getHeight()-h)*.5f);
            if(fold&&(open<=0||open>=1)){
                // TextureView creates its surface on its first hardware draw.
                drawChild(c,open==0?inner:cover,getDrawingTime());
                c.drawColor(Color.BLACK);
            }
            if(!fold||open<=0||open>=1){
                c.translate(cx-w*.5f,0);drawChild(c,p,getDrawingTime());
            }else{
                float half=w*.5f,cos=(float)Math.cos(Math.PI*open);
                float hinge=cx-half*.5f*(1-Math.max(0,-cos));
                float tilt=h*.047f*(float)Math.sin(Math.PI*open);
                panel(c,inner,half,w,hinge,hinge+half,0);
                if(cos>0){
                    float cw=cover.getWidth();
                    panel(c,cover,0,cw,hinge,hinge+cos*(cw+(half-cw)*open),tilt);
                }else panel(c,inner,0,half,hinge+half*cos,hinge,tilt);
            }
            c.restore();
        }
    }

    private final class Panel extends FrameLayout implements TextureView.SurfaceTextureListener {
        final String role,url;
        final Lib.Item item;
        final float aspect;
        final TextureView video;
        final FrameLayout content;
        final ImageView poster;
        final View ui;
        final TextView message;
        Lib.Slot slot;
        Surface surface;
        MediaPlayer player;
        File demo;
        Bitmap frame;
        boolean ready,started,failed,wanted,loading;
        int run;
        Panel(String role,Lib.Item item,String url){
            super(PreviewActivity.this);
            this.role=role;this.item=item;this.url=url;
            aspect=Store.aspect(getContext(),role);
            slot=item==null?null:item.slot(role);
            int pad=dp(2);setPadding(pad,pad,pad,pad);
            setBackground(Glass.chrome(getContext(),dp(26),true));
            FrameLayout glass=new FrameLayout(getContext());glass.setBackgroundColor(Color.BLACK);
            Glass.roundClip(glass,dp(24));addView(glass,new LayoutParams(-1,-1));
            content=new FrameLayout(getContext());glass.addView(content,new LayoutParams(-1,-1));
            video=new TextureView(getContext());
            video.setSurfaceTextureListener(this);
            content.addView(video,new LayoutParams(-1,-1));
            poster=new ImageView(getContext());poster.setScaleType(ImageView.ScaleType.MATRIX);
            content.addView(poster,new LayoutParams(-1,-1));
            ui=new View(getContext()){
                protected void onDraw(Canvas c){
                    if(overlay>0&&getWidth()>0)PhoneUi.draw(c,getContext(),getWidth(),getHeight(),role,overlay==2,status);
                }
            };
            glass.addView(ui,new LayoutParams(-1,-1));
            message=Glass.text(getContext(),"",12,Glass.TEXT_2,false);message.setGravity(Gravity.CENTER);
            glass.addView(message,new LayoutParams(-1,-1));
            content.addOnLayoutChangeListener((view,l,t,r,b,ol,ot,orr,ob)->{
                transform();
                if(android.os.Build.VERSION.SDK_INT>=33&&Store.adjusted(adjustments))adjust();
            });
        }
        private void adjust(){
            android.graphics.RuntimeShader sh=new android.graphics.RuntimeShader(LiveShot.ADJUST_AGSL);
            float[] x=adjustments;
            sh.setFloatUniform("a0",x[0],x[1],x[2]);sh.setFloatUniform("a1",x[3],x[4],x[5]);
            sh.setFloatUniform("a2",x[6],x[7],x[8]);
            sh.setFloatUniform("size",Math.max(1,content.getWidth()),Math.max(1,content.getHeight()));
            content.setRenderEffect(RenderEffect.createRuntimeShaderEffect(sh,"image"));
        }
        void reset(){
            wanted=false;loading=false;started=false;ready=false;failed=false;
            run=-1;
            poster.animate().cancel();poster.setAlpha(1f);poster.setVisibility(VISIBLE);
            message.setText("");
            MediaPlayer old=player;player=null;
            if(old!=null)UnfoldWallpaperService.media().post(()->{try{old.release();}catch(Exception ignored){}});
        }
        void dispose(){if(demo!=null)demo.delete();}
        void fail(){
            failed=true;message.setText(L.t("Не удалось загрузить видео"));
            if(active==this)showError();else advance();
        }
        void prepare(){
            run=epoch;wanted=true;
            message.setText(L.t("Загружаем…"));
            if(frame!=null){poster.setImageBitmap(frame);transform();message.setText("");}
            load();
        }
        void load(){
            if(!wanted||!resumed||loading||surface==null||player!=null||ready||failed)return;
            loading=true;
            int request=run;
            boolean local=item!=null;
            File saved=demo;
            boolean movie=!local||slot.video();
            Bitmap known=frame;
            Bg.run(()->{
                File temp=null;
                try{
                    File file=local?Lib.source(getContext(),item,slot):saved;
                    if(!local&&pair!=null&&(file==null||!file.exists())){
                        temp=File.createTempFile("ff-preview-",".mp4",getCacheDir());
                        Catalog.download(url,temp,null);file=temp;
                    }
                    Bitmap pic=known;
                    if(pic==null&&local)pic=Lib.decode(movie?Lib.still(getContext(),item,slot,"start"):file,1440);
                    if(pic==null&&file!=null&&movie){
                        android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
                        try{
                            r.setDataSource(file.getPath());
                            pic=r.getScaledFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST,1024,1024);
                        }finally{r.release();}
                    }
                    final File data=file,fresh=temp;
                    final Bitmap still=pic;
                    runOnUiThread(()->{
                        if(request!=epoch||run!=request||!resumed){
                            if(fresh!=null)fresh.delete();
                            return;
                        }
                        loading=false;
                        if(fresh!=null)demo=fresh;
                        frame=still;
                        if(frame!=null){
                            poster.setImageBitmap(frame);message.setText("");
                            if(slot==null){slot=new Lib.Slot();slot.w=frame.getWidth();slot.h=frame.getHeight();}
                            transform();
                        }
                        if(!movie){
                            if(frame==null){fail();return;}
                            ready=true;advance();return;
                        }
                        if(surface==null)return;
                        try{
                            MediaPlayer m=new MediaPlayer();player=m;
                            if(data!=null)m.setDataSource(data.getAbsolutePath());else m.setDataSource(url);
                            m.setSurface(surface);m.setVolume(0,0);
                            m.setOnPreparedListener(x->{
                                if(player!=x||run!=epoch)return;
                                if(item==null){
                                    slot=new Lib.Slot();slot.w=x.getVideoWidth();slot.h=x.getVideoHeight();
                                }
                                transform();message.setText("");ready=true;advance();
                            });
                            m.setOnCompletionListener(x->{if(player==x&&run==epoch)completed(this);});
                            m.setOnErrorListener((x,what,extra)->{if(player==x&&run==epoch)fail();return true;});
                            m.prepareAsync();
                        }catch(Exception ex){fail();}
                    });
                }catch(Exception ex){
                    if(temp!=null)temp.delete();
                    runOnUiThread(()->{if(run==request&&epoch==request)fail();});
                }
            });
        }
        void start(){
            started=true;
            if(player==null){
                int request=epoch;
                postDelayed(()->{if(run==request&&epoch==request)completed(this);},900);return;
            }
            try{
                player.start();
                float speed=Store.speed(Store.prefs(getContext()));
                if(Math.abs(speed-1f)>.01f)try{player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed));}catch(Exception ignored){}
            }catch(Exception e){fail();}
        }
        void transform(){
            int w=video.getWidth(),h=video.getHeight();
            if(slot==null||w<1||h<1)return;
            float[] c=Lib.effectiveCrop(slot,(float)w/h);
            float sx=1/(c[2]-c[0]),sy=1/(c[3]-c[1]);
            Matrix m=new Matrix();m.setScale(sx,sy);m.postTranslate(-c[0]*w*sx,-c[1]*h*sy);
            video.setTransform(m);
            if(poster.getDrawable()!=null){
                m.setScale(sx*w/poster.getDrawable().getIntrinsicWidth(),sy*h/poster.getDrawable().getIntrinsicHeight());
                m.postTranslate(-c[0]*w*sx,-c[1]*h*sy);poster.setImageMatrix(m);
            }
        }
        public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){surface=new Surface(t);load();}
        public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){transform();}
        public void onSurfaceTextureUpdated(SurfaceTexture t){
            if(wanted&&started&&player!=null&&poster.getVisibility()==VISIBLE)poster.setVisibility(GONE);
        }
        public boolean onSurfaceTextureDestroyed(SurfaceTexture t){
            boolean again=wanted;
            reset();surfaceRelease(t);
            if(again&&resumed)prepare();
            return false;
        }
        void surfaceRelease(SurfaceTexture t){
            Surface s=surface;surface=null;
            UnfoldWallpaperService.media().post(()->{if(s!=null)s.release();t.release();});
        }
    }
}
