package org.telegram.ui.Components.composer;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Shared native presentation primitives. No account, networking, or posting logic. */
public final class MessagingUi {
  private MessagingUi() {}

  public static final class Colors {
    public final int background, surface, text, muted, line, field, blue;

    public Colors(int background, int surface, int text, int muted, int line, int field, int blue) {
      this.background = background;
      this.surface = surface;
      this.text = text;
      this.muted = muted;
      this.line = line;
      this.field = field;
      this.blue = blue;
    }
  }

  public static int dp(Context c, float n) {
    return Math.round(n * c.getResources().getDisplayMetrics().density);
  }

  public static int wash(int color, int alpha) {
    return (color & 0xffffff) | (alpha << 24);
  }

  public static GradientDrawable shape(Context c, int fill, int stroke, float radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(fill);
    d.setCornerRadius(dp(c, radius));
    if (stroke != 0) d.setStroke(dp(c, 1), stroke);
    return d;
  }

  public static Drawable ripple(Context c, int fill, int stroke, float radius, int blue) {
    return new RippleDrawable(
        ColorStateList.valueOf(wash(blue, 35)),
        shape(c, fill, stroke, radius),
        shape(c, Color.WHITE, 0, radius));
  }

  private static Typeface regular, bold, heading;

  public static Typeface reportFont(Context c, boolean heavy, boolean title) {
    try {
      if (title) {
        if (heading == null) heading = Typeface.createFromAsset(c.getAssets(), "fonts/RobotoCondensed-Variable.ttf");
        return heading;
      }
      if (heavy) {
        if (bold == null) bold = Typeface.createFromAsset(c.getAssets(), "fonts/Lato-Bold.ttf");
        return bold;
      }
      if (regular == null) regular = Typeface.createFromAsset(c.getAssets(), "fonts/Lato-Regular.ttf");
      return regular;
    } catch (RuntimeException missingAsset) {
      return heavy ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
    }
  }

  public static TextView reportText(Context c, String label, int size, int color, boolean heavy) {
    TextView view = text(c, label, size, heavy);
    view.setTypeface(reportFont(c, heavy, false));
    view.setTextColor(color);
    return view;
  }

  public static TextView text(Context c, String value, float size, boolean medium) {
    TextView v = new TextView(c);
    v.setText(value);
    v.setTextSize(size);
    v.setFontFeatureSettings("kern");
    if (medium) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    v.setGravity(Gravity.CENTER_VERTICAL);
    return v;
  }

  public static TextView action(
      Context c, String label, String glyph, Colors colors, boolean primary) {
    TextView b = text(c, label, 16, true);
    b.setGravity(Gravity.CENTER);
    b.setMinHeight(dp(c, 48));
    b.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 8));
    b.setTextColor(primary ? Color.WHITE : colors.blue);
    b.setBackground(
        ripple(
            c, primary ? colors.blue : colors.surface, primary ? 0 : colors.line, 14, colors.blue));
    if (glyph != null) setActionText(b, label, glyph, primary ? Color.WHITE : colors.blue);
    b.setClickable(true);
    b.setFocusable(true);
    return b;
  }

  public static void setActionText(TextView view, String label, String glyph, int color) {
    Glyph icon = new Glyph(view.getContext(), glyph, color, 20);
    icon.setBounds(0, 0, icon.getIntrinsicWidth(), icon.getIntrinsicHeight());
    android.text.SpannableString text = new android.text.SpannableString("  " + label);
    text.setSpan(
        new android.text.style.ImageSpan(icon, android.text.style.ImageSpan.ALIGN_BASELINE),
        0,
        1,
        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    view.setText(text);
    view.setContentDescription(label);
  }

  public static ImageView icon(Context c, String glyph, int color, int size) {
    ImageView v = new ImageView(c);
    v.setImageDrawable(new Glyph(c, glyph, color, size));
    v.setScaleType(ImageView.ScaleType.CENTER);
    return v;
  }

  public static final class Glyph extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String glyph;
    private final int size;

    public Glyph(Context c, String glyph, int color, int size) {
      this.glyph = glyph;
      this.size = dp(c, size);
      p.setColor(color);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(1.65f);
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setStrokeJoin(Paint.Join.ROUND);
    }

    private void path(Canvas c, float... a) {
      Path v = new Path();
      v.moveTo(a[0], a[1]);
      for (int i = 2; i < a.length; i += 2) v.lineTo(a[i], a[i + 1]);
      c.drawPath(v, p);
    }

    @Override
    public void draw(Canvas canvas) {
      int save = canvas.save();
      Rect b = getBounds();
      canvas.translate(b.left, b.top);
      canvas.scale(b.width() / 24f, b.height() / 24f);
      switch (glyph) {
        case "search":
          canvas.drawCircle(10, 10, 6, p);
          path(canvas, 14.5f, 14.5f, 20, 20);
          break;
        case "arrow":
          path(canvas, 4, 12, 20, 12);
          path(canvas, 14, 6, 20, 12, 14, 18);
          break;
        case "media":
          canvas.drawRoundRect(3, 4, 21, 20, 3, 3, p);
          canvas.drawCircle(16, 9, 2, p);
          path(canvas, 4, 17, 9, 12, 16, 19);
          break;
        case "chat":
          canvas.drawRoundRect(3, 3, 21, 18, 7, 7, p);
          path(canvas, 7, 18, 4, 22, 12, 18);
          break;
        case "groups":
          canvas.drawCircle(9, 7, 3, p);
          canvas.drawCircle(18, 8, 2.5f, p);
          canvas.drawArc(3, 12, 15, 24, 180, 180, false, p);
          path(canvas, 3, 18, 3, 20, 15, 20, 15, 18);
          canvas.drawArc(15, 13, 23, 22, 190, 150, false, p);
          break;
        case "channel":
          path(canvas, 3, 10, 8, 10, 19, 4, 19, 20, 8, 14, 3, 14, 3, 10);
          path(canvas, 8, 14, 10, 21, 6, 21, 5, 14);
          break;
        case "clock":
          canvas.drawCircle(12, 12, 9, p);
          path(canvas, 12, 6, 12, 12, 16, 14);
          break;
        case "send":
          path(canvas, 3, 10, 21, 3, 15, 21, 11, 13, 3, 10);
          path(canvas, 11, 13, 21, 3);
          break;
        case "folder":
          path(canvas, 3, 7, 3, 5, 9, 5, 12, 8, 21, 8, 21, 20, 3, 20, 3, 7);
          break;
        case "story":
          p.setPathEffect(new DashPathEffect(new float[] {3, 3}, 0));
          canvas.drawCircle(12, 12, 9, p);
          p.setPathEffect(null);
          path(canvas, 8, 12, 16, 12);
          path(canvas, 12, 8, 12, 16);
          break;
        case "x":
          path(canvas, 3, 3, 7, 3, 21, 21, 17, 21, 3, 3);
          path(canvas, 21, 3, 3, 21);
          break;
        case "link":
          canvas.rotate(-38, 12, 12);
          canvas.drawRoundRect(2, 8, 13, 16, 4, 4, p);
          canvas.drawRoundRect(11, 8, 22, 16, 4, 4, p);
          path(canvas, 8, 12, 16, 12);
          break;
        case "bullets":
          for (int i = 0; i < 3; i++) {
            float y = 6 + i * 6;
            canvas.drawCircle(4, y, .8f, p);
            path(canvas, 9, y, 21, y);
          }
          break;
        case "numbers":
          p.setStyle(Paint.Style.FILL);
          p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
          p.setTextSize(7);
          for (int i = 0; i < 3; i++) {
            float y = 6 + i * 6;
            canvas.drawText("" + (i + 1), 1, y + 2, p);
            canvas.drawLine(9, y, 21, y, p);
          }
          p.setStyle(Paint.Style.STROKE);
          break;
        case "mono":
          path(canvas, 8, 6, 2, 12, 8, 18);
          path(canvas, 16, 6, 22, 12, 16, 18);
          break;
        case "chevron":
          path(canvas, 9, 6, 15, 12, 9, 18);
          break;
        case "more":
          p.setStyle(Paint.Style.FILL);
          for (int i = 0; i < 3; i++) canvas.drawCircle(5 + i * 7, 12, 1.6f, p);
          p.setStyle(Paint.Style.STROKE);
          break;
        case "check":
          path(canvas, 5, 12, 10, 17, 19, 7);
          break;
      }
      canvas.restoreToCount(save);
    }

    @Override
    public int getIntrinsicWidth() {
      return size;
    }

    @Override
    public int getIntrinsicHeight() {
      return size;
    }

    @Override
    public void setAlpha(int a) {
      p.setAlpha(a);
    }

    @Override
    public void setColorFilter(ColorFilter f) {
      p.setColorFilter(f);
    }

    @Override
    public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }
  }
}
