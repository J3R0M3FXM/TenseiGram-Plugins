package org.telegram.ui.Components.composer;

import static org.telegram.ui.Components.composer.MessagingUi.*;

import android.content.Context;
import android.view.*;
import android.widget.*;
import java.util.*;

/**
 * Explicit, themed collapsed values: never use a dropdown-row style for a spinner's selected value.
 */
public final class ComposerScheduleView extends LinearLayout {
  public final Spinner day, hour, minute;
  public final TextView zoneLabel;
  private final TimeZone zone;
  private final Calendar first;

  public ComposerScheduleView(Context c, Colors colors, long initial, TimeZone zone) {
    super(c);
    this.zone = zone;
    setOrientation(VERTICAL);
    setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
    first = Calendar.getInstance(zone);
    first.set(Calendar.HOUR_OF_DAY, 0);
    first.set(Calendar.MINUTE, 0);
    first.set(Calendar.SECOND, 0);
    first.set(Calendar.MILLISECOND, 0);
    LinearLayout fields = new LinearLayout(c);
    addView(fields, new LinearLayout.LayoutParams(-1, -2));
    String[] days = new String[7], hours = new String[24], minutes = new String[60];
    for (int i = 0; i < 7; i++) {
      Calendar d = (Calendar) first.clone();
      d.add(Calendar.DAY_OF_YEAR, i);
      java.text.SimpleDateFormat f =
          new java.text.SimpleDateFormat("EEE, MMM d", Locale.getDefault());
      f.setTimeZone(zone);
      days[i] = f.format(d.getTime());
    }
    for (int i = 0; i < 24; i++) hours[i] = String.format(Locale.ROOT, "%02d", i);
    for (int i = 0; i < 60; i++) minutes[i] = String.format(Locale.ROOT, "%02d", i);
    day = field(c, fields, "Date", days, 2, colors);
    hour = field(c, fields, "Hour", hours, 1, colors);
    minute = field(c, fields, "Minute", minutes, 1, colors);
    Calendar selected = Calendar.getInstance(zone);
    selected.setTimeInMillis(initial);
    int index = 0;
    Calendar d = (Calendar) first.clone();
    while (index < 6
        && d.get(Calendar.YEAR) * 400 + d.get(Calendar.DAY_OF_YEAR)
            < selected.get(Calendar.YEAR) * 400 + selected.get(Calendar.DAY_OF_YEAR)) {
      index++;
      d.add(Calendar.DAY_OF_YEAR, 1);
    }
    day.setSelection(index);
    hour.setSelection(selected.get(Calendar.HOUR_OF_DAY));
    minute.setSelection(selected.get(Calendar.MINUTE));
    zoneLabel = text(c, "24-hour time · " + zone.getID(), 12, false);
    zoneLabel.setTextColor(colors.muted);
    zoneLabel.setPadding(0, dp(c, 10), 0, 0);
    addView(zoneLabel);
  }

  private Spinner field(
      Context c, LinearLayout parent, String title, String[] values, int weight, Colors colors) {
    LinearLayout column = new LinearLayout(c);
    column.setOrientation(VERTICAL);
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, weight);
    if (parent.getChildCount() > 0) p.leftMargin = dp(c, 8);
    parent.addView(column, p);
    TextView label = text(c, title, 12, true);
    label.setTypeface(reportFont(c, true, false));
    label.setTextColor(colors.muted);
    column.addView(label);
    Spinner spinner = new Spinner(c, Spinner.MODE_DROPDOWN);
    spinner.setContentDescription(title);
    spinner.setPadding(0, 0, 0, 0);
    spinner.setBackground(shape(c, colors.field, colors.line, 10));
    spinner.setPopupBackgroundDrawable(shape(c, colors.surface, colors.line, 10));
    spinner.setAdapter(
        new BaseAdapter() {
          public int getCount() {
            return values.length;
          }

          public Object getItem(int i) {
            return values[i];
          }

          public long getItemId(int i) {
            return i;
          }

          public View getView(int i, View old, ViewGroup parent) {
            TextView value = text(c, values[i], title.equals("Date") ? 13 : 18, true);
            value.setSingleLine();
            value.setEllipsize(android.text.TextUtils.TruncateAt.END);
            value.setTypeface(reportFont(c, true, false));
            value.setTextColor(colors.text);
            value.setGravity(Gravity.CENTER);
            value.setPadding(dp(c, 4), 0, dp(c, 4), 0);
            value.setMinHeight(dp(c, 48));
            value.setContentDescription(title + ": " + values[i]);
            return value;
          }

          public View getDropDownView(int i, View old, ViewGroup parent) {
            TextView value = (TextView) getView(i, old, parent);
            value.setBackgroundColor(colors.surface);
            return value;
          }
        });
    column.addView(spinner, new LinearLayout.LayoutParams(-1, dp(c, 52)));
    return spinner;
  }

  public long selectedTime() {
    Calendar value = (Calendar) first.clone();
    value.add(Calendar.DAY_OF_YEAR, day.getSelectedItemPosition());
    value.set(Calendar.HOUR_OF_DAY, hour.getSelectedItemPosition());
    value.set(Calendar.MINUTE, minute.getSelectedItemPosition());
    return value.getTimeInMillis();
  }
}
