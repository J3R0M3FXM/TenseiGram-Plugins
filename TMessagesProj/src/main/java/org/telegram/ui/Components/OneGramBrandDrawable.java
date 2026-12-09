package org.telegram.ui.Components;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import org.telegram.messenger.R;

/** Renders the supplied artwork without its white canvas, on either app theme. */
public final class OneGramBrandDrawable extends Drawable {
    private final Bitmap bitmap;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    public static ColorMatrixColorFilter inkFilter() {
        // White becomes transparent. The exact supplied mark and lettering stay blue.
        return new ColorMatrixColorFilter(new ColorMatrix(new float[]{
            0,0,0,0,33, 0,0,0,0,166, 0,0,0,0,232, -1.15f,0,0,0,293.25f
        }));
    }
    public OneGramBrandDrawable(Context context) {
        BitmapFactory.Options options = new BitmapFactory.Options(); options.inSampleSize=2;
        bitmap=BitmapFactory.decodeResource(context.getResources(), R.drawable.onegram_systemwide, options);
        paint.setColorFilter(inkFilter());
    }
    @Override public void draw(Canvas canvas) { if (bitmap != null) canvas.drawBitmap(bitmap,null,getBounds(),paint); }
    @Override public int getIntrinsicWidth() { return 600; }
    @Override public int getIntrinsicHeight() { return 200; }
    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
