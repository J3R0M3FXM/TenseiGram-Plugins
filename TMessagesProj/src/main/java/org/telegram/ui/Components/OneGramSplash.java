package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
import android.os.Build;
import android.view.*;
import android.view.animation.LinearInterpolator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.TenseiTheme;

/** Short launcher-only animation. Never starts a service or delays a scheduled job. */
public final class OneGramSplash extends View {
    private final Bitmap bitmap;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint background=new Paint();
    private final Rect iconSource=new Rect(18,23,302,202);
    private final Rect wordSource=new Rect(18,220,302,296);
    private final RectF icon=new RectF(), word=new RectF();
    private static boolean shown;
    private ValueAnimator spin;
    private float angle;
    private final Runnable dismiss=() -> {
        if (getParent() instanceof ViewGroup) ((ViewGroup)getParent()).removeView(this);
    };
    private OneGramSplash(Activity activity) {
        super(activity);
        bitmap=BitmapFactory.decodeResource(getResources(),R.drawable.onegram_splash_lockup);
        background.setColor(TenseiTheme.isDark(activity) ? 0xff111827 : Color.WHITE);
        setBackgroundColor(background.getColor());
        setClickable(true); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setContentDescription("OneGram");
    }
    public static void install(Activity activity, Bundle saved) {
        // Capture this now: LaunchActivity clears the consumed intent before the OS exit callback.
        Intent initial=activity.getIntent();
        if (initial==null || !Intent.ACTION_MAIN.equals(initial.getAction())) return;
        if (Build.VERSION.SDK_INT >= 31) {
            activity.getSplashScreen().setOnExitAnimationListener(system -> {
                show(activity);
                system.remove();
            });
        } else activity.getWindow().getDecorView().post(() -> show(activity));
    }
    private static void show(Activity activity) {
        if (shown || activity.isFinishing()) return;
        shown=true;
        ViewGroup decor=(ViewGroup)activity.getWindow().getDecorView();
        OneGramSplash view=new OneGramSplash(activity);
        decor.addView(view,new ViewGroup.LayoutParams(-1,-1));
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (ValueAnimator.areAnimatorsEnabled()) {
            spin=ValueAnimator.ofFloat(0,360); spin.setDuration(800); spin.setRepeatCount(ValueAnimator.INFINITE);
            spin.setInterpolator(new LinearInterpolator());
            spin.addUpdateListener(value -> { angle=(float)value.getAnimatedValue(); invalidate(); });
            spin.start(); postDelayed(dismiss,2400);
        } else post(dismiss);
    }
    @Override protected void onDraw(Canvas canvas) {
        if (bitmap==null) return;
        // Draw the two source regions independently. The old full-square draw could
        // place the wordmark below the decor view's measured bottom and clip it.
        final float gap=AndroidUtilities.dp(12);
        final float groupWidth=Math.min(getWidth()*0.72f, AndroidUtilities.dp(280));
        final float scale=groupWidth/(float) iconSource.width();
        final float iconHeight=iconSource.height()*scale;
        final float wordHeight=wordSource.height()*scale;
        final float groupHeight=iconHeight+gap+wordHeight;
        final float left=(getWidth()-groupWidth)/2f;
        final float top=Math.max(AndroidUtilities.dp(24), (getHeight()-groupHeight)/2f);
        icon.set(left, top, left+groupWidth, top+iconHeight);
        word.set(left, top+iconHeight+gap, left+groupWidth, top+iconHeight+gap+wordHeight);
        canvas.drawBitmap(bitmap, wordSource, word, ink);
        int save=canvas.save();
        canvas.clipRect(icon);
        canvas.drawRect(icon,background);
        canvas.rotate(angle,icon.centerX(),icon.centerY());
        canvas.drawBitmap(bitmap,iconSource,icon,ink);
        canvas.restoreToCount(save);
    }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(dismiss);
        if (spin != null) { spin.cancel(); spin.removeAllUpdateListeners(); spin=null; }
        super.onDetachedFromWindow();
    }
}
