package org.telegram.ui.Components.composer;

import static org.telegram.ui.Components.composer.MessagingUi.*;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Account-filtered metadata, displayed without single-line dialog truncation. */
public final class PublicationHistorySurface extends LinearLayout {
  public static final class Item {
    public long key, scheduled, started, posted, confirmed;
    public int storyId;
    public String status = "", detail = "";
  }

  private Colors colors;
  private final TimeZone zone;
  private final ArrayList<Item> items = new ArrayList<>();
  private final HashSet<Long> expanded = new HashSet<>();
  private final TextView summary, zoneLabel;
  private final LinearLayout filters, cards;
  public final ScrollView scroll;
  public final ArrayList<TextView> filterButtons = new ArrayList<>();
  private int filter;
  private boolean loading = true;
  private String error;

  public PublicationHistorySurface(Context c, Colors p, TimeZone zone) {
    super(c);
    this.colors = p;
    this.zone = zone;
    setOrientation(VERTICAL);
    setPadding(dp(c, 12), dp(c, 8), dp(c, 12), 0);
    summary = text(c, "Loading publication history…", 14, false);
    summary.setPadding(dp(c, 4), 0, dp(c, 4), dp(c, 4));
    addView(summary, new LayoutParams(-1, -2));
    zoneLabel = text(c, "Times shown in " + zone.getID(), 12, false);
    zoneLabel.setPadding(dp(c, 4), 0, dp(c, 4), dp(c, 12));
    addView(zoneLabel, new LayoutParams(-1, -2));
    filters = new LinearLayout(c);
    addView(filters, new LayoutParams(-1, -2));
    String[] names = {"All", "Published", "Needs Review"};
    for (int i = 0; i < names.length; i++) {
      final int selected = i;
      TextView b = action(c, names[i], null, p, false);
      b.setTextSize(13);
      b.setPadding(dp(c, 4), dp(c, 8), dp(c, 4), dp(c, 8));
      LayoutParams lp =
          new LayoutParams(
              0, dp(c, Math.max(48, 32 * c.getResources().getConfiguration().fontScale + 16)), 1);
      if (i > 0) lp.leftMargin = dp(c, 6);
      filters.addView(b, lp);
      filterButtons.add(b);
      b.setOnClickListener(
          v -> {
            filter = selected;
            render();
          });
    }
    scroll = new ScrollView(c);
    scroll.setFillViewport(true);
    scroll.setClipToPadding(false);
    scroll.setPadding(0, dp(c, 12), 0, dp(c, 16));
    addView(scroll, new LayoutParams(-1, 0, 1));
    cards = new LinearLayout(c);
    cards.setOrientation(VERTICAL);
    scroll.addView(cards, new ScrollView.LayoutParams(-1, -2));
    setColors(p);
  }

  public void setItems(Collection<Item> values) {
    items.clear();
    items.addAll(values);
    loading = false;
    error = null;
    render();
  }

  public void setError(String message) {
    loading = false;
    error = message;
    render();
  }

  public void setColors(Colors p) {
    colors = p;
    setBackgroundColor(p.background);
    summary.setTextColor(p.muted);
    zoneLabel.setTextColor(p.muted);
    render();
  }

  private String date(long value, String pattern) {
    if (value <= 0) return "Unavailable";
    SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.getDefault());
    f.setTimeZone(zone);
    return f.format(new Date(value));
  }

  public static String statusTitle(String raw) {
    if (raw.startsWith("Needs Review")) return "Needs Review";
    if (raw.startsWith("Failed")) return "Failed";
    if (raw.equals("Published")
        || raw.equals("Pending")
        || raw.equals("Uploading")
        || raw.equals("Cancelled")) return raw;
    return "Needs Review";
  }

  private boolean review(Item item) {
    String s = statusTitle(item.status);
    return s.equals("Needs Review") || s.equals("Failed");
  }

  private void render() {
    if (cards == null) return;
    Context c = getContext();
    summary.setText(
        loading
            ? "Loading publication history…"
            : error != null
                ? error
                : items.size() == 1
                    ? "1 record for this account"
                    : items.size() + " records for this account");
    for (int i = 0; i < filterButtons.size(); i++) {
      TextView b = filterButtons.get(i);
      b.setTextColor(i == filter ? Color.WHITE : colors.text);
      b.setBackground(
          ripple(
              c,
              i == filter ? colors.blue : colors.surface,
              i == filter ? 0 : colors.line,
              12,
              colors.blue));
      b.setSelected(i == filter);
    }
    cards.removeAllViews();
    int shown = 0;
    for (Item item : items) {
      if (filter == 1 && !item.status.equals("Published") || filter == 2 && !review(item)) continue;
      shown++;
      addCard(item);
    }
    if (shown == 0 && !loading) {
      TextView empty =
          text(
              c,
              error != null
                  ? "Try opening history again."
                  : items.isEmpty()
                      ? "Your scheduled publications will appear here."
                      : "No records match this filter.",
              15,
              false);
      empty.setGravity(Gravity.CENTER);
      empty.setTextColor(colors.muted);
      empty.setPadding(dp(c, 16), dp(c, 40), dp(c, 16), dp(c, 40));
      cards.addView(empty, new LayoutParams(-1, -2));
    }
  }

  private void addCard(Item item) {
    Context c = getContext();
    LinearLayout card = new LinearLayout(c);
    card.setOrientation(VERTICAL);
    card.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 8));
    card.setBackground(shape(c, colors.surface, colors.line, 16));
    LayoutParams lp = new LayoutParams(-1, -2);
    lp.bottomMargin = dp(c, 10);
    cards.addView(card, lp);
    String status = statusTitle(item.status);
    boolean dark = Color.red(colors.background) < 100;
    int tone =
        status.equals("Published")
            ? (dark ? 0xff69d6a5 : 0xff19845c)
            : review(item) ? (dark ? 0xffffbd72 : 0xffb96516) : colors.blue;
    TextView badge = text(c, status, 13, true);
    badge.setTextColor(tone);
    badge.setPadding(dp(c, 10), dp(c, 5), dp(c, 10), dp(c, 5));
    badge.setBackground(shape(c, wash(tone, 22), 0, 8));
    card.addView(badge, new LayoutParams(-2, -2));
    TextView day = text(c, date(item.scheduled, "EEEE, MMM d, yyyy"), 16, true);
    day.setTextColor(colors.text);
    day.setPadding(0, dp(c, 12), 0, dp(c, 8));
    card.addView(day, new LayoutParams(-1, -2));
    row(card, "Scheduled For", date(item.scheduled, "HH:mm:ss"));
    row(card, "Posted At", date(item.posted, "MMM d · HH:mm:ss"));
    if (item.posted > 0 && item.scheduled > 0) {
      long seconds = (item.posted - item.scheduled) / 1000;
      String difference =
          seconds == 0
              ? "On time"
              : Math.abs(seconds) >= 60
                  ? Math.abs(seconds) / 60
                      + " min "
                      + Math.abs(seconds) % 60
                      + " sec "
                      + (seconds > 0 ? "late" : "early")
                  : Math.abs(seconds) + " sec " + (seconds > 0 ? "late" : "early");
      TextView timing = text(c, difference, 13, true);
      timing.setTextColor(seconds > 60 ? (dark ? 0xffffbd72 : 0xffb96516) : colors.blue);
      timing.setPadding(0, dp(c, 4), 0, dp(c, 4));
      card.addView(timing, new LayoutParams(-1, -2));
    }
    boolean open = expanded.contains(item.key);
    if (open) {
      row(card, "Upload Started", date(item.started, "MMM d, yyyy · HH:mm:ss"));
      row(card, "Confirmed At", date(item.confirmed, "MMM d, yyyy · HH:mm:ss"));
      row(card, "Story ID", item.storyId > 0 ? Integer.toString(item.storyId) : "Unavailable");
      String detail = item.detail.isEmpty() && review(item) ? item.status : item.detail;
      if (!detail.isEmpty()) {
        TextView note = text(c, detail, 13, false);
        note.setTextColor(colors.muted);
        note.setPadding(0, dp(c, 8), 0, dp(c, 6));
        card.addView(note, new LayoutParams(-1, -2));
      }
      TextView explanation =
          text(
              c,
              "Posted At is Telegram’s publication time. Confirmed At is when OneGram received"
                  + " confirmation.",
              12,
              false);
      explanation.setTextColor(colors.muted);
      explanation.setPadding(0, dp(c, 8), 0, dp(c, 6));
      card.addView(explanation, new LayoutParams(-1, -2));
    }
    TextView details = action(c, open ? "Hide Details" : "View Details", null, colors, false);
    details.setGravity(Gravity.CENTER_VERTICAL);
    details.setPadding(0, dp(c, 8), 0, dp(c, 8));
    details.setTextSize(14);
    details.setBackground(ripple(c, Color.TRANSPARENT, 0, 8, colors.blue));
    card.addView(details, new LayoutParams(-1, -2));
    details.setOnClickListener(
        v -> {
          int y = scroll.getScrollY();
          if (!expanded.remove(item.key)) expanded.add(item.key);
          render();
          scroll.post(() -> scroll.scrollTo(0, y));
        });
  }

  private void row(LinearLayout card, String title, String value) {
    TextView label = text(getContext(), title, 12, true);
    label.setTextColor(colors.muted);
    label.setPadding(0, dp(getContext(), 5), 0, 0);
    card.addView(label, new LayoutParams(-1, -2));
    TextView data = text(getContext(), value, 15, false);
    data.setTextColor(colors.text);
    card.addView(data, new LayoutParams(-1, -2));
  }
}
