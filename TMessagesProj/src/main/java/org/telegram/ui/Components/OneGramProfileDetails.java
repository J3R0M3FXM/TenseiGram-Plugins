package org.telegram.ui.Components;

import android.app.AlertDialog;
import android.content.Context;
import android.text.TextUtils;
import org.telegram.tgnet.TLRPC;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

/** Displays Telegram-exposed identity data and a local, account-scoped change history. */
public final class OneGramProfileDetails {
    private static final String PREFS = "onegram_profile_history";
    private static final int MAX_ENTRIES = 8;
    private OneGramProfileDetails() { }

    public static void show(Context context, TLRPC.User user, TLRPC.Chat chat) {
        if (context == null || (user == null && chat == null)) return;
        String key = user != null ? "user_" + user.id : "chat_" + chat.id;
        String name;
        String username = "Not available";
        String phone = "Not available (hidden or not supplied by Telegram)";
        String id;
        String kind;
        String photo = "Not available";
        if (user != null) {
            name = org.telegram.messenger.UserObject.getUserName(user);
            id = Long.toString(user.id);
            kind = "User";
            if (!TextUtils.isEmpty(user.username)) username = "@" + user.username;
            if (!TextUtils.isEmpty(user.phone)) phone = user.phone;
            if (user.photo != null && user.photo.photo_id != 0) photo = Long.toString(user.photo.photo_id);
        } else {
            name = chat.title;
            id = Long.toString(chat.id);
            kind = org.telegram.messenger.ChatObject.isChannel(chat) ? "Channel" : "Group";
            if (!TextUtils.isEmpty(chat.username)) username = "@" + chat.username;
            if (chat.photo != null && chat.photo.photo_small != null && chat.photo.photo_small.volume_id != 0) photo = Long.toString(chat.photo.photo_small.volume_id);
        }
        String now = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault()).format(new Date());
        String snapshot = now + " - " + name + " | " + username + " | Photo " + photo;
        if (user != null && !"Not available (hidden or not supplied by Telegram)".equals(phone)) snapshot += " | " + phone;
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String old = prefs.getString(key, "");
        if (!snapshot.equals(old.isEmpty() ? "" : old.substring(0, old.indexOf('\n') < 0 ? old.length() : old.indexOf('\n')))) {
            String history = snapshot + (old.isEmpty() ? "" : "\n" + old);
            String[] lines = history.split("\\n");
            StringBuilder bounded = new StringBuilder();
            for (int i = 0; i < Math.min(MAX_ENTRIES, lines.length); i++) {
                if (i > 0) bounded.append('\n');
                bounded.append(lines[i]);
            }
            prefs.edit().putString(key, bounded.toString()).apply();
            old = bounded.toString();
        }
        StringBuilder text = new StringBuilder();
        text.append("Type: ").append(kind).append('\n');
        text.append("Name: ").append(name).append('\n');
        text.append("Phone: ").append(phone).append('\n');
        text.append("Username: ").append(username).append('\n');
        text.append("User/Chat ID: ").append(id).append('\n');
        text.append("Created: Unavailable from Telegram API\n");
        text.append("Created By: Unavailable from Telegram API\n\n");
        text.append("Observed Change History (this device)\n").append(old.isEmpty() ? "No observations yet" : old);
        new AlertDialog.Builder(context).setTitle("Profile Details").setMessage(text.toString()).setPositiveButton("Close", null).show();
    }
}
