package org.telegram.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.TenseiDeviceFingerprint;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.TenseiPillSwitch;

import java.util.List;

/** Local editor for the metadata sent by the next Telegram connection. */
public class DeviceFingerprintActivity extends BaseFragment {
    private TextView summary;
    private TenseiPillSwitch enabledSwitch;
    private int colorBg, colorCard, colorTitle, colorSub, colorIconBg, colorIconTint, colorChevron;

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        hasOwnBackground = true;
        return true;
    }

    @Override
    public ActionBar createActionBar(Context context) {
        ActionBar bar = super.createActionBar(context);
        if (bar != null) {
            bar.setAddToContainer(false);
            bar.setVisibility(View.GONE);
        }
        return bar;
    }

    @Override
    public boolean isLightStatusBar() {
        return !TenseiTheme.isDark(getParentActivity());
    }

    @Override
    public View createView(Context context) {
        if (actionBar != null) {
            actionBar.setAddToContainer(false);
            actionBar.setVisibility(View.GONE);
        }
        boolean dark = TenseiTheme.isDark(context);
        colorBg = TenseiTheme.getBgColor(context);
        colorCard = TenseiTheme.getCardColor(context);
        colorTitle = TenseiTheme.getTitleColor(context);
        colorSub = TenseiTheme.getSubtitleColor(context);
        colorIconBg = TenseiTheme.getIconBgColor(context);
        colorIconTint = TenseiTheme.getIconTintColor(context);
        colorChevron = TenseiTheme.getChevronColor(context);

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(colorBg);
        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, LayoutHelper.createFrame(-1, -1));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(14), AndroidUtilities.statusBarHeight + AndroidUtilities.dp(4),
                AndroidUtilities.dp(14), AndroidUtilities.dp(24));
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        FrameLayout back = new FrameLayout(context);
        back.setBackground(Theme.createSimpleSelectorCircleDrawable(AndroidUtilities.dp(44), colorIconBg,
                dark ? 0x22FFFFFF : 0x18000000));
        back.setClickable(true);
        back.setOnClickListener(v -> finishFragment());
        ImageView backIcon = new ImageView(context);
        backIcon.setImageResource(R.drawable.ic_ab_back);
        backIcon.setColorFilter(colorTitle);
        back.addView(backIcon, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        content.addView(back, LayoutHelper.createLinear(44, 44, Gravity.START));

        TextView title = text(context, "Device Fingerprint", 24, colorTitle, true);
        content.addView(title, LayoutHelper.createLinear(-1, -2, 0, 14, 0, 2));
        content.addView(text(context, "Change the device metadata used when Telegram creates the next connection. This is local and opt-in.",
                14, colorSub, false), LayoutHelper.createLinear(-1, -2, 0, 0, 0, 14));

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(colorCard);
        cardBg.setCornerRadius(AndroidUtilities.dp(22));
        if (dark) cardBg.setStroke(AndroidUtilities.dp(1), 0xFF242C38);
        card.setBackground(cardBg);
        content.addView(card, LayoutHelper.createLinear(-1, -2));

        LinearLayout toggleRow = new LinearLayout(context);
        toggleRow.setGravity(Gravity.CENTER_VERTICAL);
        toggleRow.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        LinearLayout toggleText = new LinearLayout(context);
        toggleText.setOrientation(LinearLayout.VERTICAL);
        toggleText.addView(text(context, "Use a custom fingerprint", 16, colorTitle, true));
        toggleText.addView(text(context, "The original device values are used when disabled.", 13, colorSub, false));
        toggleRow.addView(toggleText, LayoutHelper.createLinear(0, -2, 1));
        enabledSwitch = new TenseiPillSwitch(context);
        enabledSwitch.setChecked(TenseiDeviceFingerprint.isEnabled(), false);
        toggleRow.addView(enabledSwitch, LayoutHelper.createLinear(-2, -2));
        enabledSwitch.setOnCheckedChangeListener((view, checked) -> {
            TenseiDeviceFingerprint.setEnabled(checked);
            refreshSummary();
        });
        card.addView(toggleRow);

        summary = text(context, "", 13, colorSub, false);
        summary.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(4), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        card.addView(summary);
        card.addView(divider(context));
        card.addView(actionRow(context, "Choose a preset", "Use a known Android profile", v -> showPresets()));
        card.addView(divider(context));
        card.addView(actionRow(context, "Edit custom values", "Set the three metadata fields manually", v -> showCustomEditor()));
        card.addView(divider(context));
        card.addView(actionRow(context, "Restore original device", "Disable the custom profile and clear its values", v -> {
            TenseiDeviceFingerprint.restoreOriginal();
            enabledSwitch.setChecked(false, false);
            refreshSummary();
        }));

        refreshSummary();
        fragmentView = root;
        return root;
    }

    private void refreshSummary() {
        if (summary == null) return;
        String prefix = TenseiDeviceFingerprint.isEnabled() ? "Active on next connection:\n" : "Current real profile:\n";
        summary.setText(prefix + TenseiDeviceFingerprint.getProfile().summary());
    }

    private void showPresets() {
        Context context = getParentActivity();
        if (context == null) return;
        List<TenseiDeviceFingerprint.Profile> profiles = TenseiDeviceFingerprint.presets();
        CharSequence[] labels = new CharSequence[profiles.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = profiles.get(i).summary();
        showDialog(new AlertDialog.Builder(context).setTitle("Choose a preset").setItems(labels, (dialog, which) -> {
            if (which >= 0 && which < profiles.size()) {
                TenseiDeviceFingerprint.setPreset(profiles.get(which));
                enabledSwitch.setChecked(true, false);
                refreshSummary();
            }
        }).setNegativeButton("Cancel", null).create());
    }

    private void showCustomEditor() {
        Context context = getParentActivity();
        if (context == null) return;
        TenseiDeviceFingerprint.Profile current = TenseiDeviceFingerprint.getProfile();
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(20);
        box.setPadding(pad, AndroidUtilities.dp(8), pad, 0);
        EditText device = input(context, "Device model", current.deviceModel);
        EditText system = input(context, "System version", current.systemVersion);
        EditText app = input(context, "App version", current.appVersion);
        box.addView(device); box.addView(system); box.addView(app);
        showDialog(new AlertDialog.Builder(context).setTitle("Custom fingerprint").setView(box)
                .setPositiveButton("Save", (dialog, which) -> {
                    TenseiDeviceFingerprint.setCustom(device.getText().toString(), system.getText().toString(), app.getText().toString());
                    enabledSwitch.setChecked(true, false);
                    refreshSummary();
                }).setNegativeButton("Cancel", null).create());
    }

    private EditText input(Context context, String hint, String value) {
        EditText edit = new EditText(context);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setText(value);
        edit.setTextColor(colorTitle);
        edit.setHintTextColor(colorSub);
        return edit;
    }

    private TextView text(Context context, String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(AndroidUtilities.bold());
        return view;
    }

    private View divider(Context context) {
        View view = new View(context);
        view.setBackgroundColor(TenseiTheme.getDividerColor(context));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 1);
        lp.leftMargin = AndroidUtilities.dp(16);
        lp.rightMargin = AndroidUtilities.dp(16);
        view.setLayoutParams(lp);
        return view;
    }

    private View actionRow(Context context, String title, String subtitle, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        row.setBackground(Theme.getSelectorDrawable(false));
        row.setClickable(true);
        row.setOnClickListener(listener);
        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(context, title, 16, colorTitle, true));
        texts.addView(text(context, subtitle, 13, colorSub, false));
        row.addView(texts, LayoutHelper.createLinear(0, -2, 1));
        ImageView chevron = new ImageView(context);
        chevron.setImageResource(R.drawable.ic_tensei_chevron);
        chevron.setColorFilter(colorChevron);
        row.addView(chevron, LayoutHelper.createLinear(18, 18));
        return row;
    }
}
