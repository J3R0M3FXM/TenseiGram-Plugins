package org.telegram.ui.Components;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/** One unified profile card for identity data, chat inspection data, and local change history. */
public final class OneGramProfileDetails {
    private static final String PREFS = "onegram_profile_history";
    private static final int MAX_ENTRIES = 8;

    private OneGramProfileDetails() { }

    /** Creates the inline card shown in a profile. It is intentionally not an overflow-menu action. */
    public static ProfileCardView createInlineCard(Context context, int account, TLRPC.User user, TLRPC.Chat chat, TLRPC.PeerSettings settings) {
        ProfileCardView card = new ProfileCardView(context);
        card.bind(account, user, chat, settings, null);
        return card;
    }

    public static void show(Context context, TLRPC.User user, TLRPC.Chat chat) {
        show(context, user, chat, null, null);
    }

    public static void show(Context context, TLRPC.User user, TLRPC.Chat chat, TLRPC.PeerSettings settings) {
        show(context, user, chat, settings, null);
    }

    /** Kept for compatibility with older plugin calls; the UI remains one Profile Details card. */
    public static void showChannelInspector(Context context, TLRPC.Chat chat) {
        showChannelInspector(context, UserConfig.selectedAccount, chat);
    }

    /** Kept for compatibility with older plugin calls; Details and Inspector are no longer separate screens. */
    public static void showChannelInspector(Context context, int account, TLRPC.Chat chat) {
        if (context == null || chat == null) return;
        requestInspector(account, chat, data -> show(context, null, chat, null, data));
    }

    private static void show(Context context, TLRPC.User user, TLRPC.Chat chat, TLRPC.PeerSettings settings, InspectorData inspectorData) {
        if (context == null || (user == null && chat == null)) return;
        ProfileCardView card = new ProfileCardView(context);
        card.bind(UserConfig.selectedAccount, user, chat, settings, inspectorData);
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.addView(card, new ScrollView.LayoutParams(-1, -2));
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("Profile Details")
                .setView(scroll)
                .setPositiveButton("Close", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setLayout(Math.min(AndroidUtilities.dp(430), (int) (AndroidUtilities.displaySize.x * 0.92f)), -2);
            }
        });
        dialog.show();
    }

    /** Inline card used by ProfileActivity. */
    public static final class ProfileCardView extends LinearLayout {
        private int account;
        private TLRPC.User user;
        private TLRPC.Chat chat;
        private TLRPC.PeerSettings settings;
        private InspectorData inspectorData;
        private String boundKey;
        private boolean inspectorRequested;
        private boolean historyExpanded;

        public ProfileCardView(Context context) {
            super(context);
            setOrientation(VERTICAL);
            setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
            GradientDrawable background = new GradientDrawable();
            background.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            background.setCornerRadius(AndroidUtilities.dp(18));
            setBackground(background);
        }

        public void bind(int account, TLRPC.User user, TLRPC.Chat chat, TLRPC.PeerSettings settings) {
            bind(account, user, chat, settings, null);
        }

        private void bind(int account, TLRPC.User user, TLRPC.Chat chat, TLRPC.PeerSettings settings, InspectorData initialInspectorData) {
            String nextKey = user != null ? "user_" + user.id : chat != null ? "chat_" + chat.id : "";
            boolean changed = !TextUtils.equals(boundKey, nextKey);
            this.account = account;
            this.user = user;
            this.chat = chat;
            this.settings = settings;
            if (changed) {
                boundKey = nextKey;
                inspectorData = initialInspectorData;
                inspectorRequested = initialInspectorData != null || chat == null;
                historyExpanded = false;
            } else if (initialInspectorData != null) {
                inspectorData = initialInspectorData;
                inspectorRequested = true;
            }
            render();
            if (chat != null && !inspectorRequested) {
                inspectorRequested = true;
                requestInspector(account, chat, data -> {
                    if (TextUtils.equals(boundKey, nextKey)) {
                        inspectorData = data;
                        render();
                    }
                });
            }
        }

        private void render() {
            removeAllViews();
            if (user == null && chat == null) return;
            int primary = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
            int secondary = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
            int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
            String name = user != null ? UserObject.getUserName(user) : chat.title;
            String username = "Unavailable";
            String phone = "Unavailable";
            String id = user != null ? Long.toString(user.id) : Long.toString(chat.id);
            String photo = "Unavailable";
            String kind = "User";
            if (user != null) {
                if (!TextUtils.isEmpty(user.username)) username = "@" + user.username;
                if (!TextUtils.isEmpty(user.phone)) phone = user.phone;
                if (user.photo != null && user.photo.photo_id != 0) photo = Long.toString(user.photo.photo_id);
            } else {
                kind = ChatObject.isChannel(chat) ? (chat.megagroup ? "Supergroup" : "Channel") : "Group";
                if (!TextUtils.isEmpty(chat.username)) username = "@" + chat.username;
                if (chat.photo != null && chat.photo.photo_small != null && chat.photo.photo_small.volume_id != 0) {
                    photo = Long.toString(chat.photo.photo_small.volume_id);
                }
            }

            TextView title = rowLabel(getContext(), "Profile Details", primary, 17);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            addView(title, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(42)));

            LinearLayout table = new LinearLayout(getContext());
            table.setOrientation(VERTICAL);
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
            addRow(table, user != null ? "Account Created" : "Created", created, primary, secondary);
            addRow(table, "Profile Photo ID", photo, primary, secondary);
            if (user != null && settings != null) {
                addRow(table, "Phone Country", TextUtils.isEmpty(settings.phone_country) ? "Unavailable" : settings.phone_country, primary, secondary);
                addRow(table, "Name Changed", formatTimestamp(settings.name_change_date), primary, secondary);
                addRow(table, "Photo Changed", formatTimestamp(settings.photo_change_date), primary, secondary);
            }
            if (chat != null) {
                addRow(table, "Type", kind, primary, secondary);
                String members;
                if (chat.participants_count > 0) {
                    members = Integer.toString(chat.participants_count);
                } else if (inspectorData != null && inspectorData.memberCount > 0) {
                    members = Integer.toString(inspectorData.memberCount);
                } else if (inspectorData != null && !inspectorData.participantError.isEmpty()) {
                    members = inspectorData.participantError;
                } else {
                    members = inspectorData == null ? "Loading…" : "Unavailable";
                }
                addRow(table, "Members", members, primary, secondary);
                addRow(table, "Public Username", username, primary, secondary);
                addRow(table, "Verified", chat.verified ? "Yes" : "No", primary, secondary);
                addRow(table, "Scam Or Fake", chat.scam || chat.fake ? "Yes" : "No", primary, secondary);
                addRow(table, "Admin Access", chat.admin_rights != null || chat.creator ? "Yes" : "No", primary, secondary);
                String creator = inspectorData == null ? (chat.creator ? "You" : "Loading…") : inspectorData.creatorName();
                addRow(table, "Creator", creator, primary, secondary);
                String administrators = inspectorData == null ? "Loading…" : inspectorData.adminSummary();
                addRow(table, "Administrators", administrators, primary, secondary);
                String adminLog = inspectorData == null ? "Loading…" : inspectorData.adminLogSummary();
                addRow(table, "Admin Log", adminLog, primary, secondary);
                if (inspectorData != null && inspectorData.firstEventDate > 0) {
                    addRow(table, "Earliest Loaded Event", formatTimestamp(inspectorData.firstEventDate), primary, secondary);
                }
            }
            addView(table, new LinearLayout.LayoutParams(-1, -2));

            String key = boundKey == null ? "" : boundKey;
            String snapshot = snapshot(name, username, phone, photo);
            String old = updateHistory(getContext(), key, snapshot);
            TextView historyTitle = rowLabel(getContext(), historyExpanded ? "Change History  ⌃" : "Change History  ›", accent, 14);
            historyTitle.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(12), 0, AndroidUtilities.dp(4));
            addView(historyTitle, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(40)));
            TextView history = label(getContext(), old.isEmpty() ? "No Observations Yet" : old, secondary, 13);
            history.setGravity(Gravity.TOP);
            history.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(6), AndroidUtilities.dp(4), AndroidUtilities.dp(4));
            history.setVisibility(historyExpanded ? VISIBLE : GONE);
            addView(history, new LinearLayout.LayoutParams(-1, -2));
            historyTitle.setOnClickListener(v -> {
                historyExpanded = !historyExpanded;
                render();
            });
        }

        private String snapshot(String name, String username, String phone, String photo) {
            String now = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault()).format(new Date());
            String value = now + " - " + name + " | " + username + " | Photo " + photo;
            if (user != null && !"Unavailable".equals(phone)) value += " | " + phone;
            return value;
        }
    }

    private interface InspectorCallback {
        void onResult(InspectorData data);
    }

    private static void requestInspector(int account, TLRPC.Chat chat, InspectorCallback callback) {
        if (chat == null) return;
        if (!ChatObject.isChannel(chat)) {
            InspectorData data = new InspectorData(account);
            TLRPC.TL_messages_getFullChat request = new TLRPC.TL_messages_getFullChat();
            request.chat_id = chat.id;
            ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
                if (response instanceof TLRPC.TL_messages_chatFull) {
                    TLRPC.TL_messages_chatFull result = (TLRPC.TL_messages_chatFull) response;
                    if (result.users != null) data.users = result.users;
                    if (result.full_chat != null) {
                        data.memberCount = chat.participants_count > 0 ? chat.participants_count : result.full_chat.participants_count;
                        if (result.full_chat.participants != null && result.full_chat.participants.participants != null) {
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
                AndroidUtilities.runOnUIThread(() -> callback.onResult(data));
            }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
            return;
        }

        InspectorData data = new InspectorData(account);
        AtomicInteger pending = new AtomicInteger(2);
        Runnable complete = () -> {
            if (pending.decrementAndGet() == 0) AndroidUtilities.runOnUIThread(() -> callback.onResult(data));
        };
        TLRPC.TL_channels_getParticipants participants = new TLRPC.TL_channels_getParticipants();
        participants.channel = MessagesController.getInputChannel(chat);
        participants.filter = new TLRPC.TL_channelParticipantsAdmins();
        participants.offset = 0;
        participants.limit = 100;
        ConnectionsManager.getInstance(account).sendRequest(participants, (response, error) -> {
            if (response instanceof TLRPC.TL_channels_channelParticipants) {
                TLRPC.TL_channels_channelParticipants result = (TLRPC.TL_channels_channelParticipants) response;
                data.memberCount = chat.participants_count > 0 ? chat.participants_count : result.count;
                if (result.participants != null) data.admins = result.participants;
                if (result.users != null) data.users = result.users;
                if (result.participants != null) {
                    for (TLRPC.ChannelParticipant participant : result.participants) {
                        if (participant instanceof TLRPC.TL_channelParticipantCreator) {
                            data.creatorId = participant.peer != null ? participant.peer.user_id : participant.user_id;
                            break;
                        }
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
                TLRPC.TL_channels_adminLogResults result = (TLRPC.TL_channels_adminLogResults) response;
                if (result.events != null) {
                    data.events = result.events;
                    if (!data.events.isEmpty()) data.firstEventDate = data.events.get(data.events.size() - 1).date;
                }
            } else if (error != null) {
                data.adminLogError = readableError(error);
            }
            complete.run();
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

    private static String updateHistory(Context context, String key, String snapshot) {
        if (TextUtils.isEmpty(key)) return "";
        android.content.SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String old = prefs.getString(key, "");
        String first = old.isEmpty() ? "" : old.substring(0, old.indexOf('\n') < 0 ? old.length() : old.indexOf('\n'));
        if (!snapshot.equals(first)) {
            String history = snapshot + (old.isEmpty() ? "" : "\n" + old);
            String[] lines = history.split("\\n");
            StringBuilder bounded = new StringBuilder();
            for (int i = 0; i < Math.min(MAX_ENTRIES, lines.length); i++) {
                if (i > 0) bounded.append('\n');
                bounded.append(lines[i]);
            }
            old = bounded.toString();
            prefs.edit().putString(key, old).apply();
        }
        return old;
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
        final int account;
        int memberCount;
        long creatorId;
        int firstEventDate;
        ArrayList<TLRPC.ChannelParticipant> admins = new ArrayList<>();
        ArrayList<Long> groupAdmins = new ArrayList<>();
        ArrayList<TLRPC.User> users = new ArrayList<>();
        ArrayList<TLRPC.TL_channelAdminLogEvent> events = new ArrayList<>();
        String participantError = "";
        String adminLogError = "";

        InspectorData(int account) {
            this.account = account;
        }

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
            return user == null ? Long.toString(creatorId) : UserObject.getUserName(user);
        }

        String adminSummary() {
            if (admins.isEmpty() && groupAdmins.isEmpty()) return participantError.isEmpty() ? "Unavailable" : participantError;
            ArrayList<String> names = new ArrayList<>();
            for (TLRPC.ChannelParticipant participant : admins) {
                long id = participant.peer == null ? participant.user_id : participant.peer.user_id;
                TLRPC.User user = findUser(id);
                if (user != null) names.add(UserObject.getUserName(user));
            }
            for (Long id : groupAdmins) {
                TLRPC.User user = findUser(id);
                if (user != null) names.add(UserObject.getUserName(user));
            }
            int count = admins.size() + groupAdmins.size();
            return names.isEmpty() ? Integer.toString(count) : TextUtils.join(", ", names);
        }

        String adminLogSummary() {
            return events.isEmpty() ? (adminLogError.isEmpty() ? "Unavailable" : adminLogError) : events.size() + " Recent Events";
        }
    }

    private static TextView label(Context context, String text, int color, float size) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setFontFeatureSettings("kern");
        return view;
    }

    private static TextView rowLabel(Context context, String text, int color, float size) {
        TextView view = label(context, text, color, size);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private static void addRow(LinearLayout table, String key, String value, int primary, int secondary) {
        LinearLayout row = new LinearLayout(table.getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView left = label(table.getContext(), key, secondary, 14);
        TextView right = label(table.getContext(), value == null ? "Unavailable" : value, primary, 15);
        right.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        right.setMaxLines(3);
        right.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(left, new LinearLayout.LayoutParams(0, AndroidUtilities.dp(44), 0.42f));
        row.addView(right, new LinearLayout.LayoutParams(0, AndroidUtilities.dp(44), 0.58f));
        table.addView(row);
    }
}
