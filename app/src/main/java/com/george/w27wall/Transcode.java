package com.george.w27wall;

import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/**
 * Пережимает тяжёлое видео при добавлении: под размер экрана (до 2400 px) и с ключевым кадром
 * каждую секунду. Анимация при раскрытии стартует мгновенно, памяти и заряда уходит меньше.
 * Без звука — обоям он не нужен. Любая ошибка — остаётся оригинал.
 */
final class Transcode {

    static final int MAX_SIDE = 2400;

    /** Нужна ли переработка: слишком большой размер кадра или файл. */
    static boolean needed(File f, int w, int h) {
        return Math.max(w, h) > 2560 || f.length() > 25L * 1024 * 1024;
    }

    /** Сделать облегчённую копию в out. true — получилось. */
    static boolean run(File in, File out) {
        try { go(in, out); return out.length() > 0; }
        catch (Throwable e) { out.delete(); return false; }
    }

    private static void go(File in, File out) throws Exception {
        segment(in,out,0,Long.MAX_VALUE);
    }

    // Both halves include the transition frame. Each file starts on its own sync sample.
    static void segment(File in,File out,long startUs,long endUs) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(in.getAbsolutePath());
        int track = -1;
        MediaFormat inFmt = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat f = ex.getTrackFormat(i);
            if (f.getString(MediaFormat.KEY_MIME).startsWith("video/")) { track = i; inFmt = f; break; }
        }
        if (track < 0) { ex.release(); throw new IllegalStateException("no video"); }
        int rotation=inFmt.getInteger(MediaFormat.KEY_ROTATION,0);
        if(rotation!=0)inFmt.setInteger(MediaFormat.KEY_ROTATION,0);
        ex.selectTrack(track);
        if(startUs>0)ex.seekTo(startUs,MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
        long first=-1;
        int sw = inFmt.getInteger(MediaFormat.KEY_WIDTH), sh = inFmt.getInteger(MediaFormat.KEY_HEIGHT);
        float k = Math.min(1f, MAX_SIDE / (float) Math.max(sw, sh));
        int w = Math.max(16, Math.round(sw * k / 16f) * 16), h = Math.max(16, Math.round(sh * k / 16f) * 16);
        int fps = inFmt.containsKey(MediaFormat.KEY_FRAME_RATE) ? inFmt.getInteger(MediaFormat.KEY_FRAME_RATE) : 30;

        MediaFormat outFmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
        outFmt.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        outFmt.setInteger(MediaFormat.KEY_BIT_RATE, Math.max(4_000_000, Math.round(w * h * 3.5f)));
        outFmt.setInteger(MediaFormat.KEY_FRAME_RATE, Math.max(24, Math.min(60, fps)));
        outFmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
        MediaCodec enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        enc.configure(outFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        Surface encIn = enc.createInputSurface();
        enc.start();

        // EGL на входе кодировщика
        EGLDisplay dpy = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] ver = new int[2];
        EGL14.eglInitialize(dpy, ver, 0, ver, 1);
        int[] attr = {EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, 0x3142, 1, EGL14.EGL_NONE};
        EGLConfig[] cfg = new EGLConfig[1];
        int[] n = new int[1];
        EGL14.eglChooseConfig(dpy, attr, 0, cfg, 0, 1, n, 0);
        EGLContext ctx = EGL14.eglCreateContext(dpy, cfg[0], EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        EGLSurface surf = EGL14.eglCreateWindowSurface(dpy, cfg[0], encIn, new int[]{EGL14.EGL_NONE}, 0);
        EGL14.eglMakeCurrent(dpy, surf, surf, ctx);

        // кадры декодера приходят в OES-текстуру
        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, t[0]);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        HandlerThread ht = new HandlerThread("ff-transcode");
        ht.start();
        SurfaceTexture st = new SurfaceTexture(t[0]);
        st.setDefaultBufferSize(sw, sh);
        Object lock = new Object();
        boolean[] ready = {false};
        st.setOnFrameAvailableListener(s -> { synchronized (lock) { ready[0] = true; lock.notifyAll(); } }, new Handler(ht.getLooper()));
        Surface decOut = new Surface(st);

        MediaCodec dec = MediaCodec.createDecoderByType(inFmt.getString(MediaFormat.KEY_MIME));
        dec.configure(inFmt, decOut, null, 0);
        dec.start();

        int prog = program();
        FloatBuffer quad = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(new float[]{-1, -1, 0, 0, 1, -1, 1, 0, -1, 1, 0, 1, 1, 1, 1, 1}).position(0);
        int aPos = GLES20.glGetAttribLocation(prog, "aPos"), aUv = GLES20.glGetAttribLocation(prog, "aUv");
        int uMx = GLES20.glGetUniformLocation(prog, "uMx");
        float[] mx = new float[16];

        MediaMuxer mux = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        if(rotation!=0)mux.setOrientationHint(rotation);
        int[] trackOut = {-1};
        boolean[] muxing = {false};
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo(), einfo = new MediaCodec.BufferInfo();
        boolean inDone = false, decDone = false;
        long guard = System.currentTimeMillis() + 120_000;          // не дольше двух минут
        try {
            while (!decDone) {
                if (System.currentTimeMillis() > guard) throw new IllegalStateException("timeout");
                if (!inDone) {
                    int ii = dec.dequeueInputBuffer(10_000);
                    if (ii >= 0) {
                        ByteBuffer b = dec.getInputBuffer(ii);
                        int size = ex.readSampleData(b, 0);
                        if (size < 0) { dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true; }
                        else { dec.queueInputBuffer(ii, 0, size, ex.getSampleTime(), 0); ex.advance(); }
                    }
                }
                int oi = dec.dequeueOutputBuffer(info, 10_000);
                if (oi >= 0) {
                    boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    boolean render = info.size > 0 && info.presentationTimeUs>=startUs;
                    if(render){
                        if(first<0)first=info.presentationTimeUs;
                        if(info.presentationTimeUs>=endUs)eos=true;
                    }
                    dec.releaseOutputBuffer(oi, render);
                    if (render) {
                        synchronized (lock) {
                            long until = System.currentTimeMillis() + 2500;
                            while (!ready[0] && System.currentTimeMillis() < until) lock.wait(100);
                            if (!ready[0]) throw new IllegalStateException("frame wait");
                            ready[0] = false;
                        }
                        st.updateTexImage();
                        st.getTransformMatrix(mx);
                        GLES20.glViewport(0, 0, w, h);
                        GLES20.glUseProgram(prog);
                        GLES20.glUniformMatrix4fv(uMx, 1, false, mx, 0);
                        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
                        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, t[0]);
                        quad.position(0);
                        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, quad);
                        GLES20.glEnableVertexAttribArray(aPos);
                        quad.position(2);
                        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, quad);
                        GLES20.glEnableVertexAttribArray(aUv);
                        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
                        EGLExt.eglPresentationTimeANDROID(dpy, surf, (info.presentationTimeUs-first) * 1000);
                        EGL14.eglSwapBuffers(dpy, surf);
                    }
                    drain(enc, mux, einfo, trackOut, muxing, false);
                    if (eos) { enc.signalEndOfInputStream(); decDone = true; }
                }
            }
            if(first<0)throw new IllegalStateException("empty segment");
            drain(enc, mux, einfo, trackOut, muxing, true);
        } finally {
            try { dec.stop(); } catch (Throwable ignored) { }
            dec.release();
            ex.release();
            decOut.release();
            st.release();
            ht.quitSafely();
            GLES20.glDeleteTextures(1, t, 0);
            EGL14.eglMakeCurrent(dpy, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            EGL14.eglDestroySurface(dpy, surf);
            EGL14.eglDestroyContext(dpy, ctx);
            encIn.release();
            try { enc.stop(); } catch (Throwable ignored) { }
            enc.release();
            try { if (muxing[0]) mux.stop(); } catch (Throwable ignored) { }
            mux.release();
        }
    }

    private static void drain(MediaCodec enc, MediaMuxer mux, MediaCodec.BufferInfo info, int[] track, boolean[] muxing, boolean end) {
        long deadline = System.currentTimeMillis() + (end ? 8000 : 0);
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

    private static int program() {
        String vs = "attribute vec2 aPos; attribute vec2 aUv; uniform mat4 uMx; varying vec2 vUv;\n"
                + "void main(){ vUv = (uMx * vec4(aUv, 0.0, 1.0)).xy; gl_Position = vec4(aPos, 0.0, 1.0); }";
        String fs = "#extension GL_OES_EGL_image_external : require\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\nvarying vec2 vUv;\n"
                + "uniform samplerExternalOES uTex; void main(){ gl_FragColor = texture2D(uTex, vUv); }";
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

    private Transcode() { }
}
