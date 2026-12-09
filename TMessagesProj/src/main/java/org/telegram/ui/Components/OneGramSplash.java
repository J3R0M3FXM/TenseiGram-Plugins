package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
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
    private final Rect iconSource=new Rect(275,545,665,970);
    private final RectF full=new RectF(), icon=new RectF();
    private ValueAnimator spin;
    private float angle;
    private final Runnable dismiss=() -> {
        if (getParent() instanceof ViewGroup) ((ViewGroup)getParent()).removeView(this);
    };
    private OneGramSplash(Activity activity) {
        super(activity);
        bitmap=BitmapFactory.decodeResource(getResources(),R.drawable.onegram_splash);
        ink.setColorFilter(OneGramBrandDrawable.inkFilter());
        background.setColor(TenseiTheme.isDark(activity) ? 0xff111827 : Color.WHITE);
        setBackgroundColor(background.getColor());
        setClickable(true); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setContentDescription("OneGram");
    }
    public static void show(Activity activity, Bundle saved) {
        Intent intent=activity.getIntent();
        // Keep share links, notifications, authentication, rotation and restored screens immediate.
        if (saved != null || intent == null || !Intent.ACTION_MAIN.equals(intent.getAction())
                || !intent.hasCategory(Intent.CATEGORY_LAUNCHER) || activity.isFinishing()) return;
        ViewGroup decor=(ViewGroup)activity.getWindow().getDecorView();
        OneGramSplash view=new OneGramSplash(activity);
        decor.addView(view,new ViewGroup.LayoutParams(-1,-1));
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (ValueAnimator.areAnimatorsEnabled()) {
            spin=ValueAnimator.ofFloat(0,360); spin.setDuration(900);
            spin.setInterpolator(new LinearInterpolator());
            spin.addUpdateListener(value -> { angle=(float)value.getAnimatedValue(); invalidate(); });
            spin.start(); postDelayed(dismiss,950);
        } else post(dismiss);
    }
    @Override protected void onDraw(Canvas canvas) {
        if (bitmap==null) return;
        float scale=Math.min(getWidth()/(float)bitmap.getWidth(),getHeight()/(float)bitmap.getHeight());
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
