package org.telegram.ui;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.TreeMap;
import org.telegram.SQLite.SQLiteCursor;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;

/** Local view of Telegram's explicit forwarding metadata. No extra message archive. */
final class ForwardLog {
    static final int MENU_ID = 81237;
    interface Jump { void open(int messageId); }

    static boolean eligible(TLRPC.Chat chat) {
        return chat != null && !ChatObject.isNotInChat(chat)
                && !ChatObject.isChannelAndNotMegaGroup(chat) && !ChatObject.isMonoForum(chat);
    }

    private static String key(long owner, long dialog) {
        return "onegram_forward_alerts_" + owner + "_" + dialog;
    }

    private static final class Entry {
        final int id, date;
        final long poster, origin;
        final boolean linked;
        Entry(int id, TLRPC.Message message) {
            this.id = id;
            date = message.date;
            // getSenderId() can substitute the original author. Use only the destination sender.
            poster = MessageObject.getPeerId(message.from_id);
            TLRPC.MessageFwdHeader header = message.fwd_from;
            origin = MessageObject.getPeerId(header.from_id);
            linked = poster < 0 && header.channel_post != 0
                    && poster == MessageObject.getPeerId(header.saved_from_peer);
        }
    }

    private static Entry read(int id, TLRPC.Message msg, long dialog) {
        if (id <= 0 || msg == null || msg.out || msg.action != null
                || !MessageObject.isForwardedMessage(msg)
                || MessageObject.getPeerId(msg.peer_id) != dialog) return null;
        return new Entry(id, msg);
    }

    private static String clean(String name) {
        if (name == null) return "";
        return name.replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Zl}\\p{Zp}]", " ").trim();
    }

    private static String peer(MessagesController controller, long id) {
        if (id == 0) return "Not shown";
        if (id > 0) {
            TLRPC.User user = controller.getUser(id);
            String name = user == null ? "" : clean(UserObject.getUserName(user));
            return (name.isEmpty() ? "User" : name) + " · " + id;
        }
        TLRPC.Chat chat = controller.getChat(-id);
        String title = chat == null ? "" : clean(chat.title);
        return (title.isEmpty() ? "Group or channel" : title) + " · " + (-id);
    }

    private static String poster(MessagesController controller, Entry entry) {
        if (entry.linked) return "Linked channel post · " + peer(controller, entry.poster);
        if (entry.poster == 0) return "Poster not shown";
        if (entry.poster < 0) return "Posted as " + peer(controller, entry.poster);
        return "Posted by " + peer(controller, entry.poster);
    }

    static void incoming(ChatActivity host, long dialog, List<MessageObject> messages) {
        long owner = host.getUserConfig().getClientUserId();
        if (owner == 0 || !eligible(host.getCurrentChat())
                || !MessagesController.getNotificationsSettings(host.getCurrentAccount())
                    .getBoolean(key(owner, dialog), false)) return;
        int count = 0;
        Entry latest = null;
        for (MessageObject item : messages) {
            Entry entry = read(item.getId(), item.messageOwner, dialog);
            if (entry == null) continue;
            count++;
            latest = entry;
        }
        if (latest != null) {
            BulletinFactory.of(host).createSimpleBulletin(R.raw.chats_infotip,
                    count == 1 ? "Incoming forward" : count + " incoming forwards",
                    poster(host.getMessagesController(), latest)).show();
        }
    }

    static void show(ChatActivity host, long dialog, Jump jump) {
        long owner = host.getUserConfig().getClientUserId();
        if (owner == 0 || dialog >= 0 || !eligible(host.getCurrentChat())) return;
        MessagesStorage storage = host.getMessagesStorage();
        storage.getStorageQueue().postRunnable(() -> {
            TreeMap<Integer, Entry> entries = new TreeMap<>();
            SQLiteCursor cursor = null;
            boolean failed = false;
            try {
                cursor = storage.getDatabase().queryFinalized(
                        "SELECT mid, data FROM messages_v2 WHERE uid = ? AND mid > 0 ORDER BY mid DESC LIMIT 500", dialog);
                while (cursor.next()) {
                    NativeByteBuffer data = cursor.byteBufferValue(1);
                    if (data == null) continue;
                    try {
                        TLRPC.Message msg = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                        Entry entry = read(cursor.intValue(0), msg, dialog);
                        if (entry != null) entries.put(entry.id, entry);
                    } finally {
                        data.reuse();
                    }
                }
            } catch (Exception error) {
                FileLog.e(error);
                failed = true;
            } finally {
                if (cursor != null) cursor.dispose();
            }
            final boolean limited = failed;
            AndroidUtilities.runOnUIThread(() -> {
                if (host.isFinished || host.isPaused() || host.getContext() == null
                        || owner != host.getUserConfig().getClientUserId() || host.getDialogId() != dialog
                        || !eligible(host.getCurrentChat())) return;
                for (MessageObject item : host.messages) {
                    if (item == null || item.getDialogId() != dialog) continue;
                    Entry entry = read(item.getId(), item.messageOwner, dialog);
                    if (item.deleted || entry == null) entries.remove(item.getId());
                    else entries.put(entry.id, entry);
                }
                display(host, owner, dialog, jump, entries, limited);
            });
        });
    }

    private static void display(ChatActivity host, long owner, long dialog, Jump jump,
                                TreeMap<Integer, Entry> entries, boolean limited) {
        SharedPreferences prefs = MessagesController.getNotificationsSettings(host.getCurrentAccount());
        String setting = key(owner, dialog);
        boolean alerts = prefs.getBoolean(setting, false);
        LinearLayout list = new LinearLayout(host.getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(20);
        list.setPadding(pad, 0, pad, 0);
        DateFormat time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        MessagesController controller = host.getMessagesController();
        ArrayList<View> rows = new ArrayList<>();
        for (Entry entry : entries.descendingMap().values()) {
            if (rows.size() == 50) break;
            TextView row = new TextView(host.getContext());
            row.setTextSize(15);
            row.setTextColor(host.getThemedColor(Theme.key_dialogTextBlack));
            row.setPadding(0, pad / 2, 0, pad / 2);
            row.setText(poster(controller, entry) + "\nOriginal sender · " + peer(controller, entry.origin)
                    + "\n" + time.format(new Date(entry.date * 1000L)) + "   ›");
            row.setTag(entry.id);
            rows.add(row);
            list.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        String summary = limited ? "Cache unavailable. Showing loaded messages only."
                : "Up to 50 incoming forwards from loaded messages and the latest 500 cached messages.";
        if (rows.isEmpty()) summary += "\nNo incoming forwards found.";
        else summary += "\nTap an entry to open it. The poster may not be the first forwarder.";
        AlertDialog dialogView = new AlertDialog.Builder(host.getContext(), host.getResourceProvider())
                .setTitle("Forward log")
                .setMessage(summary + "\nAlerts appear only while this group is open.")
                .setView(list)
                .setNegativeButton("Close", null)
                .setPositiveButton(alerts ? "Turn alerts off" : "Turn alerts on", (d, which) -> {
                    if (owner == host.getUserConfig().getClientUserId())
                        prefs.edit().putBoolean(setting, !alerts).apply();
                }).create();
        for (View row : rows) row.setOnClickListener(v -> {
            dialogView.dismiss();
            if (owner == host.getUserConfig().getClientUserId() && host.getDialogId() == dialog)
                jump.open((Integer) v.getTag());
        });
        host.showDialog(dialogView);
    }
}
