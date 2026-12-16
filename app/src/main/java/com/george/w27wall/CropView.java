package com.george.w27wall;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/**
 * Обрезка картинки: рамка с пропорцией экрана стоит на месте,
 * картинку двигают одним пальцем и масштабируют двумя.
 */
class CropView extends View {

    private Bitmap bmp;
    private float aspect = 0.5f;               // ширина/высота рамки
    private float[] initialCrop;
    private final RectF frame = new RectF();
    private float scale, tx, ty, minScale;
    private float lastX, lastY;
    private int topInset, bottomInset;

    private final Paint imgPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint dim = new Paint();
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ScaleGestureDetector scaler;

    CropView(Context c) {
        super(c);
        dim.setColor(0xB3000000);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Glass.dp(c, 1.5f));
        border.setColor(0xE6FFFFFF);
        grid.setStrokeWidth(Glass.dp(c, 0.8f));
        grid.setColor(0x40FFFFFF);
        scaler = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                float f = d.getScaleFactor();
                float ns = Math.max(minScale, Math.min(scale * f, minScale * 8));
                f = ns / scale;
                tx = d.getFocusX() - (d.getFocusX() - tx) * f;
                ty = d.getFocusY() - (d.getFocusY() - ty) * f;
                scale = ns;
                clamp();
                invalidate();
                return true;
            }
        });
    }

    void setInsets(int top, int bottom) {
        topInset = top;
        bottomInset = bottom;
        layoutFrame();
    }

    void setImage(Bitmap b, float aspect, float[] crop) {
        this.bmp = b;
        this.aspect = aspect;
        this.initialCrop = crop;
        layoutFrame();
    }

    void setAspect(float aspect, float[] crop) {
        this.aspect = aspect;
        this.initialCrop = crop;
        layoutFrame();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if(ow>0 && oh>0 && bmp!=null && scale>0)initialCrop=getCrop();
        layoutFrame();
    }

    private void layoutFrame() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0 || bmp == null) return;
        float m = Glass.dp(getContext(), 24);
        float availW = w - 2 * m, availH = h - topInset - bottomInset - 2 * m;
        float fw = availW, fh = fw / aspect;
        if (fh > availH) { fh = availH; fw = fh * aspect; }
        float cx = w / 2f, cy = topInset + m + availH / 2f;
        frame.set(cx - fw / 2, cy - fh / 2, cx + fw / 2, cy + fh / 2);

        minScale = Math.max(frame.width() / bmp.getWidth(), frame.height() / bmp.getHeight());
        float[] c = initialCrop;
        if (c != null && c[2] > c[0] && c[3] > c[1]) {
            scale = Math.max(minScale, frame.width() / ((c[2] - c[0]) * bmp.getWidth()));
            tx = frame.left - c[0] * bmp.getWidth() * scale;
            ty = frame.top - c[1] * bmp.getHeight() * scale;
        } else {
            scale = minScale;
            tx = frame.centerX() - bmp.getWidth() * scale / 2;
            ty = frame.centerY() - bmp.getHeight() * scale / 2;
        }
        clamp();
        invalidate();
    }

    private void clamp() {
        float bw = bmp.getWidth() * scale, bh = bmp.getHeight() * scale;
        tx = Math.min(frame.left, Math.max(frame.right - bw, tx));
        ty = Math.min(frame.top, Math.max(frame.bottom - bh, ty));
    }

    /** Текущая обрезка в долях картинки: l, t, r, b. */
    float[] getCrop() {
        float bw = bmp.getWidth(), bh = bmp.getHeight();
        float l = (frame.left - tx) / scale / bw, t = (frame.top - ty) / scale / bh;
        float r = (frame.right - tx) / scale / bw, b = (frame.bottom - ty) / scale / bh;
        return new float[]{clamp01(l), clamp01(t), clamp01(r), clamp01(b)};
    }

    private static float clamp01(float v) { return Math.max(0f, Math.min(1f, v)); }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (bmp == null) return false;
        scaler.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX(); lastY = e.getY();
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_POINTER_DOWN:
                int idx = e.getActionIndex() == 0 ? 1 : 0;
                if (idx < e.getPointerCount()) { lastX = e.getX(idx); lastY = e.getY(idx); }
                break;
            case MotionEvent.ACTION_MOVE:
                if (!scaler.isInProgress() && e.getPointerCount() == 1) {
                    tx += e.getX() - lastX;
                    ty += e.getY() - lastY;
                    clamp();
                    invalidate();
                }
                lastX = e.getX(); lastY = e.getY();
                break;
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (bmp == null) return;
        c.save();
        c.translate(tx, ty);
        c.scale(scale, scale);
        c.drawBitmap(bmp, 0, 0, imgPaint);
        c.restore();

        float r = Glass.dp(getContext(), 22);
        Path outside = new Path();
        outside.setFillType(Path.FillType.EVEN_ODD);
        outside.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
        outside.addRoundRect(frame, r, r, Path.Direction.CW);
        c.drawPath(outside, dim);

        for (int i = 1; i < 3; i++) {
            float x = frame.left + frame.width() * i / 3f, y = frame.top + frame.height() * i / 3f;
            c.drawLine(x, frame.top, x, frame.bottom, grid);
            c.drawLine(frame.left, y, frame.right, y, grid);
        }
        c.drawRoundRect(frame, r, r, border);
    }
}
