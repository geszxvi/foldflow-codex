package com.george.w27wall;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

/** Modal view in the Screens window. Its arrival never changes system bars or page insets. */
final class PreviewLayer extends FrameLayout {
    private final ScreensPart owner;
    private final View frame, header, tools, source;
    private final ColorDrawable shade = new ColorDrawable(0xff000000);
    private final Runnable cleanup, back;
    private Runnable unregisterBack;
    private ValueAnimator motion;
    private boolean started, leaving, disposed;
    private float progress;
    private float dx, dy, startScale;
    private final int pagesAccess, dockAccess;

    PreviewLayer(ScreensPart owner, FrameLayout content, View frame, View header, View tools,
                 String screen, Runnable cleanup, Runnable back) {
        super(owner);
        this.owner = owner;
        this.frame = frame;
        this.header = header;
        this.tools = tools;
        this.cleanup = cleanup;
        this.back = back;
        source = owner.mockFrames[Store.COVER.equals(screen) ? 0 : 1];
        pagesAccess = owner.pages.getImportantForAccessibility();
        dockAccess = owner.dock.getImportantForAccessibility();
        setClickable(true);
        setElevation(Glass.dp(owner,20));
        setAccessibilityPaneTitle(Store.title(screen));
        shade.setAlpha(0);
        content.setBackground(shade);
        frame.setAlpha(.01f);
        header.setAlpha(0);
        tools.setAlpha(0);
        addView(content,new LayoutParams(-1,-1));
    }

    void present() {
        owner.pages.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        owner.dock.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        owner.root.addView(this,new LayoutParams(-1,-1));
        if (Build.VERSION.SDK_INT >= 33) unregisterBack = bindBack();
    }

    @android.annotation.TargetApi(33)
    private Runnable bindBack() {
        android.window.OnBackInvokedDispatcher dispatcher = owner.getOnBackInvokedDispatcher();
        android.window.OnBackInvokedCallback callback = back::run;
        dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY,callback);
        return () -> dispatcher.unregisterOnBackInvokedCallback(callback);
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        return !started || leaving || motion != null || super.onInterceptTouchEvent(event);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed,l,t,r,b);
        if (started || disposed || frame.getWidth() == 0) return;
        started = true;
        locateSource();
        render(0);
        // Give the TextureView its first draw before starting the transition clock.
        postOnAnimation(() -> { if (!leaving && !disposed) animateTo(1); });
    }

    private void locateSource() {
        startScale = 1;
        dx = dy = 0;
        if (source == null || !source.isShown() || source.getWidth() == 0) return;
        int[] from = new int[2], origin = new int[2];
        source.getLocationInWindow(from);
        getLocationInWindow(origin);
        dx = from[0] - origin[0] + source.getWidth()*.5f - frame.getLeft() - frame.getWidth()*.5f;
        dy = from[1] - origin[1] + source.getHeight()*.5f - frame.getTop() - frame.getHeight()*.5f;
        startScale = source.getHeight() / (float)Math.max(1,frame.getHeight());
    }

    private void render(float p) {
        progress = p;
        float rest = 1-p;
        float scale = 1 + (startScale-1)*rest;
        frame.setScaleX(scale);
        frame.setScaleY(scale);
        frame.setTranslationX(dx*rest);
        frame.setTranslationY(dy*rest);
        frame.setAlpha(Math.max(.01f,Math.min(1,p*3)));
        if (source != null) source.setAlpha(Math.max(0,1-p*4));
        shade.setAlpha(Math.round(255*Math.min(1,p*1.35f)));
        float controls = Math.max(0,(p-.32f)/.68f);
        header.setAlpha(controls);
        tools.setAlpha(controls);
        tools.setTranslationY(Glass.dp(owner,14)*(1-controls));
    }

    private void cancelMotion() {
        if (motion == null) return;
        motion.removeAllListeners();
        motion.cancel();
        motion = null;
    }

    private void animateTo(float end) {
        cancelMotion();
        motion = ValueAnimator.ofFloat(progress,end);
        motion.setDuration(end == 1 ? 440 : Math.max(100,Math.round(320*progress)));
        motion.setInterpolator(new PathInterpolator(.32f,0,.2f,1));
        motion.addUpdateListener(a -> render((float)a.getAnimatedValue()));
        motion.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                motion = null;
                if (leaving) remove();
            }
        });
        motion.start();
    }

    void leave(boolean fadeOnly) {
        if (leaving || disposed) return;
        leaving = true;
        if (!started || progress == 0) { remove(); return; }
        if (fadeOnly) {
            cancelMotion();
            if (source != null) source.setAlpha(1);
            animate().alpha(0).setDuration(250).withEndAction(this::remove).start();
            return;
        }
        locateSource();
        frame.setPivotX(frame.getWidth()*.5f);
        frame.setPivotY(frame.getHeight()*.5f);
        animateTo(0);
    }

    void remove() {
        if (disposed) return;
        disposed = true;
        cancelMotion();
        animate().cancel();
        if (unregisterBack != null) unregisterBack.run();
        owner.pages.setImportantForAccessibility(pagesAccess);
        owner.dock.setImportantForAccessibility(dockAccess);
        if (source != null) source.setAlpha(1);
        cleanup.run();
        if (getParent() instanceof FrameLayout parent) parent.removeView(this);
    }
}
