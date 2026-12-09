package org.telegram.ui.Components;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.view.Window;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import java.util.ArrayList;
import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/** Displays Telegram-exposed identity data and a local, account-scoped change history. */
public final class OneGramProfileDetails {
    private static final String PREFS = "onegram_profile_history";
    private static final int MAX_ENTRIES = 8;
    private OneGramProfileDetails() { }

    public static void show(Context context, TLRPC.User user, TLRPC.Chat chat) {
        show(context, user, chat, null, false);
    }

    public static void show(Context context, TLRPC.User user, TLRPC.Chat chat, TLRPC.PeerSettings settings) {
        show(context, user, chat, settings, false);
    }

    public static void showChannelInspector(Context context, TLRPC.Chat chat) {
        showChannelInspector(context, UserConfig.selectedAccount, chat);
    }

    public static void showChannelInspector(Context context, int account, TLRPC.Chat chat) {
        if (context == null || chat == null) return;
        if (!org.telegram.messenger.ChatObject.isChannel(chat)) {
            showGroupInspector(context, account, chat);
            return;
        }
        InspectorData data = new InspectorData();
        data.account = account;
        AtomicInteger pending = new AtomicInteger(2);
        Runnable complete = () -> {
            if (pending.decrementAndGet() == 0) {
                AndroidUtilities.runOnUIThread(() -> show(context, null, chat, null, true, data));
            }
        };
        TLRPC.TL_channels_getParticipants participants = new TLRPC.TL_channels_getParticipants();
        participants.channel = MessagesController.getInputChannel(chat);
        participants.filter = new TLRPC.TL_channelParticipantsAdmins();
        participants.offset = 0;
        participants.limit = 100;
        ConnectionsManager.getInstance(account).sendRequest(participants, (response, error) -> {
            if (response instanceof TLRPC.TL_channels_channelParticipants) {
                TLRPC.TL_channels_channelParticipants result = (TLRPC.TL_channels_channelParticipants) response;
                data.memberCount = result.count;
                data.admins = result.participants;
                data.users = result.users;
                for (TLRPC.ChannelParticipant participant : result.participants) {
                    if (participant instanceof TLRPC.TL_channelParticipantCreator) {
                        data.creatorId = participant.peer != null ? participant.peer.user_id : participant.user_id;
                        break;
                    }
                }
            } else if (error != null) {
                data.participantError = readableError(error);
            }
            complete.run();
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
        TLRPC.TL_channels_getAdminLog log = new TLRPC.TL_channels_getAdminLog();
        log.channel = MessagesController.getInputChannel(chat);
        log.q = "";
        log.limit = 100;
        ConnectionsManager.getInstance(account).sendRequest(log, (response, error) -> {
            if (response instanceof TLRPC.TL_channels_adminLogResults) {
                data.events = ((TLRPC.TL_channels_adminLogResults) response).events;
                if (!data.events.isEmpty()) {
                    data.firstEventDate = data.events.get(data.events.size() - 1).date;
                }
            } else if (error != null) {
                data.adminLogError = readableError(error);
            }
            complete.run();
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static void showGroupInspector(Context context, int account, TLRPC.Chat chat) {
        InspectorData data = new InspectorData();
        data.account = account;
        TLRPC.TL_messages_getFullChat request = new TLRPC.TL_messages_getFullChat();
        request.chat_id = chat.id;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            if (response instanceof TLRPC.TL_messages_chatFull) {
                TLRPC.TL_messages_chatFull result = (TLRPC.TL_messages_chatFull) response;
                data.users = result.users;
                if (result.full_chat != null) {
                    data.memberCount = result.full_chat.participants_count;
                    if (result.full_chat.participants != null) {
                        for (TLRPC.ChatParticipant participant : result.full_chat.participants.participants) {
                            if (participant instanceof TLRPC.TL_chatParticipantCreator) {
                                data.creatorId = participant.user_id;
                            } else if (participant instanceof TLRPC.TL_chatParticipantAdmin) {
                                data.groupAdmins.add(participant.user_id);
                            }
                        }
                    }
                }
            } else if (error != null) {
                data.participantError = readableError(error);
            }
            AndroidUtilities.runOnUIThread(() -> show(context, null, chat, null, true, data));
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static String readableError(TLRPC.TL_error error) {
        if (error == null || TextUtils.isEmpty(error.text)) return "Request Failed";
        String value = error.text.replace('_', ' ');
        if ("CHAT ADMIN REQUIRED".equals(value)) return "Admin Access Required";
        if ("CHANNEL PRIVATE".equals(value)) return "Private Chat Access Required";
        if ("CHAT NOT MODIFIED".equals(value)) return "No New Data";
        return value.substring(0, 1).toUpperCase(Locale.US) + value.substring(1).toLowerCase(Locale.US);
    }

    private static void show(Context context, TLRPC.User user, TLRPC.Chat chat, TLRPC.PeerSettings settings, boolean inspector) {
        show(context, user, chat, settings, inspector, null);
    }

    private static void show(Context context, TLRPC.User user, TLRPC.Chat chat, TLRPC.PeerSettings settings, boolean inspector, InspectorData inspectorData) {
        if (context == null || (user == null && chat == null)) return;
        String key = user != null ? "user_" + user.id : "chat_" + chat.id;
        String name;
        String username = "Unavailable";
        String phone = "Unavailable";
        String id;
        String kind;
        String photo = "Unavailable";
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
            kind = org.telegram.messenger.ChatObject.isChannel(chat) ? (chat.megagroup ? "Supergroup" : "Channel") : "Group";
            if (!TextUtils.isEmpty(chat.username)) username = "@" + chat.username;
            if (chat.photo != null && chat.photo.photo_small != null && chat.photo.photo_small.volume_id != 0) photo = Long.toString(chat.photo.photo_small.volume_id);
        }
        String now = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault()).format(new Date());
        String snapshot = now + " - " + name + " | " + username + " | Photo " + photo;
        if (user != null && !"Unavailable".equals(phone)) snapshot += " | " + phone;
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
        int primary = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        int secondary = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
        int card = Theme.getColor(Theme.key_windowBackgroundWhite);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(4), AndroidUtilities.dp(20), AndroidUtilities.dp(4));
        LinearLayout stored = card(context, card);
        TextView storedValue = rowLabel(context, "Profile Data  ›", primary, 16);
        stored.addView(storedValue, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(42)));
        root.addView(stored, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(62)));

        LinearLayout table = card(context, card);
        addRow(table, "Name", name, primary, secondary);
        addRow(table, "Phone Number", phone, primary, secondary);
        addRow(table, "Username", username, primary, secondary);
        addRow(table, user != null ? "User ID" : "Chat ID", id, primary, secondary);
        String created;
        if (user != null && settings != null && !TextUtils.isEmpty(settings.registration_month)) {
            created = formatRegistrationMonth(settings.registration_month);
        } else if (chat != null && chat.date > 0) {
            created = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()).format(new Date(chat.date * 1000L));
        } else {
            created = "Unavailable";
        }
        addRow(table, "Account Created", created, primary, secondary);
        addRow(table, "Profile Photo ID", photo, primary, secondary);
        if (user != null && settings != null) {
            addRow(table, "Phone Country", TextUtils.isEmpty(settings.phone_country) ? "Unavailable" : settings.phone_country, primary, secondary);
            addRow(table, "Name Changed", formatTimestamp(settings.name_change_date), primary, secondary);
            addRow(table, "Photo Changed", formatTimestamp(settings.photo_change_date), primary, secondary);
        }
        if (inspector && chat != null) {
            addRow(table, "Type", kind, primary, secondary);
            int count = inspectorData != null && inspectorData.memberCount > 0 ? inspectorData.memberCount : chat.participants_count;
            String members = count > 0 ? Integer.toString(count)
                : inspectorData != null && !inspectorData.participantError.isEmpty() ? inspectorData.participantError : "Unavailable";
            addRow(table, "Members", members, primary, secondary);
            addRow(table, "Public Username", username, primary, secondary);
            addRow(table, "Verified", chat.verified ? "Yes" : "No", primary, secondary);
            addRow(table, "Scam or Fake", chat.scam || chat.fake ? "Yes" : "No", primary, secondary);
            addRow(table, "Admin Access", chat.admin_rights != null || chat.creator ? "Yes" : "No", primary, secondary);
            if (inspectorData != null) {
                addRow(table, "Creator", inspectorData.creatorName(), primary, secondary);
                addRow(table, "Administrators", inspectorData.adminSummary(context), primary, secondary);
                String adminLog = inspectorData.events.isEmpty()
                    ? (inspectorData.adminLogError.isEmpty() ? "Unavailable" : inspectorData.adminLogError)
                    : inspectorData.events.size() + " Recent Events";
                addRow(table, "Admin Log", adminLog, primary, secondary);
                if (inspectorData.firstEventDate > 0) {
                    addRow(table, "Earliest Loaded Event", formatTimestamp(inspectorData.firstEventDate), primary, secondary);
                }
            }
        }
        root.addView(table, new LinearLayout.LayoutParams(-1, -2));

        TextView historyTitle = label(context, "Change History", accent, 14);
        historyTitle.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(18), 0, AndroidUtilities.dp(7));
        root.addView(historyTitle, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(48)));
        TextView history = label(context, old.isEmpty() ? "No Observations Yet" : old, secondary, 13);
        history.setGravity(Gravity.TOP);
        history.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(14));
        root.addView(history, new LinearLayout.LayoutParams(-1, -2));

        stored.setOnClickListener(v -> {
            boolean show = history.getVisibility() != View.VISIBLE;
            history.setVisibility(show ? View.VISIBLE : View.GONE);
            historyTitle.setVisibility(show ? View.VISIBLE : View.GONE);
            storedValue.setText(show ? "Profile Data  ⌃" : "Profile Data  ›");
        });
        history.setVisibility(View.GONE);
        historyTitle.setVisibility(View.GONE);
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        String inspectorTitle = chat != null && org.telegram.messenger.ChatObject.isChannel(chat) ? "Channel Inspector" : "Group Inspector";
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle(inspector ? inspectorTitle : "Profile Details").setView(scroll).setPositiveButton("Close", null).create();
        dialog.setOnShowListener(ignored -> {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setLayout(Math.min(AndroidUtilities.dp(430), (int) (AndroidUtilities.displaySize.x * 0.92f)), -2);
            }
        });
        dialog.show();
    }

    private static String formatRegistrationMonth(String value) {
        try {
            String[] parts = value.split("-");
            if (parts.length == 2) {
                int month = Integer.parseInt(parts[1]);
                String[] names = {"", "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"};
                if (month > 0 && month < names.length) return names[month] + " " + parts[0];
            }
        } catch (Exception ignored) { }
        return value;
    }

    private static String formatTimestamp(int timestamp) {
        return timestamp > 0 ? DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()).format(new Date(timestamp * 1000L)) : "Unavailable";
    }

    private static final class InspectorData {
        int account;
        int memberCount;
        long creatorId;
        int firstEventDate;
        ArrayList<TLRPC.ChannelParticipant> admins = new ArrayList<>();
        ArrayList<Long> groupAdmins = new ArrayList<>();
        ArrayList<TLRPC.User> users = new ArrayList<>();
        ArrayList<TLRPC.TL_channelAdminLogEvent> events = new ArrayList<>();
        String participantError = "";
        String adminLogError = "";

        private TLRPC.User findUser(long id) {
            TLRPC.User user = MessagesController.getInstance(account).getUser(id);
            if (user == null) {
                for (TLRPC.User candidate : users) if (candidate.id == id) return candidate;
            }
            return user;
        }

        String creatorName() {
            if (creatorId == 0) return "Unavailable";
            TLRPC.User user = findUser(creatorId);
            return user == null ? Long.toString(creatorId) : org.telegram.messenger.UserObject.getUserName(user);
        }

        String adminSummary(Context context) {
            if (admins.isEmpty() && groupAdmins.isEmpty()) {
                return participantError.isEmpty() ? "Unavailable" : participantError;
            }
            ArrayList<String> names = new ArrayList<>();
            for (TLRPC.ChannelParticipant participant : admins) {
                long id = participant.peer == null ? 0 : participant.peer.user_id;
                TLRPC.User user = findUser(id);
                if (user != null) names.add(org.telegram.messenger.UserObject.getUserName(user));
            }
            for (Long id : groupAdmins) {
                TLRPC.User user = findUser(id);
                if (user != null) names.add(org.telegram.messenger.UserObject.getUserName(user));
            }
            int count = admins.size() + groupAdmins.size();
            return names.isEmpty() ? Integer.toString(count) : TextUtils.join(", ", names);
        }
    }

    private static TextView label(Context context, String text, int color, float size) {
        TextView view = new TextView(context);
        view.setText(text); view.setTextColor(color); view.setTextSize(size);
        view.setFontFeatureSettings("kern");
        return view;
    }
    private static TextView rowLabel(Context context, String text, int color, float size) {
        TextView view = label(context, text, color, size);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }
    private static LinearLayout card(Context context, int color) {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        GradientDrawable background = new GradientDrawable();
        background.setColor(color); background.setCornerRadius(AndroidUtilities.dp(18));
        view.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = AndroidUtilities.dp(7);
        view.setLayoutParams(params);
        return view;
    }
    private static void addRow(LinearLayout table, String key, String value, int primary, int secondary) {
        LinearLayout row = new LinearLayout(table.getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView left = label(table.getContext(), key, secondary, 14);
        TextView right = label(table.getContext(), value, primary, 15);
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        row.addView(left, new LinearLayout.LayoutParams(0, AndroidUtilities.dp(46), 1));
        row.addView(right, new LinearLayout.LayoutParams(0, AndroidUtilities.dp(46), 1));
        table.addView(row);
    }
}
