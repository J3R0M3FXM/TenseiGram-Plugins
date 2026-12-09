package org.telegram.messenger;

import android.app.Activity;

import androidx.collection.LongSparseArray;

import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.Stories.recorder.StoryEntry;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;

/**
 * Publishes a story on the owner's profile and then sends that story to chats
 * as a story message.  The target picker is deliberately restricted to groups
 * and channels; it is also usable before a scheduled story has been uploaded.
 */
public final class TenseiStoryCrossPoster {
    private static WeakReference<Activity> pendingActivity;
    private static int pendingAccount = -1;

    private TenseiStoryCrossPoster() {
    }

    public static synchronized void arm(Activity activity, int account) {
        pendingActivity = activity == null ? null : new WeakReference<>(activity);
        pendingAccount = account;
    }

    public static synchronized void clear() {
        pendingActivity = null;
        pendingAccount = -1;
    }

    private static synchronized Activity takeActivity(int account) {
        if (pendingAccount != account || pendingActivity == null) {
            return null;
        }
        Activity activity = pendingActivity.get();
        pendingActivity = null;
        pendingAccount = -1;
        return activity;
    }

    private static ArrayList<Long> selectedTargets(LongSparseArray<TLRPC.Dialog> selected) {
        ArrayList<Long> targets = new ArrayList<>();
        HashSet<Long> seen = new HashSet<>();
        for (int i = 0; i < selected.size(); i++) {
            long dialogId = selected.keyAt(i);
            if (dialogId < 0 && DialogObject.isChatDialog(dialogId) && seen.add(dialogId)) {
                targets.add(dialogId);
            }
        }
        return targets;
    }

    public static ShareAlert createTargetPicker(Activity activity, int account,
                                                Utilities.Callback<ArrayList<Long>> callback) {
        ShareAlert picker = new ShareAlert(activity, null, null, null, null, false,
                null, null, false, false, false, null, null);
        picker.setOnlyChatDialogs(true);
        picker.setSelectionOnly(selected -> {
            ArrayList<Long> targets = selectedTargets(selected);
            if (callback != null && !targets.isEmpty()) {
                callback.run(targets);
            }
        });
        return picker;
    }

    public static void showPicker(Activity activity, int account,
                                  Utilities.Callback<ArrayList<Long>> callback,
                                  Runnable cancelled) {
        final boolean[] resolved = new boolean[]{false};
        ShareAlert picker = createTargetPicker(activity, account, targets -> {
            resolved[0] = true;
            if (callback != null) {
                callback.run(targets);
            }
        });
        picker.setOnDismissListener(dialog -> {
            if (!resolved[0] && cancelled != null) {
                cancelled.run();
            }
        });
        picker.show();
    }

    public static void onStoryPublished(int account, TL_stories.StoryItem story, StoryEntry entry) {
        if (entry == null || !entry.tenseiCrossPost || story == null) {
            return;
        }
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner == 0) {
            clear();
            return;
        }
        if (story.dialogId == 0) {
            story.dialogId = owner;
        }
        ArrayList<Long> savedTargets = cleanTargets(entry.tenseiCrossPostTargets);
        if (!savedTargets.isEmpty()) {
            clear();
            sendToTargets(account, story, savedTargets);
            return;
        }
        Activity activity = takeActivity(account);
        if (activity == null || activity.isFinishing()) {
            return;
        }
        AndroidUtilities.runOnUIThread(() -> showPicker(activity, account,
                targets -> sendToTargets(account, story, targets), null));
    }

    public static void sendToTargets(int account, TL_stories.StoryItem story, ArrayList<Long> targets) {
        if (story == null) {
            return;
        }
        ArrayList<Long> clean = cleanTargets(targets);
        if (clean.isEmpty()) {
            return;
        }
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (story.dialogId == 0) {
            story.dialogId = owner;
        }
        AndroidUtilities.runOnUIThread(() -> {
            for (Long target : clean) {
                if (target == null || target >= 0) {
                    continue;
                }
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(
                        null, target, null, null, null, true, null, null, null, true, 0, 0, null, false);
                params.sendingStory = story;
                SendMessagesHelper.getInstance(account).sendMessage(params);
            }
        });
    }

    private static ArrayList<Long> cleanTargets(ArrayList<Long> targets) {
        ArrayList<Long> clean = new ArrayList<>();
        if (targets == null) {
            return clean;
        }
        HashSet<Long> seen = new HashSet<>();
        for (Long target : targets) {
            if (target != null && target < 0 && DialogObject.isChatDialog(target) && seen.add(target)) {
                clean.add(target);
            }
        }
        return clean;
    }
}
