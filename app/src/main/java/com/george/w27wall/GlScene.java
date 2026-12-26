package com.george.w27wall;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Рисование обоев через OpenGL ES 2.0. Все методы вызываются только из GL-потока.
 * Один и тот же «холст» показывает и неподвижный кадр (текстура 2D), и видео
 * (внешняя текстура SurfaceTexture), поэтому переход кадр → видео идёт без чёрных вспышек.
 */
final class GlScene {

    private static final String VS =
            "attribute vec2 aPos;\n" +
            "attribute vec2 aUv;\n" +
            "uniform mat4 uTex;\n" +
            "uniform vec4 uCrop;\n" +
            "uniform float uScale;\n" +
            "uniform vec2 uOffset;\n" +
            "varying vec2 vUv;\n" +
            "varying vec2 vScr;\n" +
            "void main() {\n" +
            "  vec2 uv = vec2(mix(uCrop.x, uCrop.z, aUv.x), mix(uCrop.y, uCrop.w, aUv.y));\n" +
            "  vUv = (uTex * vec4(uv, 0.0, 1.0)).xy;\n" +
            "  vec2 p = aPos * uScale + uOffset;\n" +
            "  vScr = vec2(p.x * 0.5 + 0.5, 0.5 - p.y * 0.5);\n" +
            "  gl_Position = vec4(p, 0.0, 1.0);\n" +
            "}\n";

    // Общая часть фрагментного шейдера: рябь по воде и затемнение
    private static final String FX =
            "uniform float uAlpha;\n" +
            "uniform float uDim;\n" +
            "uniform vec4 uRip;\n" +        // x, y (0..1 экрана), время (с), сила
            "uniform float uAspect;\n" +
            "uniform vec2 uGlare;\n" +      // положение полосы блика (по диагонали), сила
            "varying vec2 vUv;\n" +
            "varying vec2 vScr;\n" +
            "float gWave;\n" +
            // Настройка картинки: uA0 = яркость, контраст, светлые; uA1 = тени, насыщенность, сочность;
            // uA2 = теплота, оттенок, виньетка. Все −1..1, 0 — без изменений. Та же формула — в превью приложения.
            "uniform vec3 uA0;\n" +
            "uniform vec3 uA1;\n" +
            "uniform vec3 uA2;\n" +
            "vec3 tint(vec3 c) {\n" +
            "  c *= exp2(uA0.x * 0.9);\n" +
            "  c = (c - 0.5) * (1.0 + uA0.y * (uA0.y > 0.0 ? 0.8 : 0.6)) + 0.5;\n" +
            "  float l = dot(c, vec3(0.2126, 0.7152, 0.0722));\n" +
            "  c += uA0.z * 0.32 * smoothstep(0.45, 1.0, l);\n" +
            "  c += uA1.x * 0.32 * (1.0 - smoothstep(0.0, 0.55, l));\n" +
            "  l = dot(c, vec3(0.2126, 0.7152, 0.0722));\n" +
            "  c = mix(vec3(l), c, 1.0 + uA1.y);\n" +
            "  float cs = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));\n" +
            "  c = mix(vec3(l), c, 1.0 + uA1.z * (1.0 - clamp(cs, 0.0, 1.0)) * 1.3);\n" +
            "  c += vec3(0.09, 0.02, -0.09) * uA2.x;\n" +
            "  c += vec3(0.05, -0.07, 0.05) * uA2.y;\n" +
            "  vec2 vd = (vScr - 0.5) * 1.35;\n" +
            "  float v = smoothstep(0.3, 0.95, length(vd));\n" +
            "  c *= 1.0 - uA2.z * v * (uA2.z > 0.0 ? 0.75 : 0.35);\n" +
            "  return clamp(c, 0.0, 1.0);\n" +
            "}\n" +
            // Блик: широкая мягкая полоса и тонкая яркая рядом, как свет по стеклу; ярче на светлых местах
            "vec3 glare(vec3 c) {\n" +
            "  if (uGlare.y <= 0.0) return c;\n" +
            "  vec2 q = vScr - 0.5;\n" +
            "  q.x *= uAspect;\n" +
            "  float s = dot(q, vec2(0.8, 0.6));\n" +
            "  float d1 = (s - uGlare.x) / 0.15;\n" +
            "  float d2 = (s - uGlare.x - 0.2) / 0.03;\n" +
            "  float g = exp(-d1 * d1) * 0.5 + exp(-d2 * d2) * 0.32;\n" +
            "  float l = dot(c, vec3(0.2126, 0.7152, 0.0722));\n" +
            "  return c + vec3(1.0, 0.98, 0.94) * g * uGlare.y * (0.3 + 0.7 * l);\n" +
            "}\n" +
            "vec2 ripple(vec2 uv) {\n" +
            "  gWave = 0.0;\n" +
            "  if (uRip.w <= 0.0) return uv;\n" +
            "  vec2 d = vScr - uRip.xy;\n" +
            "  d.x *= uAspect;\n" +
            "  float r = length(d);\n" +
            "  float front = uRip.z * 0.55;\n" +
            "  float band = (1.0 - smoothstep(0.0, 0.22, abs(r - front)));\n" +
            "  float wave = sin((r - front) * 70.0) * band * exp(-2.2 * uRip.z) * uRip.w;\n" +
            "  vec2 dir = r > 0.0001 ? d / r : vec2(0.0);\n" +
            "  dir.x /= uAspect;\n" +
            "  gWave = wave;\n" +
            "  return uv + dir * wave * 0.016;\n" +
            "}\n";

    // Точность обязательно высокая: при «средней» координаты текстуры округляются примерно до 1/2048 —
    // на экране 2504 пикселя это ступеньки в 1–2 пикселя, края становятся зубчатыми и «мыльными».
    private static final String HP = "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n";

    private static final String FS_2D =
            HP + FX +
            "uniform sampler2D uS;\n" +
            "void main() { vec2 q = ripple(vUv); vec3 c = texture2D(uS, q).rgb + vec3(max(gWave, 0.0) * 0.09);\n" +
            "  gl_FragColor = vec4(clamp(glare(tint(c)), 0.0, 1.0) * uAlpha * (1.0 - uDim), 1.0); }\n";

    private static final String FS_OES =
            "#extension GL_OES_EGL_image_external : require\n" +
            HP + FX +
            "uniform samplerExternalOES uS;\n" +
            "void main() { vec2 q = ripple(vUv); vec3 c = texture2D(uS, q).rgb + vec3(max(gWave, 0.0) * 0.09);\n" +
            "  gl_FragColor = vec4(clamp(glare(tint(c)), 0.0, 1.0) * uAlpha * (1.0 - uDim), 1.0); }\n";

    // Блёстки: мягкие светящиеся точки, складываются с картинкой
    private static final String VS_P =
            "attribute vec2 aP;\n" +
            "attribute float aS;\n" +
            "attribute float aA;\n" +
            "varying float vA;\n" +
            "void main() { vA = aA; gl_PointSize = aS; gl_Position = vec4(aP, 0.0, 1.0); }\n";

    private static final String FS_P =
            "precision mediump float;\n" +
            "varying float vA;\n" +
            "uniform vec3 uCol;\n" +
            "void main() {\n" +
            "  vec2 d = gl_PointCoord - vec2(0.5);\n" +
            "  float r = length(d) * 2.0;\n" +
            "  float core = exp(-r * r * 9.0);\n" +
            "  float halo = exp(-r * r * 2.2) * 0.35;\n" +
            "  vec3 c = mix(uCol, vec3(1.0), core);\n" +
            "  gl_FragColor = vec4(c * (core + halo) * vA, 1.0);\n" +
            "}\n";

    // x, y, u, v — u/v считаются от левого верхнего угла картинки
    private static final float[] QUAD = {
            -1f,  1f, 0f, 0f,
            -1f, -1f, 0f, 1f,
             1f,  1f, 1f, 0f,
             1f, -1f, 1f, 1f,
    };

    private EGLDisplay dpy = EGL14.EGL_NO_DISPLAY;
    private EGLContext ctx = EGL14.EGL_NO_CONTEXT;
    private EGLConfig cfg;
    private EGLSurface pbuffer = EGL14.EGL_NO_SURFACE;
    private EGLSurface window = EGL14.EGL_NO_SURFACE;

    private int prog2d, progOes, progP;
    boolean sparkles;
    float sparkLevel;                 // 0..1 — искры плавно появляются и гаснут, без вспышек
    final SparkleModel spark = new SparkleModel();
    private static final int N = SparkleModel.MAX;
    private FloatBuffer pBuf;
    private long lastP;
    private int stillTex, oesTex;
    private boolean hasStill;
    private SurfaceTexture videoTexture;
    private Surface videoSurface;
    private final float[] stMatrix = new float[16];
    private final float[] oesMatrix = new float[16];
    private final float[] identity = new float[16];
    private final float[] flip = new float[16];
    private FloatBuffer quad;
    private int width, height;

    // эффекты (меняются из GL-потока движка)
    float dim, offX, offY, extraScale = 1f;
    final float[] adj = new float[9];       // настройка картинки (см. Store.adjust)
    float ripX, ripY, ripT, ripAmp;
    float glarePos, glareAmp;               // блик при наклоне
    final BurstModel burst = new BurstModel();  // искры от касания
    boolean burstAlive;
    private long lastB;
    private FloatBuffer bBuf;

    /** Создаёт контекст, шейдеры и текстуры. Возвращает Surface для MediaPlayer. */
    Surface init(SurfaceTexture.OnFrameAvailableListener onFrame, android.os.Handler glHandler) {
        dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] ver = new int[2];
        if (dpy == EGL14.EGL_NO_DISPLAY || !EGL14.eglInitialize(dpy, ver, 0, ver, 1))
            throw new IllegalStateException("EGL display");
        int[] attrs = {
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT | EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE};
        EGLConfig[] cfgs = new EGLConfig[1];
        int[] n = new int[1];
        if (!EGL14.eglChooseConfig(dpy, attrs, 0, cfgs, 0, 1, n, 0) || n[0] == 0)
            throw new IllegalStateException("EGL config");
        cfg = cfgs[0];
        ctx = EGL14.eglCreateContext(dpy, cfg, EGL14.EGL_NO_CONTEXT,
                new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        pbuffer = EGL14.eglCreatePbufferSurface(dpy, cfg,
                new int[]{EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE}, 0);
        if (ctx == EGL14.EGL_NO_CONTEXT || pbuffer == EGL14.EGL_NO_SURFACE
                || !EGL14.eglMakeCurrent(dpy, pbuffer, pbuffer, ctx))
            throw new IllegalStateException("EGL context");

        prog2d = program(VS, FS_2D);
        progOes = program(VS, FS_OES);
        progP = program(VS_P, FS_P);
        pBuf = ByteBuffer.allocateDirect(N * 4 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        bBuf = ByteBuffer.allocateDirect(BurstModel.MAX * 4 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();

        int[] t = new int[2];
        GLES20.glGenTextures(2, t, 0);
        stillTex = t[0];
        oesTex = t[1];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, stillTex);
        texParams(GLES20.GL_TEXTURE_2D);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex);
        texParams(GLES11Ext.GL_TEXTURE_EXTERNAL_OES);

        quad = ByteBuffer.allocateDirect(QUAD.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(QUAD).position(0);

        Matrix.setIdentityM(identity, 0);
        Matrix.setIdentityM(stMatrix, 0);
        Matrix.setIdentityM(flip, 0);
        Matrix.translateM(flip, 0, 0f, 1f, 0f);
        Matrix.scaleM(flip, 0, 1f, -1f, 1f);

        videoTexture = new SurfaceTexture(oesTex);
        videoTexture.setOnFrameAvailableListener(onFrame, glHandler);
        videoSurface = new Surface(videoTexture);
        return videoSurface;
    }

    boolean attach(Surface s) {
        detach();
        try {
            window = EGL14.eglCreateWindowSurface(dpy, cfg, s, new int[]{EGL14.EGL_NONE}, 0);
        } catch (Throwable e) {
            window = EGL14.EGL_NO_SURFACE;
        }
        if (window == EGL14.EGL_NO_SURFACE) return false;
        if (EGL14.eglMakeCurrent(dpy, window, window, ctx)) return true;
        detach();
        return false;
    }

    void detach() {
        if (window != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(dpy, pbuffer, pbuffer, ctx);
            EGL14.eglDestroySurface(dpy, window);
            window = EGL14.EGL_NO_SURFACE;
        }
    }

    boolean hasWindow() { return window != EGL14.EGL_NO_SURFACE; }

    void setSize(int w, int h) { width = w; height = h; }

    void setStill(Bitmap b) {
        hasStill = false;
        if (b == null || b.isRecycled() || ctx == EGL14.EGL_NO_CONTEXT) return;
        int[] max = new int[1];
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, max, 0);
        Bitmap up = b;
        int lim = max[0] > 0 ? max[0] : 4096;
        try {
            if (b.getWidth() > lim || b.getHeight() > lim) {
                float k = (float) lim / Math.max(b.getWidth(), b.getHeight());
                up = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)),
                        Math.max(1, Math.round(b.getHeight() * k)), true);
            }
            if (up.getConfig() != Bitmap.Config.ARGB_8888) {
                Bitmap copy = up.copy(Bitmap.Config.ARGB_8888, false);
                if (up != b) up.recycle();
                up = copy;
                if (up == null) return;
            }
            // A lost context can keep returning an error.
            for (int i = 0; i < 8 && GLES20.glGetError() != GLES20.GL_NO_ERROR; i++) { }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, stillTex);
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, up, 0);
            hasStill = GLES20.glGetError() == GLES20.GL_NO_ERROR;
        } catch (RuntimeException | OutOfMemoryError error) {
            W27App.ev("GL bitmap · " + error.getClass().getSimpleName());
        } finally {
            if (up != null && up != b) up.recycle();
        }
    }

    boolean hasStill() { return hasStill; }

    /** Забрать свежий кадр видео (вызывать на каждый onFrameAvailable). */
    boolean latchVideo() {
        try {
            videoTexture.updateTexImage();
            videoTexture.getTransformMatrix(stMatrix);
            return true;
        } catch (RuntimeException ignored) { return false; }
    }

    void drawStill(float[] crop, float scale, float alpha) {
        if (!hasWindow()) return;
        begin();
        if (hasStill) draw(prog2d, GLES20.GL_TEXTURE_2D, stillTex, identity, crop, scale, alpha);
        drawSparkles();
        drawBurst();
        EGL14.eglSwapBuffers(dpy, window);
    }

    void drawVideo(float[] crop, float scale, float alpha) {
        if (!hasWindow()) return;
        begin();
        Matrix.multiplyMM(oesMatrix, 0, stMatrix, 0, flip, 0);
        draw(progOes, GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex, oesMatrix, crop, scale, alpha);
        drawSparkles();
        drawBurst();
        EGL14.eglSwapBuffers(dpy, window);
    }

    void drawBlank() {
        if (!hasWindow()) return;
        begin();
        EGL14.eglSwapBuffers(dpy, window);
    }

    private final java.util.HashMap<String, Integer> livePrograms = new java.util.HashMap<>();
    private int liveFbo, liveTex, liveW, liveH;
    private String liveKey;
    private final float[] flipV = {1, 0, 0, 0,  0, -1, 0, 0,  0, 0, 1, 0,  0, 1, 0, 1};
    private static final float[] FULL = {0, 0, 1, 1};

    /**
     * Живая сцена: кадр сюжета u. Сцена рисуется в свою текстуру только когда кадр изменился,
     * а на экран выводится как обычная картинка — с настройками цвета, рябью, параллаксом и искрами.
     * Поэтому в покое (искры, наклон) телефон не пересчитывает сцену каждый кадр.
     * false — сцена не собралась на этом телефоне, рисуйте картинку.
     */
    boolean drawLive(String id, float u, float t, float debris) {
        if (!hasWindow()) return true;
        Integer prog = livePrograms.get(id);
        if (prog == null) {
            String fs = LiveScenes.source(id);
            int p = fs == null ? 0 : program(LiveScenes.VS, fs);
            if (p != 0) {
                int[] ok = new int[1];
                GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
                if (ok[0] == 0) { GLES20.glDeleteProgram(p); p = 0; }
            }
            prog = p;
            livePrograms.put(id, prog);
        }
        if (prog == 0 || width <= 0 || height <= 0) return prog != 0;
        if (liveFbo == 0 || liveW != width || liveH != height) {
            int[] ids = new int[1];
            if (liveTex != 0) { ids[0] = liveTex; GLES20.glDeleteTextures(1, ids, 0); }
            if (liveFbo != 0) { ids[0] = liveFbo; GLES20.glDeleteFramebuffers(1, ids, 0); }
            GLES20.glGenTextures(1, ids, 0);
            liveTex = ids[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, liveTex);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glGenFramebuffers(1, ids, 0);
            liveFbo = ids[0];
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, liveFbo);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, liveTex, 0);
            boolean complete = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE;
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            liveW = width; liveH = height; liveKey = null;
            if (!complete) return false;
        }
        String key = id + "|" + u + "|" + t + "|" + debris;
        if (!key.equals(liveKey)) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, liveFbo);
            GLES20.glViewport(0, 0, width, height);
            GLES20.glUseProgram(prog);
            int aPos = GLES20.glGetAttribLocation(prog, "aPos");
            quad.position(0);
            GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad);
            GLES20.glEnableVertexAttribArray(aPos);
            GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uRes"), width, height);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uU"), u);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uT"), t);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uD"), debris);
            GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uDim"), 0f);   // затемнение — уже при выводе
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            liveKey = key;
        }
        begin();
        draw(prog2d, GLES20.GL_TEXTURE_2D, liveTex, flipV, FULL, 1f, 1f);
        drawSparkles();
        drawBurst();
        EGL14.eglSwapBuffers(dpy, window);
        return true;
    }

    void release() {
        livePrograms.clear();
        liveFbo = liveTex = 0; liveKey = null;      // удаляются вместе с контекстом
        detach();
        if (videoSurface != null) { videoSurface.release(); videoSurface = null; }
        if (videoTexture != null) {
            videoTexture.setOnFrameAvailableListener(null);
            videoTexture.release();
            videoTexture = null;
        }
        if (dpy != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (pbuffer != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(dpy, pbuffer);
            if (ctx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(dpy, ctx);
            EGL14.eglTerminate(dpy);
        }
        dpy = EGL14.EGL_NO_DISPLAY;
        pbuffer = EGL14.EGL_NO_SURFACE;
        ctx = EGL14.EGL_NO_CONTEXT;
        EGL14.eglReleaseThread();
    }

    // ---------- внутреннее ----------

    private void begin() {
        GLES20.glViewport(0, 0, width, height);
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
    }

    private void draw(int prog, int target, int tex, float[] texMatrix, float[] crop, float scale, float alpha) {
        GLES20.glUseProgram(prog);
        int aPos = GLES20.glGetAttribLocation(prog, "aPos");
        int aUv = GLES20.glGetAttribLocation(prog, "aUv");
        quad.position(0);
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(aPos);
        quad.position(2);
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(aUv);

        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uTex"), 1, false, texMatrix, 0);
        GLES20.glUniform4f(GLES20.glGetUniformLocation(prog, "uCrop"), crop[0], crop[1], crop[2], crop[3]);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uScale"), scale * extraScale);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uAlpha"), alpha);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uOffset"), offX, offY);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uDim"), dim);
        GLES20.glUniform3f(GLES20.glGetUniformLocation(prog, "uA0"), adj[0], adj[1], adj[2]);
        GLES20.glUniform3f(GLES20.glGetUniformLocation(prog, "uA1"), adj[3], adj[4], adj[5]);
        GLES20.glUniform3f(GLES20.glGetUniformLocation(prog, "uA2"), adj[6], adj[7], adj[8]);
        GLES20.glUniform4f(GLES20.glGetUniformLocation(prog, "uRip"), ripX, ripY, ripT, ripAmp);
        GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uAspect"), height > 0 ? (float) width / height : 1f);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(prog, "uGlare"), glarePos, glareAmp);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(target, tex);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(prog, "uS"), 0);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    private void drawSparkles() {
        if (!sparkles) return;
        long now = android.os.SystemClock.uptimeMillis();
        float dt = lastP == 0 ? 0f : Math.min(0.1f, (now - lastP) / 1000f);
        lastP = now;
        float t = now / 1000f;
        float k = Math.max(width, height) / 1400f;            // размер точек под плотность экрана
        spark.step(dt, t);
        int n = spark.count;
        pBuf.position(0);
        for (int i = 0; i < n; i++) {
            float a = spark.alpha(i, t) * (1f - dim) * sparkLevel;
            float depth = 0.6f + spark.size[i] / 10f;          // ближние сильнее реагируют на параллакс
            pBuf.put(spark.x[i] * 2f - 1f + offX * depth);
            pBuf.put(1f - spark.y[i] * 2f + offY * depth);
            pBuf.put(spark.size[i] * k);
            pBuf.put(a);
        }
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        GLES20.glUseProgram(progP);
        GLES20.glUniform3f(GLES20.glGetUniformLocation(progP, "uCol"), spark.r, spark.g, spark.b);
        int aP = GLES20.glGetAttribLocation(progP, "aP"), aS = GLES20.glGetAttribLocation(progP, "aS"),
                aA = GLES20.glGetAttribLocation(progP, "aA");
        pBuf.position(0);
        GLES20.glVertexAttribPointer(aP, 2, GLES20.GL_FLOAT, false, 16, pBuf);
        GLES20.glEnableVertexAttribArray(aP);
        pBuf.position(2);
        GLES20.glVertexAttribPointer(aS, 1, GLES20.GL_FLOAT, false, 16, pBuf);
        GLES20.glEnableVertexAttribArray(aS);
        pBuf.position(3);
        GLES20.glVertexAttribPointer(aA, 1, GLES20.GL_FLOAT, false, 16, pBuf);
        GLES20.glEnableVertexAttribArray(aA);
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, n);
        GLES20.glDisableVertexAttribArray(aS);
        GLES20.glDisableVertexAttribArray(aA);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    /** Вспышка искр от касания — поверх картинки, тем же мягким свечением, что и блёстки. */
    void fireBurst(float fx, float fy) {
        burst.fire(fx, fy, height > 0 ? (float) width / height : 1f);
        burstAlive = true;
        lastB = 0;
    }

    private void drawBurst() {
        if (!burstAlive || bBuf == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        float dt = lastB == 0 ? 0.016f : Math.min(0.05f, (now - lastB) / 1000f);
        lastB = now;
        burstAlive = burst.step(dt);
        float k = Math.max(width, height) / 1400f;
        int n = 0;
        bBuf.position(0);
        for (int i = 0; i < BurstModel.MAX; i++) {
            if (!burst.live(i)) continue;
            bBuf.put(burst.x[i] * 2f - 1f);
            bBuf.put(1f - burst.y[i] * 2f);
            bBuf.put(burst.size[i] * k);
            bBuf.put(burst.alpha(i) * (1f - dim * 0.6f));
            n++;
        }
        if (n == 0) return;
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE);
        GLES20.glUseProgram(progP);
        GLES20.glUniform3f(GLES20.glGetUniformLocation(progP, "uCol"), spark.r, spark.g, spark.b);
        int aP = GLES20.glGetAttribLocation(progP, "aP"), aS = GLES20.glGetAttribLocation(progP, "aS"),
                aA = GLES20.glGetAttribLocation(progP, "aA");
        bBuf.position(0);
        GLES20.glVertexAttribPointer(aP, 2, GLES20.GL_FLOAT, false, 16, bBuf);
        GLES20.glEnableVertexAttribArray(aP);
        bBuf.position(2);
        GLES20.glVertexAttribPointer(aS, 1, GLES20.GL_FLOAT, false, 16, bBuf);
        GLES20.glEnableVertexAttribArray(aS);
        bBuf.position(3);
        GLES20.glVertexAttribPointer(aA, 1, GLES20.GL_FLOAT, false, 16, bBuf);
        GLES20.glEnableVertexAttribArray(aA);
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, n);
        GLES20.glDisableVertexAttribArray(aS);
        GLES20.glDisableVertexAttribArray(aA);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private static void texParams(int target) {
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    private static int program(String vs, String fs) {
        int v = shader(GLES20.GL_VERTEX_SHADER, vs), f = shader(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        GLES20.glDeleteShader(v);
        GLES20.glDeleteShader(f);
        return p;
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        return s;
    }
}
