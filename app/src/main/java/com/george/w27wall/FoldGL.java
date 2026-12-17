package com.george.w27wall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.Surface;
import android.view.TextureView;
import java.util.concurrent.atomic.AtomicBoolean;
import static android.opengl.EGL14.*;

/** One EGL context per folding preview. TextureView keeps the preview controls above the scene. */
final class FoldGL extends TextureView implements TextureView.SurfaceTextureListener {
    static final String ENABLED="diag_fold_gl";
    interface Listener {
        void outputs(Surface outer, Surface inner);
        void firstFrame();
        void unavailable();
    }
    private final Listener listener;
    private final float[] adjustments;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final HandlerThread thread=new HandlerThread("Fold preview GL");
    private Handler gpu;
    private final AtomicBoolean queued=new AtomicBoolean();
    private volatile boolean closed,failed;
    private volatile float open;
    private volatile int width,height;
    private final int inset;
    private boolean uploaded,reported;
    private EGLDisplay display=EGL_NO_DISPLAY;
    private EGLContext context=EGL_NO_CONTEXT;
    private EGLSurface window=EGL_NO_SURFACE;
    private Surface target;
    private FoldScene scene;

    FoldGL(Context c,float[] adjustments,Listener listener){
        super(c);
        this.listener=listener;this.adjustments=adjustments;
        inset=Glass.dp(c,12);
        setOpaque(false);
        setSurfaceTextureListener(this);
    }

    private void runOnGL(Runnable task){
        if(closed||failed||gpu==null)return;
        gpu.post(()->{
            if(closed||failed)return;
            try{task.run();}
            catch(RuntimeException | OutOfMemoryError error){
                android.util.Log.w("FoldPreview","GL preview unavailable",error);
                failed=true;
                ui.post(()->{if(!closed)listener.unavailable();});
            }
        });
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){
        if(closed)return;
        width=w;height=h;
        thread.start();gpu=new Handler(thread.getLooper());
        runOnGL(()->{
            display=eglGetDisplay(EGL_DEFAULT_DISPLAY);
            int[] version=new int[2];
            if(display==EGL_NO_DISPLAY||!eglInitialize(display,version,0,version,1))throw new IllegalStateException("EGL display");
            int[] attrs={EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,
                    EGL_DEPTH_SIZE,16,EGL_SURFACE_TYPE,EGL_WINDOW_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_NONE};
            EGLConfig[] configs=new EGLConfig[1];
            int[] n=new int[1];
            if(!eglChooseConfig(display,attrs,0,configs,0,1,n,0)||n[0]<1)throw new IllegalStateException("EGL config");
            context=eglCreateContext(display,configs[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
            target=new Surface(t);
            window=eglCreateWindowSurface(display,configs[0],target,new int[]{EGL_NONE},0);
            if(context==EGL_NO_CONTEXT||window==EGL_NO_SURFACE||!eglMakeCurrent(display,window,window,context))
                throw new IllegalStateException("EGL window");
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

    void pose(float progress){
        open=progress;
        redraw();
    }
    private void redraw(){
        if(!queued.compareAndSet(false,true))return;
        runOnGL(()->{
            queued.set(false);
            if(!uploaded)return;
            scene.render(width,height,inset,open);
            if(!eglSwapBuffers(display,window))throw new IllegalStateException("EGL swap");
        });
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){
        width=w;height=h;redraw();
    }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture t){
        if(!reported&&!closed&&!failed){
            reported=true;
            listener.firstFrame();
        }
    }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture t){
        closed=true;
        if(gpu==null)return true;
        // Decoder releases were enqueued by FoldPlayer.pause() before removal.
        UnfoldWallpaperService.media().post(()->gpu.post(()->{
            try{
                if(scene!=null)scene.release();
                if(display!=EGL_NO_DISPLAY){
                    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
                    if(window!=EGL_NO_SURFACE)eglDestroySurface(display,window);
                    if(context!=EGL_NO_CONTEXT)eglDestroyContext(display,context);
                    eglTerminate(display);
                    eglReleaseThread();
                }
            }finally{
                if(target!=null)target.release();
                t.release();
                thread.quitSafely();
            }
        }));
        return false;
    }
}
