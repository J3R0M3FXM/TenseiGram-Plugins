package org.telegram.ui;

import static org.telegram.ui.Components.composer.MessagingUi.*;
import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

/** Storage Details typography and spacing, inside Telegram's existing scrolling dialog. */
public final class ComposerDialog extends AlertDialog.Builder {
  private final LinearLayout body;
  private final int ink = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
  private final int muted = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
  private final int blue = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
  private final int paper = Theme.getColor(Theme.key_windowBackgroundWhite);
  private final int line = Theme.getColor(Theme.key_divider);

  public ComposerDialog(Context context) {
    super(context);
    body = new LinearLayout(context);
    body.setOrientation(LinearLayout.VERTICAL);
    body.setBackgroundColor(paper);
  }

  public ComposerDialog overview(int drafts, int submitted) {
    Context c = getContext();
    LinearLayout report = new LinearLayout(c);
    report.setOrientation(LinearLayout.VERTICAL);
    report.setPadding(dp(c, 20), 0, dp(c, 20), dp(c, 12));
    int total = drafts + submitted;
    TextView title = reportText(c, total + (total == 1 ? " post" : " posts"), 26, ink, false);
    title.setTypeface(reportFont(c, false, true));
    report.addView(title);
    report.addView(reportText(c, drafts + (drafts == 1 ? " draft" : " drafts") + "  ·  "
        + submitted + " submitted", 14, muted, false));
    LinearLayout bar = new LinearLayout(c);
    LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, dp(c, 8));
    size.topMargin = dp(c, 10);
    report.addView(bar, size);
    int[] counts = {drafts, submitted};
    for (int i = 0; i < counts.length; i++) {
      if (counts[i] == 0) continue;
      View segment = new View(c);
      segment.setBackgroundColor(i == 0 ? 0xff3584ef : 0xff13a997);
      bar.addView(segment, new LinearLayout.LayoutParams(0, -1, counts[i]));
    }
    body.addView(report, -1, -2);
    return this;
  }

  private void rule() {
    View divider = new View(getContext());
    divider.setBackgroundColor(line);
    body.addView(divider, -1, dp(getContext(), 1));
  }

  @Override
  public ComposerDialog setMessage(CharSequence message) {
    Context c = getContext();
    TextView note = reportText(c, "", 14, ink, false);
    note.setText(message);
    note.setPadding(dp(c,20), dp(c,6), dp(c,20), dp(c,12));
    body.addView(note, -1, -2);
    super.setView(body);
    return this;
  }

  @Override
  public ComposerDialog setItems(CharSequence[] items, DialogInterface.OnClickListener listener) {
    Context c = getContext();
    AlertDialog dialog = create();
    for (int i = 0; i < items.length; i++) {
      if (items[i] == null) continue;
      final int index = i;
      rule();
      String[] parts = items[i].toString().split("\n", 3);
      LinearLayout row = new LinearLayout(c);
      row.setOrientation(LinearLayout.VERTICAL);
      row.setGravity(android.view.Gravity.CENTER_VERTICAL);
      row.setMinimumHeight(dp(c,48));
      row.setPadding(dp(c,20), dp(c,10), dp(c,20), dp(c,10));
      row.setBackground(ripple(c, paper, 0, 0, blue));
      int action = parts[0].matches("Delete|Remove|Delete Draft|Clear Record")
          ? Theme.getColor(Theme.key_text_RedRegular) : blue;
      row.addView(reportText(c, parts[0], 14, parts.length == 1 ? action : ink, true), -1, -2);
      for (int n = 1; n < parts.length; n++) {
        int tone = parts[n].startsWith("Submitted ·") ? Theme.getColor(Theme.key_windowBackgroundWhiteGreenText) : blue;
        TextView sub = reportText(c, parts[n], 13, n == 1 ? muted : tone, n > 1);
        sub.setPadding(0, dp(c,3), 0, 0);
        row.addView(sub, -1, -2);
      }
      row.setFocusable(true);
      row.setOnClickListener(v -> {
        dialog.dismiss();
        listener.onClick(dialog, index);
      });
      body.addView(row, -1, -2);
    }
    if (items.length > 0) rule();
    super.setView(body);
    return this;
  }
}
