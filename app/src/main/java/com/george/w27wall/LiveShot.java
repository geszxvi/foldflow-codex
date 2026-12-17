package com.george.w27wall;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Build;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Экран на макете вкладки «Экраны»: обои с той же обрезкой, что и на телефоне, плюс живые эффекты
 * (блёстки, рябь, затемнение, параллакс) и слой с иконками. Касание — проиграть анимацию,
 * долгое нажатие — меню, взмах в сторону — «сложить/раскрыть».
 */
final class LiveShot extends FrameLayout {

    interface Gestures { void tap(); void longPress(); }

    private final FrameLayout content;      // то, что двигается параллаксом и «рябит»
    private final ImageView still;
    private final View dim;
    private final Sparkles sparkles;
    private final PhoneUi ui;
    private TextureView tex;
    private String stream;
    private Playback playback;
    private Lib.Item item;
    private Lib.Slot slot;
    private String screen;

    String screen() { return screen; }
    private Gestures gestures;
    private final GestureDetector gd;

    LiveShot(Context c) {
        super(c);
        content = new FrameLayout(c);
        addView(content, new LayoutParams(-1, -1));
        still = new ImageView(c);
        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        content.addView(still, new LayoutParams(-1, -1));
        dim = new View(c);
        dim.setBackgroundColor(0xFF000000);
        dim.setAlpha(0f);
        addView(dim, new LayoutParams(-1, -1));
        sparkles = new Sparkles(c);
        sparkles.setVisibility(GONE);
        addView(sparkles, new LayoutParams(-1, -1));
        ui = new PhoneUi(c);
        addView(ui, new LayoutParams(-1, -1));

        gd = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                if (rippleOn) ripple(e.getX(), e.getY());
                if (gestures != null) gestures.tap();
                return true;
            }
            @Override public void onLongPress(MotionEvent e) {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                if (gestures != null) gestures.longPress();
            }
        });
    }

    void setGestures(Gestures g) { gestures = g; }

    @Override public boolean onTouchEvent(MotionEvent e) {
        return gd.onTouchEvent(e) || super.onTouchEvent(e);
    }

    // ---------- обои ----------

    void setDarkText(boolean dark){ui.setDarkText(dark);}

    // Static home tiles retain their configured hold frame. A full-size preview
    // starts from the opening pose and hands over to video on the first update.
    void bind(Lib.Item it,Lib.Slot s,String role){
        setSource(it,s,role,null);
        if(s==null)return;
        if(s.video())loadHold();
        else Thumbs.local(still,Thumbs.key(it,s,role,1200),()->Lib.preview(getContext(),it,s,role,1200));
    }
    void open(Lib.Item it,String role,String url){
        Lib.Slot s=it==null?null:it.slot(role);
        if(s==null&&url!=null){s=new Lib.Slot();s.type="video";}
        if(s==null||!s.video()){bind(it,s,role);return;}
        setSource(it,s,role,url);
        play();
    }
    private void setSource(Lib.Item it,Lib.Slot s,String role,String url){
        stop();
        item=it;slot=s;screen=role;stream=url;
        ui.setScreen(role);
        still.setTag(null);still.setImageDrawable(null);
        still.resetPivot();
        still.setScaleX(1);still.setScaleY(1);
        still.setTranslationX(0);still.setTranslationY(0);
        still.setScaleType(canPlay()?ImageView.ScaleType.FIT_XY:ImageView.ScaleType.CENTER_CROP);
        if(canPlay())fitVideo();
    }
    private void loadHold(){
        boolean mid="middle".equals(Store.prefs(getContext()).getString(Store.KEY_HOLD,"end"));
        loadFrame(mid?"mid":"end",mid?1201:1200);
    }
    private void loadFrame(String which,int key){
        Lib.Item it=item;Lib.Slot s=slot;
        if(it==null||s==null)return;
        Thumbs.local(still,Thumbs.key(it,s,screen,key),()->Lib.decode(Lib.still(getContext(),it,s,which),1200));
    }
    private void fitVideo(){
        int w=getWidth(),h=getHeight();
        if(!canPlay()||w<1||h<1||slot.w<=0||slot.h<=0)return;
        float[] c=Lib.effectiveCrop(slot,(float)w/h);
        float sx=1/(c[2]-c[0]),sy=1/(c[3]-c[1]);
        float dx=-c[0]*w*sx,dy=-c[1]*h*sy;
        still.setPivotX(0);still.setPivotY(0);
        still.setScaleX(sx);still.setScaleY(sy);
        still.setTranslationX(dx);still.setTranslationY(dy);
        if(tex!=null){
            Matrix mx=new Matrix();mx.setScale(sx,sy);mx.postTranslate(dx,dy);
            tex.setTransform(mx);
        }
    }

    boolean canPlay() { return slot != null && slot.video(); }

    /** Проиграть анимацию с начала, как при раскрытии. */
    void play() {
        if (slot == null) return;
        if (!canPlay()) {
            still.setAlpha(0f); still.setScaleX(1.1f); still.setScaleY(1.1f);
            still.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(900).start();
            return;
        }
        stop();
        still.setImageDrawable(null);
        loadFrame("start",1202);
        TextureView view=tex=new TextureView(getContext());
        view.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            boolean rendered;
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st,int w,int h){
                if(view!=tex)return;
                fitVideo();
                Playback next=playback=new Playback(new Surface(st));
                UnfoldWallpaperService.media().post(next::prepare);
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st,int w,int h){
                if(view==tex)fitVideo();
            }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st){
                if(view==tex)release();
                UnfoldWallpaperService.media().post(st::release);
                return false;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st){
                if(view!=tex||rendered)return;
                rendered=true;
                still.setAlpha(0f);
                loadHold();
            }
        });
        content.addView(view,0,new LayoutParams(-1,-1));
    }

    private final class Playback {
        final Surface output;
        final boolean remote=stream!=null;
        final String path=remote?stream:Lib.source(getContext(),item,slot).getAbsolutePath();
        final float speed=Store.speed(Store.prefs(getContext()));
        MediaPlayer decoder;
        Playback(Surface surface){output=surface;}
        void prepare(){
            try{
                MediaPlayer mp=decoder=new MediaPlayer();
                mp.setDataSource(path);
                mp.setSurface(output);mp.setVolume(0,0);
                mp.setOnPreparedListener(m->{
                    if(decoder!=m)return;
                    int w=m.getVideoWidth(),h=m.getVideoHeight();
                    if(remote)post(()->{
                        if(playback!=this)return;
                        slot.w=w;slot.h=h;fitVideo();
                    });
                    try{
                        m.start();
                        if(Math.abs(speed-1f)>.01f)try{
                            m.setPlaybackParams(m.getPlaybackParams().setSpeed(speed));
                        }catch(Exception ignored){}
                    }catch(Exception e){fail();}
                });
                mp.setOnCompletionListener(m->post(()->{
                    if(playback!=this)return;
                    if(remote)release();else stop();
                }));
                mp.setOnErrorListener((m,what,extra)->{fail();return true;});
                mp.prepareAsync();
            }catch(Exception e){fail();}
        }
        void fail(){
            post(()->{
                if(playback!=this)return;
                stop();loadHold();
                android.widget.Toast.makeText(getContext(),L.t("Не удалось загрузить видео"),android.widget.Toast.LENGTH_SHORT).show();
            });
        }
        void dispose(){
            MediaPlayer old=decoder;decoder=null;
            if(old!=null)try{old.release();}catch(Exception ignored){}
            output.release();
        }
    }
    void freeze(){release();}
    private void release(){
        Playback old=playback;playback=null;
        if(old!=null)UnfoldWallpaperService.media().post(old::dispose);
    }
    void stop(){
        release();
        TextureView old=tex;tex=null;
        if(old!=null&&old.getParent()==content)content.removeView(old);
        still.animate().cancel();still.setAlpha(1f);
    }

    // ---------- эффекты ----------

    private boolean rippleOn, parallaxOn;

    /** Применить текущие настройки эффектов к макету. */
    void applyFx(android.content.SharedPreferences p, boolean showIcons) {
        boolean d = p.getBoolean(Store.FX_DIM, false);
        float a = d ? p.getInt(Store.FX_DIM_LEVEL, 30) * 0.008f : 0f;
        if (p.getBoolean(Store.FX_NIGHT, false) && Store.isNight(p)) a = Math.max(a, p.getInt(Store.FX_NIGHT_LEVEL, 40) * 0.008f);
        dim.animate().alpha(a).setDuration(250).start();
        boolean sp = p.getBoolean(Store.FX_SPARKLES, false);
        if (sp && sparkles.getVisibility() != VISIBLE) {
            sparkles.setAlpha(0f);
            sparkles.setVisibility(VISIBLE);
            sparkles.animate().alpha(1f).setDuration(300).start();
            sparkles.invalidate();
        }
        if (!sp) sparkles.setVisibility(GONE);
        rippleOn = p.getBoolean(Store.FX_RIPPLE, false);
        ui.setHome(showIcons);
        Boolean tl = Tone.lightOn(getContext(), screen);     // цвет текста — как сейчас на телефоне
        ui.setDarkText(tl != null && tl);
        // настройка картинки — та же формула, что в шейдере обоев
        setAdjust(Store.adjust(p));
        boolean px = p.getBoolean(Store.FX_PARALLAX, false);
        if (px != parallaxOn) {
            parallaxOn = px;
            content.animate().scaleX(px ? 1.07f : 1f).scaleY(px ? 1.07f : 1f).translationX(0).translationY(0).setDuration(250).start();
            updateSensor();
        }
    }

    private ValueAnimator ripple;
    private static final String RIPPLE_AGSL =
            "uniform shader image;\n uniform float2 center;\n uniform float t;\n uniform float2 size;\n" +
            "half4 main(float2 p) {\n float2 d = p - center;\n float len = length(d);\n float r = len / size.y;\n" +
            " float front = t * 0.55;\n float band = (1.0 - smoothstep(0.0, 0.22, abs(r - front)));\n" +
            " float wave = sin((r - front) * 70.0) * band * exp(-2.2 * t);\n" +
            " float2 dir = len > 0.001 ? d / len : float2(0.0);\n half4 c = image.eval(p + dir * wave * 0.016 * size.y);\n" +
            " return half4(c.rgb + half3(max(wave, 0.0) * 0.09), c.a);\n}\n";

    static final String ADJUST_AGSL =
            "uniform shader image;\n uniform float3 a0;\n uniform float3 a1;\n uniform float3 a2;\n uniform float2 size;\n" +
            "half4 main(float2 p) {\n half4 col = image.eval(p);\n float3 c = float3(col.rgb);\n" +
            " c *= exp2(a0.x * 0.9);\n" +
            " c = (c - 0.5) * (1.0 + a0.y * (a0.y > 0.0 ? 0.8 : 0.6)) + 0.5;\n" +
            " float l = dot(c, float3(0.2126, 0.7152, 0.0722));\n" +
            " c += a0.z * 0.32 * smoothstep(0.45, 1.0, l);\n" +
            " c += a1.x * 0.32 * (1.0 - smoothstep(0.0, 0.55, l));\n" +
            " l = dot(c, float3(0.2126, 0.7152, 0.0722));\n" +
            " c = mix(float3(l), c, 1.0 + a1.y);\n" +
            " float cs = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));\n" +
            " c = mix(float3(l), c, 1.0 + a1.z * (1.0 - clamp(cs, 0.0, 1.0)) * 1.3);\n" +
            " c += float3(0.09, 0.02, -0.09) * a2.x;\n" +
            " c += float3(0.05, -0.07, 0.05) * a2.y;\n" +
            " float2 vd = (p / size - 0.5) * 1.35;\n" +
            " float v = smoothstep(0.3, 0.95, length(vd));\n" +
            " c *= 1.0 - a2.z * v * (a2.z > 0.0 ? 0.75 : 0.35);\n" +
            " return half4(half3(clamp(c, 0.0, 1.0)), col.a);\n}\n";

    private RenderEffect adjustFx;
    private RuntimeShader adjustSh;
    private float[] lastAdj;

    /** Настройка картинки поверх обоев превью (на Android 13+ — точно как на обоях, ниже — без «светлых/теней/виньетки»). */
    void setAdjust(float[] a) {
        if (lastAdj != null && java.util.Arrays.equals(lastAdj, a)) return;
        lastAdj = a.clone();
        if (!Store.adjusted(a)) {
            adjustFx = null;
            if (ripple == null || !ripple.isRunning()) content.setRenderEffect(null);
            content.setLayerType(LAYER_TYPE_NONE, null);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            if (adjustSh == null) adjustSh = new RuntimeShader(ADJUST_AGSL);
            adjustSh.setFloatUniform("a0", a[0], a[1], a[2]);
            adjustSh.setFloatUniform("a1", a[3], a[4], a[5]);
            adjustSh.setFloatUniform("a2", a[6], a[7], a[8]);
            adjustSh.setFloatUniform("size", Math.max(1, getWidth()), Math.max(1, getHeight()));
            adjustFx = RenderEffect.createRuntimeShaderEffect(adjustSh, "image");
            if (ripple == null || !ripple.isRunning()) content.setRenderEffect(adjustFx);
        } else {
            android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
            cm.setSaturation(1f + a[4]);
            float k = (float) Math.pow(2, a[0] * 0.9) * (1f + a[1] * 0.7f), off = (0.5f - 0.5f * (1f + a[1] * 0.7f)) * 255f;
            cm.postConcat(new android.graphics.ColorMatrix(new float[]{
                    k, 0, 0, 0, off + (0.09f * a[6] + 0.05f * a[7]) * 255f,
                    0, k, 0, 0, off + (0.02f * a[6] - 0.07f * a[7]) * 255f,
                    0, 0, k, 0, off + (-0.09f * a[6] + 0.05f * a[7]) * 255f,
                    0, 0, 0, 1, 0}));
            Paint lp = new Paint();
            lp.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
            content.setLayerType(LAYER_TYPE_HARDWARE, lp);
        }
    }

    boolean homeUi() { return ui.home(); }

    /** Нарисовать поверх картинки то, что лежит над обоями: затемнение и интерфейс телефона — для кадров анимации раскрытия. */
    void drawOverlays(android.graphics.Canvas c) {
        if (dim.getAlpha() > 0f) c.drawColor(android.graphics.Color.argb(Math.round(dim.getAlpha() * 255), 0, 0, 0));
        if (ui.getWidth() > 0) {
            int s0 = c.save();
            c.translate(ui.getLeft(), ui.getTop());
            ui.draw(c);
            c.restoreToCount(s0);
        }
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        fitVideo();
        if (lastAdj != null) { float[] a = lastAdj; lastAdj = null; setAdjust(a); }   // виньетка — под новый размер
    }

    private void ripple(float x, float y) {
        if (Build.VERSION.SDK_INT < 33) return;
        if (ripple != null) ripple.cancel();
        RuntimeShader sh = new RuntimeShader(RIPPLE_AGSL);
        sh.setFloatUniform("center", x, y);
        sh.setFloatUniform("size", getWidth(), getHeight());
        ripple = ValueAnimator.ofFloat(0f, 2.4f);
        ripple.setDuration(2400);
        ripple.setInterpolator(new android.view.animation.LinearInterpolator());
        ripple.addUpdateListener(v -> {
            sh.setFloatUniform("t", (float) v.getAnimatedValue());
            RenderEffect re = RenderEffect.createRuntimeShaderEffect(sh, "image");
            content.setRenderEffect(adjustFx != null ? RenderEffect.createChainEffect(adjustFx, re) : re);
        });
        ripple.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator v) { content.setRenderEffect(adjustFx); }
        });
        ripple.start();
    }

    private android.hardware.SensorManager sm;
    private float[] base;
    private float px, py;
    private final ParallaxCalc calc = new ParallaxCalc();
    private float tx, ty;
    private boolean stepping;
    private long lastNs;

    /** Кадр параллакса в такт экрану: смещение мягко догоняет наклон, без рывков от событий датчика. */
    private final Runnable step = new Runnable() {
        @Override public void run() {
            long now = System.nanoTime();
            float dt = lastNs == 0 ? 0.016f : Math.min(0.05f, (now - lastNs) / 1e9f);
            lastNs = now;
            float k = 1f - (float) Math.exp(-dt * 8f);
            px += (tx - px) * k;
            py += (ty - py) * k;
            content.setTranslationX(px * getWidth() / 2f);
            content.setTranslationY(-py * getHeight() / 2f);
            if (Math.abs(tx - px) + Math.abs(ty - py) > 0.0003f && isAttachedToWindow()) postOnAnimation(this);
            else stepping = false;
        }
    };
    private final float[] pt = new float[2];

    private final android.hardware.SensorEventListener tilt = new android.hardware.SensorEventListener() {
        @Override
        public void onSensorChanged(android.hardware.SensorEvent e) {
            int r = 0;
            try { r = getDisplay() != null ? getDisplay().getRotation() : 0; } catch (Throwable ignored) { }
            if (!calc.update(e.values, r, pt)) return;
            tx = pt[0];
            ty = pt[1];
            if (!stepping) { stepping = true; lastNs = 0; postOnAnimation(step); }   // двигаем покадрово, плавно
        }
        @Override public void onAccuracyChanged(android.hardware.Sensor s, int a) { }
    };

    private static float clamp(float v) { return Math.max(-0.055f, Math.min(0.055f, v)); }

    private void updateSensor() {
        if (sm == null) sm = (android.hardware.SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
        sm.unregisterListener(tilt);
        calc.reset();
        if (parallaxOn && isAttachedToWindow()) {
            android.hardware.Sensor rv = sm.getDefaultSensor(android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR);
            if (rv != null) sm.registerListener(tilt, rv, android.hardware.SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateSensor();
    }

    @Override protected void onDetachedFromWindow() {
        release();
        if (sm != null) sm.unregisterListener(tilt);
        if (ripple != null) ripple.cancel();
        super.onDetachedFromWindow();
    }

    /** Блёстки — та же модель, что в обоях. */
    private static final class Sparkles extends View {
        private final SparkleModel m = new SparkleModel();
        private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG), core = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long last, cfgAt;

        Sparkles(Context c) {
            super(c);
            // без размытия и программного слоя — рисуется видеокартой; мягкость даёт второй, бледный ореол
            core.setColor(0xFFFFFFFF);
        }

        @Override protected void onDraw(Canvas cv) {
            if (getVisibility() != VISIBLE || !isAttachedToWindow()) return;
            long nowCfg = android.os.SystemClock.uptimeMillis();
            if (nowCfg - cfgAt > 1000) { m.configure(Store.prefs(getContext())); cfgAt = nowCfg; }   // настройки — раз в секунду, не каждый кадр
            long now = android.os.SystemClock.uptimeMillis();
            float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f);
            last = now;
            float t = now / 1000f, w = getWidth(), h = getHeight();
            float k = Math.max(w, h) / 1400f * 2.2f;
            m.step(dt, t);
            halo.setColor(android.graphics.Color.rgb(Math.round(m.r * 255), Math.round(m.g * 255), Math.round(m.b * 255)));
            for (int i = 0; i < m.count; i++) {
                float a = m.alpha(i, t);
                float rad = m.size[i] * k * 0.25f;
                halo.setAlpha(Math.round(170 * a));
                core.setAlpha(Math.round(255 * a));
                int ha = halo.getAlpha();
                halo.setAlpha(ha / 3);
                cv.drawCircle(m.x[i] * w, m.y[i] * h, rad * 2.2f, halo);
                halo.setAlpha(ha * 2 / 3);
                cv.drawCircle(m.x[i] * w, m.y[i] * h, rad * 1.3f, halo);
                cv.drawCircle(m.x[i] * w, m.y[i] * h, rad * 0.45f, core);
            }
            postInvalidateOnAnimation();
        }
    }
}
