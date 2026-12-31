package org.telegram.ui;

import static org.telegram.ui.Components.composer.MessagingUi.*;

import android.app.Activity;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import org.telegram.ui.Components.composer.*;

/** Offline fixtures for the actual production surfaces. No account login or network posting. */
public class MessagingDesignCheckActivity extends Activity {
  public ComposerSurface composer;
  public ComposerReport report;
  public int selectedPost = -1;
  public ComposerTextTools textTools;
  public PublicationHistorySurface history;
  public ComposerScheduleView schedulePicker;
  public ContactListSurface contacts;
  public EditText editor;
  public int posted, saved, scheduled, media, formatting;
  public int selectedKind = -1;
  public boolean dark;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    Configuration config = new Configuration(getResources().getConfiguration());
    config.fontScale = getIntent().getFloatExtra("fontScale", 1f);
    getResources().updateConfiguration(config, getResources().getDisplayMetrics());
    dark = getIntent().getBooleanExtra("dark", false);
    Colors p =
        dark
            ? new Colors(
                0xff172431, 0xff1e2d3b, 0xffedf4fa, 0xff99adbe, 0xff354959, 0xff253747, 0xff32a9ec)
            : new Colors(
                0xfff4f7fa,
                Color.WHITE,
                0xff172b3a,
                0xff7b8794,
                0xffdce3e9,
                0xfff1f5f8,
                0xff279fe2);
    getWindow().setStatusBarColor(p.surface);
    getWindow().setNavigationBarColor(p.surface);
    if (!dark)
      getWindow()
          .getDecorView()
          .setSystemUiVisibility(
              View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(1);
    root.setBackgroundColor(p.surface);
    setContentView(root);
    String mode = getIntent().getStringExtra("screen");
    boolean chat = "contacts".equals(mode);
    if ("drafts".equals(mode)) {
      TextView title = text(this, "Saved Composer Drafts", 19, true);
      title.setTextColor(p.text);
      title.setPadding(dp(this,20),dp(this,18),dp(this,20),dp(this,12));
      root.addView(title);
      ScrollView scroll = new ScrollView(this);
      root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
      report = new ComposerReport(this, p.surface, p.text, p.muted, p.blue, p.line, 0xffe66060,
          dark ? 0xff69d6a5 : 0xff19845c);
      report.overview(3, 1);
      report.setItems(new String[]{
        "Video post · 24 MB\nDec 31, 2026 · 8:28 PM\nDraft · 12 recipients",
        "Year-end offers are live!\nDec 31, 2026 · 6:42 PM\nSubmitted · 8 recipients · Story",
        "Photo post · 584 KB\nDec 30, 2026 · 4:28 PM\nDraft · 3 recipients",
        "Happy New Year from PRIME\nDec 29, 2026 · 9:15 AM\nDraft · 2 recipients"
      }, index -> selectedPost = index);
      scroll.addView(report);
      return;
    }
    if ("schedule".equals(mode)) {
      java.util.TimeZone zone = java.util.TimeZone.getTimeZone("Asia/Manila");
      java.util.Calendar initial = java.util.Calendar.getInstance(zone);
      initial.set(java.util.Calendar.HOUR_OF_DAY, 23);
      initial.set(java.util.Calendar.MINUTE, 30);
      schedulePicker = new ComposerScheduleView(this, p, initial.getTimeInMillis(), zone);
      root.addView(schedulePicker, new LinearLayout.LayoutParams(-1, -2));
      return;
    }

    LinearLayout header = new LinearLayout(this);
    header.setGravity(Gravity.CENTER_VERTICAL);
    header.setPadding(dp(this, 12), 0, dp(this, 16), 0);
    root.addView(header, new LinearLayout.LayoutParams(-1, dp(this, 56)));
    ImageView back = icon(this, "arrow", p.text, 24);
    back.setRotation(180);
    header.addView(back, new LinearLayout.LayoutParams(dp(this, 40), -1));
    TextView title =
        text(
            this,
            "history".equals(mode) ? "Publication History" : chat ? "New Chat" : "Composer",
            21,
            true);
    title.setTextColor(p.text);
    header.addView(title, new LinearLayout.LayoutParams(0, -1, 1));
    if (!chat)
      header.addView(
          icon(this, "folder", p.text, 24), new LinearLayout.LayoutParams(dp(this, 40), -1));
    if ("history".equals(mode)) {
      history =
          new PublicationHistorySurface(this, p, java.util.TimeZone.getTimeZone("Asia/Manila"));
      root.addView(history, new LinearLayout.LayoutParams(-1, 0, 1));
      java.util.ArrayList<PublicationHistorySurface.Item> items = new java.util.ArrayList<>();
      java.util.Calendar base =
          java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Manila"));
      base.set(2026, 11, 13, 23, 30, 0);
      base.set(java.util.Calendar.MILLISECOND, 0);
      for (int i = 0; i < 3; i++) {
        PublicationHistorySurface.Item item = new PublicationHistorySurface.Item();
        item.key = i + 1;
        item.scheduled = base.getTimeInMillis() - i * 86400000L;
        item.status = i == 1 ? "Needs Review: Previous Upload Interrupted" : "Published";
        if (i != 1) {
          item.posted = item.scheduled + (i == 0 ? 240000 : 0);
          item.started = item.scheduled + 1000;
          item.confirmed = item.posted + 3000;
          item.storyId = 42 + i;
        }
        item.detail =
            i == 1
                ? "The previous upload was interrupted. Review your published stories before trying"
                      + " again."
                : "";
        items.add(item);
      }
      history.setItems(items);
      return;
    }
    if (chat) {
      contacts = new ContactListSurface(this, true, "Contacts", p, () -> {}, () -> {});
      root.addView(contacts, new LinearLayout.LayoutParams(-1, 0, 1));
      String[] names = {
        "Alex Morgan",
        "Jamie Rivera",
        "Sam Torres",
        "Casey Lim",
        "Taylor Cruz",
        "Jordan Lee",
        "Morgan Reyes",
        "Drew Santos"
      };
      String[] handles = {
        "@alexmorgan",
        "last seen recently",
        "@samtorres",
        "@caseylim",
        "last seen recently",
        "@jordanlee",
        "@morganr",
        "last seen recently"
      };
      int[] tints = {0xff2ca9e9, 0xffa780dc, 0xff5bc76a, 0xffef8080, 0xffd9b447, 0xff38bfbc};
      contacts.list.setAdapter(
          new BaseAdapter() {
            public int getCount() {
              return names.length;
            }

            public Object getItem(int i) {
              return names[i];
            }

            public long getItemId(int i) {
              return i;
            }

            public View getView(int i, View recycled, ViewGroup parent) {
              ContactListSurface.ContactRow row =
                  recycled instanceof ContactListSurface.ContactRow
                      ? (ContactListSurface.ContactRow) recycled
                      : new ContactListSurface.ContactRow(MessagingDesignCheckActivity.this);
              row.bind(names[i], handles[i], false, false, i < names.length - 1, p);
              row.placeholder(names[i], tints[i % tints.length]);
              return row;
            }
          });
      contacts.setCount(8, 0);
    } else {
      editor = new EditText(this);
      editor.setTextSize(17);
      editor.setHint("Write a caption…");
      editor.setTextColor(p.text);
      editor.setHintTextColor(p.muted);
      editor.setGravity(Gravity.TOP);
      editor.setMinLines(3);
      editor.setMaxLines(8);
      textTools = new ComposerTextTools(editor);
      editor.setInputType(
          android.text.InputType.TYPE_CLASS_TEXT
              | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
      composer =
          new ComposerSurface(
              this,
              editor,
              p,
              new ComposerSurface.Actions() {
                public void media() {
                  media++;
                }

                public void format(int i) {
                  formatting++;
                  if (i == 3) textTools.toggleList(false);
                  else if (i == 4) textTools.toggleList(true);
                }

                public void destination(int kind) {
                  selectedKind = kind;
                  composer.setDestinationCount(kind, 2);
                }

                public void post() {
                  posted++;
                }

                public void schedule() {
                  scheduled++;
                }

                public void save() {
                  saved++;
                }

                public void audience() {
                  composer.audience.setSelection(1);
                }
              });
      root.addView(composer, new LinearLayout.LayoutParams(-1, 0, 1));
      composer.myStory.setChecked(true);
      composer.setDestinationCount(1, 2);
    }
  }
}
