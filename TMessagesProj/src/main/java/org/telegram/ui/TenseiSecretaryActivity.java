package org.telegram.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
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
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;

/** Native Secretary settings screen. */
public class TenseiSecretaryActivity extends BaseFragment {
    private EditText message;
    private EditText mediaPath;
    private EditText caption;
    private RadioGroup contentType;
    private LinearLayout buttonList;
    private final ArrayList<ButtonFields> buttons = new ArrayList<>();

    private static class ButtonFields {
        EditText text;
        EditText url;
        View row;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(org.telegram.messenger.R.drawable.ic_ab_back);
        actionBar.setTitle("Secretary");
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1) finishFragment();
            }
        });
        ScrollView scroll = new ScrollView(context);
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(24));
        scroll.addView(content, LayoutHelper.createFrame(-1, -2));

        addLabel(content, "Welcome Content");
        contentType = new RadioGroup(context);
        contentType.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton textType = radio(context, "Text", "text");
        RadioButton photoType = radio(context, "Photo", "photo");
        RadioButton videoType = radio(context, "Video", "video");
        contentType.addView(textType, LayoutHelper.createLinear(0, -2, 1, 0, 0, 0, 0));
        contentType.addView(photoType, LayoutHelper.createLinear(0, -2, 1, 0, 0, 0, 0));
        contentType.addView(videoType, LayoutHelper.createLinear(0, -2, 1, 0, 0, 0, 0));
        content.addView(contentType, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
        if ("photo".equals(TenseiConfig.secretaryContentType)) photoType.setChecked(true);
        else if ("video".equals(TenseiConfig.secretaryContentType)) videoType.setChecked(true);
        else textType.setChecked(true);

        message = addInput(context, content, TenseiConfig.secretaryMessage, "Text message", true);
        mediaPath = addInput(context, content, TenseiConfig.secretaryMediaPath, "Photo or video file path", false);
        caption = addInput(context, content, TenseiConfig.secretaryCaption, "Caption", true);
        TextView note = new TextView(context);
        note.setText("Text sends the message. Photo and Video send the selected file with the caption.");
        note.setTextSize(12);
        note.setTextColor(0xFF777777);
        content.addView(note, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 10));

        addLabel(content, "Inline Buttons");
        buttonList = new LinearLayout(context);
        buttonList.setOrientation(LinearLayout.VERTICAL);
        content.addView(buttonList, LayoutHelper.createLinear(-1, -2));
        loadButtons(context);

        Button add = new Button(context);
        add.setText("+ Add Button");
        add.setAllCaps(false);
        add.setOnClickListener(v -> addButton(context, "", ""));
        content.addView(add, LayoutHelper.createLinear(-1, -2, 0, 8, 0, 0));

        TextView save = new TextView(context);
        save.setText("Save");
        save.setTextColor(0xFFFFFFFF);
        save.setTextSize(15);
        save.setGravity(Gravity.CENTER);
        save.setTypeface(AndroidUtilities.bold());
        save.setBackground(round(0xFF2A8FF7, 14));
        save.setPadding(0, AndroidUtilities.dp(13), 0, AndroidUtilities.dp(13));
        save.setOnClickListener(v -> saveAndClose());
        content.addView(save, LayoutHelper.createLinear(-1, -2, 0, 18, 0, 0));
        fragmentView = scroll;
        return scroll;
    }

    private RadioButton radio(Context context, String label, String value) {
        RadioButton button = new RadioButton(context);
        button.setText(label);
        button.setTextSize(14);
        button.setTag(value);
        button.setId(View.generateViewId());
        return button;
    }

    private void loadButtons(Context context) {
        boolean loaded = false;
        try {
            JSONArray array = new JSONArray(TenseiConfig.secretaryButtonsJson == null ? "[]" : TenseiConfig.secretaryButtonsJson);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item != null) {
                    addButton(context, item.optString("text"), item.optString("url"));
                    loaded = true;
                }
            }
        } catch (Exception ignored) { }
        if (!loaded) {
            if (!TenseiConfig.secretaryButtonOneText.isEmpty() || !TenseiConfig.secretaryButtonOneUrl.isEmpty()) {
                addButton(context, TenseiConfig.secretaryButtonOneText, TenseiConfig.secretaryButtonOneUrl);
                loaded = true;
            }
            if (!TenseiConfig.secretaryButtonTwoText.isEmpty() || !TenseiConfig.secretaryButtonTwoUrl.isEmpty()) {
                addButton(context, TenseiConfig.secretaryButtonTwoText, TenseiConfig.secretaryButtonTwoUrl);
                loaded = true;
            }
        }
        if (!loaded) addButton(context, "", "");
    }

    private void addButton(Context context, String textValue, String urlValue) {
        ButtonFields fields = new ButtonFields();
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(8), AndroidUtilities.dp(12), AndroidUtilities.dp(8));
        card.setBackground(round(0x10000000, 12));
        TextView title = new TextView(context);
        title.setTextSize(14);
        title.setTypeface(AndroidUtilities.bold());
        card.addView(title, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 4));
        fields.text = addInput(context, card, textValue, "Button text", false);
        fields.url = addInput(context, card, urlValue, "https:// or tg:// link", false);
        Button remove = new Button(context);
        remove.setText("Remove");
        remove.setAllCaps(false);
        remove.setOnClickListener(v -> {
            buttons.remove(fields);
            buttonList.removeView(card);
            relabelButtons();
        });
        card.addView(remove, LayoutHelper.createLinear(-1, -2, 0, 2, 0, 0));
        fields.row = card;
        buttons.add(fields);
        buttonList.addView(card, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 8));
        relabelButtons();
    }

    private void relabelButtons() {
        for (int i = 0; i < buttons.size(); i++) {
            View row = buttons.get(i).row;
            if (row instanceof LinearLayout && ((LinearLayout) row).getChildAt(0) instanceof TextView) {
                ((TextView) ((LinearLayout) row).getChildAt(0)).setText("Button " + (i + 1));
            }
        }
    }

    private void addLabel(LinearLayout content, String text) {
        TextView label = new TextView(getContext());
        label.setText(text);
        label.setTextSize(14);
        label.setTypeface(AndroidUtilities.bold());
        label.setPadding(0, AndroidUtilities.dp(16), 0, AndroidUtilities.dp(6));
        content.addView(label, LayoutHelper.createLinear(-1, -2));
    }

    private EditText addInput(Context context, LinearLayout content, String value, String hint, boolean multiline) {
        EditText edit = new EditText(context);
        edit.setText(value == null ? "" : value);
        edit.setHint(hint);
        edit.setTextSize(15);
        edit.setSingleLine(!multiline);
        if (multiline) {
            edit.setMinLines(3);
            edit.setGravity(Gravity.TOP | Gravity.START);
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        } else {
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        }
        edit.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        edit.setBackground(round(0x12000000, 12));
        content.addView(edit, LayoutHelper.createLinear(-1, -2, 0, 0, 0, 6));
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
            try {
                array.put(new JSONObject().put("text", text).put("url", url));
            } catch (Exception ignored) { }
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
