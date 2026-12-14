package org.telegram.ui.Components.composer;

import static org.telegram.ui.Components.composer.MessagingUi.*;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;

/** Search and recycled avatar rows used by real account-backed contacts and destination pickers. */
public final class ContactListSurface extends LinearLayout {
  public final EditText search;
  public final ListView list;
  public final TextView heading, count, done;
  public final ImageView searchAction;
  private final FrameLayout searchBox;
  private final ImageView searchIcon;
  private Colors colors;

  public ContactListSurface(
      Context c, boolean newChat, String title, Colors p, Runnable resolve, Runnable apply) {
    super(c);
    colors = p;
    setOrientation(1);
    searchBox = new FrameLayout(c);
    LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, dp(c, 48));
    searchParams.setMargins(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
    addView(searchBox, searchParams);
    searchIcon = icon(c, "search", p.muted, 21);
    FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(dp(c, 44), -1, Gravity.START);
    searchBox.addView(searchIcon, ip);
    search = new EditText(c);
    search.setSingleLine();
    search.setTextSize(16);
    search.setBackground(null);
    search.setPadding(dp(c, 44), 0, dp(c, newChat ? 48 : 12), 0);
    search.setHint("Name, @username or ID");
    search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
    search.setInputType(
        android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    searchBox.addView(search, new FrameLayout.LayoutParams(-1, -1));
    search.setOnEditorActionListener(
        (v, action, event) -> {
          if (action == EditorInfo.IME_ACTION_SEARCH && newChat) {
            resolve.run();
            return true;
          }
          return false;
        });
    searchAction = icon(c, "arrow", p.blue, 22);
    searchAction.setContentDescription("Open matching username or user ID");
    searchAction.setFocusable(true);
    searchAction.setOnClickListener(v -> resolve.run());
    if (newChat)
      searchBox.addView(searchAction, new FrameLayout.LayoutParams(dp(c, 48), -1, Gravity.END));
    LinearLayout section = new LinearLayout(c);
    section.setGravity(Gravity.CENTER_VERTICAL);
    section.setPadding(dp(c, 16), 0, dp(c, 20), 0);
    addView(section, new LinearLayout.LayoutParams(-1, dp(c, 40)));
    heading = text(c, title, 15, true);
    section.addView(heading, new LinearLayout.LayoutParams(0, -1, 1));
    count = text(c, "", 13, false);
    section.addView(count);
    list = new ListView(c);
    list.setDivider(null);
    list.setVerticalScrollBarEnabled(false);
    list.setClipToPadding(false);
    list.setPadding(0, 0, 0, dp(c, 8));
    addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
    done = action(c, "Use Selected Destinations", null, p, true);
    if (!newChat) {
      LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(-1, -2);
      doneParams.setMargins(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 12));
      addView(done, doneParams);
      done.setOnClickListener(v -> apply.run());
    }
    setColors(p);
  }

  public void setColors(Colors p) {
    colors = p;
    setBackgroundColor(p.surface);
    searchBox.setBackground(shape(getContext(), p.field, 0, 24));
    search.setTextColor(p.text);
    search.setHintTextColor(p.muted);
    searchIcon.setImageDrawable(new Glyph(getContext(), "search", p.muted, 21));
    searchAction.setImageDrawable(new Glyph(getContext(), "arrow", p.blue, 22));
    searchAction.setBackground(ripple(getContext(), Color.TRANSPARENT, 0, 24, p.blue));
    heading.setTextColor(p.text);
    count.setTextColor(p.muted);
    list.setSelector(ripple(getContext(), Color.TRANSPARENT, 0, 0, p.blue));
    done.setBackground(ripple(getContext(), p.blue, 0, 14, p.blue));
  }

  public void setCount(int count, int selected) {
    this.count.setText("" + count);
    done.setText(selected == 0 ? "Use Selected Destinations" : "Use " + selected + " Selected");
  }

  public static final class ContactRow extends LinearLayout {
    public final FrameLayout avatar;
    public final TextView name, subtitle;
    private final ImageView check;
    private Colors colors;
    private boolean divider = true;

    public ContactRow(Context c) {
      super(c);
      setOrientation(0);
      setGravity(Gravity.CENTER_VERTICAL);
      setPadding(dp(c, 16), dp(c, 10), dp(c, 16), dp(c, 10));
      setMinimumHeight(dp(c, 64));
      setWillNotDraw(false);
      avatar = new FrameLayout(c);
      addView(avatar, new LinearLayout.LayoutParams(dp(c, 44), dp(c, 44)));
      LinearLayout copy = new LinearLayout(c);
      copy.setOrientation(1);
      LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1);
      cp.leftMargin = dp(c, 14);
      addView(copy, cp);
      name = text(c, "", 16, true);
      name.setSingleLine();
      name.setEllipsize(TextUtils.TruncateAt.END);
      subtitle = text(c, "", 13, false);
      subtitle.setSingleLine();
      subtitle.setEllipsize(TextUtils.TruncateAt.END);
      copy.addView(name);
      LinearLayout.LayoutParams sub = new LinearLayout.LayoutParams(-1, -2);
      sub.topMargin = dp(c, 2);
      copy.addView(subtitle, sub);
      check = new ImageView(c);
      check.setScaleType(ImageView.ScaleType.CENTER);
      LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(dp(c, 28), dp(c, 28));
      checkParams.leftMargin = dp(c, 8);
      addView(check, checkParams);
    }

    public void bind(
        String title,
        String detail,
        boolean selectable,
        boolean selected,
        boolean divider,
        Colors p) {
      this.colors = p;
      this.divider = divider;
      name.setText(title);
      subtitle.setText(detail);
      name.setTextColor(p.text);
      subtitle.setTextColor(p.muted);
      check.setVisibility(selectable ? VISIBLE : GONE);
      check.setBackground(
          shape(getContext(), selected ? p.blue : Color.TRANSPARENT, selected ? 0 : p.line, 20));
      check.setImageDrawable(selected ? new Glyph(getContext(), "check", Color.WHITE, 19) : null);
      setBackgroundColor(p.surface);
      setContentDescription(
          title + ", " + detail + (selectable ? (selected ? ", selected" : ", not selected") : ""));
      invalidate();
    }

    public void placeholder(String name, int tint) {
      ImageView image = new ImageView(getContext());
      image.setImageDrawable(new Initials(name, tint));
      avatar.removeAllViews();
      avatar.addView(image, new FrameLayout.LayoutParams(-1, -1));
    }

    @Override
    protected void onDraw(Canvas c) {
      super.onDraw(c);
      if (divider && colors != null) {
        Paint paint = new Paint();
        paint.setColor(colors.line);
        c.drawRect(dp(getContext(), 74), getHeight() - 1, getWidth(), getHeight(), paint);
      }
    }
  }

  public static final class Initials extends Drawable {
    private final String letters;
    private final int tint;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    public Initials(String name, int tint) {
      this.tint = tint;
      String[] words = name.trim().split("\\s+");
      letters =
          (words.length == 0 || words[0].isEmpty() ? "?" : words[0].substring(0, 1))
              + (words.length > 1 ? words[words.length - 1].substring(0, 1) : "");
    }

    @Override
    public void draw(Canvas c) {
      Rect r = getBounds();
      p.setColor(tint);
      c.drawCircle(r.exactCenterX(), r.exactCenterY(), Math.min(r.width(), r.height()) / 2f, p);
      p.setColor(Color.WHITE);
      p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
      p.setTextSize(r.width() * .36f);
      p.setTextAlign(Paint.Align.CENTER);
      Paint.FontMetrics f = p.getFontMetrics();
      c.drawText(
          letters.toUpperCase(java.util.Locale.ROOT),
          r.exactCenterX(),
          r.exactCenterY() - (f.ascent + f.descent) / 2,
          p);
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
