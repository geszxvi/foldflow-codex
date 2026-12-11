package com.george.w27wall;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.nio.ByteBuffer;

/** Вырезать кусок видео без перекодирования (для «пары-продолжения»). */
final class Trim {

    static long durationUs(File f) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(f.getAbsolutePath());
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat m = ex.getTrackFormat(i);
                if (m.getString(MediaFormat.KEY_MIME).startsWith("video/")) return m.getLong(MediaFormat.KEY_DURATION);
            }
        } finally { ex.release(); }
        throw new IllegalStateException("no video");
    }

    /** Кусок [fromUs, toUs). Начало — с ближайшего предыдущего ключевого кадра. */
    static void cut(File in, File out, long fromUs, long toUs) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(in.getAbsolutePath());
        int track = -1;
        MediaFormat fmt = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat m = ex.getTrackFormat(i);
            if (m.getString(MediaFormat.KEY_MIME).startsWith("video/")) { track = i; fmt = m; break; }
        }
        if (track < 0) { ex.release(); throw new IllegalStateException("no video"); }
        ex.selectTrack(track);
        MediaMuxer mux = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int t = mux.addTrack(fmt);
        mux.start();
        ex.seekTo(fromUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
        ByteBuffer buf = ByteBuffer.allocate(fmt.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)
                ? Math.max(1 << 20, fmt.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)) : 8 << 20);
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long base = -1;
        try {
            while (true) {
                int size = ex.readSampleData(buf, 0);
                if (size < 0) break;
                long ts = ex.getSampleTime();
                if (ts >= toUs) break;
                if (base < 0) base = ts;
                info.offset = 0;
                info.size = size;
                info.presentationTimeUs = ts - base;
                info.flags = (ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0 ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                mux.writeSampleData(t, buf, info);
                ex.advance();
            }
        } finally {
            ex.release();
            try { mux.stop(); } catch (Throwable ignored) { }
            mux.release();
        }
    }

    private Trim() { }
}
