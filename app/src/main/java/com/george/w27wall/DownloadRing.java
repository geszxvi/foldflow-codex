package com.george.w27wall;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import java.util.WeakHashMap;

/** One passive overlay per visible card. State belongs to the transfer, not the dialog. */
final class DownloadRing extends View {
    private static final WeakHashMap<DownloadRing, String> attached = new WeakHashMap<>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String key, name;
    private int percent = -1;
    private float shown;
    private long frameTime;

    private DownloadRing(Context c, Collection.Pair pair) {
        super(c);
        key = pair.id;
        name = pair.name;
        setVisibility(INVISIBLE);
        setClickable(false);
        setFocusable(false);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    static void add(FrameLayout tile, Collection.Pair pair) {
        Context c = tile.getContext();
        int size = Glass.dp(c,32);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(size,size, Gravity.TOP | Gravity.END);
        lp.setMarginEnd(Glass.dp(c,8));
        lp.topMargin = Glass.dp(c,8);
        tile.addView(new DownloadRing(c,pair), lp);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached.put(this,key);
        show(LibraryPart.collectionProgress(key));
    }

    @Override protected void onDetachedFromWindow() {
        attached.remove(this);
        super.onDetachedFromWindow();
    }

    static void update(String id, int value) {
        for (DownloadRing ring : attached.keySet())
            if (ring != null && id.equals(ring.key)) ring.show(value);
    }

    private void show(int value) {
        if (value == percent) return;
        if (percent < 0 || value <= 0) shown = Math.max(0,value);
        percent = value;
        setVisibility(value < 0 ? INVISIBLE : VISIBLE);
        setContentDescription(value < 0 ? null : name + " · " + L.t("Загрузка ") + value + "%");
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        if (percent < 0) return;
        long now = android.os.SystemClock.uptimeMillis();
        long elapsed = Math.min(64,Math.max(1,now-frameTime));
        frameTime = now;
        float unit = getWidth()/32f;
        c.scale(unit,unit);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xBE080B12);
        c.drawCircle(16,16,16,p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.6f);
        p.setColor(0x52FFFFFF);
        c.drawCircle(16,16,10.5f,p);
        p.setColor(0xFFFFFFFF);
        if (percent == 0) {
            float angle = now % 1200 * .3f;
            c.drawArc(5.5f,5.5f,26.5f,26.5f,angle,52,false,p);
            if (isShown()) postInvalidateOnAnimation();
        } else {
            shown += (percent - shown) * (1f - (float)Math.exp(-elapsed / 45f));
            if (percent - shown < .1f) shown = percent;
            else postInvalidateOnAnimation();
            c.drawArc(5.5f,5.5f,26.5f,26.5f,-90,Math.max(3,shown*3.6f),false,p);
        }
    }
}
