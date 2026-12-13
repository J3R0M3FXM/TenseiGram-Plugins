package org.telegram.messenger;

import android.app.Activity;
import android.widget.Toast;
import org.telegram.tgnet.ConnectionsManager;

import androidx.collection.LongSparseArray;

import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.Components.ShareAlert;
import org.telegram.ui.Stories.recorder.StoryEntry;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;

/**
 * Publishes a story on the owner's profile and then sends its photo/video to chats
 * as an ordinary media message, without a forwarded-story wrapper.  The target picker is deliberately restricted to groups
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
        if (entry == null || !(entry.tenseiCrossPost || entry.tenseiCrossPostX) || story == null) return;
        final long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner == 0) { clear(); return; }
        if (story.dialogId == 0) story.dialogId = owner;
        ArrayList<Long> savedTargets = cleanTargets(entry.tenseiCrossPostTargets);
        Activity activity = takeActivity(account);
        AndroidUtilities.runOnUIThread(() -> {
            if (UserConfig.getInstance(account).getClientUserId() != owner) return;
            boolean scheduled = entry.tenseiScheduleId != 0;
            String xDraft = entry.tenseiCrossPostX ? TenseiXCrossPost.prepare(account, story, entry, !entry.tenseiCrossPost && !scheduled) : null;
            if (!entry.tenseiCrossPost) return;
            Runnable reviewX = () -> { if (!scheduled) TenseiXCrossPost.openWhenReady(xDraft, account); };
            if (!savedTargets.isEmpty()) {
                sendToTargets(account, story, savedTargets);
                reviewX.run();
            } else if (activity != null && !activity.isFinishing()) {
                showPicker(activity, account, targets -> { sendToTargets(account, story, targets); reviewX.run(); }, reviewX);
            } else {
                reviewX.run();
            }
        });
    }

    public static void sendToTargets(int account, TL_stories.StoryItem story, ArrayList<Long> targets) {
        if (story == null) {
            return;
        }
        ArrayList<Long> clean = cleanTargets(targets);
        if (clean.isEmpty()) {
            return;
        }
        final long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner == 0) return;
        if (story.dialogId == 0) story.dialogId = owner;
        AndroidUtilities.runOnUIThread(() -> {
            if (UserConfig.getInstance(account).getClientUserId() != owner) return;
            if (hasOrdinaryMedia(story) && story.caption != null) {
                sendMedia(account, owner, story, clean);
                return;
            }
            // Some publication responses contain only the story ID or omit caption metadata. Resolve once;
            // never substitute a forwarded-story card or retry an uncertain send.
            TL_stories.TL_stories_getStoriesByID request = new TL_stories.TL_stories_getStoriesByID();
            request.peer = MessagesController.getInstance(account).getInputPeer(story.dialogId);
            request.id.add(story.id);
            if (request.peer == null) { shareFailed(); return; }
            ConnectionsManager.getInstance(account).sendRequest(request, (response, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (UserConfig.getInstance(account).getClientUserId() != owner) return;
                    if (error == null && response instanceof TL_stories.TL_stories_stories) {
                        TL_stories.TL_stories_stories result = (TL_stories.TL_stories_stories) response;
                        MessagesController.getInstance(account).putUsers(result.users, false);
                        MessagesController.getInstance(account).putChats(result.chats, false);
                        for (TL_stories.StoryItem resolved : result.stories) {
                            if (resolved.id == story.id && hasOrdinaryMedia(resolved)) {
                                resolved.dialogId = story.dialogId;
                                sendMedia(account, owner, resolved, clean);
                                return;
                            }
                        }
                    }
                    shareFailed();
                }));
        });
    }

    private static boolean hasOrdinaryMedia(TL_stories.StoryItem story) {
        return story.media != null && (story.media.photo instanceof TLRPC.TL_photo
                || story.media.document instanceof TLRPC.TL_document);
    }

    private static void sendMedia(int account, long owner, TL_stories.StoryItem story, ArrayList<Long> targets) {
        if (UserConfig.getInstance(account).getClientUserId() != owner) return;
        for (Long target : targets) {
            String caption = story.caption == null ? "" : story.caption;
            ArrayList<TLRPC.MessageEntity> entities = story.entities == null ? null : new ArrayList<>(story.entities);
            SendMessagesHelper.SendMessageParams params;
            if (story.media.photo instanceof TLRPC.TL_photo) {
                params = SendMessagesHelper.SendMessageParams.of((TLRPC.TL_photo) story.media.photo,
                        null, target, null, null, caption, entities, null, null, true, 0, 0, 0, story, false);
            } else {
                params = SendMessagesHelper.SendMessageParams.of((TLRPC.TL_document) story.media.document,
                        null, null, target, null, null, caption, entities, null, null, true, 0, 0, 0, story, null, false);
            }
            // parentObject is for Telegram file-reference refresh only. sendingStory stays null.
            SendMessagesHelper.getInstance(account).sendMessage(params);
        }
    }

    private static void shareFailed() {
        Toast.makeText(ApplicationLoader.applicationContext,
                "Story published, but its media could not be shared to chats.", Toast.LENGTH_LONG).show();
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
