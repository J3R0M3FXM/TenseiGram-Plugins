package org.telegram.ui;

import android.content.Context;
import android.view.View;
import java.util.*;
import org.telegram.messenger.*;
import org.telegram.ui.ActionBar.*;
import org.telegram.ui.Components.composer.*;

/** Current Telegram account only; history contains metadata, never captions or media. */
public final class PublicationHistoryActivity extends BaseFragment {
  private long owner;
  private PublicationHistorySurface surface;

  @Override
  public boolean onFragmentCreate() {
    owner = getUserConfig().getClientUserId();
    return owner != 0 && super.onFragmentCreate();
  }

  private boolean owns() {
    return !isFinished && owner != 0 && owner == getUserConfig().getClientUserId();
  }

  private MessagingUi.Colors palette() {
    return new MessagingUi.Colors(
        getThemedColor(Theme.key_windowBackgroundGray),
        getThemedColor(Theme.key_windowBackgroundWhite),
        getThemedColor(Theme.key_dialogTextBlack),
        getThemedColor(Theme.key_windowBackgroundWhiteGrayText),
        getThemedColor(Theme.key_divider),
        getThemedColor(Theme.key_windowBackgroundGray),
        getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
  }

  @Override
  public View createView(Context context) {
    actionBar.setTitle("Publication History");
    actionBar.setBackButtonImage(R.drawable.ic_ab_back);
    actionBar.createMenu().addItem(1, R.drawable.msg_delete).setContentDescription("Clear History");
    actionBar.setActionBarMenuOnItemClick(
        new ActionBar.ActionBarMenuOnItemClick() {
          public void onItemClick(int id) {
            if (id == -1) finishFragment();
            else if (id == 1 && owns()) clear();
          }
        });
    surface = new PublicationHistorySurface(context, palette(), TimeZone.getDefault());
    fragmentView = surface;
    load();
    return surface;
  }

  private void load() {
    Utilities.globalQueue.postRunnable(
        () -> {
          try {
            ArrayList<PublicationHistorySurface.Item> items = new ArrayList<>();
            for (TenseiStoryHistory.Record r : TenseiStoryScheduler.readHistory(owner)) {
              PublicationHistorySurface.Item item = new PublicationHistorySurface.Item();
              item.key = r.key;
              item.scheduled = r.scheduled;
              item.started = r.started;
              item.posted = r.posted;
              item.confirmed = r.confirmed;
              item.storyId = r.storyId;
              item.status = r.status;
              item.detail = r.detail;
              items.add(item);
            }
            AndroidUtilities.runOnUIThread(
                () -> {
                  if (owns() && surface != null) surface.setItems(items);
                });
          } catch (Exception e) {
            FileLog.e(e);
            AndroidUtilities.runOnUIThread(
                () -> {
                  if (owns() && surface != null)
                    surface.setError("Could not load publication history.");
                });
          }
        });
  }

  private void clear() {
    showDialog(
        new AlertDialog.Builder(getContext())
            .setTitle("Clear Publication History?")
            .setMessage("Remove this account’s history? Queued stories will remain scheduled.")
            .setPositiveButton(
                "Clear History",
                (dialog, which) -> {
                  if (!owns()) return;
                  Utilities.globalQueue.postRunnable(
                      () -> {
                        try {
                          if (owner == UserConfig.getInstance(currentAccount).getClientUserId())
                            TenseiStoryScheduler.clearHistory(owner);
                          AndroidUtilities.runOnUIThread(
                              () -> {
                                if (owns()) load();
                              });
                        } catch (Exception e) {
                          FileLog.e(e);
                          AndroidUtilities.runOnUIThread(
                              () -> {
                                if (owns())
                                  surface.setError("Could not clear publication history.");
                              });
                        }
                      });
                })
            .setNegativeButton("Cancel", null)
            .create());
  }

  @Override
  public ArrayList<ThemeDescription> getThemeDescriptions() {
    ArrayList<ThemeDescription> list = super.getThemeDescriptions();
    for (int key :
        new int[] {
          Theme.key_windowBackgroundGray,
          Theme.key_windowBackgroundWhite,
          Theme.key_dialogTextBlack,
          Theme.key_windowBackgroundWhiteGrayText,
          Theme.key_divider,
          Theme.key_windowBackgroundWhiteBlueText
        })
      list.add(
          new ThemeDescription(
              null,
              0,
              null,
              null,
              null,
              () -> {
                if (surface != null) surface.setColors(palette());
              },
              key));
    return list;
  }
}
