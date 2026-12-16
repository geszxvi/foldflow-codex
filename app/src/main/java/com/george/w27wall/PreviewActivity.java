package com.george.w27wall;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.WindowInsets;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;

/**
 * Предпросмотр: макет Fold. Сначала закрытый телефон (внешний экран), затем «раскрытие» —
 * экран расширяется до внутреннего и играет его анимация. Ничего не устанавливается.
 */
public class PreviewActivity extends Activity implements TextureView.SurfaceTextureListener {

    private Lib.Item item;
    private FrameLayout device, screen;
    private TextureView video;
    private ImageView still, image;
    private View crease;
    private TextView emptyText;
    private LinearLayout toggle;
    private MediaPlayer player;
    private Surface surface;
    private boolean solo,teaser,sequence;
    private String current = Store.COVER;
    private int deviceH;
    private float[] crop = {0, 0, 1, 1};
    private int videoW, videoH;
    private ValueAnimator morph;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Glass.edgeToEdge(this);
        item = Lib.get(this, getIntent().getStringExtra("item"));
        Lib.restoreDraft(getIntent().getExtras(),item);
        solo=!Store.foldable(this);
        teaser=getIntent().getBooleanExtra("teaser",false);
        sequence=!solo && getIntent().getBooleanExtra("sequence",false);
        if(solo&&item!=null&&item.cover==null)item.cover=item.any();
        coverUrl = getIntent().getStringExtra("cover_url");
        innerUrl = getIntent().getStringExtra("inner_url");
        remote = item == null && (coverUrl != null || innerUrl != null);
        if (item == null && !remote) { finish(); return; }
        String title = item != null ? item.shown(this) : getIntent().getStringExtra("name");

        FrameLayout root = Glass.backdrop(this);

        // Верх: закрыть + название
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        View close = Glass.circle(this, R.drawable.ic_close, 48);
        close.setOnClickListener(v -> finish());
        top.addView(close);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(Glass.dp(this, 14), 0, 0, 0);
        TextView k = Glass.text(this, L.t("ПРЕДПРОСМОТР"), 11, Glass.TEXT_2, false);
        k.setLetterSpacing(0.18f);
        titles.addView(k);
        titles.addView(Glass.title(this, title, 22));
        top.addView(titles);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        root.addView(top, tl);

        // Макет телефона
        device = new FrameLayout(this);
        int rim = Glass.dp(this, 3);
        device.setPadding(rim, rim, rim, rim);
        device.setBackground(Glass.chrome(this, Glass.dp(this, 30), true));
        screen = new FrameLayout(this);
        screen.setBackgroundColor(0xFF000000);
        Glass.roundClip(screen, Glass.dp(this, 27));
        device.addView(screen, new FrameLayout.LayoutParams(-1, -1));
        video = new TextureView(this);
        video.setSurfaceTextureListener(this);
        screen.addView(video, new FrameLayout.LayoutParams(-1, -1));
        image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.MATRIX);
        screen.addView(image, new FrameLayout.LayoutParams(-1, -1));
        still = new ImageView(this);
        still.setScaleType(ImageView.ScaleType.MATRIX);
        screen.addView(still, new FrameLayout.LayoutParams(-1, -1));
        crease = new View(this);
        crease.setBackgroundColor(0x33FFFFFF);
        screen.addView(crease, new FrameLayout.LayoutParams(Math.max(1, Glass.dp(this, 1)), -1, Gravity.CENTER_HORIZONTAL));
        crease.setAlpha(0f);
        emptyText = Glass.text(this, L.t("Для этого экрана обоев нет"), 13, Glass.TEXT_2, false);
        emptyText.setGravity(Gravity.CENTER);
        screen.addView(emptyText, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(1, 1, Gravity.CENTER);
        root.addView(device, dl);

        // Низ: раскрыть/сложить + повтор
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        toggle = Glass.orbPill(this, R.drawable.ic_screens, L.t("Раскрыть"));
        toggle.setOnClickListener(v -> morphTo(Store.COVER.equals(current) ? Store.INNER : Store.COVER));
        if(!solo&&!teaser)bar.addView(toggle, new LinearLayout.LayoutParams(0,-2,1f));
        else bar.setGravity(Gravity.CENTER);
        if(!teaser){
            PhoneUi.Status status=PhoneUi.Status.get(this);
            View overlay=new View(this){
                protected void onDraw(android.graphics.Canvas c){
                    PhoneUi.draw(c,PreviewActivity.this,getWidth(),getHeight(),current,showHome,status);
                }
            };
            showHome=getIntent().getBooleanExtra("icons",false);
            overlay.setVisibility(showHome?View.VISIBLE:View.GONE);
            screen.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
            View clock=Glass.circle(this,R.drawable.ic_apps,48);
            clock.setContentDescription(L.t("Часы и значки"));
            clock.setOnClickListener(v->{
                if(overlay.getVisibility()!=View.VISIBLE){showHome=false;overlay.setVisibility(View.VISIBLE);}
                else if(!showHome)showHome=true;
                else overlay.setVisibility(View.GONE);
                overlay.invalidate();
            });
            bar.addView(clock);
        }
        View replay = Glass.circle(this, R.drawable.ic_refresh, 60);
        ((LinearLayout.LayoutParams) replay.getLayoutParams()).leftMargin = Glass.dp(this, 12);
        replay.setOnClickListener(v -> {
            if(sequence && Store.INNER.equals(current))morphTo(Store.COVER);else playScreen(current);
        });
        bar.addView(replay);
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        root.addView(bar, bl);

        root.setOnApplyWindowInsetsListener((v, ins) -> {
            android.graphics.Insets i = ins.getInsets(WindowInsets.Type.systemBars());
            int m = Glass.dp(this, 20);
            tl.setMargins(m, i.top + Glass.dp(this, 12), m, 0);
            top.setLayoutParams(tl);
            bl.setMargins(m, 0, m, i.bottom + Glass.dp(this, 20));
            bar.setLayoutParams(bl);
            int avail = getResources().getDisplayMetrics().heightPixels - i.top - i.bottom - Glass.dp(this, 260);
            int availW = getResources().getDisplayMetrics().widthPixels - Glass.dp(this, 40);
            deviceH = Math.max(1,Math.min(avail,Math.round(availW / (teaser?teaserAspect():Store.aspect(this,solo?Store.COVER:Store.INNER)))));
            setDeviceWidth(widthFor(current));
            return ins;
        });
        setContentView(root);
        pageRoot = root;
        lastDpi = getResources().getConfiguration().densityDpi;
    }

    private FrameLayout pageRoot;
    private int lastDpi;

    /** Сложили или разложили телефон — пересчитать макет под новый экран и проиграть заново, без перезапуска. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration nc) {
        super.onConfigurationChanged(nc);
        if (pageRoot == null || isFinishing()) return;
        if (nc.densityDpi != lastDpi) { recreate(); return; }
        pageRoot.requestApplyInsets();
        pageRoot.post(() -> { if (!isFinishing()) playScreen(current); });
    }

    private boolean showHome;
    private float teaserAspect(){return solo?288f/672f:520f/576f;}
    private int widthFor(String s) {return Math.round(deviceH*(teaser?teaserAspect():Store.aspect(this,s)));}

    private void setDeviceWidth(int w) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) device.getLayoutParams();
        lp.width = w;
        lp.height = deviceH;
        device.setLayoutParams(lp);
        device.post(this::applyTransforms);
    }

    // ---------- раскрытие / складывание ----------

    private void morphTo(String target) {
        if (morph != null) morph.cancel();
        int from = device.getLayoutParams().width, to = widthFor(target);
        current = target;
        ((TextView) toggle.getChildAt(1)).setText(Store.COVER.equals(target) ? L.t("Раскрыть") : L.t("Сложить"));
        crease.animate().alpha(Store.INNER.equals(target) ? 1f : 0f).setDuration(300).start();
        playScreen(target);
        morph = ValueAnimator.ofInt(from, to);
        morph.setDuration(520);
        morph.setInterpolator(new PathInterpolator(0.3f, 0f, 0.1f, 1f));
        morph.addUpdateListener(a -> setDeviceWidth((int) a.getAnimatedValue()));
        morph.start();
    }

    // Предпросмотр из каталога: видео проигрывается прямо по ссылке, без скачивания
    private boolean remote;
    private String coverUrl, innerUrl;

    private void playRemote(String s) {
        String url = Store.COVER.equals(s) ? coverUrl : innerUrl;
        stopPlayer();
        image.setVisibility(View.GONE);
        still.setVisibility(View.GONE);
        currentSlot = null;
        emptyText.setText(url == null ? L.t("Для этого экрана обоев нет") : L.t("Загружаем…"));
        emptyText.setVisibility(View.VISIBLE);
        if (url == null || surface == null) return;
        try {
            MediaPlayer m = new MediaPlayer();
            m.setDataSource(this,android.net.Uri.parse(url));
            m.setSurface(surface);
            m.setVolume(0f, 0f);
            m.setOnPreparedListener(x -> {
                Lib.Slot sl = new Lib.Slot();
                sl.type = "video";
                sl.w = x.getVideoWidth();
                sl.h = x.getVideoHeight();
                currentSlot = sl;
                applyTransforms();
                emptyText.setVisibility(View.GONE);
                x.start();
                float sp = Store.speed(Store.prefs(this));
                if (Math.abs(sp - 1f) > 0.01f) x.setPlaybackParams(x.getPlaybackParams().setSpeed(sp));
            });
            m.setOnErrorListener((x, w, e) -> { emptyText.setText(L.t("Не удалось загрузить видео")); return true; });
            m.prepareAsync();
            player = m;
        } catch (Throwable e) {
            emptyText.setText(L.t("Не удалось загрузить видео"));
        }
    }

    private void playScreen(String s) {
        if (remote) { playRemote(s); return; }
        Lib.Slot slot = item.slot(s);
        stopPlayer();
        emptyText.setText(L.t("Для этого экрана обоев нет"));
        emptyText.setVisibility(slot == null ? View.VISIBLE : View.GONE);
        if (slot == null) { still.setImageDrawable(null); image.setImageDrawable(null); return; }
        crop = slot.crop;
        if (slot.video()) {
            image.setVisibility(View.GONE);
            Bitmap st = Lib.decode(Lib.still(this, item, slot, "start"), 1600);
            still.setImageBitmap(st);
            still.setAlpha(1f);
            still.setVisibility(View.VISIBLE);
            videoW = slot.w;
            videoH = slot.h;
            startVideo(Lib.source(this, item, slot));
        } else {
            still.setVisibility(View.GONE);
            image.setVisibility(View.VISIBLE);
            image.setImageBitmap(Lib.decode(Lib.source(this, item, slot), 2400));
            videoW = slot.w;
            videoH = slot.h;
            image.setAlpha(0f);
            image.setScaleX(1.12f);
            image.setScaleY(1.12f);
            image.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(900)
                    .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).start();
        }
        currentSlot = slot;
        applyTransforms();
    }

    private Lib.Slot currentSlot;

    private void startVideo(File f) {
        if (surface == null) return;
        try {
            MediaPlayer m = new MediaPlayer();
            m.setDataSource(f.getAbsolutePath());
            if(sequence && Store.COVER.equals(current) && item.inner!=null)
                m.setOnCompletionListener(mp->{if(player==mp&&!isFinishing()&&Store.COVER.equals(current))morphTo(Store.INNER);});
            m.setSurface(surface);
            m.setVolume(0f, 0f);
            m.setOnPreparedListener(x -> {
                x.start();
                float sp = Store.speed(Store.prefs(this));
                if (Math.abs(sp - 1f) > 0.01f) x.setPlaybackParams(x.getPlaybackParams().setSpeed(sp));
            });
            m.prepareAsync();
            player = m;
        } catch (Throwable ignored) { }
    }

    private void stopPlayer() {
        if (player != null) {
            android.media.MediaPlayer old = player;
            old.setOnCompletionListener(null);
            old.setOnPreparedListener(null);
            player = null;
            UnfoldWallpaperService.media().post(() -> { try { old.release(); } catch (Throwable ignored) { } });
        }
    }

    /** Показать нужную часть кадра (обрезку), как на настоящем экране. */
    private void applyTransforms() {
        if (currentSlot == null) return;
        int vw = screen.getWidth(), vh = screen.getHeight();
        if (vw == 0 || vh == 0) return;
        float[] c = Lib.effectiveCrop(currentSlot, (float) vw / vh);
        // видео: TextureView растягивает кадр на весь вид — масштабируем нужную область
        Matrix m = new Matrix();
        float sx = 1f / (c[2] - c[0]), sy = 1f / (c[3] - c[1]);
        m.setScale(sx, sy);
        m.postTranslate(-c[0] * vw * sx, -c[1] * vh * sy);
        video.setTransform(m);
        // картинки и стоп-кадр: та же область
        for (ImageView iv : new ImageView[]{still, image}) {
            if (iv.getDrawable() == null) continue;
            int bw = iv.getDrawable().getIntrinsicWidth(), bh = iv.getDrawable().getIntrinsicHeight();
            Matrix im = new Matrix();
            float ix = vw / ((c[2] - c[0]) * bw), iy = vh / ((c[3] - c[1]) * bh);
            im.setScale(ix, iy);
            im.postTranslate(-c[0] * bw * ix, -c[1] * bh * iy);
            iv.setImageMatrix(im);
        }
    }

    // ---------- TextureView ----------

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        surface = new Surface(st);
        playScreen(current);
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { applyTransforms(); }

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        stopPlayer();                                    // плеер освобождается в потоке плееров…
        Surface sf = surface;
        surface = null;
        // …поверхность — после него, там же
        UnfoldWallpaperService.media().post(() -> {
            if (sf != null) try { sf.release(); } catch (Throwable ignored) { }
            try { st.release(); } catch (Throwable ignored) { }
        });
        return false;
    }

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture st) {
        // Первый кадр видео пришёл — убираем стоп-кадр
        if (still.getVisibility() == View.VISIBLE && still.getAlpha() == 1f && player != null) {
            still.animate().alpha(0f).setDuration(120).withEndAction(() -> still.setVisibility(View.GONE)).start();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopPlayer();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (surface != null) playScreen(current);
    }
}
