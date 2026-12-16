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
        final int text = textColor();
        final int muted = mutedColor();
        final int accent = accentColor();
        actionBar.setBackButtonImage(org.telegram.messenger.R.drawable.ic_ab_back);
        actionBar.setTitle("Secretary");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setBackgroundColor(backgroundColor());
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(28));
        scroll.addView(content, LayoutHelper.createFrame(-1, -2));

        LinearLayout introCard = card(context, fieldColor(), 18);
        TextView introTitle = sectionTitle(context, "Make every first message count", text, 17);
        introCard.addView(introTitle, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        introCard.addView(bodyText(context, "Set the welcome message and quick actions that are sent automatically to new contacts.", muted, 13), LayoutHelper.createLinear(-1, -2));
        content.addView(introCard, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 20));

        content.addView(sectionTitle(context, "Welcome Content", text, 20), LayoutHelper.createLinear(-1, -2, 0, 4, 0, 2));
        content.addView(bodyText(context, "Choose what a new contact receives.", muted, 13), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        LinearLayout contentCard = card(context, fieldColor(), 16);
        content.addView(contentCard, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 18));
        contentCard.addView(fieldLabel(context, "Content Type", text), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 7));
        contentType = new RadioGroup(context);
        contentType.setOrientation(RadioGroup.HORIZONTAL);
        contentType.setGravity(Gravity.CENTER_VERTICAL);
        RadioButton textType = radio(context, "Text", "text", text);
        RadioButton photoType = radio(context, "Photo", "photo", text);
        RadioButton videoType = radio(context, "Video", "video", text);
        contentType.addView(textType, LayoutHelper.createLinear(0, 42, 1, 0, 0, 0, 0));
        contentType.addView(photoType, LayoutHelper.createLinear(0, 42, 1, 0, 0, 0, 0));
        contentType.addView(videoType, LayoutHelper.createLinear(0, 42, 1, 0, 0, 0, 0));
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

        content.addView(sectionTitle(context, "Quick Actions", text, 20), LayoutHelper.createLinear(-1, -2, 0, 8, 0, 2));
        content.addView(bodyText(context, "Add an action and its link. Empty rows are ignored.", muted, 13), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 12));
        buttonList = new LinearLayout(context);
        buttonList.setOrientation(LinearLayout.VERTICAL);
        content.addView(buttonList, LayoutHelper.createLinear(-1, -2));
        loadButtons(context, text, muted);

        TextView add = action(context, "+  Add an action", accent, fieldColor(), 14, true);
        add.setOnClickListener(v -> addButton(context, "", "", text, muted));
        content.addView(add, LayoutHelper.createLinear(-1, 46, 0, 8, 0, 0));
        content.addView(bodyText(context, "Your changes take effect after saving.", muted, 12), LayoutHelper.createLinear(-1, -2, 0, 14, 0, 7));
        TextView save = action(context, "Save Configuration", 0xffffffff, accent, 15, true);
        save.setOnClickListener(v -> saveAndClose());
        content.addView(save, LayoutHelper.createLinear(-1, 52, 0, 0, 0, 0));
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
        view.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14));
        view.setBackground(round(color, radius));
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
        LinearLayout card = card(context, fieldColor(), 14);
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = sectionTitle(context, "Button", textColor, 15);
        header.addView(title, LayoutHelper.createLinear(0, -2, 1, 0, 0, 0, 0));
        TextView remove = bodyText(context, "Remove", dangerColor(), 13);
        remove.setGravity(Gravity.CENTER);
        remove.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(5), 0, AndroidUtilities.dp(5));
        header.addView(remove, LayoutHelper.createLinear(-2, -2));
        card.addView(header, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        fields.text = addInput(context, card, textValue, "Button Text", "Label", false, textColor);
        fields.url = addInput(context, card, urlValue, "Button Link", "https:// or tg:// link", false, textColor);
        remove.setOnClickListener(v -> {
            if (buttons.size() == 1) {
                fields.text.setText("");
                fields.url.setText("");
                return;
            }
            buttons.remove(fields);
            buttonList.removeView(card);
            relabelButtons();
        });
        fields.row = card;
        buttons.add(fields);
        buttonList.addView(card, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));
        relabelButtons();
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
        TextView label = bodyText(context, fieldLabel, mutedColor(), 12);
        label.setTypeface(AndroidUtilities.bold());
        container.addView(label, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
        EditText edit = new EditText(context);
        edit.setText(value == null ? "" : value);
        edit.setHint(hint);
        edit.setTextColor(textColor);
        edit.setHintTextColor(mutedColor());
        edit.setTextSize(15);
        edit.setSingleLine(!multiline);
        if (multiline) {
            edit.setMinLines(3);
            edit.setGravity(Gravity.TOP | Gravity.START);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        } else {
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        }
        edit.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        edit.setBackground(round(backgroundColor(), 12));
        edit.setTag(label);
        container.addView(edit, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 9));
        return edit;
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
