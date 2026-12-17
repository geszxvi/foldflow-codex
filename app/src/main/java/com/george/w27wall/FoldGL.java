package com.george.w27wall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.Choreographer;
import static android.opengl.EGL14.*;

/** Present the animated handset directly, below the normal preview controls. */
final class FoldGL extends SurfaceView implements SurfaceHolder.Callback {
    static final String LAST="diag_fold_frames";
    static final String ENABLED="diag_fold_gl";
    // Samsung regional model IDs. A Fold8, Flip or a similar display ratio isn't sufficient.
    static boolean supported(){
        if(!"samsung".equalsIgnoreCase(android.os.Build.MANUFACTURER))return false;
        String id=android.os.Build.MODEL.trim().toUpperCase(java.util.Locale.ROOT);
        if(id.endsWith("/DS"))id=id.substring(0,id.length()-3);
        return switch(id){
            case "SM-F976B","SM-F976BE","SM-F976U","SM-F976U1","SM-F976W","SM-F976Z",
                 "SM-F976Q","SM-F976C","SM-F976N","SM-F9760","SM-F9760V","SCG39","SC-56G" -> true;
            default -> false;
        };
    }
    static boolean enabled(Context context){
        return supported() && Store.foldable(context) && Store.prefs(context).getBoolean(ENABLED,true);
    }

    interface Listener {
        void outputs(Surface outer, Surface inner);
        void firstFrame();
        void startInner();
        void unfolded();
        void unavailable();
    }
    private final Listener listener;
    private final float[] adjustments;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final HandlerThread thread=new HandlerThread("Fold preview GL",android.os.Process.THREAD_PRIORITY_DISPLAY);
    private Handler gpu;
    // Only the EGL looper owns the clock and pending frame. A decoder notification
    // invalidates its texture, it never submits a second pose for the same refresh.
    private Choreographer clock;
    private final Choreographer.FrameCallback tick=this::drawFrame;
    private boolean pending,turning,innerSent;
    private long startNanos, durationNanos;
    private volatile boolean closed,failed;
    private float open;
    private volatile int width,height;
    private final int inset;
    private boolean uploaded,reported;
    private EGLDisplay display=EGL_NO_DISPLAY;
    private EGLContext context=EGL_NO_CONTEXT;
    private EGLSurface window=EGL_NO_SURFACE;
    private final Object surfaceUse=new Object();
    private long firstSwap,lastSwap,longestGap,slowestSwap,slowestDraw;
    private int intervals;
    private FoldScene scene;

    FoldGL(Context c,float[] adjustments,Listener listener){
        super(c);
        this.listener=listener;this.adjustments=adjustments;
        inset=Glass.dp(c,12);
        getHolder().setFormat(PixelFormat.RGBA_8888);
        getHolder().addCallback(this);
    }

    private void runOnGL(Runnable task){
        if(closed||failed||gpu==null)return;
        gpu.post(()->{
            if(closed||failed)return;
            try{task.run();}
            catch(RuntimeException | OutOfMemoryError error){fail(error);}
        });
    }

    private void fail(Throwable error){
        android.util.Log.w("FoldPreview","GL preview unavailable",error);
        failed=true;
        ui.post(()->{if(!closed)listener.unavailable();});
    }

    @Override public void surfaceCreated(SurfaceHolder holder){
        if(closed)return;
        Surface target=holder.getSurface();
        width=holder.getSurfaceFrame().width();
        height=holder.getSurfaceFrame().height();
        // Request a seamless high refresh rate early, while the cover is still preparing.
        // Android retains control of power limits and the actual display mode.
        try{
            target.setFrameRate(120f,Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
        }catch(IllegalArgumentException | IllegalStateException ignored){}
        thread.start();gpu=new Handler(thread.getLooper());
        runOnGL(()->{
            clock=Choreographer.getInstance();
            display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
            int[] version=new int[2];
            if(display==EGL_NO_DISPLAY||!eglInitialize(display,version,0,version,1))throw new IllegalStateException("EGL display");
            int[] attrs={EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,
                    EGL_DEPTH_SIZE,16,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_NONE};
            EGLConfig[] configs=new EGLConfig[1];
            int[] n=new int[1];
            if(!eglChooseConfig(display,attrs,0,configs,0,1,n,0)||n[0]<1)throw new IllegalStateException("EGL config");
            context=eglCreateContext(display,configs[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
            synchronized(surfaceUse){
                if(closed)return;
                window=eglCreateWindowSurface(display,configs[0],target,new int[]{EGL_NONE},0);
                if(context==EGL_NO_CONTEXT||window==EGL_NO_SURFACE||!eglMakeCurrent(display,window,window,context))
                    throw new IllegalStateException("EGL window");
                // Submit a black frame immediately, before the streams start producing data.
                android.opengl.GLES20.glClearColor(0,0,0,1);
                android.opengl.GLES20.glClear(android.opengl.GLES20.GL_COLOR_BUFFER_BIT);
                if(!eglSwapBuffers(display,window))throw new IllegalStateException("EGL init");
            }
            scene=new FoldScene(gpu,this::redraw,adjustments);
            ui.post(()->{
                if(!closed&&!failed)listener.outputs(scene.cover.output,scene.inner.output);
            });
        });
    }

    void prepare(Bitmap outer,Bitmap outerUi,float[] outerCrop,Bitmap inner,Bitmap innerUi,float[] innerCrop){
        runOnGL(()->{
            scene.cover.upload(outer,outerUi,outerCrop);
            scene.inner.upload(inner,innerUi,innerCrop);
            uploaded=true;
            redraw();
        });
    }

    void unfold(){
        float scale=android.os.Build.VERSION.SDK_INT>=33
                ? android.animation.ValueAnimator.getDurationScale()
                : (android.animation.ValueAnimator.areAnimatorsEnabled()?1f:0f);
        runOnGL(()->{
            if(turning||open>=1)return;
            startNanos=-1;
            durationNanos=(long)(1_300_000_000L*(double)scale);
            turning=true;
            redraw();
        });
    }
    private void redraw(){
        if(pending||!uploaded||closed||failed)return;
        pending=true;
        clock.postFrameCallback(tick);
    }
    private void drawFrame(long frameNanos){
        pending=false;
        if(closed||failed)return;
        try{
            if(turning){
                if(startNanos<0)startNanos=frameNanos;
                double t=durationNanos<=0 ? 1 : Math.min(1,(frameNanos-startNanos)/(double)durationNanos);
                // Ease into a nearly constant angular speed. The projected edge already
                // accelerates as it approaches side-on, so avoid a second speed peak.
                double ramp=.14;
                double u=Math.min(t,1-t);
                double a=(u<ramp ? .5*(u-ramp/Math.PI*Math.sin(Math.PI*u/ramp))
                        : u-.5*ramp)/(1-ramp);
                open=(float)(t<.5?a:1-a);
                if(open<1)redraw();  // request the next vsync before the driver can block
                if(!innerSent && open>=.15f){
                    innerSent=true;
                    ui.post(()->{if(!closed&&!failed)listener.startInner();});
                }
            }
            long begin=System.nanoTime(),beforeSwap;
            synchronized(surfaceUse){
                if(closed)return;
                scene.render(width,height,inset,open);
                beforeSwap=System.nanoTime();
                if(!eglSwapBuffers(display,window))throw new IllegalStateException("EGL swap");
            }
            if(!reported){
                reported=true;
                ui.post(()->{if(!closed&&!failed)listener.firstFrame();});
            }
            if(turning){
                long now=System.nanoTime();
                if(lastSwap!=0){
                    longestGap=Math.max(longestGap,now-lastSwap);
                    intervals++;
                }else firstSwap=now;
                lastSwap=now;
                slowestSwap=Math.max(slowestSwap,now-beforeSwap);
                slowestDraw=Math.max(slowestDraw,beforeSwap-begin);
                if(open>=1){
                    turning=false;
                    ui.post(()->{if(!closed&&!failed)listener.unfolded();});
                    if(intervals>0 && lastSwap>firstSwap){
                        String report=Math.round(intervals*1e9/(lastSwap-firstSwap))+","+
                                Math.round(longestGap/1e6)+","+Math.round(slowestDraw/1e6)+","+Math.round(slowestSwap/1e6);
                        Store.prefs(getContext()).edit().putString(LAST,report).apply();
                    }
                }
            }
        }catch(RuntimeException | OutOfMemoryError error){fail(error);}
    }
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int w,int h){
        width=w;height=h;
        runOnGL(this::redraw);
    }
    @Override public void surfaceDestroyed(SurfaceHolder holder){
        synchronized(surfaceUse){closed=true;}
        if(gpu==null)return;
        // Decoder releases were enqueued by FoldPlayer.pause() before removal.
        UnfoldWallpaperService.media().post(()->gpu.post(()->{
            try{
                if(clock!=null)clock.removeFrameCallback(tick);
                if(scene!=null)scene.release();
                if(display!=EGL_NO_DISPLAY){
                    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
                    if(window!=EGL_NO_SURFACE)eglDestroySurface(display,window);
                    if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
                    eglTerminate(display);
                    eglReleaseThread();
                }
            }finally{
                thread.quitSafely();
            }
        }));
    }
}
