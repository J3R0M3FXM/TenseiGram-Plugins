package org.telegram.ui.Components.composer;

import static org.telegram.ui.Components.composer.MessagingUi.*;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;
import android.widget.CheckBox;
import android.widget.ScrollView;
import java.util.HashSet;
import java.util.TreeSet;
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
  private final TextView add, hint, presets;
  private final LinearLayout actions;
  private SharedPreferences preferences;
  private Colors palette;

  public ComposerLinks(Context c, Colors colors) {
    super(c);
    setOrientation(VERTICAL);
    add = action(c, "+ Inline button", null, colors, false);
    add.setOnClickListener(v -> append("", ""));
    actions = new LinearLayout(c);
    presets = action(c, "Saved buttons", null, colors, true);
    presets.setOnClickListener(v -> choose());
    actions.addView(presets, new LayoutParams(0, -2, 1));
    LayoutParams next = new LayoutParams(0, -2, 1);
    next.leftMargin = dp(c, 8);
    actions.addView(add, next);
    addView(actions, new LayoutParams(-1, -2));
    hint = text(c, "Two per row · Sent by the PRIME bot to Chats, Groups and Channels. Post Now only.", 12, false);
    hint.setPadding(0, dp(c, 6), 0, 0);
    addView(hint);
    setColors(colors);
    refresh();
  }

  public void bindOwner(long owner) {
    preferences = getContext().getSharedPreferences("composer_buttons_" + owner, Context.MODE_PRIVATE);
  }

  public boolean hasButtons() {
    return !rows.isEmpty();
  }

  private TreeSet<String> saved() {
    return new TreeSet<>(preferences.getStringSet("links", new HashSet<>()));
  }

  private void notice(String message) {
    Toast.makeText(getContext(), message, Toast.LENGTH_SHORT).show();
  }

  private void savePreset(Row row) {
    try {
      String key = row.key();
      TreeSet<String> saved = saved();
      if (ComposerPresets.DEFAULTS.contains(key) || !saved.add(key)) {
        notice("Already saved");
        return;
      }
      preferences.edit().putStringSet("links", saved).apply();
      notice("Button saved");
    } catch (IOException e) {
      notice(e.getMessage());
    }
  }

  private boolean soloFirst() {
    if (rows.isEmpty()) return false;
    try {
      return ComposerPresets.ORDER_NOW.equals(rows.get(0).key());
    } catch (IOException ignored) {
      return false;
    }
  }

  private void choose() {
    HashSet<String> used = new HashSet<>();
    for (Row row : rows) {
      try {
        used.add(row.key());
      } catch (IOException ignored) {
        // Incomplete custom buttons stay in the draft.
      }
    }
    TreeSet<String> saved = saved();
    ArrayList<String> options = ComposerPresets.available(saved, used);
    ArrayList<String> selected = new ArrayList<>();
    boolean solo = soloFirst();
    AlertDialog.Builder picker = new AlertDialog.Builder(getContext())
        .setTitle("Saved Buttons")
        .setNegativeButton("Cancel", null);
    if (options.isEmpty()) {
      picker.setMessage("All saved buttons are in this post.");
    } else {
      ScrollView scroll = new ScrollView(getContext());
      LinearLayout list = new LinearLayout(getContext());
      list.setOrientation(VERTICAL);
      list.setBackgroundColor(palette.surface);
      scroll.addView(list);
      int pad = dp(getContext(), 20);
      for (String key : options) {
        String[] parts = key.split("\n", 2);
        LinearLayout row = new LinearLayout(getContext());
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setPadding(pad, dp(getContext(), 10), pad, dp(getContext(), 10));
        row.setMinimumHeight(dp(getContext(), 48));
        row.setBackground(ripple(getContext(), palette.surface, 0, 0, palette.blue));
        LinearLayout copy = new LinearLayout(getContext());
        copy.setOrientation(VERTICAL);
        copy.addView(reportText(getContext(), parts[0], 14, palette.text, true));
        if (parts.length > 1) copy.addView(reportText(getContext(), parts[1], 12, palette.muted, false));
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        CheckBox check = new CheckBox(getContext());
        check.setButtonTintList(android.content.res.ColorStateList.valueOf(palette.blue));
        check.setContentDescription(parts[0]);
        row.addView(check);
        check.setOnCheckedChangeListener((button, checked) -> {
          if (!checked) selected.remove(key);
          else if (rows.size() + selected.size() < ComposerPresets.limit(
              solo || selected.contains(ComposerPresets.ORDER_NOW) || ComposerPresets.ORDER_NOW.equals(key))) {
            selected.add(key);
          } else {
            button.setChecked(false);
            notice("Up to six rows. ORDER NOW uses its own row.");
          }
        });
        row.setOnClickListener(v -> check.toggle());
        list.addView(row, -1, -2);
        android.view.View line = new android.view.View(getContext());
        line.setBackgroundColor(palette.line);
        list.addView(line, -1, dp(getContext(), 1));
      }
      picker.setView(scroll).setPositiveButton("Add", (dialog, which) -> {
        for (String key : selected) {
          String[] parts = key.split("\n", 2);
          append(parts[0], parts[1]);
        }
      });
    }
    if (!saved.isEmpty()) picker.setNeutralButton("Manage", (dialog, which) -> manage());
    picker.show();
  }

  private void manage() {
    String[] options = saved().toArray(new String[0]);
    new AlertDialog.Builder(getContext()).setTitle("Saved Buttons")
        .setAdapter(new android.widget.ArrayAdapter<String>(getContext(), android.R.layout.simple_list_item_1, options) {
          @Override public android.view.View getView(int position, android.view.View old, android.view.ViewGroup parent) {
            TextView row = reportText(getContext(), options[position], 14, palette.text, true);
            int pad = dp(getContext(), 10);
            row.setPadding(2 * pad, pad, 2 * pad, pad);
            row.setMinHeight(dp(getContext(), 48));
            row.setBackground(ripple(getContext(), palette.surface, 0, 0, palette.blue));
            return row;
          }
        }, (dialog, index) -> new AlertDialog.Builder(getContext())
            .setTitle("Remove from saved buttons?").setMessage(options[index])
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Remove", (confirm, which) -> {
              TreeSet<String> saved = saved();
              saved.remove(options[index]);
              preferences.edit().putStringSet("links", saved).apply();
            }).show())
        .setNegativeButton("Cancel", null).show();
  }

  void setColors(Colors colors) {
    palette = colors;
    presets.setBackground(ripple(getContext(), colors.blue, 0, 12, colors.blue));
    add.setTextColor(colors.blue);
    add.setBackground(ripple(getContext(), colors.surface, colors.line, 12, colors.blue));
    hint.setTextColor(colors.muted);
    for (Row row : rows) row.tint();
  }

  private void refresh() {
    for (int i = 0; i < rows.size(); i++) {
      Row row = rows.get(i);
      row.label.setHint("Button " + (i + 1) + " · Row " + ComposerPresets.row(i, soloFirst()));
      row.remove.setContentDescription("Remove button " + (i + 1));
    }
    hint.setVisibility(rows.isEmpty() ? GONE : VISIBLE);
    actions.setVisibility(rows.size() >= ComposerPresets.limit(soloFirst()) ? GONE : VISIBLE);
    add.setText("+ Custom button");
  }

  private final class Row extends LinearLayout {
    final EditText label, url;
    final TextView remove, save;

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
      save = text(c, "Save", 14, true);
      save.setMinHeight(dp(c, 44));
      save.setPadding(pad, 0, pad * 2, 0);
      save.setContentDescription("Save for future posts");
      save.setOnClickListener(v -> savePreset(this));
      header.addView(save);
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

    String key() throws IOException {
      return ComposerPresets.key(label.getText().toString().trim(), url.getText().toString().trim());
    }

    void tint() {
      save.setTextColor(palette.blue);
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
    int index = ComposerPresets.ORDER_NOW.equals(label + "\n" + url) ? 0 : rows.size();
    addView(row, index, params);
    rows.add(index, row);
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
    boolean solo = soloFirst();
    if (sending && rows.size() > ComposerPresets.limit(solo))
      throw new IOException("ORDER NOW uses its own row. Remove one button to fit six rows.");
    JSONArray result = new JSONArray();
    for (Row row : rows) {
      String label = row.label.getText().toString().trim();
      String url = row.url.getText().toString().trim();
      if (sending) {
        url = ComposerPresets.validate(label, url);
      }
      try {
        result.put(new JSONObject().put("text", label).put("url", url).put("row", ComposerPresets.row(result.length(), solo)));
      } catch (JSONException e) {
        throw new IOException("Cannot save inline button", e);
      }
    }
    return result;
  }
}
