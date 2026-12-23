package org.telegram.ui.Components.composer;

import static org.telegram.ui.Components.composer.MessagingUi.*;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Optional URL buttons for the Telegram destinations of a Composer draft. */
public final class ComposerLinks extends LinearLayout {
  private final ArrayList<Row> rows = new ArrayList<>();
  private final TextView add, hint;
  private Colors palette;

  public ComposerLinks(Context c, Colors colors) {
    super(c);
    setOrientation(VERTICAL);
    add = action(c, "+ Inline button", null, colors, false);
    add.setOnClickListener(v -> append("", ""));
    addView(add, new LayoutParams(-1, -2));
    hint = text(c, "Two per row · Telegram links only · Sent by the PRIME bot to Chats, Groups and Channels. Post Now only.", 12, false);
    hint.setPadding(0, dp(c, 6), 0, 0);
    addView(hint);
    setColors(colors);
    refresh();
  }

  void setColors(Colors colors) {
    palette = colors;
    add.setTextColor(colors.blue);
    add.setBackground(ripple(getContext(), colors.surface, colors.line, 12, colors.blue));
    hint.setTextColor(colors.muted);
    for (Row row : rows) row.tint();
  }

  private void refresh() {
    for (int i = 0; i < rows.size(); i++) {
      Row row = rows.get(i);
      row.label.setHint("Button " + (i + 1) + " · Row " + (i / 2 + 1));
      row.remove.setContentDescription("Remove button " + (i + 1));
    }
    hint.setVisibility(rows.isEmpty() ? GONE : VISIBLE);
    add.setVisibility(rows.size() >= 12 ? GONE : VISIBLE);
    add.setText(rows.isEmpty() ? "+ Inline button" : "+ Add another button");
  }

  private final class Row extends LinearLayout {
    final EditText label, url;
    final TextView remove;

    Row(Context c) {
      super(c);
      setOrientation(VERTICAL);
      int pad = dp(c, 8);
      setPadding(pad, pad, pad, pad);
      LinearLayout header = new LinearLayout(c);
      label = new EditText(c);
      label.setHint("Button label");
      label.setSingleLine();
      label.setFilters(new InputFilter[] {new InputFilter.LengthFilter(64)});
      header.addView(label, new LayoutParams(0, -2, 1));
      remove = text(c, "Remove", 14, true);
      remove.setMinHeight(dp(c, 44));
      remove.setOnClickListener(v -> {
        rows.remove(this);
        ComposerLinks.this.removeView(this);
        refresh();
      });
      header.addView(remove);
      addView(header, new LayoutParams(-1, -2));
      url = new EditText(c);
      url.setSingleLine();
      url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
      url.setHint("https://t.me/…");
      addView(url, new LayoutParams(-1, -2));
      tint();
    }

    void tint() {
      setBackground(shape(getContext(), palette.surface, palette.line, 12));
      remove.setTextColor(palette.blue);
      for (EditText field : new EditText[] {label, url}) {
        field.setTextColor(palette.text);
        field.setHintTextColor(palette.muted);
      }
    }
  }

  private void append(String label, String url) {
    Row row = new Row(getContext());
    row.label.setText(label);
    row.url.setText(url);
    LayoutParams params = new LayoutParams(-1, -2);
    params.bottomMargin = dp(getContext(), 6);
    addView(row, rows.size(), params);
    rows.add(row);
    refresh();
  }

  public void restore(String saved) throws JSONException {
    JSONArray data = new JSONArray(saved);
    for (Row row : rows) removeView(row);
    rows.clear();
    for (int i = 0; i < data.length(); i++) {
      JSONObject item = data.getJSONObject(i);
      append(item.getString("text"), item.getString("url"));
    }
    refresh();
  }

  public JSONArray collect(boolean sending) throws IOException {
    JSONArray result = new JSONArray();
    for (Row row : rows) {
      String label = row.label.getText().toString().trim();
      String url = row.url.getText().toString().trim();
      if (sending) {
        if (label.isEmpty()) throw new IOException("Enter a label or remove the empty button.");
        if (url.matches("(?i)tg://resolve[?]domain=[a-z0-9_]{3,64}(&(start|startapp|startgroup)=[a-z0-9_-]{1,512})?"))
          url = "https://t.me/" + url.substring("tg://resolve?domain=".length()).replace('&', '?');
        if (url.length() > 2048 || !url.matches("(?i)https://t[.]me/[a-z0-9_+][^\\s<>\"'\\\\]*"))
          throw new IOException("Enter a Telegram deep link such as https://t.me/primenetworkphbot?startapp=shop");
      }
      try {
        result.put(new JSONObject().put("text", label).put("url", url).put("row", result.length() / 2 + 1));
      } catch (JSONException e) {
        throw new IOException("Cannot save inline button", e);
      }
    }
    return result;
  }
}
