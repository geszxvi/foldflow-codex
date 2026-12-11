package com.george.w27wall;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Живой макет рабочего стола: текущие обои, сетка иконок и часы.
 * Показывает затемнение в реальном времени; по касанию — рябь (если она включена).
 */
final class HomePreview extends FrameLayout {

    private static final String RIPPLE_AGSL =
            "uniform shader image;\n" +
            "uniform float2 center;\n" +
            "uniform float t;\n" +
            "uniform float2 size;\n" +
            "half4 main(float2 p) {\n" +
            "  float2 d = p - center;\n" +
            "  float len = length(d);\n" +
            "  float r = len / size.y;\n" +
            "  float front = t * 0.55;\n" +
            "  float band = (1.0 - smoothstep(0.0, 0.22, abs(r - front)));\n" +
            "  float wave = sin((r - front) * 70.0) * band * exp(-2.2 * t);\n" +
            "  float2 dir = len > 0.001 ? d / len : float2(0.0);\n" +
            "  half4 c = image.eval(p + dir * wave * 0.016 * size.y);\n" +
            "  return half4(c.rgb + half3(max(wave, 0.0) * 0.09), c.a);\n" +
            "}\n";

    private final ImageView wall;
    private final View dim;
    private boolean rippleOn;
    private ValueAnimator ripple;

    HomePreview(Context c, Bitmap wallpaper, float aspect, int heightPx) {
        super(c);
        int w = Math.round(heightPx * aspect);
        setLayoutParams(new android.widget.LinearLayout.LayoutParams(w, heightPx));
        int rim = Glass.dp(c, 3);
        setPadding(rim, rim, rim, rim);
        setBackground(Glass.chrome(c, Glass.dp(c, 26), true));

        FrameLayout screen = new FrameLayout(c);
        screen.setBackgroundColor(0xFF000000);
        Glass.roundClip(screen, Glass.dp(c, 23));
        addView(screen, new LayoutParams(-1, -1));

        wall = new ImageView(c);
        wall.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (wallpaper != null) wall.setImageBitmap(wallpaper);
        screen.addView(wall, new LayoutParams(-1, -1));

        dim = new View(c);
        dim.setBackgroundColor(0xFF000000);
        dim.setAlpha(0f);
        screen.addView(dim, new LayoutParams(-1, -1));

        sparkleView = new Sparkles(c);
        sparkleView.setVisibility(GONE);
        screen.addView(sparkleView, new LayoutParams(-1, -1));

        glareView = new Glare(c);
        glareView.setVisibility(GONE);
        screen.addView(glareView, new LayoutParams(-1, -1));

        burstView = new Burst(c);
        screen.addView(burstView, new LayoutParams(-1, -1));

        screen.addView(new Icons(c), new LayoutParams(-1, -1));
    }

    // ---------- блик при наклоне ----------

    private final Glare glareView;
    private boolean glareOn;
    private float glareAmp;

    void setGlare(boolean on, int level) {
        glareAmp = level * 0.011f;
        if (on != glareOn) {
            glareOn = on;
            glareView.setVisibility(VISIBLE);
            glareView.animate().cancel();
            glareView.setAlpha(on ? 0f : glareView.getAlpha());
            glareView.animate().alpha(on ? 1f : 0f).setDuration(300)
                    .withEndAction(() -> { if (!glareOn) glareView.setVisibility(GONE); }).start();
            updateSensor();
        }
        glareView.invalidate();
    }

    /** Та же формула, что в шейдере обоев: широкая мягкая полоса и тонкая яркая, по диагонали. */
    private final class Glare extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Glare(Context c) {
            super(c);
            p.setBlendMode(android.graphics.BlendMode.PLUS);
        }
        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float pos = 0.42f + (px - py) * 7f;
            // s = 0.8·(x−0.5)·aspect + 0.6·(y−0.5), в долях высоты; направление полосы — вдоль (0.8, 0.6)
            float ux = 0.8f, uy = 0.6f;
            float cx = w / 2f + ux * pos * h, cy = h / 2f + uy * pos * h;
            int a1 = Math.min(255, Math.round(255 * 0.5f * glareAmp * 0.65f)), a2 = Math.min(255, Math.round(255 * 0.32f * glareAmp * 0.65f));
            float wide = 0.15f * h * 1.6f, thin = 0.03f * h * 1.6f, off = 0.2f * h;
            int[] cols = {0x00FFFBF0, (a1 << 24) | 0xFFFBF0, 0x00FFFBF0};
            p.setShader(new android.graphics.LinearGradient(cx - ux * wide, cy - uy * wide, cx + ux * wide, cy + uy * wide,
                    cols, null, android.graphics.Shader.TileMode.CLAMP));
            cv.drawRect(0, 0, w, h, p);
            float tx2 = cx + ux * off, ty2 = cy + uy * off;
            int[] cols2 = {0x00FFFBF0, (a2 << 24) | 0xFFFBF0, 0x00FFFBF0};
            p.setShader(new android.graphics.LinearGradient(tx2 - ux * thin, ty2 - uy * thin, tx2 + ux * thin, ty2 + uy * thin,
                    cols2, null, android.graphics.Shader.TileMode.CLAMP));
            cv.drawRect(0, 0, w, h, p);
        }
    }

    // ---------- искры от касания ----------

    private final Burst burstView;
    private boolean tapSparkOn;

    void setTapSparksEnabled(boolean on) { tapSparkOn = on; }

    private final class Burst extends View {
        private final BurstModel m = new BurstModel();
        private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG), core = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final SparkleModel colors = new SparkleModel();
        private long last;
        private boolean running;
        Burst(Context c) { super(c); core.setColor(0xFFFFFFFF); }
        void fire(float x, float y) {
            colors.configure(fxp());
            m.fire(x / Math.max(1, getWidth()), y / Math.max(1, getHeight()), getHeight() > 0 ? (float) getWidth() / getHeight() : 1f);
            last = 0;
            running = true;
            invalidate();
        }
        @Override
        protected void onDraw(Canvas cv) {
            if (!running) return;
            long now = android.os.SystemClock.uptimeMillis();
            float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1000f);
            last = now;
            running = m.step(dt);
            float w = getWidth(), h = getHeight(), k = Math.max(w, h) / 1400f * 2.2f;
            halo.setColor(android.graphics.Color.rgb(Math.round(colors.r * 255), Math.round(colors.g * 255), Math.round(colors.b * 255)));
            for (int i = 0; i < BurstModel.MAX; i++) {
                if (!m.live(i)) continue;
                float a = m.alpha(i), rad = m.size[i] * k * 0.25f, x = m.x[i] * w, y = m.y[i] * h;
                halo.setAlpha(Math.round(60 * a));
                cv.drawCircle(x, y, rad * 2.2f, halo);
                halo.setAlpha(Math.round(115 * a));
                cv.drawCircle(x, y, rad * 1.3f, halo);
                core.setAlpha(Math.round(255 * a));
                cv.drawCircle(x, y, rad * 0.45f, core);
            }
            if (running) postInvalidateOnAnimation();
        }
    }

    private final Sparkles sparkleView;

    /** Откуда брать настройки искр: настройки экрана, на котором открыты «Эффекты». */
    android.content.SharedPreferences fxPrefs;
    android.content.SharedPreferences fxp() { return fxPrefs != null ? fxPrefs : Store.prefs(getContext()); }

    void setSparklesEnabled(boolean on) {
        sparkleView.setVisibility(on ? VISIBLE : GONE);
        sparkleView.setAlpha(0f);
        if (on) sparkleView.animate().alpha(1f).setDuration(300).start();
    }

    /** Блёстки — та же модель движения и мерцания, что и в обоях. */
    private final class Sparkles extends View {
        private final SparkleModel m = new SparkleModel();
        private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG), core = new Paint(Paint.ANTI_ALIAS_FLAG);
        private long last, cfgAt;

        Sparkles(Context c) {
            super(c);
            // без размытия и программного слоя — рисуется видеокартой; мягкость даёт второй, бледный ореол
            core.setColor(0xFFFFFFFF);
        }

        @Override
        protected void onDraw(Canvas cv) {
            long nowCfg = android.os.SystemClock.uptimeMillis();
            if (nowCfg - cfgAt > 250) { m.configure(fxp()); cfgAt = nowCfg; }   // настройки — раз в секунду, не каждый кадр
            long now = android.os.SystemClock.uptimeMillis();
            float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f);
            last = now;
            float t = now / 1000f, w = getWidth(), h = getHeight();
            float k = Math.max(w, h) / 1400f * 2.2f;
            m.step(dt, t);
            halo.setColor(android.graphics.Color.rgb(Math.round(m.r * 255), Math.round(m.g * 255), Math.round(m.b * 255)));
            for (int i = 0; i < m.count; i++) {
                float a = m.alpha(i, t);
                float depth = 0.6f + m.size[i] / 10f;
                float px = m.x[i] * w + wall.getTranslationX() * depth;
                float py = m.y[i] * h + wall.getTranslationY() * depth;
                float rad = m.size[i] * k * 0.25f;
                halo.setAlpha(Math.round(170 * a));
                core.setAlpha(Math.round(255 * a));
                int ha = halo.getAlpha();
                halo.setAlpha(ha / 3);
                cv.drawCircle(px, py, rad * 2.2f, halo);
                halo.setAlpha(ha * 2 / 3);
                cv.drawCircle(px, py, rad * 1.3f, halo);
                cv.drawCircle(px, py, rad * 0.45f, core);
            }
            postInvalidateOnAnimation();
        }
    }

    void setWallpaper(Bitmap b) { wall.setImageBitmap(b); }

    /** level 0..100 — та же формула, что в обоях. */
    void setDim(boolean on, int level) {
        dim.setAlpha(on ? level * 0.008f : 0f);
    }

    void setRippleEnabled(boolean on) { rippleOn = on; }

    // ---------- параллакс: та же математика, что и в обоях ----------

    private boolean parallaxOn;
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
            if (parallaxOn) {
                wall.setTranslationX(px * wall.getWidth() / 2f);
                wall.setTranslationY(-py * wall.getHeight() / 2f);
            }
            if (glareOn) glareView.invalidate();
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

    void setParallaxEnabled(boolean on) {
        parallaxOn = on;
        updateSensor();
        if (!on) {
            wall.animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).setDuration(250).start();
        } else {
            wall.animate().scaleX(1.07f).scaleY(1.07f).setDuration(250).start();
        }
    }

    private void updateSensor() {
        if (sm == null) sm = (android.hardware.SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
        sm.unregisterListener(tilt);
        calc.reset();
        if ((parallaxOn || glareOn) && isAttachedToWindow()) {
            android.hardware.Sensor rv = sm.getDefaultSensor(android.hardware.Sensor.TYPE_GAME_ROTATION_VECTOR);
            if (rv != null) sm.registerListener(tilt, rv, android.hardware.SensorManager.SENSOR_DELAY_GAME);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateSensor();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (sm != null) sm.unregisterListener(tilt);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            if (rippleOn) playRipple(e.getX() - getPaddingLeft(), e.getY() - getPaddingTop());
            if (tapSparkOn) burstView.fire(e.getX() - getPaddingLeft(), e.getY() - getPaddingTop());
            return true;
        }
        return super.onTouchEvent(e);
    }

    private void playRipple(float x, float y) {
        if (Build.VERSION.SDK_INT < 33) return;
        if (ripple != null) ripple.cancel();
        RuntimeShader sh = new RuntimeShader(RIPPLE_AGSL);
        sh.setFloatUniform("center", x, y);
        sh.setFloatUniform("size", wall.getWidth(), wall.getHeight());
        ripple = ValueAnimator.ofFloat(0f, 2.4f);
        ripple.setDuration(2400);
        ripple.setInterpolator(new android.view.animation.LinearInterpolator());
        ripple.addUpdateListener(a -> {
            sh.setFloatUniform("t", (float) a.getAnimatedValue());
            wall.setRenderEffect(RenderEffect.createRuntimeShaderEffect(sh, "image"));
        });
        ripple.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) { wall.setRenderEffect(null); }
        });
        ripple.start();
    }

    /** Схематичные иконки, док и часы — чтобы было видно, как обои выглядят под интерфейсом. */
    private static final class Icons extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);

        Icons(Context c) {
            super(c);
            fill.setColor(0x40FFFFFF);
            text.setColor(0xF2FFFFFF);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            text.setTextSize(h * 0.075f);
            cv.drawText("12:45", w / 2f, h * 0.17f, text);
            int cols = w / h > 0.6f ? 5 : 4;
            float cell = w / (cols + 1f), s = cell * 0.62f, r = s * 0.28f;
            for (int row = 0; row < 2; row++) {
                for (int col = 0; col < cols; col++) {
                    float cx = cell * (col + 1), cy = h * 0.55f + row * cell * 1.15f;
                    cv.drawRoundRect(new RectF(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2), r, r, fill);
                }
            }
            float dy = h * 0.9f;
            for (int col = 0; col < cols; col++) {
                float cx = cell * (col + 1);
                cv.drawRoundRect(new RectF(cx - s / 2, dy - s / 2, cx + s / 2, dy + s / 2), r, r, fill);
            }
        }
    }
}
