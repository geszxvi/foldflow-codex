package com.george.w27wall;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.widget.FrameLayout;

/** Common front of the handset for the flat preview and each moving leaf.
 * Dimensions follow the rendered height so a small cover preview retains a slim rim.
 */
class FoldShell extends FrameLayout {
    private final boolean cover;
    final Path shell = new Path();
    private final Path display = new Path();
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private LinearGradient metal, hinge, keys;
    private float left, right, bevel;

    FoldShell(Context context, String screen) {
        super(context);
        cover = Store.COVER.equals(screen);
    }

    @Override protected void onMeasure(int ws, int hs) {
        int h = MeasureSpec.getSize(hs);
        int bezel = Math.max(2, Math.round(h * .009f));
        int rail = Math.round(h * .003f);
        int spine = cover ? Math.round(h * .010f) : 0;
        setPadding(spine + bezel, bezel, rail + bezel, bezel);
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
        bevel = Math.max(1f, h * .0036f);
        float radius = Math.min(h * .046f, w * .12f);
        float near = cover ? h * .014f : radius;
        contour(shell,left,0,right,h,near,radius);
        int rim = getPaddingTop();
        contour(display,getPaddingLeft(),rim,w-getPaddingRight(),h-rim,
                Math.max(0,near-rim),Math.max(0,radius-rim));
        metal = new LinearGradient(0,0,0,h,new int[]{
                0xffe6e9ee,0xff858994,0xff444854,0xffa7afbb,0xff565a65,0xffc7ccd6,0xff666a74},
                new float[]{0,.05f,.24f,.51f,.82f,.97f,1}, Shader.TileMode.CLAMP);
        if(cover) hinge = new LinearGradient(0,0,left+bevel,0,
                new int[]{0xff303441,0xffbac1cb,0xff727985,0xff171922},null,Shader.TileMode.CLAMP);
        keys = new LinearGradient(right-bevel,0,w,0,0xff3d414c,0xffcdd2db,Shader.TileMode.CLAMP);
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        int w=getWidth(), h=getHeight();
        if(w<=0 || h<=0)return;
        if(cover){
            ink.setShader(hinge);
            canvas.drawRoundRect(0,.01f*h,left+bevel,.99f*h,bevel,bevel,ink);
        }
        ink.setShader(keys);
        canvas.drawRoundRect(right-bevel,.24f*h,w,.368f*h,bevel,bevel,ink);
        canvas.drawRoundRect(right-bevel,.409f*h,w,.498f*h,bevel,bevel,ink);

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

        canvas.save();
        canvas.clipPath(display);
        super.dispatchDraw(canvas);
        float x=getPaddingLeft()+(w-getPaddingLeft()-getPaddingRight())*(cover?.5f:.745f);
        float y=getPaddingTop()+.022f*h, radius=.010f*h;
        ink.setColor(0xff363941);
        canvas.drawCircle(x,y,radius,ink);
        ink.setColor(0xff030407);
        canvas.drawCircle(x,y,radius*.85f,ink);
        ink.setColor(0xff1d2332);
        canvas.drawCircle(x-radius*.15f,y-radius*.18f,radius*.31f,ink);
        canvas.restore();
    }
}
