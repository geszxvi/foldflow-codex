package com.george.w27wall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.view.Surface;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.List;

/**
 * Готовит «обратную» копию видео (кадры в обратном порядке) для анимации при закрытии телефона.
 * Делается один раз на каждое видео внешнего экрана, в фоне, прямо на телефоне.
 */
final class Reverser {

    private static volatile boolean running;
    private static volatile String status = "";

    static String status() {
        return running ? status : (status.isEmpty() ? L.t("Обратные версии видео готовы") : status);
    }

    /** Файл обратного видео для половинки (может ещё не существовать). */
    static File revFile(Context c, Lib.Item it, Lib.Slot s) {
        return new File(Lib.dir(c, it), s.src + "_rev.mp4");
    }

    static synchronized void prepareAll(Context ctx) {
        if (running) return;
        Context c = ctx.getApplicationContext();
        running = true;
        new Thread(() -> {
            try {
                List<Lib.Item> items = Lib.all(c);
                int total = 0, done = 0;
                for (Lib.Item it : items) if (!"collection".equals(it.tag) && it.cover != null && it.cover.video() && !revFile(c, it, it.cover).exists()) total++;
                for (Lib.Item it : items) {
                    Lib.Slot s = it.cover;
                    if (s == null || !s.video() || "collection".equals(it.tag)) continue;   // пары коллекции не разворачиваем
                    File out = revFile(c, it, s);
                    if (out.exists()) continue;
                    done++;
                    String prefix = L.t("Готовим «") + it.name + "» (" + done + L.t(" из ") + total + ")… ";
                    File tmp = new File(out.getPath() + ".tmp");
                    try {
                        make(Lib.source(c, it, s), tmp, p -> status = prefix + p + "%");
                        tmp.renameTo(out);
                        Store.log(c, L.t("обратное видео готово: ") + it.name);
                    } catch (Throwable e) {
                        tmp.delete();
                        Store.log(c, L.t("обратное видео не получилось: ") + it.name + " — " + e.getClass().getSimpleName());
                    }
                }
                status = "";
            } finally {
                running = false;
            }
        }).start();
    }

    interface Progress { void on(int percent); }

    static void make(File src, File out, Progress p) throws Exception {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        MediaCodec enc = null;
        MediaMuxer mux = null;
        Surface in = null;
        try {
            r.setDataSource(src.getAbsolutePath());
            int n = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT));
            long durMs = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            int vw = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int vh = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            float fps = Math.max(1f, n * 1000f / Math.max(1, durMs));
            long frameUs = Math.round(1_000_000.0 / fps);

            float k = Math.min(1f, 1920f / Math.max(vw, vh));
            int w = Math.max(16, Math.round(vw * k / 16f) * 16), h = Math.max(16, Math.round(vh * k / 16f) * 16);

            MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(MediaFormat.KEY_BIT_RATE, 14_000_000);
            f.setInteger(MediaFormat.KEY_FRAME_RATE, Math.round(fps));
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
            enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            in = enc.createInputSurface();
            enc.start();
            mux = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

            int[] track = {-1};
            long[] written = {0};
            Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
            Rect dst = new Rect(0, 0, w, h);

            // Читаем кадры кусками вперёд (так быстрее), а отдаём кодеру в обратном порядке
            long frameBytes = (long) vw * vh * 4;
            int chunk = (int) Math.max(1, Math.min(24, (48L << 20) / Math.max(1, frameBytes)));
            Bitmap last = null;
            int fed = 0;
            for (int end = n; end > 0; end -= chunk) {
                int start = Math.max(0, end - chunk);
                List<Bitmap> frames;
                try {
                    frames = r.getFramesAtIndex(start, end - start);
                } catch (Throwable t) {
                    frames = new java.util.ArrayList<>();
                    for (int i = start; i < end; i++) frames.add(r.getFrameAtIndex(i));
                }
                for (int i = frames.size() - 1; i >= 0; i--) {
                    Bitmap b = frames.get(i);
                    if (b == null) b = last;
                    if (b == null) continue;
                    Canvas cv = in.lockHardwareCanvas();
                    cv.drawBitmap(b, null, dst, paint);
                    in.unlockCanvasAndPost(cv);
                    fed++;
                    drain(enc, mux, track, written, frameUs, false);
                    p.on(Math.min(99, fed * 100 / n));
                }
                if (last != null) last.recycle();
                last = frames.isEmpty() ? null : frames.get(0);
                for (int i = 1; i < frames.size(); i++) if (frames.get(i) != null) frames.get(i).recycle();
            }
            enc.signalEndOfInputStream();
            drain(enc, mux, track, written, frameUs, true);
            p.on(100);
        } finally {
            try { if (enc != null) { enc.stop(); enc.release(); } } catch (Throwable ignored) { }
            try { if (mux != null) { mux.stop(); mux.release(); } } catch (Throwable ignored) { }
            if (in != null) in.release();
            r.release();
        }
    }

    private static void drain(MediaCodec enc, MediaMuxer mux, int[] track, long[] written, long frameUs, boolean eos)
            throws Exception {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long deadline = System.currentTimeMillis() + (eos ? 10_000 : 2_000);
        while (System.currentTimeMillis() < deadline) {
            int idx = enc.dequeueOutputBuffer(info, 10_000);
            if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!eos) return;
                continue;
            }
            if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track[0] = mux.addTrack(enc.getOutputFormat());
                mux.start();
                continue;
            }
            if (idx < 0) continue;
            ByteBuffer buf = enc.getOutputBuffer(idx);
            boolean config = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
            if (!config && info.size > 0 && track[0] >= 0 && buf != null) {
                info.presentationTimeUs = written[0] * frameUs;   // ровные отметки времени
                written[0]++;
                buf.position(info.offset);
                buf.limit(info.offset + info.size);
                mux.writeSampleData(track[0], buf, info);
            }
            enc.releaseOutputBuffer(idx, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
        }
    }

    private Reverser() { }
}
