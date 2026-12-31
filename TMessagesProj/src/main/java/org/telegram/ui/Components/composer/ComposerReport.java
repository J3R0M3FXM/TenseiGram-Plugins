package org.telegram.ui.Components.composer;

import static org.telegram.ui.Components.composer.MessagingUi.*;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Scrollable dialog content shared by the native composer and Android UI checks. */
public final class ComposerReport extends LinearLayout {
  public interface Choice { void select(int index); }
  private final int paper, ink, muted, blue, line, red, green;

  public ComposerReport(Context c, int paper, int ink, int muted, int blue, int line, int red, int green) {
    super(c);
    this.paper = paper;
    this.ink = ink;
    this.muted = muted;
    this.blue = blue;
    this.line = line;
    this.red = red;
    this.green = green;
    setOrientation(VERTICAL);
    setBackgroundColor(paper);
  }

  public void overview(int drafts, int submitted) {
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
    addView(report, -1, -2);

  }

  private void rule() {
    View divider = new View(getContext());
    divider.setBackgroundColor(line);
    addView(divider, -1, dp(getContext(), 1));
  }

  public void setItems(CharSequence[] items, Choice listener) {
    Context c = getContext();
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
          ? red : blue;
      row.addView(reportText(c, parts[0], 14, parts.length == 1 ? action : ink, true), -1, -2);
      for (int n = 1; n < parts.length; n++) {
        int tone = parts[n].startsWith("Submitted ·") ? green : blue;
        TextView sub = reportText(c, parts[n], 13, n == 1 ? muted : tone, n > 1);
        sub.setPadding(0, dp(c,3), 0, 0);
        row.addView(sub, -1, -2);
      }
      row.setFocusable(true);
      row.setOnClickListener(v -> {
        listener.select(index);
      });
      addView(row, -1, -2);
    }
    if (items.length > 0) rule();
  }
}
