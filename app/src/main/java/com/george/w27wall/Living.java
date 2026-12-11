package com.george.w27wall;

import android.graphics.Bitmap;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.view.Surface;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * «Живые фото»: из картинки делается короткий ролик (как у W27), который заканчивается ровно на исходном кадре —
 * поэтому при раскрытии обои «оживают», а потом стоят как обычная картинка.
 * Кодирование на телефоне: OpenGL рисует кадры прямо во входную поверхность видеокодека H.264.
 */
final class Living {

    static final String[] EFFECT_L = {L.t("Наезд камеры"), L.t("Панорама"), L.t("Проявление"), L.t("Блик света")};

    interface Progress { void on(int pct); }

    /** Сделать mp4 размером w×h из картинки (уже обрезанной под экран). */
    static void make(Bitmap src, int effect, int w, int h, File out, Progress p) throws Exception {
        int[] wh = fit(w, h);
        w = wh[0]; h = wh[1];
        final int fps = 30, frames = 96;               // 3,2 секунды
        MediaFormat fmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
        fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        fmt.setInteger(MediaFormat.KEY_BIT_RATE, Math.max(4_000_000, w * h * 5));
        fmt.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        fmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);     // частые ключевые кадры — быстрый переход к нужному кадру
        MediaCodec enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        Surface input = enc.createInputSurface();
        enc.start();
        MediaMuxer mux = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

        EGLDisplay dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] ver = new int[2];
        EGL14.eglInitialize(dpy, ver, 0, ver, 1);
        int[] attr = {EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, 0x3142 /* EGL_RECORDABLE_ANDROID */, 1, EGL14.EGL_NONE};
        EGLConfig[] cfg = new EGLConfig[1];
        int[] n = new int[1];
        EGL14.eglChooseConfig(dpy, attr, 0, cfg, 0, 1, n, 0);
        EGLContext ctx = EGL14.eglCreateContext(dpy, cfg[0], EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface surf = EGL14.eglCreateWindowSurface(dpy, cfg[0], input, new int[]{EGL14.EGL_NONE}, 0);
        EGL14.eglMakeCurrent(dpy, surf, surf, ctx);

        int prog = program();
        int tex = texture(src);
        FloatBuffer quad = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(new float[]{-1, -1, 0, 1, 1, -1, 1, 1, -1, 1, 0, 0, 1, 1, 1, 0}).position(0);
        int aPos = GLES20.glGetAttribLocation(prog, "aPos"), aUv = GLES20.glGetAttribLocation(prog, "aUv");
        int uScale = GLES20.glGetUniformLocation(prog, "uScale"), uOff = GLES20.glGetUniformLocation(prog, "uOff");
        int uBright = GLES20.glGetUniformLocation(prog, "uBright"), uSweep = GLES20.glGetUniformLocation(prog, "uSweep");

        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int track = -1;
        boolean muxing = false;
        try {
            for (int f = 0; f <= frames; f++) {
                float t = f / (float) frames;                     // 0..1
                float e = 1f - (float) Math.pow(1f - t, 3);       // плавное замедление к концу
                float scale = 1f, ox = 0f, oy = 0f, bright = 1f, sweep = -2f;
                switch (effect) {
                    case 0: scale = 1.16f - 0.16f * e; break;                                   // наезд
                    case 1: scale = 1.10f - 0.10f * e; ox = 0.045f * (1f - e); break;          // панорама
                    case 2: scale = 1.06f - 0.06f * e; bright = Math.min(1f, t * 1.8f); break; // проявление
                    default: scale = 1.07f - 0.07f * e; sweep = -0.6f + 2.2f * t; break;       // блик
                }
                GLES20.glViewport(0, 0, w, h);
                GLES20.glClearColor(0, 0, 0, 1);
                GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
                GLES20.glUseProgram(prog);
                GLES20.glUniform1f(uScale, 1f / scale);
                GLES20.glUniform2f(uOff, ox, oy);
                GLES20.glUniform1f(uBright, bright);
                GLES20.glUniform1f(uSweep, sweep);
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
                quad.position(0);
                GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad);
                GLES20.glEnableVertexAttribArray(aPos);
                quad.position(2);
                GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, quad);
                GLES20.glEnableVertexAttribArray(aUv);
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                EGLExt.eglPresentationTimeANDROID(dpy, surf, f * 1_000_000_000L / fps);
                EGL14.eglSwapBuffers(dpy, surf);
                // забираем готовые кадры
                int[] tr = {track};
                boolean[] mx = {muxing};
                drain(enc, mux, info, tr, mx, false);
                track = tr[0]; muxing = mx[0];
                if (p != null && f % 8 == 0) p.on(f * 100 / frames);
            }
            enc.signalEndOfInputStream();
            int[] tr = {track};
            boolean[] mx = {muxing};
            drain(enc, mux, info, tr, mx, true);
            muxing = mx[0];
        } finally {
            GLES20.glDeleteTextures(1, new int[]{tex}, 0);
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(dpy, surf);
            EGL14.eglDestroyContext(dpy, ctx);
            input.release();
            try { enc.stop(); } catch (Throwable ignored) { }
            enc.release();
            try { if (muxing) mux.stop(); } catch (Throwable ignored) { }
            mux.release();
        }
    }

    private static void drain(MediaCodec enc, MediaMuxer mux, MediaCodec.BufferInfo info, int[] track, boolean[] muxing, boolean end) {
        long deadline = System.currentTimeMillis() + (end ? 5000 : 0);
        while (true) {
            int i = enc.dequeueOutputBuffer(info, end ? 10_000 : 0);
            if (i == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end || System.currentTimeMillis() > deadline) return; continue; }
            if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track[0] = mux.addTrack(enc.getOutputFormat());
                mux.start();
                muxing[0] = true;
                continue;
            }
            if (i < 0) continue;
            ByteBuffer b = enc.getOutputBuffer(i);
            if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
            if (info.size > 0 && muxing[0] && b != null) {
                b.position(info.offset);
                b.limit(info.offset + info.size);
                mux.writeSampleData(track[0], b, info);
            }
            enc.releaseOutputBuffer(i, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
        }
    }

    /** Размер, который точно примет аппаратный кодек: чётный, не больше его предела. */
    private static int[] fit(int w, int h) {
        int maxW = 1920, maxH = 1920;
        try {
            for (MediaCodecInfo ci : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
                if (!ci.isEncoder()) continue;
                for (String t : ci.getSupportedTypes()) if (t.equalsIgnoreCase(MediaFormat.MIMETYPE_VIDEO_AVC)) {
                    MediaCodecInfo.VideoCapabilities vc = ci.getCapabilitiesForType(t).getVideoCapabilities();
                    maxW = Math.max(maxW, vc.getSupportedWidths().getUpper());
                    maxH = Math.max(maxH, vc.getSupportedHeights().getUpper());
                }
            }
        } catch (Throwable ignored) { }
        float k = Math.min(1f, Math.min(Math.min(maxW, 2160) / (float) w, Math.min(maxH, 2400) / (float) h));
        return new int[]{Math.round(w * k / 16f) * 16, Math.round(h * k / 16f) * 16};
    }

    private static int texture(Bitmap b) {
        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
        return t[0];
    }

    private static int program() {
        String vs = "attribute vec2 aPos; attribute vec2 aUv; varying vec2 vUv;\n"
                + "void main(){ vUv = aUv; gl_Position = vec4(aPos, 0.0, 1.0); }";
        String fs = "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\nvarying vec2 vUv; uniform sampler2D uTex;\n"
                + "uniform float uScale; uniform vec2 uOff; uniform float uBright; uniform float uSweep;\n"
                + "void main(){\n"
                + "  vec2 uv = (vUv - 0.5) * uScale + 0.5 + uOff;\n"
                + "  vec3 c = texture2D(uTex, clamp(uv, 0.0, 1.0)).rgb * uBright;\n"
                + "  float d = (vUv.x + vUv.y) * 0.5 - uSweep;\n"           // диагональная полоса света
                + "  c += vec3(0.22) * exp(-d * d * 60.0);\n"
                + "  gl_FragColor = vec4(c, 1.0);\n"
                + "}";
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vs));
        GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fs));
        GLES20.glLinkProgram(p);
        return p;
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        return s;
    }

    private Living() { }
}
