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
    final Panel cover,inner;
    final boolean fold,embedded;
    final String pair;
    final float[] adjustments;
    final PhoneUi.Status status;
    final LiveShot original;
    String originalRole;
    Panel active;
    boolean sequence,resumed;
    private boolean coverDone,innerDone;
    private int epoch;
    int overlay;
    Runnable onEnter=()->{},onEnd=()->{},onError=()->{};
    interface Progress { void set(float p); }
    Progress onProgress=p->{};

    FoldPlayer(Activity host,Lib.Item a,Lib.Item b,String u,String v,String pair,
               float[] adjustments,int overlay,LiveShot original){
        this.host=host;this.pair=pair;this.overlay=overlay;this.original=original;
        this.adjustments=adjustments;embedded=original!=null;
        status=PhoneUi.Status.get(host);
        boolean hasA=a!=null||u!=null;
        fold=Store.foldable(host)&&hasA&&(b!=null||v!=null);
        stage=new Stage();
        cover=hasA?new Panel(Store.COVER,a,u):null;
        inner=fold||!hasA?new Panel(Store.INNER,b,v):null;
        if(cover!=null)stage.addView(cover);
        if(inner!=null)stage.addView(inner);
        active=hasA?cover:inner;
    }

    private int dp(int n){return Glass.dp(host,n);}
    void play(boolean inside,boolean both){
        pause();
        resumed=true;
        sequence=both&&fold;
        coverDone=innerDone=false;
        active=cover==null||inside&&inner!=null&&!sequence?inner:cover;
        stage.reset();
        active.prepare();
        if(sequence)inner.prepare();
    }
    void pause(){
        resumed=false;++epoch;
        stage.cancel();
        if(cover!=null)cover.reset();
        if(inner!=null)inner.reset();
    }
    void dispose(){
        pause();
        if(cover!=null)cover.dispose();
        if(inner!=null)inner.dispose();
    }
    void cycleUi(){
        overlay=(overlay+1)%3;
        if(cover!=null)cover.ui.invalidate();
        if(inner!=null)inner.ui.invalidate();
    }
    private void advance(){
        if(!resumed||active==null||active.started||!active.ready||active.failed)return;
        if(!sequence){active.start();return;}
        if(active!=cover||inner.failed||stage.entering)return;
        if(!inner.ready){cover.message.setText(L.t("Загружаем…"));return;}
        cover.message.setText("");
        onEnter.run();
        stage.enter();
    }
    private void completed(Panel p){
        if(!resumed||p!=active||!sequence)return;
        if(p==cover){coverDone=true;stage.openWhenReady();}
        else{innerDone=true;finishWhenReady();}
    }
    private void finishWhenReady(){
        if(!innerDone||stage.open<1||!resumed)return;
        int request=epoch;
        stage.postDelayed(()->{if(request==epoch&&resumed)onEnd.run();},160);
    }

    // Same entrance, camera distances, hinge and easing as the original 13.0 model.
    // Clip a single live inner display twice so both leaves always show the same frame.
    final class Stage extends FrameLayout {
        final View phone=new View(host),body=new View(host),left=new View(host);
        final android.view.animation.PathInterpolator outE=new android.view.animation.PathInterpolator(.2f,0,0,1);
        final android.view.animation.PathInterpolator inOut=new android.view.animation.PathInterpolator(.45f,0,.15f,1);
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF projected=new RectF(),leaf=new RectF();
        final Matrix leafTransform=new Matrix();
        final Path coverOutline=new Path();
        final android.graphics.drawable.GradientDrawable spine=gradient(0xff3a3a3e,0xffe6e6ea,0xff6e6e73);
        final android.graphics.drawable.GradientDrawable glint=gradient(0x00ffffff,0x30ffffff,0x00ffffff);
        ValueAnimator animation;
        float open,arrival,time;
        boolean entering,arrived,opening;
        Stage(){
            super(host);
            float d=getResources().getDisplayMetrics().density;
            phone.setCameraDistance(9000*d);left.setCameraDistance(7000*d);body.setCameraDistance(7000*d);
            spine.setCornerRadius(dp(3));
            setClipChildren(false);
        }
        private android.graphics.drawable.GradientDrawable gradient(int... colors){
            return new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,colors);
        }
        private float seg(float t,float a,float b){return Math.max(0,Math.min(1,(t-a)/(b-a)));}
        void cancel(){
            if(animation!=null){animation.removeAllUpdateListeners();animation.cancel();animation=null;}
        }
        void reset(){
            entering=arrived=opening=false;
            time=arrival=0;open=active==inner?1:0;
            onProgress.set(open);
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
                if(opening)onProgress.set(open);
                invalidate();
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
            animateTime(850,2150);
        }
        @Override protected void onMeasure(int ws,int hs){
            int w=MeasureSpec.getSize(ws),h=MeasureSpec.getSize(hs);
            setMeasuredDimension(w,h);
            float ratio=sequence?inner.aspect:active.aspect;
            int height=Math.max(2,Math.min(h-(embedded?0:dp(24)),Math.round((w-(embedded?0:dp(6)))/ratio)));
            for(int i=0;i<getChildCount();i++){
                Panel p=(Panel)getChildAt(i);
                int pw=Math.round(height*p.aspect);
                if(sequence&&p==cover)pw=(Math.round(height*ratio)+1)/2;
                p.measure(MeasureSpec.makeMeasureSpec(Math.max(2,pw),MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(height,MeasureSpec.EXACTLY));
            }
        }
        @Override protected void onLayout(boolean change,int l,int t,int r,int b){
            for(int i=0;i<getChildCount();i++){
                View v=getChildAt(i);v.layout(0,0,v.getMeasuredWidth(),v.getMeasuredHeight());
            }
            if(!fold)return;
            int w=inner.getWidth(),h=inner.getHeight(),half=w/2;
            phone.layout(0,0,w,h);body.layout(0,0,w-half,h);left.layout(0,0,half,h);
            phone.setPivotX(w/2f);phone.setPivotY(h/2f);
            left.setPivotX(half);left.setPivotY(h/2f);body.setPivotX(0);body.setPivotY(h/2f);
            spine.setBounds(half-dp(4),dp(18),half+dp(1),h-dp(18));
            glint.setBounds(0,0,half/2,h);
            coverOutline.rewind();
            coverOutline.addRoundRect(0,0,w-half,h,dp(26),dp(26),Path.Direction.CW);
        }
        private void drawPanel(Canvas c,Panel p){
            c.save();c.translate((getWidth()-p.getWidth())*.5f,(getHeight()-p.getHeight())*.5f);
            drawChild(c,p,getDrawingTime());c.restore();
        }
        // Project both leaves, including their near edges, into stage coordinates.
        // Leave headroom for the perspective turn and return to 1:1 when flat.
        private float fit(int w,int h,int half,float p){
            projected.set(half,0,w,h);
            phone.getMatrix().mapRect(projected);
            leafTransform.set(phone.getMatrix());
            if(p<.5f){
                body.setRotationY(-180*p);
                leafTransform.preTranslate(half,0);
                leafTransform.preConcat(body.getMatrix());
                leaf.set(0,0,w-half,h);
            }else{
                left.setRotationY(180*(1-p));
                leafTransform.preConcat(left.getMatrix());
                leaf.set(0,0,half,h);
            }
            leafTransform.mapRect(leaf);
            projected.union(leaf);
            float extentX=Math.max(w-2*projected.left,2*projected.right-w);
            float extentY=Math.max(h-2*projected.top,2*projected.bottom-h);
            float room=1-p;
            float limit=Math.min((getWidth()-dp(6)*room)/Math.max(1,extentX),
                    (getHeight()-dp(12)*room)/Math.max(1,extentY));
            float scale=Math.min(1,getHeight()/(h*(1+.12f*room)));
            return Math.max(.01f,Math.min(scale,limit));
        }
        @Override protected void dispatchDraw(Canvas c){
            if(active==null)return;
            if(!sequence){drawPanel(c,active);return;}
            if(!entering){
                // TextureView creates its surface only on the first hardware draw.
                c.saveLayerAlpha(0,0,getWidth(),getHeight(),1);
                drawPanel(c,inner);drawPanel(c,cover);c.restore();
                if(!embedded&&!cover.failed&&!inner.failed){
                    paint.setTextSize(13*getResources().getDisplayMetrics().scaledDensity);
                    paint.setTextAlign(Paint.Align.CENTER);paint.setColor(Glass.TEXT_2);
                    c.drawText(L.t("Загружаем…"),getWidth()*.5f,getHeight()*.5f,paint);
                }
                return;
            }
            if(open>=1){drawPanel(c,inner);return;}
            int w=inner.getWidth(),h=inner.getHeight(),half=w/2;
            float p=open,b=arrival;
            c.save();

            phone.setScaleX(.86f+.14f*b);phone.setScaleY(.86f+.14f*b);
            phone.setTranslationX(-half/2f*(1-p));phone.setTranslationY(dp(30)*(1-b));
            phone.setRotationY((-26+12*b)*(1-p));
            float fit=fit(w,h,half,p);
            if(b<1)c.saveLayerAlpha(0,0,getWidth(),getHeight(),(int)(255*b));
            c.scale(fit,fit,getWidth()*.5f,getHeight()*.5f);
            c.translate((getWidth()-w)*.5f,(getHeight()-h)*.5f);
            c.concat(phone.getMatrix());
            if(p>0){
                c.save();c.clipRect(half,0,w,h);
                drawChild(c,inner,getDrawingTime());
                c.drawARGB((int)(255*.92f*(1-seg(p,.15f,.95f))),0,0,0);c.restore();
            }
            c.save();
            if(p<.5f){
                c.translate(half,0);c.concat(body.getMatrix());
                c.clipPath(coverOutline);
                drawChild(c,cover,getDrawingTime());
                paint.setColor(0x33ffffff);
                c.drawCircle((w-half)*.5f,dp(16),dp(4),paint);
                paint.setColor(Color.BLACK);
                c.drawCircle((w-half)*.5f,dp(16),dp(3),paint);
                c.drawARGB((int)(255*Math.min(.7f,p*1.5f)),0,0,0);
                if(time<850){
                    c.translate(-half+half*2.2f*seg(time,260,850),0);glint.draw(c);
                }
            }else{
                float q=(p-.5f)*2;
                c.concat(left.getMatrix());
                c.clipRect(0,0,half,h);drawChild(c,inner,getDrawingTime());
                c.drawARGB((int)(255*.75f*(1-q)),0,0,0);
            }
            c.restore();
            spine.setAlpha((int)(255*(1-seg(p,.6f,1))));spine.draw(c);
            if(b<1)c.restore();
            c.restore();
        }
    }

    final class Panel extends FrameLayout implements TextureView.SurfaceTextureListener {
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
        File demo;
        Bitmap frame;
        boolean ready,started,failed,wanted,loading;
        int run;
        Panel(String role,Lib.Item item,String url){
            super(host);
            this.role=role;this.item=item;this.url=url;
            aspect=Store.aspect(getContext(),role);
            slot=item==null?null:item.slot(role);
            int pad=dp(3);setPadding(pad,pad,pad,pad);
            setBackground(Glass.chrome(getContext(),dp(26),true));
            FrameLayout glass=new FrameLayout(getContext());glass.setBackgroundColor(Color.BLACK);
            Glass.roundClip(glass,dp(23));addView(glass,new LayoutParams(-1,-1));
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
        void dispose(){if(demo!=null)demo.delete();}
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
            File saved=demo;
            boolean movie=!local||slot.video();
            Bitmap known=frame;
            Bg.run(()->{
                File temp=null;
                try{
                    File file=local?Lib.source(getContext(),item,slot):saved;
                    if(!local&&pair!=null&&(file==null||!file.exists())){
                        temp=File.createTempFile("ff-preview-",".mp4",host.getCacheDir());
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
                    if(pic!=null)pic.prepareToDraw();
                    final Bitmap still=pic;
                    host.runOnUiThread(()->{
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
                        Surface output=surface;
                        Clip next=clip=new Clip();
                        UnfoldWallpaperService.media().post(()->next.prepare(data,output));
                    });
                }catch(Exception ex){
                    if(temp!=null)temp.delete();
                    host.runOnUiThread(()->{if(run==request&&epoch==request)fail();});
                }
            });
        }
        void start(){
            started=true;
            if(clip==null){
                int request=epoch;
                postDelayed(()->{if(run==request&&epoch==request)completed(this);},900);return;
            }
            Clip current=clip;
            float speed=Store.speed(Store.prefs(getContext()));
            UnfoldWallpaperService.media().post(()->current.start(speed));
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
            if(again&&resumed)stage.post(()->{if(resumed&&run==-1)play(active==inner,sequence);});
            return false;
        }
        void surfaceRelease(SurfaceTexture t){
            Surface s=surface;surface=null;
            UnfoldWallpaperService.media().post(()->{if(s!=null)s.release();t.release();});
        }
    }
}
