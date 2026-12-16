package org.telegram.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.TenseiConfig;
import org.telegram.messenger.TenseiSecretary;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

/** Native Secretary settings screen. */
public class TenseiSecretaryActivity extends BaseFragment {
    private EditText message;
    private EditText oneText;
    private EditText oneUrl;
    private EditText twoText;
    private EditText twoUrl;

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

        addLabel(content, "Welcome Message");
        message = addInput(context, content, TenseiConfig.secretaryMessage, "Message sent to a new private chat", true);
        addLabel(content, "First Button");
        oneText = addInput(context, content, TenseiConfig.secretaryButtonOneText, "Button text", false);
        oneUrl = addInput(context, content, TenseiConfig.secretaryButtonOneUrl, "https:// or tg:// link", false);
        addLabel(content, "Second Button");
        twoText = addInput(context, content, TenseiConfig.secretaryButtonTwoText, "Button text", false);
        twoUrl = addInput(context, content, TenseiConfig.secretaryButtonTwoUrl, "https:// or tg:// link", false);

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
        TenseiConfig.secretaryMessage = message.getText().toString().trim();
        TenseiConfig.secretaryButtonOneText = oneText.getText().toString().trim();
        TenseiConfig.secretaryButtonOneUrl = oneUrl.getText().toString().trim();
        TenseiConfig.secretaryButtonTwoText = twoText.getText().toString().trim();
        TenseiConfig.secretaryButtonTwoUrl = twoUrl.getText().toString().trim();
        TenseiConfig.save();
        TenseiSecretary.initialize();
        finishFragment();
    }
}
