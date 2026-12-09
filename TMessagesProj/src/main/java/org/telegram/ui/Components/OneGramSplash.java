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
    private final Rect iconSource=new Rect(68,14,252,207);
    private final RectF full=new RectF(), icon=new RectF();
    private static boolean shown;
    private ValueAnimator spin;
    private float angle;
    private final Runnable dismiss=() -> {
        if (getParent() instanceof ViewGroup) ((ViewGroup)getParent()).removeView(this);
    };
    private OneGramSplash(Activity activity) {
        super(activity);
        bitmap=BitmapFactory.decodeResource(getResources(),R.drawable.onegram_splash_lockup);
        ink.setColorFilter(OneGramBrandDrawable.inkFilter());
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
        // Keep the lockup compact and animate only the icon, leaving the wordmark steady.
        float scale=Math.min(AndroidUtilities.dp(232)/(float)bitmap.getWidth(),
                Math.min(getWidth()*0.8f/bitmap.getWidth(),getHeight()*0.8f/bitmap.getHeight()));
        float left=(getWidth()-bitmap.getWidth()*scale)/2, top=(getHeight()-bitmap.getHeight()*scale)/2;
        full.set(left,top,left+bitmap.getWidth()*scale,top+bitmap.getHeight()*scale);
        canvas.drawBitmap(bitmap,null,full,ink);
        icon.set(left+iconSource.left*scale,top+iconSource.top*scale,left+iconSource.right*scale,top+iconSource.bottom*scale);
        canvas.drawRect(icon,background);
        int save=canvas.save(); canvas.rotate(angle,icon.centerX(),icon.centerY());
        canvas.drawBitmap(bitmap,iconSource,icon,ink); canvas.restoreToCount(save);
    }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(dismiss);
        if (spin != null) { spin.cancel(); spin.removeAllUpdateListeners(); spin=null; }
        super.onDetachedFromWindow();
    }
}
