package com.george.w27wall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Offline random access to the actual installed inner clip. One sequential
 * decode per source, never seek a long-GOP MP4 in the sensor callback. */
final class HingeFrames {
    static final String KEY = "fx_hinge_pairs";
    static final int LAST = 104; // 0, 2, ... 208. The final frames are a hold.
    private static final int W = 1128, H = 1252;
    private static final ExecutorService BUILD = Executors.newSingleThreadExecutor(
            r -> new Thread(r, "fold-hinge-build"));
    private static final ExecutorService READ = Executors.newSingleThreadExecutor(
            r -> new Thread(r, "fold-hinge-read"));
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static boolean supports(Lib.Item it) {
        return it != null && "collection".equals(it.tag) && it.inner != null && it.inner.video()
                && ("col:resonance_1".equals(it.origin) || "col:magnetism_v1".equals(it.origin));
    }

    static int position(float angle, int previous) {
        // Flat and closed tolerances also absorb endpoint sensor noise.
        float x = Math.max(0f, Math.min(1f, (angle - 10f) / 166f)) * LAST;
        if (previous >= 0 && Math.abs(x - previous) < .75f) return previous;
        return Math.round(x);
    }

    private final File file;
    private final int[] offsets = new int[LAST + 2];

    private HingeFrames(File file) throws IOException {
        this.file = file;
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            int prior = offsets.length * 4;
            for (int i = 0; i < offsets.length; i++) {
                int next = in.readInt();
                if ((i == 0 ? next != prior : next <= prior) || next - prior > 4_000_000)
                    throw new IOException("index");
                offsets[i] = prior = next;
            }
            if (prior != in.length()) throw new IOException("incomplete");
        }
    }

    // Serialized builder. A second engine reuses the first one's atomic result.
    static void prepare(Context c, Lib.Item it, Consumer<HingeFrames> done) {
        Context app = c.getApplicationContext();
        File src = Lib.source(app, it, it.inner);
        BUILD.execute(() -> {
            HingeFrames frames = null;
            try {
                if (!Store.prefs(app).getBoolean(KEY, false) || !src.isFile()) return;
                String key = src.getPath() + "|" + src.length() + "|" + src.lastModified();
                String name = "hinge1-" + java.util.UUID.nameUUIDFromBytes(key.getBytes("UTF-8"));
                File target = new File(app.getCacheDir(), name);
                if (target.isFile()) {
                    try { frames = new HingeFrames(target); }
                    catch (IOException bad) { target.delete(); }
                }
                if (frames == null) {
                    if (target.getParentFile().getUsableSpace() < 64L * 1024 * 1024)
                        throw new IOException("space");
                    File tmp = new File(app.getCacheDir(), name + ".tmp");
                    Store.log(app, L.t("Шарнир: подготовка кадров"));
                    try {
                        build(app, src, tmp);
                        new HingeFrames(tmp);
                        if (!tmp.renameTo(target)) throw new IOException("cache rename");
                    } finally { tmp.delete(); }
                    frames = new HingeFrames(target);
                    Store.log(app, L.t("Шарнир: кадры готовы"));
                }
            } catch (Exception | OutOfMemoryError e) {
                Store.log(app, L.t("Шарнир: обычное видео") + " (" + e.getClass().getSimpleName() + ")");
            } finally {
                HingeFrames result = frames;
                if (done != null) MAIN.post(() -> done.accept(result));
            }
        });
    }

    // Only one read is ever in flight for a given engine. GL returns its
    // bitmap for reuse after texImage2D has copied the pixels.
    private Bitmap reuse;
    private byte[] bytes = new byte[0];

    void read(int index, Consumer<Bitmap> done) {
        READ.execute(() -> {
            Bitmap b = null;
            try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
                int n = offsets[index + 1] - offsets[index];
                if (bytes.length < n) bytes = new byte[n + 8192];
                in.seek(offsets[index]);
                in.readFully(bytes, 0, n);
                BitmapFactory.Options opt = new BitmapFactory.Options();
                opt.inMutable = true;
                opt.inPreferredConfig = Bitmap.Config.ARGB_8888;
                opt.inBitmap = reuse;
                b = BitmapFactory.decodeByteArray(bytes, 0, n, opt);
            } catch (Exception | OutOfMemoryError ignored) { }
            if (b == null) file.delete();
            Bitmap result = b;
            MAIN.post(() -> done.accept(result));
        });
    }

    void returned(Bitmap b) { reuse = b; }

    private static void build(Context app, File src, File tmp) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        GlScene gl = new GlScene();
        HandlerThread thread = new HandlerThread("fold-hinge-surface");
        MediaCodec codec = null;
        Bitmap image = null;
        try (RandomAccessFile out = new RandomAccessFile(tmp, "rw")) {
            ex.setDataSource(src.getPath());
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat m = ex.getTrackFormat(i);
                if ("video/avc".equals(m.getString(MediaFormat.KEY_MIME))) {
                    fmt = m;
                    ex.selectTrack(i);
                    break;
                }
            }
            if (fmt == null || fmt.getInteger(MediaFormat.KEY_WIDTH) != W * 2
                    || fmt.getInteger(MediaFormat.KEY_HEIGHT) != H * 2)
                throw new IOException("unsupported clip");
            thread.start();
            Semaphore available = new Semaphore(0);
            Surface surface = gl.init(s -> available.release(), new Handler(thread.getLooper()), W, H);
            codec = MediaCodec.createDecoderByType("video/avc");
            codec.configure(fmt, surface, null, 0);
            codec.start();
            image = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            ByteBuffer rgba = ByteBuffer.allocateDirect(W * H * 4);
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream(128 * 1024);
            OutputStream sink = new OutputStream() {
                public void write(int b) throws IOException { out.write(b); }
                public void write(byte[] b, int off, int len) throws IOException { out.write(b, off, len); }
            };
            int[] index = new int[LAST + 2];
            out.setLength(0);
            out.seek(index.length * 4);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long until = SystemClock.elapsedRealtime() + 90000;
            boolean eos = false;
            int frames = 0;
            while (frames <= LAST * 2) {
                if (SystemClock.elapsedRealtime() > until || !Store.prefs(app).getBoolean(KEY, false))
                    throw new IOException("cancelled");
                if (!eos) {
                    int i = codec.dequeueInputBuffer(2000);
                    if (i >= 0) {
                        int n = ex.readSampleData(codec.getInputBuffer(i), 0);
                        eos = n < 0;
                        codec.queueInputBuffer(i, 0, Math.max(n, 0), eos ? 0 : ex.getSampleTime(),
                                eos ? MediaCodec.BUFFER_FLAG_END_OF_STREAM : 0);
                        if (!eos) ex.advance();
                    }
                }
                int j = codec.dequeueOutputBuffer(info, 5000);
                if (j < 0) continue;
                boolean frame = info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0;
                boolean take = frame && frames % 2 == 0;
                codec.releaseOutputBuffer(j, take);
                if (take) {
                    if (!available.tryAcquire(2500, TimeUnit.MILLISECONDS)) throw new IOException("surface");
                    gl.captureHinge(image, rgba);
                    jpeg.reset();
                    if (!image.compress(Bitmap.CompressFormat.JPEG, 93, jpeg)) throw new IOException("jpeg");
                    index[frames / 2] = (int) out.getFilePointer();
                    jpeg.writeTo(sink);
                    if (out.getFilePointer() > 40 * 1024 * 1024) throw new IOException("size");
                }
                if (frame) frames++;
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
            if (frames <= LAST * 2) throw new IOException("short clip");
            index[LAST + 1] = (int) out.getFilePointer();
            out.seek(0);
            for (int offset : index) out.writeInt(offset);
        } finally {
            if (codec != null) try { codec.release(); } catch (Exception ignored) { }
            ex.release();
            if (image != null) image.recycle();
            thread.quitSafely();
            gl.release();
        }
    }
}
