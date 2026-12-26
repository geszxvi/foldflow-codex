package com.george.w27wall;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Handler;
import android.os.SystemClock;
import android.view.Surface;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.function.Consumer;

/**
 * One-shot playback for clips with audio and recovery after a player failure.
 * Only the video track is selected. No audio sink, media session or focus request.
 * All codec operations are serialized with MediaPlayer release on w27-media.
 */
final class SilentVideo implements Runnable {
    private final Handler worker;
    private final Consumer<String> result;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    private MediaExtractor source;
    private MediaCodec codec;
    private boolean closed, inputDone;
    private long firstUs, startMs, lastOutput, skipUntilUs = Long.MIN_VALUE, stopUs = Long.MAX_VALUE;
    private int frames, pending = -1;
    private float speed;

    SilentVideo(Handler worker, Consumer<String> result) {
        this.worker = worker;
        this.result = result;
    }

    static boolean hasAudio(File file) throws java.io.IOException {
        MediaExtractor tracks = new MediaExtractor();
        try {
            tracks.setDataSource(file.getAbsolutePath());
            for (int i = 0; i < tracks.getTrackCount(); i++) {
                String mime = tracks.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) return true;
            }
            return false;
        } finally { tracks.release(); }
    }

    void start(File file, Surface surface, float rate, boolean halfway, int offsetMs) {
        if (closed) return;
        try {
            if (surface == null || !surface.isValid()) throw new IllegalStateException("surface");
            speed = rate;
            source = new MediaExtractor();
            source.setDataSource(file.getAbsolutePath());
            for (int i = 0; i < source.getTrackCount(); i++) {
                MediaFormat format = source.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null || !mime.startsWith("video/")) continue;
                source.selectTrack(i);
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    long duration = format.getLong(MediaFormat.KEY_DURATION);
                    long stop = halfway ? duration / 2 : duration;
                    long offset = Math.min(offsetMs * 1000L, Math.max(0, stop - 300_000));
                    long origin = Math.max(0, source.getSampleTime());
                    if (halfway) stopUs = origin + stop;
                    if (offset > 0) {
                        skipUntilUs = origin + offset;
                        source.seekTo(skipUntilUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
                    }
                }
                format.setInteger(MediaFormat.KEY_PRIORITY, 1);
                codec = MediaCodec.createDecoderByType(mime);
                codec.configure(format, surface, null, 0);
                codec.start();
                lastOutput = SystemClock.uptimeMillis();
                worker.post(this);
                return;
            }
            finish("no video");
        } catch (Exception e) { finish(reason(e)); }
    }

    @Override public void run() {
        if (closed) return;
        try {
            // Bound each pass so an engine on the other display can prepare or release.
            for (int n = 0; !inputDone && n < 4; n++) {
                int i = codec.dequeueInputBuffer(0);
                if (i < 0) break;
                ByteBuffer buf = codec.getInputBuffer(i);
                buf.clear();
                int size = source.readSampleData(buf, 0);
                if (size < 0) {
                    codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    inputDone = true;
                } else {
                    codec.queueInputBuffer(i, 0, size, source.getSampleTime(), 0);
                    source.advance();
                }
            }
            long now = SystemClock.uptimeMillis();
            if (pending < 0) pending = codec.dequeueOutputBuffer(info, 0);
            if (pending < 0) {
                if (now - lastOutput > 1800) { finish("decoder timeout"); return; }
                worker.postDelayed(this, 4);
                return;
            }
            boolean draw = info.size > 0 && info.presentationTimeUs >= skipUntilUs
                    && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0;
            boolean end = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
            if (draw) {
                if (frames == 0) { firstUs = info.presentationTimeUs; startMs = now; }
                long elapsedUs = Math.max(0, info.presentationTimeUs - firstUs);
                long wait = startMs + (long)(elapsedUs / (1000.0 * speed)) - now;
                if (wait > 2000) { finish("timestamp gap"); return; }
                if (wait > 0) { worker.postDelayed(this, wait); return; }
                if (info.presentationTimeUs >= stopUs) end = true;
                frames++;
            }
            codec.releaseOutputBuffer(pending, draw);
            pending = -1;
            lastOutput = now;
            if (end) finish(frames > 0 ? null : "no frames");
            else worker.post(this);
        } catch (RuntimeException e) { finish(reason(e)); }
    }

    private static String reason(Exception e) {
        if (e instanceof MediaCodec.CodecException failure)
            return "MediaCodec " + failure.getErrorCode();
        return e.getClass().getSimpleName();
    }

    private void finish(String error) {
        close();
        result.accept(error);
    }

    void close() {
        if (closed) return;
        closed = true;
        worker.removeCallbacks(this);
        if (codec != null) try { codec.release(); } catch (RuntimeException ignored) { }
        if (source != null) try { source.release(); } catch (RuntimeException ignored) { }
    }
}
