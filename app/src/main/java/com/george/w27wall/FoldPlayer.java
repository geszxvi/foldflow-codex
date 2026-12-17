package com.george.w27wall;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.*;
import android.media.MediaPlayer;
import android.view.*;
import android.widget.*;
import java.io.File;

/** Shared preview for both the Screens dialog and standalone previews. */
final class FoldPlayer {
    final Activity host;
    final Stage stage;
    final FoldGL gl;
    private boolean uploading,rendered;
    Runnable onGpuFailure=()->{};
    private final Runnable timeout=()->{if(this.resumed&&!rendered)onGpuFailure.run();};
    final Panel cover,inner;
    final float[] adjustments;
    final PhoneUi.Status status;
    final LiveShot original;
    String originalRole;
    Panel active;
    boolean resumed;
    private boolean coverDone,innerDone;
    private int epoch;
    int overlay;
    Runnable onEnter=()->{},onEnd=()->{},onError=()->{};
    FoldPlayer(Activity host,Lib.Item a,Lib.Item b,String u,String v,
               float[] adjustments,int overlay,LiveShot original,boolean useGL){
        this.host=host;this.overlay=overlay;this.original=original;
        this.adjustments=adjustments;
        status=PhoneUi.Status.get(host);
        stage=new Stage();
        cover=new Panel(Store.COVER,a,u);
        inner=new Panel(Store.INNER,b,v);
        gl=useGL?new FoldGL(host,adjustments,new FoldGL.Listener(){
            public void outputs(Surface outer,Surface inside){
                if(!resumed)return;
                stage.removeCallbacks(timeout);
                cover.surface=outer;inner.surface=inside;
                cover.load();inner.load();
            }
            public void firstFrame(){
                stage.post(()->{
                    if(!resumed)return;
                    stage.removeCallbacks(timeout);
                    rendered=true;advance();
                });
            }
            public void startInner(){
                if(resumed&&active==cover){
                    active=inner;
                    inner.start();
                }
            }
            public void unfolded(){
                if(!resumed)return;
                stage.open=1;
                finishWhenReady();
            }
            public void unavailable(){if(resumed)onGpuFailure.run();}
        }):null;
        if(gl==null){
            stage.addView(cover);stage.addView(inner);
        }else{
            gl.setAlpha(.01f);
            stage.addView(gl,new FrameLayout.LayoutParams(-1,-1));
        }
        active=cover;
    }

    private int dp(int n){return Glass.dp(host,n);}
    void play(){
        pause();
        resumed=true;
        coverDone=innerDone=false;
        active=cover;
        stage.reset();
        if(gl!=null)stage.postDelayed(timeout,4000);
        cover.prepare();inner.prepare();
    }
    void pause(){
        resumed=false;++epoch;
        stage.removeCallbacks(timeout);
        stage.cancel();
        cover.reset();inner.reset();
    }
    void fadeOut(Runnable done){
        if(gl==null){
            stage.animate().alpha(0).setDuration(300).withEndAction(done).start();
            return;
        }
        // SurfaceView owns a separate layer. Drive its own alpha instead of a parent layer.
        stage.cancel();
        ValueAnimator fade=stage.animation=ValueAnimator.ofFloat(1,0);
        fade.setDuration(300);
        fade.addUpdateListener(a->gl.setAlpha((float)a.getAnimatedValue()));
        fade.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){
                stage.animation=null;
                done.run();
            }
        });
        fade.start();
    }

    private void advance(){
        if(!resumed||active==null||active.started||!active.ready||active.failed)return;
        if(active!=cover||inner.failed||stage.entering)return;
        if(!inner.ready){cover.message.setText(L.t("Загружаем…"));return;}
        cover.message.setText("");
        if(gl!=null&&!rendered){
            if(uploading)return;
            uploading=true;
            stage.postDelayed(timeout,4000);
            try{
                gl.prepare(cover.frame,cover.labels(),cover.crop(),inner.frame,inner.labels(),inner.crop());
            }catch(RuntimeException | OutOfMemoryError error){onGpuFailure.run();}
            return;
        }
        onEnter.run();
        stage.enter();
    }
    private void completed(Panel p){
        if(!resumed||p!=active)return;
        if(p==cover){coverDone=true;stage.openWhenReady();}
        else{innerDone=true;finishWhenReady();}
    }
    private void finishWhenReady(){
        if(!innerDone||stage.open<1||!resumed)return;
        int request=epoch;
        stage.postDelayed(()->{if(request==epoch&&resumed)onEnd.run();},160);
    }

    // The same timeline drives the default canvas and the optional GPU scene.
    final class Stage extends FrameLayout {
        final android.view.animation.PathInterpolator outE=new android.view.animation.PathInterpolator(.2f,0,0,1);
        final android.view.animation.PathInterpolator inOut=new android.view.animation.PathInterpolator(.45f,0,.15f,1);
        final android.graphics.drawable.GradientDrawable edge=gradient(0xff242832,0xff505763,0xff343a42);
        final android.graphics.drawable.GradientDrawable glint=gradient(0x00ffffff,0x12ffffff,0x00ffffff);
        ValueAnimator animation;
        float open,arrival,time;
        boolean entering,arrived,opening;
        Stage(){
            super(host);
            setClipChildren(false);
        }
        private android.graphics.drawable.GradientDrawable gradient(int... colors){
            return new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,colors);
        }
        private float seg(float t,float a,float b){return Math.max(0,Math.min(1,(t-a)/(b-a)));}
        void cancel(){
            if(animation!=null){animation.removeAllListeners();animation.removeAllUpdateListeners();animation.cancel();animation=null;}
        }
        void reset(){
            entering=arrived=opening=false;
            time=arrival=0;open=active==inner?1:0;
            requestLayout();invalidate();
        }
        private void animateTime(int from,int to){
            cancel();
            animation=ValueAnimator.ofFloat(from,to);
            animation.setDuration(to-from);
            animation.setInterpolator(new android.view.animation.LinearInterpolator());
            animation.addUpdateListener(x->{
                time=(float)x.getAnimatedValue();
                arrival=outE.getInterpolation(seg(time,150,700));
                open=inOut.getInterpolation(seg(time,850,2150));
                if(gl!=null)gl.setAlpha(Math.max(.01f,arrival));
                else invalidate();
                if(!opening){
                    if(time>=380&&!cover.started)cover.start();
                    if(time>=850){arrived=true;openWhenReady();}
                }else{
                    // The inner screen lights up as soon as the front starts to turn.
                    if(open>=.15f&&active==cover){
                        active=inner;
                        inner.start();
                    }
                    if(time>=2150)finishWhenReady();
                }
            });
            animation.start();
        }
        void enter(){entering=true;animateTime(0,850);}
        void openWhenReady(){
            if(!arrived||!coverDone||opening||!resumed)return;
            opening=true;
            if(gl!=null)gl.unfold();
            else animateTime(850,2150);
        }
        @Override protected void onMeasure(int ws,int hs){
            if(gl!=null){super.onMeasure(ws,hs);return;}
            int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
            setMeasuredDimension(w,h);
            float ratio=FoldShell.OPEN_RATIO;
            int height=Math.max(2,Math.min(h-2*dp(12),Math.round(w/ratio)));
            for(int i=0;i<getChildCount();i++){
                Panel p=(Panel)getChildAt(i);
                int pw=Math.round(height*(p==cover?FoldShell.CLOSED_RATIO:FoldShell.OPEN_RATIO));
                p.measure(MeasureSpec.makeMeasureSpec(Math.max(2,pw),MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
            }
        }
        @Override protected void onLayout(boolean change,int l,int t,int r,int b){
            if(gl!=null){super.onLayout(change,l,t,r,b);return;}
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);v.layout(0,0,v.getMeasuredWidth(),v.getMeasuredHeight());
            }
            int w=inner.getWidth(),h=inner.getHeight(),half=w/2;
            edge.setBounds(0,0,Math.max(1,Math.round(h*.007f)),h);
            edge.setCornerRadius(Math.max(1,h*.002f));
            glint.setBounds(0,0,half/2,h);
        }
        private void drawPanel(Canvas c,Panel p){
            c.save();c.translate((getWidth()-p.getWidth())*.5f,(getHeight()-p.getHeight())*.5f);
            drawChild(c,p,getDrawingTime());c.restore();
        }
        @Override protected void dispatchDraw(Canvas c){
            if(gl!=null){super.dispatchDraw(c);return;}
            if(active==null)return;
            if(!entering){
                // Both media surfaces must get a hardware draw before playback.
                c.saveLayerAlpha(0,0,getWidth(),getHeight(),1);
                drawPanel(c,inner);drawPanel(c,cover);c.restore();
                return;
            }
            if(open>=1){drawPanel(c,inner);return;}
            int w=inner.getWidth(),h=inner.getHeight(),half=w/2;
            float cos=(float)Math.cos(Math.PI*open);
            float face=Math.abs(cos);
            boolean front=cos>0;
            float span=front?cover.getWidth():half;
            float thickness=edge.getBounds().width()*(float)Math.sin(Math.PI*open);
            float reach=span*face;
            float left=(front?0:-reach)-thickness;
            float right=Math.max(w-half,front?reach:0);
            float hinge=(getWidth()-left-right)*.5f;
            c.save();
            if(arrival<1)c.saveLayerAlpha(0,0,getWidth(),getHeight(),(int)(255*arrival));
            c.translate(hinge,(getHeight()-h)*.5f);
            // Show only the exposed portion of the rear leaf. Never stack two rims.
            float reveal=front?reach:0;
            if(reveal<w-half){
                c.save();
                c.clipRect(reveal,0,w-half,h);
                c.translate(-half,0);
                drawChild(c,inner,getDrawingTime());
                c.drawARGB((int)(220*(1-seg(open,.15f,.95f))),0,0,0);
                c.restore();
            }
            if(reach>=1){
                c.save();
                if(front)c.translate(-thickness,0);
                c.scale(face,1);
                if(front){
                    drawChild(c,cover,getDrawingTime());
                    c.clipPath(cover.shell);
                    if(time<850){
                        c.save();c.translate(-half+half*2.2f*seg(time,260,850),0);glint.draw(c);c.restore();
                    }
                }else{
                    c.translate(-half,0);
                    c.clipRect(0,0,half,h);
                    drawChild(c,inner,getDrawingTime());
                }
                // Dim the grazing surface to opaque graphite before it collapses into a line.
                int dark=Math.round(255*(1-seg(face,.035f,.88f)));
                c.drawARGB(dark,12,14,18);
                c.restore();
            }
            if(thickness>.1f){
                c.save();
                c.translate((front?reach:-reach)-thickness,0);
                c.scale(thickness/edge.getBounds().width(),1);
                edge.draw(c);
                c.restore();
            }
            if(arrival<1)c.restore();
            c.restore();
        }
    }

    final class Panel extends FoldShell implements TextureView.SurfaceTextureListener {
        final String role,url;
        final Lib.Item item;
        final TextureView video;
        final FrameLayout content;
        final ImageView poster;
        final View ui;
        final TextView message;
        Lib.Slot slot;
        Surface surface;
        // All operations on a decoder are serialized on the media looper.
        // The view thread only owns the currently selected clip.
        Clip clip;
        final class Clip {
            private MediaPlayer decoder;
            void prepare(File file,Surface output){
                try{
                    MediaPlayer m=decoder=new MediaPlayer();
                    if(file!=null)m.setDataSource(file.getAbsolutePath());else m.setDataSource(url);
                    m.setSurface(output);m.setVolume(0,0);
                    m.setOnPreparedListener(x->{
                        if(decoder!=x)return;
                        int w=x.getVideoWidth(),h=x.getVideoHeight();
                        host.runOnUiThread(()->{
                            if(clip!=this||run!=epoch||failed)return;
                            if(item==null){
                                slot=new Lib.Slot();slot.w=w;slot.h=h;
                            }
                            transform();message.setText("");ready=true;advance();
                        });
                    });
                    m.setOnCompletionListener(x->host.runOnUiThread(()->{
                        if(clip==this&&run==epoch&&!failed)completed(Panel.this);
                    }));
                    m.setOnErrorListener((x,what,extra)->{error();return true;});
                    m.prepareAsync();
                }catch(Exception e){error();}
            }
            void start(float speed){
                try{
                    decoder.start();
                    if(Math.abs(speed-1f)>.01f)try{
                        decoder.setPlaybackParams(decoder.getPlaybackParams().setSpeed(speed));
                    }catch(Exception ignored){}
                }catch(Exception e){error();}
            }
            void error(){
                host.runOnUiThread(()->{if(clip==this&&run==epoch&&!failed)fail();});
            }
            void release(){
                MediaPlayer old=decoder;decoder=null;
                if(old!=null)try{old.release();}catch(Exception ignored){}
            }
        }
        Bitmap frame;
        boolean ready,started,failed,wanted,loading;
        int run;
        Panel(String role,Lib.Item item,String url){
            super(host,role);
            this.role=role;this.item=item;this.url=url;
            slot=item==null?null:item.slot(role);
            FrameLayout glass=new FrameLayout(getContext());glass.setBackgroundColor(Color.BLACK);
            addView(glass,new LayoutParams(-1,-1));
            content=new FrameLayout(getContext());glass.addView(content,new LayoutParams(-1,-1));
            video=new TextureView(getContext());
            video.setSurfaceTextureListener(this);
            content.addView(video,new LayoutParams(-1,-1));
            poster=new ImageView(getContext());poster.setScaleType(ImageView.ScaleType.MATRIX);
            content.addView(poster,new LayoutParams(-1,-1));
            ui=new View(getContext()){
                protected void onDraw(Canvas c){
                    if(original!=null&&original.getWidth()>0&&original.getHeight()>0&&Panel.this.role.equals(originalRole)){
                        c.save();
                        c.scale((float)getWidth()/original.getWidth(),(float)getHeight()/original.getHeight());
                        original.drawOverlays(c);c.restore();
                    }else if(overlay>0&&getWidth()>0)PhoneUi.draw(c,getContext(),getWidth(),getHeight(),role,overlay==2,status);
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
            Clip old=clip;clip=null;
            if(old!=null)UnfoldWallpaperService.media().post(old::release);
        }
        void fail(){
            failed=true;message.setText(L.t("Не удалось загрузить видео"));
            stage.cancel();
            onError.run();
        }
        void prepare(){
            run=epoch;wanted=true;
            message.setText(L.t("Загружаем…"));
            if(frame!=null){poster.setImageBitmap(frame);transform();message.setText("");}
            load();
        }
        void load(){
            if(!wanted||!resumed||loading||surface==null||clip!=null||ready||failed)return;
            loading=true;
            int request=run;
            boolean local=item!=null;
            boolean movie=!local||slot.video();
            Bitmap known=frame;
            Bg.run(()->{
                try{
                    File file=local?Lib.source(getContext(),item,slot):null;
                    Bitmap pic=known;
                    if(pic==null&&local)pic=Lib.decode(movie?Lib.still(getContext(),item,slot,"start"):file,1440);
                    if(pic==null&&file!=null&&movie){
                        android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
                        try{
                            r.setDataSource(file.getPath());
                            pic=r.getScaledFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST,1024,1024);
                        }finally{r.release();}
                    }
                    final File data=file;
                    if(pic!=null)pic.prepareToDraw();
                    final Bitmap still=pic;
                    host.runOnUiThread(()->{
                        if(request!=epoch||run!=request||!resumed)return;
                        loading=false;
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
                        Surface output=surface;
                        Clip next=clip=new Clip();
                        UnfoldWallpaperService.media().post(()->next.prepare(data,output));
                    });
                }catch(Exception ex){
                    host.runOnUiThread(()->{if(run==request&&epoch==request)fail();});
                }
            });
        }
        void start(){
            started=true;
            if(clip==null){
                int request=epoch;
                stage.postDelayed(()->{if(run==request&&epoch==request)completed(this);},900);return;
            }
            Clip current=clip;
            float speed=Store.speed(Store.prefs(getContext()));
            UnfoldWallpaperService.media().post(()->current.start(speed));
        }
        float displayAspect(){
            return (this==FoldPlayer.this.cover?FoldMesh.OUTER_W:FoldMesh.DISPLAY_W)/FoldMesh.DISPLAY_H;
        }
        float[] crop(){return Lib.effectiveCrop(slot,displayAspect());}
        Bitmap labels(){
            int h=Math.min(1440,Math.max(240,stage.getHeight()-2*dp(12)));
            int w=Math.round(h*displayAspect());
            Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(bitmap);
            if(original!=null&&role.equals(originalRole)&&original.getWidth()>0&&original.getHeight()>0){
                canvas.scale((float)w/original.getWidth(),(float)h/original.getHeight());
                original.drawOverlays(canvas);
            }else if(overlay>0)PhoneUi.draw(canvas,host,w,h,role,overlay==2,status);
            return bitmap;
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
            if(wanted&&started&&clip!=null&&poster.getVisibility()==VISIBLE)poster.setVisibility(INVISIBLE);
        }
        public boolean onSurfaceTextureDestroyed(SurfaceTexture t){
            boolean again=wanted;
            reset();surfaceRelease(t);
            if(again&&resumed)stage.post(()->{if(resumed&&run==-1)play();});
            return false;
        }
        void surfaceRelease(SurfaceTexture t){
            Surface s=surface;surface=null;
            UnfoldWallpaperService.media().post(()->{if(s!=null)s.release();t.release();});
        }
    }
}
