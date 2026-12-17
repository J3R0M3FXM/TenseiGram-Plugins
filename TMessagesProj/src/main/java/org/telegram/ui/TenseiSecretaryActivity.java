package org.telegram.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TenseiConfig;
import org.telegram.messenger.TenseiSecretary;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;

/** Native Secretary settings screen. */
public class TenseiSecretaryActivity extends BaseFragment {
    private EditText message;
    private EditText mediaPath;
    private EditText caption;
    private RadioGroup contentType;
    private LinearLayout contentFields;
    private LinearLayout buttonList;
    private TextView contentHint;
    private LinearLayout previewCard;
    private boolean previewReady;
    private final ArrayList<ButtonFields> buttons = new ArrayList<>();

    private static class ButtonFields {
        EditText text;
        EditText url;
        View row;
    }

    private int textColor() {
        try { return Theme.getColor(Theme.key_windowBackgroundWhiteBlackText); }
        catch (Exception ignored) { return 0xff202124; }
    }

    private int mutedColor() {
        try { return Theme.getColor(Theme.key_windowBackgroundWhiteGrayText); }
        catch (Exception ignored) { return 0xff73777d; }
    }

    private int backgroundColor() {
        try { return Theme.getColor(Theme.key_windowBackgroundWhite); }
        catch (Exception ignored) { return 0xffffffff; }
    }

    private int fieldColor() {
        try { return Theme.getColor(Theme.key_windowBackgroundGray); }
        catch (Exception ignored) { return 0xfff1f2f4; }
    }

    private int accentColor() {
        try { return Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4); }
        catch (Exception ignored) { return 0xff2a8ff7; }
    }

    private int dangerColor() {
        try { return Theme.getColor(Theme.key_text_RedBold); }
        catch (Exception ignored) { return 0xffe53935; }
    }

    @Override
    public View createView(Context context) {
        buttons.clear();
        previewReady = false;
        final int text = textColor();
        final int muted = mutedColor();
        final int accent = accentColor();
        actionBar.setBackButtonImage(org.telegram.messenger.R.drawable.ic_ab_back);
        actionBar.setTitle("Secretary");
        actionBar.setBackgroundColor(0xff10263e);
        actionBar.setTitleColor(0xffffffff);
        actionBar.setItemsColor(0xffffffff, false);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.setBackgroundColor(fieldColor());
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        scroll.addView(content, new android.widget.FrameLayout.LayoutParams(-1, -2));

        LinearLayout enabledRow = card(context, backgroundColor(), 12);
        enabledRow.setOrientation(LinearLayout.HORIZONTAL);
        enabledRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout status = new LinearLayout(context);
        status.setOrientation(LinearLayout.VERTICAL);
        status.addView(sectionTitle(context, "Automatic Replies", text, 16), new LinearLayout.LayoutParams(-1, -2));
        TextView enabledLabel = bodyText(context, TenseiConfig.secretaryEnabled ? "Enabled" : "Disabled", muted, 12);
        status.addView(enabledLabel, new LinearLayout.LayoutParams(-1, -2));
        enabledRow.addView(status, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch enabled = new Switch(context);
        enabled.setChecked(TenseiConfig.secretaryEnabled);
        enabled.setOnCheckedChangeListener((button, checked) -> {
            TenseiSecretary.setEnabled(checked);
            enabledLabel.setText(checked ? "Enabled" : "Disabled");
        });
        enabledRow.addView(enabled, LayoutHelper.createLinear(-2, -2));
        content.addView(enabledRow, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 16));

        content.addView(sectionTitle(context, "Welcome Message", text, 18), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));

        LinearLayout contentCard = card(context, backgroundColor(), 12);
        content.addView(contentCard, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        contentCard.addView(fieldLabel(context, "Message Type", text), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 7));
        contentType = new RadioGroup(context);
        contentType.setOrientation(RadioGroup.HORIZONTAL);
        contentType.setGravity(Gravity.CENTER_VERTICAL);
        RadioButton textType = radio(context, "Text", "text", text);
        RadioButton photoType = radio(context, "Photo", "photo", text);
        RadioButton videoType = radio(context, "Video", "video", text);
        contentType.addView(textType, new RadioGroup.LayoutParams(0, AndroidUtilities.dp(42), 1f));
        contentType.addView(photoType, new RadioGroup.LayoutParams(0, AndroidUtilities.dp(42), 1f));
        contentType.addView(videoType, new RadioGroup.LayoutParams(0, AndroidUtilities.dp(42), 1f));
        contentCard.addView(contentType, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 9));
        contentHint = bodyText(context, "Send a text message.", muted, 12);
        contentCard.addView(contentHint, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));

        contentFields = new LinearLayout(context);
        contentFields.setOrientation(LinearLayout.VERTICAL);
        contentCard.addView(contentFields, LayoutHelper.createLinear(-1, -2));
        message = addInput(context, contentFields, TenseiConfig.secretaryMessage, "Welcome Message", "Write the message new contacts should receive.", true, text);
        mediaPath = addInput(context, contentFields, TenseiConfig.secretaryMediaPath, "Media File", "Path or content URI", false, text);
        caption = addInput(context, contentFields, TenseiConfig.secretaryCaption, "Caption", "Optional caption", true, text);
        if ("photo".equals(TenseiConfig.secretaryContentType)) photoType.setChecked(true);
        else if ("video".equals(TenseiConfig.secretaryContentType)) videoType.setChecked(true);
        else textType.setChecked(true);
        contentType.setOnCheckedChangeListener((group, checkedId) -> updateContentFields(muted));
        updateContentFields(muted);

        content.addView(sectionTitle(context, "Inline Buttons", text, 18), LayoutHelper.createLinear(-1, -2, 0, 4, 0, 6));
        buttonList = new LinearLayout(context);
        buttonList.setOrientation(LinearLayout.VERTICAL);
        content.addView(buttonList, LayoutHelper.createLinear(-1, -2));
        loadButtons(context, text, muted);

        TextView add = action(context, "+ Add Button", accent, backgroundColor(), 14, true);
        add.setOnClickListener(v -> addButton(context, "", "", text, muted));
        content.addView(add, LayoutHelper.createLinear(-1, 46, 0, 8, 0, 0));
        content.addView(sectionTitle(context, "Message Preview", text, 18), LayoutHelper.createLinear(-1, -2, 0, 14, 0, 6));
        previewCard = card(context, backgroundColor(), 12);
        content.addView(previewCard, LayoutHelper.createLinear(-1, -2));
        previewReady = true;
        refreshPreview();
        TextView save = action(context, "Save Changes", 0xffffffff, accent, 15, true);
        save.setOnClickListener(v -> saveAndClose());
        content.addView(save, LayoutHelper.createLinear(-1, 48, 0, 14, 0, 0));
        fragmentView = scroll;
        return scroll;
    }

    private TextView sectionTitle(Context context, String value, int color, float size) {
        TextView view = bodyText(context, value, color, size);
        view.setTypeface(AndroidUtilities.bold());
        return view;
    }

    private TextView bodyText(Context context, String value, int color, float size) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        return view;
    }

    private TextView fieldLabel(Context context, String value, int color) {
        TextView view = bodyText(context, value, color, 13);
        view.setTypeface(AndroidUtilities.bold());
        return view;
    }

    private LinearLayout card(Context context, int color, int radius) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(8), AndroidUtilities.dp(10), AndroidUtilities.dp(8));
        GradientDrawable surface = round(color, radius);
        surface.setStroke(AndroidUtilities.dp(1), (textColor() & 0x00ffffff) | 0x22000000);
        view.setBackground(surface);
        return view;
    }

    private TextView action(Context context, String value, int foreground, int background, float size, boolean bold) {
        TextView view = bodyText(context, value, foreground, size);
        view.setGravity(Gravity.CENTER);
        if (bold) view.setTypeface(AndroidUtilities.bold());
        view.setBackground(round(background, 14));
        view.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0);
        return view;
    }

    private RadioButton radio(Context context, String label, String value, int color) {
        RadioButton button = new RadioButton(context);
        button.setText(label);
        button.setTextColor(color);
        button.setButtonTintList(android.content.res.ColorStateList.valueOf(accentColor()));
        button.setTextSize(14);
        button.setTag(value);
        button.setId(View.generateViewId());
        button.setGravity(Gravity.CENTER_VERTICAL);
        button.setPadding(0, 0, AndroidUtilities.dp(4), 0);
        return button;
    }

    private void updateContentFields(int muted) {
        String kind = "text";
        int checked = contentType.getCheckedRadioButtonId();
        View selected = checked == -1 ? null : contentType.findViewById(checked);
        if (selected != null && selected.getTag() != null) kind = String.valueOf(selected.getTag());
        boolean media = "photo".equals(kind) || "video".equals(kind);
        setInputVisible(message, !media);
        setInputVisible(mediaPath, media);
        setInputVisible(caption, media);
        contentHint.setText(media ? ("photo".equals(kind) ? "Send a photo with an optional caption." : "Send a video with an optional caption.") : "Send a text message.");
        contentHint.setTextColor(muted);
        refreshPreview();
    }

    private void setInputVisible(EditText edit, boolean visible) {
        edit.setVisibility(visible ? View.VISIBLE : View.GONE);
        Object label = edit.getTag();
        if (label instanceof View) {
            ((View) label).setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    private void loadButtons(Context context, int text, int muted) {
        boolean loaded = false;
        try {
            JSONArray array = new JSONArray(TenseiConfig.secretaryButtonsJson == null ? "[]" : TenseiConfig.secretaryButtonsJson);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item != null) {
                    addButton(context, item.optString("text"), item.optString("url"), text, muted);
                    loaded = true;
                }
            }
        } catch (Exception ignored) { }
        if (!loaded) {
            if (!TenseiConfig.secretaryButtonOneText.isEmpty() || !TenseiConfig.secretaryButtonOneUrl.isEmpty()) {
                addButton(context, TenseiConfig.secretaryButtonOneText, TenseiConfig.secretaryButtonOneUrl, text, muted);
                loaded = true;
            }
            if (!TenseiConfig.secretaryButtonTwoText.isEmpty() || !TenseiConfig.secretaryButtonTwoUrl.isEmpty()) {
                addButton(context, TenseiConfig.secretaryButtonTwoText, TenseiConfig.secretaryButtonTwoUrl, text, muted);
                loaded = true;
            }
        }
        if (!loaded) addButton(context, "", "", text, muted);
    }

    private void addButton(Context context, String textValue, String urlValue, int textColor, int mutedColor) {
        ButtonFields fields = new ButtonFields();
        LinearLayout card = card(context, backgroundColor(), 12);
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = sectionTitle(context, "Button", textColor, 15);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView remove = bodyText(context, "Remove", dangerColor(), 13);
        remove.setGravity(Gravity.CENTER);
        remove.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(5), 0, AndroidUtilities.dp(5));
        header.addView(remove, LayoutHelper.createLinear(-2, -2));
        card.addView(header, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 5));
        fields.text = addInput(context, card, textValue, "Button Label", "Label", false, textColor);
        fields.url = addInput(context, card, urlValue, "Button URL", "https:// or tg:// link", false, textColor);
        remove.setOnClickListener(v -> {
            if (buttons.size() == 1) {
                fields.text.setText("");
                fields.url.setText("");
                return;
            }
            buttons.remove(fields);
            buttonList.removeView(card);
            relabelButtons();
            refreshPreview();
        });
        fields.row = card;
        buttons.add(fields);
        buttonList.addView(card, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 7));
        relabelButtons();
        refreshPreview();
    }

    private void relabelButtons() {
        for (int i = 0; i < buttons.size(); i++) {
            View row = buttons.get(i).row;
            if (row instanceof LinearLayout) {
                View header = ((LinearLayout) row).getChildAt(0);
                if (header instanceof LinearLayout && ((LinearLayout) header).getChildAt(0) instanceof TextView) {
                    ((TextView) ((LinearLayout) header).getChildAt(0)).setText("Button " + (i + 1));
                }
            }
        }
    }

    private EditText addInput(Context context, LinearLayout container, String value, String fieldLabel,
                              String hint, boolean multiline, int textColor) {
        TextView label = bodyText(context, fieldLabel, mutedColor(), 11);
        label.setTypeface(AndroidUtilities.bold());
        container.addView(label, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 2));
        EditText edit = new EditText(context);
        edit.setText(value == null ? "" : value);
        edit.setHint(hint);
        edit.setTextColor(textColor);
        edit.setHintTextColor(mutedColor());
        edit.setTextSize(14);
        edit.setSingleLine(!multiline);
        if (multiline) {
            edit.setMinLines(3);
            edit.setGravity(Gravity.TOP | Gravity.START);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        } else {
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        }
        edit.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(7), AndroidUtilities.dp(10), AndroidUtilities.dp(7));
        edit.setMinHeight(AndroidUtilities.dp(multiline ? 72 : 42));
        edit.setBackground(round(fieldColor(), 8));
        edit.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(android.text.Editable s) { refreshPreview(); }
        });
        edit.setTag(label);
        container.addView(edit, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        return edit;
    }

    private void refreshPreview() {
        if (!previewReady || previewCard == null) return;
        Context context = previewCard.getContext();
        previewCard.removeAllViews();
        View selected = contentType.findViewById(contentType.getCheckedRadioButtonId());
        String kind = selected == null ? "text" : String.valueOf(selected.getTag());
        boolean media = !"text".equals(kind);
        if (media) {
            TextView placeholder = action(context, ("photo".equals(kind) ? "Photo" : "Video") + " preview placeholder", mutedColor(), fieldColor(), 13, false);
            previewCard.addView(placeholder, LayoutHelper.createLinear(-1, 72, 0, 0, 0, 6));
        }
        String value = (media ? caption : message).getText().toString();
        TextView bubble = bodyText(context, value.isEmpty() ? (media ? "No caption" : "Your welcome message") : value, textColor(), 14);
        bubble.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10));
        bubble.setBackground(round(fieldColor(), 10));
        previewCard.addView(bubble, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        for (ButtonFields fields : buttons) {
            String label = fields.text.getText().toString().trim();
            if (label.isEmpty() || fields.url.getText().toString().trim().isEmpty()) continue;
            TextView button = action(context, label, accentColor(), fieldColor(), 13, true);
            previewCard.addView(button, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
            button.setMinHeight(AndroidUtilities.dp(40));
        }
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(AndroidUtilities.dp(radius));
        return drawable;
    }

    private void saveAndClose() {
        String kind = "text";
        int checked = contentType.getCheckedRadioButtonId();
        View selected = checked == -1 ? null : contentType.findViewById(checked);
        if (selected != null && selected.getTag() != null) kind = String.valueOf(selected.getTag());
        TenseiConfig.secretaryContentType = kind;
        TenseiConfig.secretaryMessage = message.getText().toString().trim();
        TenseiConfig.secretaryMediaPath = mediaPath.getText().toString().trim();
        TenseiConfig.secretaryCaption = caption.getText().toString().trim();
        JSONArray array = new JSONArray();
        String firstText = "", firstUrl = "", secondText = "", secondUrl = "";
        for (int i = 0; i < buttons.size(); i++) {
            String text = buttons.get(i).text.getText().toString().trim();
            String url = buttons.get(i).url.getText().toString().trim();
            if (text.isEmpty() || url.isEmpty()) continue;
            try { array.put(new JSONObject().put("text", text).put("url", url)); }
            catch (Exception ignored) { }
            if (firstText.isEmpty()) { firstText = text; firstUrl = url; }
            else if (secondText.isEmpty()) { secondText = text; secondUrl = url; }
        }
        TenseiConfig.secretaryButtonsJson = array.toString();
        TenseiConfig.secretaryButtonOneText = firstText;
        TenseiConfig.secretaryButtonOneUrl = firstUrl;
        TenseiConfig.secretaryButtonTwoText = secondText;
        TenseiConfig.secretaryButtonTwoUrl = secondUrl;
        TenseiConfig.save();
        TenseiSecretary.initialize();
        finishFragment();
    }
}
