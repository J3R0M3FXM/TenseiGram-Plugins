package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.AssetManager;
import android.content.Intent;
import android.graphics.*;
import android.os.Bundle;
import android.os.Build;
import android.view.*;
import android.view.animation.LinearInterpolator;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import java.io.InputStream;

/** Short launcher-only animation. Never starts a service or delays a scheduled job. */
public final class OneGramSplash extends View {
    private final Bitmap artwork;
    private final Bitmap brand;
    private final Bitmap fallback;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint textPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint progressPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect source=new Rect();
    private final RectF artRect=new RectF(), brandRect=new RectF(), progressRect=new RectF();
    private float progress;
    private static boolean shown;
    private ValueAnimator animation;
    private final Runnable dismiss=() -> {
        if (getParent() instanceof ViewGroup) ((ViewGroup)getParent()).removeView(this);
    };
    private OneGramSplash(Activity activity) {
        super(activity);
        setBackgroundColor(Color.WHITE);
        artwork=readAsset(activity.getAssets(), "prime-ui/prime-splash-secure-connection.png");
        brand=readAsset(activity.getAssets(), "prime-ui/prime-header-brand-refined.png");
        fallback=BitmapFactory.decodeResource(getResources(),R.drawable.onegram_splash_lockup);
        textPaint.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL));
        progressPaint.setStyle(Paint.Style.FILL);
        setClickable(true); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        setContentDescription("OneGram");
    }
    private static Bitmap readAsset(AssetManager assets, String name) {
        try (InputStream stream=assets.open(name)) {
            return BitmapFactory.decodeStream(stream);
        } catch (Exception ignored) { return null; }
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
            animation=ValueAnimator.ofFloat(0,100); animation.setDuration(2200);
            animation.setInterpolator(new LinearInterpolator());
            animation.addUpdateListener(value -> { progress=(float)value.getAnimatedValue(); invalidate(); });
            animation.start(); postDelayed(dismiss,2400);
        } else post(dismiss);
    }
    @Override protected void onDraw(Canvas canvas) {
        final float density=getResources().getDisplayMetrics().density;
        final float gap=AndroidUtilities.dp(10), textGap=AndroidUtilities.dp(8);
        final float artWidth=getWidth();
        final Bitmap art=artwork;
        final float artHeight=art != null ? artWidth * art.getHeight() / (float) Math.max(1, art.getWidth()) : AndroidUtilities.dp(150);
        final float brandWidth=Math.min(artWidth*0.29f, AndroidUtilities.dp(110));
        final float brandHeight=brand != null ? brandWidth * brand.getHeight() / (float) Math.max(1, brand.getWidth()) : AndroidUtilities.dp(28);
        final float progressWidth=Math.min(artWidth*0.70f, AndroidUtilities.dp(220));
        final float textHeight=AndroidUtilities.dp(35);
        final float groupHeight=artHeight+gap+AndroidUtilities.dp(14)+textGap+textHeight+gap+brandHeight;
        final float top=Math.max(AndroidUtilities.dp(18), (getHeight()-groupHeight)/2f);
        float artOffset=(float) Math.sin(progress * Math.PI / 50.0) * AndroidUtilities.dp(2);
        artRect.set(0, top+artOffset, artWidth, top+artHeight+artOffset);
        if (art != null) {
            source.set(0,0,art.getWidth(),art.getHeight());
            canvas.drawBitmap(art, source, artRect, ink);
        } else if (fallback != null) {
            source.set(0,0,fallback.getWidth(),fallback.getHeight());
            canvas.drawBitmap(fallback, source, artRect, ink);
        }
        float progressTop=artRect.bottom+gap;
        progressRect.set((getWidth()-progressWidth)/2f, progressTop,
                (getWidth()+progressWidth)/2f, progressTop+AndroidUtilities.dp(14));
        progressPaint.setColor(0xffe8f4ec); canvas.drawRoundRect(progressRect, progressRect.height()/2f, progressRect.height()/2f, progressPaint);
        progressPaint.setColor(0xff17bd63);
        RectF fill=new RectF(progressRect.left,progressRect.top,progressRect.left+progressRect.width()*Math.max(.15f,progress/100f),progressRect.bottom);
        canvas.drawRoundRect(fill, fill.height()/2f, fill.height()/2f, progressPaint);
        float textBase=progressRect.bottom+textGap+AndroidUtilities.dp(12);
        textPaint.setTextAlign(Paint.Align.CENTER); textPaint.setColor(0xff17212b); textPaint.setTextSize(AndroidUtilities.dp(14));
        canvas.drawText("INITIALIZING SECURE SESSION",getWidth()/2f,textBase,textPaint);
        textPaint.setColor(0xff64748b); textPaint.setTextSize(AndroidUtilities.dp(10));
        canvas.drawText("ESTABLISHING ENCRYPTED TELEGRAM LINK...",getWidth()/2f,textBase+AndroidUtilities.dp(17),textPaint);
        if (brand != null) {
            brandRect.set((getWidth()-brandWidth)/2f, textBase+textHeight+gap, (getWidth()+brandWidth)/2f, textBase+textHeight+gap+brandHeight);
            source.set(0,0,brand.getWidth(),brand.getHeight()); canvas.drawBitmap(brand,source,brandRect,ink);
        }
    }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(dismiss);
        if (animation != null) { animation.cancel(); animation.removeAllUpdateListeners(); animation=null; }
        super.onDetachedFromWindow();
    }
}
