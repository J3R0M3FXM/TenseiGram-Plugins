package org.telegram.ui;

import static org.telegram.ui.Components.composer.MessagingUi.*;
import android.content.Context;
import android.content.DialogInterface;
import org.telegram.ui.Components.composer.ComposerReport;
import android.widget.TextView;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

/** Storage Details typography and spacing, inside Telegram's existing scrolling dialog. */
public final class ComposerDialog extends AlertDialog.Builder {
  private final ComposerReport body;
  private final int ink = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
  private final int muted = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
  private final int blue = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
  private final int paper = Theme.getColor(Theme.key_windowBackgroundWhite);
  private final int line = Theme.getColor(Theme.key_divider);

  public ComposerDialog(Context context) {
    super(context);
    body = new ComposerReport(context, paper, ink, muted, blue, line,
        Theme.getColor(Theme.key_text_RedRegular), Theme.getColor(Theme.key_windowBackgroundWhiteGreenText));
  }

  public ComposerDialog overview(int drafts, int submitted) {
    body.overview(drafts, submitted);
    return this;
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
    AlertDialog dialog = create();
    body.setItems(items, index -> {
      dialog.dismiss();
      listener.onClick(dialog, index);
    });
    super.setView(body);
    return this;
  }
}
