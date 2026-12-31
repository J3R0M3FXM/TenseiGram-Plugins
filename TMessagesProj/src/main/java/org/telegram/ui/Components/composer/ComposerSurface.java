package org.telegram.ui.Components.composer;

import static org.telegram.ui.Components.composer.MessagingUi.*;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;

/** Actual production composer layout, also exercised in the offline Android UI harness. */
public final class ComposerSurface extends FrameLayout {
  public interface Actions {
    void media();

    void format(int action);

    void destination(int kind);

    void post();

    void schedule();

    void save();

    void audience();
  }

  public final android.widget.Switch myStory, xPost;
  public final AudienceChoice audience;
  public final ComposerLinks links;
  public final TextView mediaTitle, mediaSubtitle, status, schedule, save, post;
  public final ImageView mediaPreview;
  public final ArrayList<Destination> destinations = new ArrayList<>();
  private final LinearLayout content, dock, editor, settings, toolbar, mediaCopy;
  private final FrameLayout mediaFrame;
  private final TextView crossLabel;
  public final TextView recipientGroups;
  private final ImageView mediaIcon, storyIcon, xIcon;
  private Colors colors;
  private final View caption;

  public ComposerSurface(Context c, View caption, Colors palette, Actions actions) {
    super(c);
    this.caption = caption;
    colors = palette;
    ScrollView scroll = new ScrollView(c);
    scroll.setFillViewport(true);
    scroll.setClipToPadding(true);
    scroll.setVerticalScrollBarEnabled(true);
    scroll.setVerticalFadingEdgeEnabled(true);
    scroll.setFadingEdgeLength(dp(c, 12));
    addView(scroll, new FrameLayout.LayoutParams(-1, -1));
    content = new LinearLayout(c);
    content.setOrientation(1);
    content.setGravity(Gravity.TOP);
    content.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
    scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
    editor = new LinearLayout(c);
    editor.setOrientation(1);
    editor.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), 0);
    content.addView(editor, new LinearLayout.LayoutParams(-1, -2));
    mediaFrame = new FrameLayout(c);
    editor.addView(mediaFrame, new LinearLayout.LayoutParams(-1, dp(c, 104)));
    mediaFrame.setClipToOutline(true);
    mediaFrame.setContentDescription("Add or change photo or video");
    mediaFrame.setClickable(true);
    mediaFrame.setFocusable(true);
    mediaFrame.setOnClickListener(v -> actions.media());
    mediaPreview = new ImageView(c);
    mediaPreview.setScaleType(ImageView.ScaleType.FIT_CENTER);
    mediaPreview.setVisibility(GONE);
    mediaFrame.addView(mediaPreview, new FrameLayout.LayoutParams(-1, -1));
    mediaCopy = new LinearLayout(c);
    mediaCopy.setOrientation(1);
    mediaCopy.setGravity(Gravity.CENTER);
    mediaFrame.addView(mediaCopy, new FrameLayout.LayoutParams(-1, -1));
    mediaIcon = icon(c, "media", palette.blue, 28);
    mediaCopy.addView(mediaIcon, new LinearLayout.LayoutParams(dp(c, 32), dp(c, 32)));
    mediaTitle = text(c, "Add Photo or Video", 15, true);
    mediaTitle.setGravity(Gravity.CENTER);
    mediaCopy.addView(mediaTitle);
    mediaSubtitle = text(c, "One attachment", 12, false);
    mediaSubtitle.setGravity(Gravity.CENTER);
    mediaCopy.addView(mediaSubtitle);
    caption.setPadding(dp(c, 4), dp(c, 12), dp(c, 4), dp(c, 8));
    caption.setBackground(null);
    editor.addView(caption, new LinearLayout.LayoutParams(-1, -2));
    toolbar = new LinearLayout(c);
    toolbar.setGravity(Gravity.CENTER_VERTICAL);
    editor.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(c, 44)));
    String[] tools = {"B", "I", "mono", "bullets", "numbers", "link", "more"};
    String[] descriptions = {
      "Bold selected text",
      "Italic selected text",
      "Monospace selected text",
      "Bullet list",
      "Numbered list",
      "Add hyperlink",
      "More text formatting"
    };
    for (int i = 0; i < tools.length; i++) {
      final int index = i;
      View tool;
      if (i < 2) {
        TextView t = text(c, tools[i], 21, true);
        t.setGravity(Gravity.CENTER);
        if (i == 1) t.setTypeface(Typeface.create("serif", Typeface.ITALIC));
        tool = t;
      } else tool = icon(c, tools[i], palette.text, 22);
      tool.setContentDescription(descriptions[i]);
      tool.setFocusable(true);
      tool.setOnClickListener(v -> actions.format(index));
      toolbar.addView(tool, new LinearLayout.LayoutParams(0, -1, 1));
    }
    links = new ComposerLinks(c, palette);
    LinearLayout.LayoutParams linkParams = new LinearLayout.LayoutParams(-1, -2);
    linkParams.topMargin = dp(c, 8);
    content.addView(links, linkParams);
    crossLabel = text(c, "Cross-Post To", 13, true);
    LinearLayout header = new LinearLayout(c);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.addView(crossLabel, new LinearLayout.LayoutParams(0, -2, 1));
    recipientGroups = text(c, "Recipient Groups", 14, true);
    recipientGroups.setGravity(Gravity.CENTER);
    recipientGroups.setMinHeight(dp(c, 48));
    recipientGroups.setPadding(dp(c, 8), 0, dp(c, 8), 0);
    header.addView(recipientGroups);
    content.addView(header, new LinearLayout.LayoutParams(-1, -2));
    LinearLayout targetRow = new LinearLayout(c);
    targetRow.setBaselineAligned(false);
    content.addView(targetRow, new LinearLayout.LayoutParams(-1, -2));
    String[] names = {"Chats", "Groups", "Channels"}, glyphs = {"chat", "groups", "channel"};
    for (int i = 0; i < 3; i++) {
      final int kind = i;
      Destination d = new Destination(c, names[i], glyphs[i]);
      d.setMinimumHeight(dp(c, 76));
      d.setPadding(0, dp(c, 5), 0, dp(c, 5));
      destinations.add(d);
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
      if (i > 0) p.leftMargin = dp(c, 8);
      targetRow.addView(d, p);
      d.setOnClickListener(v -> actions.destination(kind));
    }
    settings = new LinearLayout(c);
    settings.setOrientation(1);
    LinearLayout.LayoutParams settingParams = new LinearLayout.LayoutParams(-1, -2);
    settingParams.topMargin = dp(c, 12);
    content.addView(settings, settingParams);
    myStory = new android.widget.Switch(c);
    xPost = new android.widget.Switch(c);
    audience = new AudienceChoice(c);
    audience.setOnClickListener(v -> actions.audience());
    storyIcon = icon(c, "story", palette.text, 24);
    xIcon = icon(c, "x", palette.text, 24);
    LinearLayout storyCopy = new LinearLayout(c);
    storyCopy.setOrientation(1);
    TextView storyTitle = text(c, "My Story", 15, true);
    storyCopy.addView(storyTitle);
    storyCopy.addView(audience);
    addSetting(c, storyIcon, storyCopy, myStory, "My Story");
    LinearLayout xCopy = new LinearLayout(c);
    xCopy.setOrientation(1);
    xCopy.addView(text(c, "X", 15, true));
    xCopy.addView(text(c, "Review before posting", 12, false));
    addSetting(c, xIcon, xCopy, xPost, "Prepare an X review draft");
    status = new StatusView(c);
    status.setTextSize(12);
    status.setPadding(dp(c, 4), dp(c, 6), dp(c, 4), 0);
    content.addView(status, new LinearLayout.LayoutParams(-1, -2));
    status.setVisibility(GONE);
    dock = new LinearLayout(c);
    dock.setOrientation(1);
    dock.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 12));
    addView(dock, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
    post = action(c, "Post Now", null, palette, true);
    schedule = action(c, "Schedule", null, palette, false);
    save = action(c, "Save Draft", null, palette, false);
    // Keep one row when the labels fit. At large font scales give the primary
    // action its own row and let the secondary labels use the remaining width.
    TextView[] buttons = {post, schedule, save};
    int widest = 0;
    for (TextView button : buttons) {
      button.setTextSize(14);
      button.setPadding(dp(c, 5), dp(c, 8), dp(c, 5), dp(c, 8));
      widest = Math.max(widest, (int) Math.ceil(button.getPaint().measureText(button.getText().toString()))
          + button.getPaddingLeft() + button.getPaddingRight());
    }
    boolean stacked = 3 * widest + dp(c, 40) > dp(c, c.getResources().getConfiguration().screenWidthDp);
    if (stacked) {
      LinearLayout.LayoutParams primary = new LinearLayout.LayoutParams(-1, -2);
      primary.bottomMargin = dp(c, 8);
      dock.addView(post, primary);
    }
    LinearLayout actionsRow = new LinearLayout(c);
    actionsRow.setBaselineAligned(false);
    dock.addView(actionsRow, new LinearLayout.LayoutParams(-1, -2));
    for (int i = stacked ? 1 : 0; i < buttons.length; i++) {
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
      if (actionsRow.getChildCount() > 0) p.leftMargin = dp(c, 8);
      actionsRow.addView(buttons[i], p);
    }
    post.setOnClickListener(v -> actions.post());
    schedule.setOnClickListener(v -> actions.schedule());
    save.setOnClickListener(v -> actions.save());
    dock.addOnLayoutChangeListener(
        (v, l, t, r, b, ol, ot, or, ob) -> {
          int height = b - t;
          FrameLayout.LayoutParams viewport = (FrameLayout.LayoutParams) scroll.getLayoutParams();
          if (viewport.bottomMargin != height) {
            viewport.bottomMargin = height;
            scroll.setLayoutParams(viewport);
          }
        });
    setColors(palette);
  }

  private void addSetting(
      Context c,
      ImageView icon,
      LinearLayout copy,
      android.widget.Switch toggle,
      String description) {
    LinearLayout row = new LinearLayout(c);
    row.setGravity(Gravity.CENTER_VERTICAL);
    row.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
    settings.addView(row, new LinearLayout.LayoutParams(-1, -2));
    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(c, 24), dp(c, 32));
    ip.rightMargin = dp(c, 12);
    row.addView(icon, ip);
    row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
    toggle.setText("");
    toggle.setContentDescription(description);
    row.addView(toggle, new LinearLayout.LayoutParams(dp(c, 48), dp(c, 40)));
    row.setMinimumHeight(dp(c, 62));
    row.setOnClickListener(
        v -> {
          if (toggle.isEnabled()) toggle.setChecked(!toggle.isChecked());
        });
  }

  public void setColors(Colors p) {
    colors = p;
    Context c = getContext();
    setBackgroundColor(p.background);
    editor.setBackground(shape(c, p.surface, p.line, 16));
    settings.setBackground(shape(c, p.surface, p.line, 16));
    mediaFrame.setBackground(ripple(c, wash(p.blue, 18), wash(p.blue, 100), 12, p.blue));
    dock.setBackgroundColor(p.surface);
    links.setColors(p);
    crossLabel.setTextColor(p.muted);
    recipientGroups.setTextColor(p.blue);
    recipientGroups.setBackground(ripple(getContext(), Color.TRANSPARENT, 0, 10, p.blue));
    mediaTitle.setTextColor(p.text);
    mediaSubtitle.setTextColor(p.muted);
    mediaIcon.setImageDrawable(new Glyph(c, "media", p.blue, 28));
    status.setTextColor(p.muted);
    audience.setTextColor(p.muted);
    storyIcon.setImageDrawable(new Glyph(c, "story", p.text, 24));
    xIcon.setImageDrawable(new Glyph(c, "x", p.text, 24));
    for (int i = 0; i < toolbar.getChildCount(); i++) {
      View t = toolbar.getChildAt(i);
      t.setBackground(ripple(c, Color.TRANSPARENT, 0, 8, p.blue));
      if (t instanceof TextView) ((TextView) t).setTextColor(p.text);
      else
        ((ImageView) t)
            .setImageDrawable(
                new Glyph(
                    c,
                    new String[] {"", "", "mono", "bullets", "numbers", "link", "more"}[i],
                    p.text,
                    22));
    }
    for (int i = 0; i < settings.getChildCount(); i++) {
      LinearLayout row = (LinearLayout) settings.getChildAt(i);
      LinearLayout copy = (LinearLayout) row.getChildAt(1);
      for (int j = 0; j < copy.getChildCount(); j++)
        ((TextView) copy.getChildAt(j)).setTextColor(j == 0 ? p.text : p.muted);
    }
    int[][] states = {new int[] {android.R.attr.state_checked}, new int[] {}};
    for (android.widget.Switch s : new android.widget.Switch[] {myStory, xPost}) {
      s.setThumbTintList(
          new android.content.res.ColorStateList(states, new int[] {Color.WHITE, Color.WHITE}));
      s.setTrackTintList(
          new android.content.res.ColorStateList(states, new int[] {p.blue, p.line}));
    }
    for (Destination d : destinations) d.refresh(p);
    save.setTextColor(p.text);
    save.setBackground(ripple(c, p.surface, p.line, 12, p.blue));
    schedule.setTextColor(p.text);
    schedule.setText("Schedule");
    schedule.setBackground(ripple(c, p.surface, p.line, 12, p.blue));
    post.setBackground(ripple(c, p.blue, 0, 12, p.blue));
  }

  public void setAttachmentPreview(android.graphics.Bitmap bitmap) {
    mediaPreview.setImageBitmap(bitmap);
    mediaPreview.setVisibility(bitmap == null ? GONE : VISIBLE);
    mediaCopy.setVisibility(bitmap == null ? VISIBLE : GONE);
    mediaFrame.setContentDescription(bitmap == null
        ? "Add or change photo or video" : mediaTitle.getText() + ". Tap to replace or remove");
  }

  public void setDestinationCount(int kind, int count) {
    Destination d = destinations.get(kind);
    d.count = count;
    d.refresh(colors);
  }

  public static final class AudienceChoice extends TextView {
    private int selection;
    private final String[] values = {"Contacts", "Everyone", "Close Friends", "Everyone Except"};
    private int excludedCount;

    public void setExcludedCount(int count) {
      excludedCount = count;
      setSelection(selection);
    }

    AudienceChoice(Context c) {
      super(c);
      setTextSize(12);
      setPadding(0, 0, dp(c, 8), 0);
      setMinHeight(dp(c, 24));
      setSelection(0);
      setFocusable(true);
    }

    public int getSelectedItemPosition() {
      return selection;
    }

    public String getSelectedItem() {
      return values[selection];
    }

    public void setSelection(int i) {
      selection = Math.max(0, Math.min(3, i));
      setText(values[selection] + (selection == 3 ? " (" + excludedCount + ")" : "") + "  ›");
      setContentDescription("Story audience: " + values[selection] + ". Change audience");
    }
  }

  public static final class StatusView extends TextView {
    StatusView(Context c) {
      super(c);
    }

    @Override
    public void setText(CharSequence s, BufferType type) {
      super.setText(s, type);
      setVisibility(s == null || s.length() == 0 ? GONE : VISIBLE);
    }
  }

  public static final class Destination extends LinearLayout {
    public final TextView title, subtitle;
    private final ImageView icon;
    private final String name, glyph;
    int count;

    Destination(Context c, String name, String glyph) {
      super(c);
      this.name = name;
      this.glyph = glyph;
      setOrientation(1);
      setGravity(Gravity.CENTER);
      setFocusable(true);
      icon = MessagingUi.icon(c, glyph, Color.BLACK, 23);
      addView(icon, new LinearLayout.LayoutParams(dp(c, 24), dp(c, 26)));
      title = text(c, name, 14, true);
      subtitle = text(c, "Select", 12, false);
      title.setGravity(Gravity.CENTER);
      subtitle.setGravity(Gravity.CENTER);
      addView(title);
      addView(subtitle);
    }

    void refresh(Colors p) {
      boolean active = count > 0;
      setBackground(
          ripple(
              getContext(),
              active ? wash(p.blue, 18) : p.surface,
              active ? p.blue : p.line,
              13,
              p.blue));
      title.setTextColor(p.text);
      subtitle.setTextColor(active ? p.blue : p.muted);
      subtitle.setText(active ? count + " selected" : "Select");
      icon.setImageDrawable(new Glyph(getContext(), glyph, active ? p.blue : p.text, 23));
      setContentDescription(name + ", " + (active ? count + " selected" : "select destinations"));
    }
  }
}
