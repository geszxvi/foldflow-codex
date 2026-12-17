package com.george.w27wall;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.widget.FrameLayout;

/** Handset geometry for the unfolding sequence only. Dimensions in millimetres. */
class FoldShell extends FrameLayout {
    static final float OPEN_RATIO = 143.2f/158.4f;
    static final float CLOSED_RATIO = 72.8f/158.4f;
    static final float LEAF_DEPTH = 4.1f/158.4f;
    private final boolean cover;
    final Path shell = new Path();
    private final Path display = new Path();
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private LinearGradient metal, keys;
    private float left, right, bevel;

    FoldShell(Context context, String screen) {
        super(context);
        cover = Store.COVER.equals(screen);
    }

    @Override protected void onMeasure(int ws, int hs) {
        int h = MeasureSpec.getSize(hs);
        int bezel = Math.max(2,Math.round(h * .0105f));
        int rail = Math.round(h * .0018f);
        setPadding(bezel,bezel,rail+bezel,bezel);
        super.onMeasure(ws, hs);
    }

    private static void contour(Path path, float x, float y, float r, float b, float a, float z) {
        path.rewind();
        path.addRoundRect(x,y,r,b,new float[]{a,a,z,z,z,z,a,a},Path.Direction.CW);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w,h,ow,oh);
        left = getPaddingLeft() - getPaddingTop();
        right = w - getPaddingRight() + getPaddingTop();
        bevel = Math.max(1f, h * .0024f);
        float radius = Math.min(h * (cover ? .037f : .032f), w * .10f);
        float near = cover ? h * .017f : radius;
        contour(shell,left,0,right,h,near,radius);
        int rim = getPaddingTop();
        contour(display,getPaddingLeft(),rim,w-getPaddingRight(),h-rim,
                Math.max(0,near-rim),Math.max(0,radius-rim));
        metal = new LinearGradient(0,0,0,h,new int[]{
                0xff777d86,0xff454b55,0xff292e37,0xff626b78,0xff363b42,0xff767c84,0xff383d46},
                new float[]{0,.05f,.24f,.51f,.82f,.97f,1}, Shader.TileMode.CLAMP);
        keys = new LinearGradient(right-bevel,0,w,0,0xff303641,0xff626a75,Shader.TileMode.CLAMP);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        int w=getWidth(), h=getHeight();
        if(w<=0 || h<=0)return;
        ink.setShader(keys);
        canvas.drawRoundRect(right-bevel,.259f*h,w,.35f*h,bevel,bevel,ink);
        canvas.drawRoundRect(right-bevel,.411f*h,w,.473f*h,bevel,bevel,ink);

        ink.setShader(null);
        ink.setColor(0xff08090b);
        canvas.drawPath(shell,ink);
        canvas.save();
        canvas.clipPath(shell);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(2*bevel);
        ink.setShader(metal);
        canvas.drawPath(shell,ink);
        ink.setShader(null);
        ink.setStyle(Paint.Style.FILL);
        canvas.restore();

        // Polished rim interrupted by antenna bands and a recessed earpiece.
        ink.setColor(0xff30333a);
        float centre = (left+right)*.5f;
        float slot = h*.035f;
        if(cover)canvas.drawRoundRect(centre-slot,bevel,centre+slot,bevel*1.52f,bevel,bevel,ink);
        for(int i=0;i<2;i++){
            float y=h*(i==0?.104f:.903f);
            canvas.drawRect(right-bevel,y,right,y+.005f*h,ink);
            if(!cover)canvas.drawRect(left,y,left+bevel,y+.005f*h,ink);
        }
        canvas.save();
        canvas.clipPath(display);
        super.dispatchDraw(canvas);
        float x=getPaddingLeft()+(w-getPaddingLeft()-getPaddingRight())*(cover?.5f:.745f);
        float y=getPaddingTop()+.020f*h, radius=.0095f*h;
        ink.setColor(0xff363941);
        canvas.drawCircle(x,y,radius,ink);
        ink.setColor(0xff030407);
        canvas.drawCircle(x,y,radius*.85f,ink);
        ink.setColor(0xff1d2332);
        canvas.drawCircle(x-radius*.15f,y-radius*.18f,radius*.31f,ink);
        canvas.restore();
    }
}
