package org.telegram.messenger;

import android.content.SharedPreferences;

import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

public class TenseiDeletedMessages {

    // Namespace by Telegram user, not account slot: slots can be reused after logout.
    private static final Set<Long> migrated = new HashSet<>();
    private static SharedPreferences getPrefs(int account) {
        long owner = UserConfig.getInstance(account).getClientUserId();
        SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences("tensei_deleted_user_" + owner, 0);
        synchronized (migrated) {
            if (owner != 0 && migrated.add(owner)) {
                SharedPreferences legacy = ApplicationLoader.applicationContext.getSharedPreferences("tensei_deleted_msgs", 0);
                if (!legacy.contains("migration_owner")) {
                    int activated = 0;
                    for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) if (UserConfig.getInstance(i).isClientActivated()) activated++;
                    legacy.edit().putLong("migration_owner", activated == 1 ? owner : -1).apply();
                }
                if (legacy.getLong("migration_owner", -1) == owner && !prefs.getBoolean("legacy_migrated", false)) {
                    SharedPreferences.Editor edit = prefs.edit();
                    for (java.util.Map.Entry<String, ?> item : legacy.getAll().entrySet()) {
                        if (item.getKey().matches("-?[0-9]+_[0-9]+") && Boolean.TRUE.equals(item.getValue())) edit.putBoolean(item.getKey(), true);
                    }
                    edit.putBoolean("legacy_migrated", true).apply();
                }
            }
        }
        return prefs;
    }

    private static String key(long dialogId, int mid) {
        return dialogId + "_" + mid;
    }

    public static void markDeleted(int account, long dialogId, int mid) {
        if (mid <= 0 || dialogId == 0 || UserConfig.getInstance(account).getClientUserId() == 0
                || isSelfDeleted(account, dialogId, mid)) return;
        SharedPreferences prefs = getPrefs(account);
        String k = key(dialogId, mid);
        if (!prefs.getBoolean(k, false)) prefs.edit().putBoolean(k, true).apply();
        // Never look up by message ID alone: channel IDs overlap other dialogs.
    }

    public static boolean isDeleted(int account, long dialogId, int mid) {
        return mid > 0 && !isSelfDeleted(account, dialogId, mid)
                && getPrefs(account).getBoolean(key(dialogId, mid), false);
    }

    public static void markSelfDeleted(int account, long dialogId, ArrayList<Integer> mids) {
        if (mids == null || dialogId == 0) return;
        SharedPreferences.Editor edit = getPrefs(account).edit();
        for (Integer mid : mids) {
            if (mid != null && mid > 0) {
                edit.remove(key(dialogId, mid));
                edit.putBoolean("self_" + key(dialogId, mid), true);
            }
        }
        // Persistent and non-consuming: UI, controller, DB and server echo all
        // need the same decision. Telegram message IDs are not reused in a dialog.
        edit.apply();
    }

    public static boolean isSelfDeleted(int account, long dialogId, int mid) {
        return mid > 0 && getPrefs(account).getBoolean("self_" + key(dialogId, mid), false);
    }

    public static boolean isDeleted(MessageObject obj) {
        return obj != null && !isSelfDeleted(obj.currentAccount, obj.getDialogId(), obj.getId())
                && (obj.isDeletedByPeer || isDeleted(obj.currentAccount, obj.getDialogId(), obj.getId()));
    }

    public static boolean keepViewOnce(MessageObject obj) {
        try {
            if (!TenseiConfig.showDeletedMessages) return false;
            if (obj == null || obj.messageOwner == null || obj.isOut()) return false;
            TLRPC.MessageMedia media = MessageObject.getMedia(obj.messageOwner);
            return media != null && media.ttl_seconds == 0x7FFFFFFF;
        } catch (Throwable ignore) {
            return false;
        }
    }

    public static CharSequence attachDeletedIcon(CharSequence timeString) {
        if (timeString == null) return null;
        try {
            android.text.SpannableStringBuilder ssb = new android.text.SpannableStringBuilder();
            android.text.SpannableString iconSpanStr = new android.text.SpannableString("d ");
            org.telegram.ui.Components.ColoredImageSpan span = new org.telegram.ui.Components.ColoredImageSpan(
                    R.drawable.ic_tensei_dustbin, org.telegram.ui.Components.ColoredImageSpan.ALIGN_CENTER);
            span.setSize(AndroidUtilities.dp(11));
            span.setWidth(AndroidUtilities.dp(12));
            span.recolorDrawable = false;
            span.translate(0, AndroidUtilities.dp(-0.5f));
            iconSpanStr.setSpan(span, 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ssb.append(iconSpanStr);
            ssb.append(timeString);
            return ssb;
        } catch (Throwable t) {
            return timeString;
        }
    }
}
