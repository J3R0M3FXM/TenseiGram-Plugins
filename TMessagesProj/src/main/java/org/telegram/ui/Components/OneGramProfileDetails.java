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
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.ui.ActionBar.Theme;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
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
                inspectorRequested = initialInspectorData != null;
                historyExpanded = false;
            } else if (initialInspectorData != null) {
                inspectorData = initialInspectorData;
                inspectorRequested = true;
            }
            render();
            if ((chat != null || user != null) && !inspectorRequested) {
                inspectorRequested = true;
                InspectorCallback callback = data -> {
                    if (TextUtils.equals(boundKey, nextKey)) {
                        inspectorData = data;
                        render();
                    }
                };
                try {
                    if (user != null) {
                        requestUserInspector(account, user, callback);
                    } else {
                        requestInspector(account, chat, callback);
                    }
                } catch (Throwable error) {
                    FileLog.e(error);
                }
            }
        }

        private void render() {
            try {
                renderInternal();
            } catch (Throwable error) {
                FileLog.e(error);
                renderFailure();
            }
        }

        private void renderFailure() {
            removeAllViews();
            TextView title = rowLabel(getContext(), "Profile Details", Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), 17);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            addView(title, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(42)));
            addView(label(getContext(), "Details unavailable", Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), 14),
                    new LinearLayout.LayoutParams(-1, -2));
        }

        private void renderInternal() {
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
                if (chat.photo != null && chat.photo.photo_id != 0) {
                    photo = Long.toString(chat.photo.photo_id);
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
            if (user != null && inspectorData != null && !TextUtils.isEmpty(inspectorData.accountCreated)) {
                created = inspectorData.accountCreated;
            } else if (user != null && settings != null && !TextUtils.isEmpty(settings.registration_month)) {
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
            if (inspectorData != null) {
                for (Map.Entry<String, String> entry : inspectorData.extraRows.entrySet()) {
                    addRow(table, entry.getKey(), entry.getValue(), primary, secondary);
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

    private static void requestUserInspector(int account, TLRPC.User user, InspectorCallback callback) {
        if (user == null) return;
        InspectorData data = new InspectorData(account);
        AtomicInteger pending = new AtomicInteger(3);
        Runnable complete = () -> {
            if (pending.decrementAndGet() == 0) {
                AndroidUtilities.runOnUIThread(() -> callback.onResult(data));
            }
        };
        requestFullUser(account, user, data, complete);
        requestUserPhotos(account, user, data, complete);
        requestCommonChats(account, user, data, complete);
    }

    private static TLRPC.InputUser inputUser(int account, TLRPC.User user) {
        if (user == null) return null;
        return MessagesController.getInstance(account).getInputUser(user);
    }

    private static void requestFullUser(int account, TLRPC.User user, InspectorData data, Runnable complete) {
        TLRPC.InputUser input = inputUser(account, user);
        if (input == null) {
            complete.run();
            return;
        }
        TLRPC.TL_users_getFullUser request = new TLRPC.TL_users_getFullUser();
        request.id = input;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            try {
                if (response instanceof TLRPC.TL_users_userFull) {
                    TLRPC.TL_users_userFull result = (TLRPC.TL_users_userFull) response;
                    if (result.users != null) data.mergeUsers(result.users);
                    applyFullUser(result.full_user, data);
                } else if (error != null) {
                    data.put("Profile Request", readableError(error));
                }
            } catch (Throwable callbackError) {
                FileLog.e(callbackError);
                data.put("Profile Request", "Unavailable");
            } finally {
                complete.run();
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static void applyFullUser(TLRPC.UserFull full, InspectorData data) {
        if (full == null) return;
        data.put("Bio", full.about);
        data.put("Common Chats", full.common_chats_count > 0 ? full.common_chats_count : null);
        data.put("Personal Channel ID", full.personal_channel_id != 0 ? full.personal_channel_id : null);
        data.put("Gifts", full.stargifts_count > 0 ? full.stargifts_count : null);
        if (full.settings != null) {
            if (!TextUtils.isEmpty(full.settings.registration_month)) {
                data.accountCreated = formatRegistrationMonth(full.settings.registration_month);
            }
            data.put("Phone Country", full.settings.phone_country);
            if (full.settings.name_change_date > 0) data.put("Name Changed", formatTimestamp(full.settings.name_change_date));
            if (full.settings.photo_change_date > 0) data.put("Photo Changed", formatTimestamp(full.settings.photo_change_date));
        }
        if (full.birthday != null && full.birthday.day > 0 && full.birthday.month > 0) {
            String birthday = full.birthday.day + "." + full.birthday.month;
            if (full.birthday.year > 0) birthday += "." + full.birthday.year;
            data.put("Birthday", birthday);
        }
    }

    private static void requestUserPhotos(int account, TLRPC.User user, InspectorData data, Runnable complete) {
        TLRPC.InputUser input = inputUser(account, user);
        if (input == null) {
            complete.run();
            return;
        }
        TLRPC.TL_photos_getUserPhotos request = new TLRPC.TL_photos_getUserPhotos();
        request.user_id = input;
        request.offset = 0;
        request.max_id = 0;
        request.limit = 1;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            try {
                if (response instanceof TLRPC.photos_Photos) {
                    TLRPC.photos_Photos result = (TLRPC.photos_Photos) response;
                    int count = result.count > 0 ? result.count : result.photos == null ? 0 : result.photos.size();
                    data.put("Profile Photo Count", count);
                } else if (error != null) {
                    data.put("Profile Photo Count", readableError(error));
                }
            } catch (Throwable callbackError) {
                FileLog.e(callbackError);
                data.put("Profile Photo Count", "Unavailable");
            } finally {
                complete.run();
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static void requestCommonChats(int account, TLRPC.User user, InspectorData data, Runnable complete) {
        TLRPC.InputUser input = inputUser(account, user);
        if (input == null) {
            complete.run();
            return;
        }
        TLRPC.TL_messages_getCommonChats request = new TLRPC.TL_messages_getCommonChats();
        request.user_id = input;
        request.max_id = 0;
        request.limit = 15;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            try {
                if (response instanceof TLRPC.messages_Chats) {
                    TLRPC.messages_Chats result = (TLRPC.messages_Chats) response;
                    int count = result.count > 0 ? result.count : result.chats == null ? 0 : result.chats.size();
                    data.put("Common Chats", count);
                }
            } catch (Throwable callbackError) {
                FileLog.e(callbackError);
                data.put("Common Chats", "Unavailable");
            } finally {
                complete.run();
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static void requestInspector(int account, TLRPC.Chat chat, InspectorCallback callback) {
        if (chat == null) return;
        InspectorData data = new InspectorData(account);
        applyChatBase(chat, data);
        final boolean channel = ChatObject.isChannel(chat);
        // The inspector always has seven logical data sources. Ordinary groups
        // do not need the three channel-only calls below, so they complete those
        // slots immediately and still wait for every real request.
        AtomicInteger pending = new AtomicInteger(7);
        Runnable complete = () -> {
            if (pending.decrementAndGet() == 0) AndroidUtilities.runOnUIThread(() -> callback.onResult(data));
        };
        requestFullChat(account, chat, data, complete);
        requestHistory(account, chat, data, complete);
        requestSearchCounters(account, chat, data, complete);
        requestChatPhotoHistory(account, chat, data, complete);
        if (channel) {
            requestChannelParticipants(account, chat, new TLRPC.TL_channelParticipantsAdmins(), data, true, complete);
            requestChannelParticipants(account, chat, new TLRPC.TL_channelParticipantsRecent(), data, false, complete);
            requestAdminLog(account, chat, data, complete);
        } else {
            // messages.getFullChat already contains the member roster for ordinary groups.
            complete.run();
            complete.run();
            complete.run();
        }
    }

    private static void requestFullChat(int account, TLRPC.Chat chat, InspectorData data, Runnable complete) {
        if (ChatObject.isChannel(chat)) {
            TLRPC.TL_channels_getFullChannel request = new TLRPC.TL_channels_getFullChannel();
            request.channel = MessagesController.getInputChannel(chat);
            ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
                try {
                    if (response instanceof TLRPC.TL_messages_chatFull) {
                        TLRPC.TL_messages_chatFull result = (TLRPC.TL_messages_chatFull) response;
                        if (result.users != null) data.mergeUsers(result.users);
                        applyFullChat(chat, result.full_chat, data);
                    } else if (error != null) {
                        data.participantError = readableError(error);
                    }
                } catch (Throwable callbackError) {
                    FileLog.e(callbackError);
                    data.participantError = "Unavailable";
                } finally {
                    complete.run();
                }
            }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
        } else {
            TLRPC.TL_messages_getFullChat request = new TLRPC.TL_messages_getFullChat();
            request.chat_id = chat.id;
            ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
                try {
                    if (response instanceof TLRPC.TL_messages_chatFull) {
                        TLRPC.TL_messages_chatFull result = (TLRPC.TL_messages_chatFull) response;
                        if (result.users != null) data.mergeUsers(result.users);
                        applyFullChat(chat, result.full_chat, data);
                    } else if (error != null) {
                        data.participantError = readableError(error);
                    }
                } catch (Throwable callbackError) {
                    FileLog.e(callbackError);
                    data.participantError = "Unavailable";
                } finally {
                    complete.run();
                }
            }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
        }
    }

    private static void applyFullChat(TLRPC.Chat chat, TLRPC.ChatFull full, InspectorData data) {
        applyChatBase(chat, data);
        if (full == null) return;
        data.memberCount = full.participants_count > 0 ? full.participants_count : chat.participants_count;
        data.put("Description", full.about);
        data.put("Online Members", full.online_count > 0 ? full.online_count : null);
        data.put("Administrators Count", full.admins_count > 0 ? full.admins_count : null);
        data.put("Kicked Or Banned", full.kicked_count > 0 || full.banned_count > 0 ? full.kicked_count + " / " + full.banned_count : null);
        data.put("Pending Join Requests", full.requests_pending > 0 ? full.requests_pending : null);
        data.put("Linked Chat ID", full.linked_chat_id != 0 ? full.linked_chat_id : null);
        data.put("Slow Mode", full.slowmode_seconds > 0 ? full.slowmode_seconds + " Seconds" : null);
        data.put("Hidden Prehistory", full.hidden_prehistory ? "Yes" : "No");
        data.put("Participants Visible", full.can_view_participants ? "Yes" : "No");
        data.put("Statistics DC", full.stats_dc > 0 ? "DC" + full.stats_dc : null);
        data.put("Boosts Applied", full.boosts_applied > 0 ? full.boosts_applied : null);
        data.put("Pinned Message ID", full.pinned_msg_id > 0 ? full.pinned_msg_id : null);
        data.put("Migrated From Chat ID", full.migrated_from_chat_id != 0 ? full.migrated_from_chat_id : null);
        data.put("Auto Delete Period", full.ttl_period > 0 ? full.ttl_period + " Seconds" : null);
        if (full.location instanceof TLRPC.TL_channelLocation) {
            data.put("Location", ((TLRPC.TL_channelLocation) full.location).address);
        }
        if (full.participants != null && full.participants.participants != null) {
            appendGroupParticipants(full.participants.participants, data);
        }
    }

    private static void applyChatBase(TLRPC.Chat chat, InspectorData data) {
        if (chat == null) return;
        data.put("Bot API ID", ChatObject.isChannel(chat) ? "-100" + chat.id : "-" + chat.id);
        data.put("Access Hash", chat.access_hash != 0 ? chat.access_hash : null);
        data.put("Internal Link", chat.id != 0 ? "t.me/c/" + chat.id : null);
        data.put("Visibility", ChatObject.isPublic(chat) ? "Public" : "Private");
        data.put("Join Mode", chat.join_request ? "Admin Approval Required" : "Open Join");
        data.put("Write Access", chat.join_to_send ? "Members Only" : "Open");
        data.put("Author Signatures", chat.signatures ? "Enabled" : "Disabled");
        data.put("Content Protection", chat.noforwards ? "Enabled" : "Disabled");
        data.put("Boost Level", chat.level > 0 ? chat.level : null);
        data.put("Forum", chat.forum ? "Yes" : "No");
        data.put("Gigagroup", chat.gigagroup ? "Yes" : "No");
        if (chat.usernames != null && !chat.usernames.isEmpty()) {
            ArrayList<String> names = new ArrayList<>();
            for (TLRPC.TL_username username : chat.usernames) {
                if (username != null && !TextUtils.isEmpty(username.username)) {
                    names.add("@" + username.username + (username.active ? "" : " (Inactive)"));
                }
            }
            data.put("All Usernames", TextUtils.join(", ", names));
        }
        if (chat.restriction_reason != null && !chat.restriction_reason.isEmpty()) {
            ArrayList<String> reasons = new ArrayList<>();
            for (TLRPC.RestrictionReason reason : chat.restriction_reason) {
                if (reason != null) reasons.add(reason.platform + ": " + reason.text);
            }
            data.put("Restrictions", TextUtils.join("\n", reasons));
        }
        if (chat.photo != null) {
            data.put("Photo Data Center", chat.photo.dc_id > 0 ? "DC" + chat.photo.dc_id : null);
            data.put("Photo ID", chat.photo.photo_id != 0 ? chat.photo.photo_id : null);
            data.put("Animated Photo", chat.photo.has_video ? "Yes" : "No");
        }
    }

    private static void appendGroupParticipants(ArrayList<TLRPC.ChatParticipant> participants, InspectorData data) {
        ArrayList<String> roster = new ArrayList<>();
        for (TLRPC.ChatParticipant participant : participants) {
            if (participant == null) continue;
            long id = participant.user_id;
            if (participant instanceof TLRPC.TL_chatParticipantCreator) data.creatorId = id;
            if (participant instanceof TLRPC.TL_chatParticipantAdmin) data.groupAdmins.add(id);
            if (roster.size() < 20) {
                TLRPC.User user = data.findUser(id);
                String name = user == null ? Long.toString(id) : UserObject.getUserName(user);
                String role = participant instanceof TLRPC.TL_chatParticipantCreator ? "Creator" : participant instanceof TLRPC.TL_chatParticipantAdmin ? "Admin" : "Member";
                roster.add(name + " · " + role + (participant.date > 0 ? " · " + formatTimestamp(participant.date) : ""));
            }
        }
        data.put("Visible Members", participants.size());
        if (!roster.isEmpty()) data.put("Member Roster", TextUtils.join("\n", roster));
    }

    private static void requestChannelParticipants(int account, TLRPC.Chat chat, TLRPC.ChannelParticipantsFilter filter, InspectorData data, boolean admins, Runnable complete) {
        TLRPC.TL_channels_getParticipants request = new TLRPC.TL_channels_getParticipants();
        request.channel = MessagesController.getInputChannel(chat);
        request.filter = filter;
        request.offset = 0;
        request.limit = admins ? 100 : 200;
        request.hash = 0;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            try {
                if (response instanceof TLRPC.TL_channels_channelParticipants) {
                    TLRPC.TL_channels_channelParticipants result = (TLRPC.TL_channels_channelParticipants) response;
                    if (result.users != null) data.mergeUsers(result.users);
                    if (admins) {
                        data.admins = new ArrayList<>();
                        if (result.participants != null) {
                            for (TLRPC.ChannelParticipant participant : result.participants) {
                                if (participant != null) data.admins.add(participant);
                            }
                        }
                        ArrayList<String> adminList = new ArrayList<>();
                        for (TLRPC.ChannelParticipant participant : data.admins) {
                            long participantId = participant.peer != null ? participant.peer.user_id : participant.user_id;
                            TLRPC.User participantUser = data.findUser(participantId);
                            String participantName = participantUser == null ? Long.toString(participantId) : UserObject.getUserName(participantUser);
                            String role = participant instanceof TLRPC.TL_channelParticipantCreator ? "Creator" : "Admin";
                            if (!TextUtils.isEmpty(participant.rank)) role += " · " + participant.rank;
                            adminList.add(participantName + " · " + role);
                            if (participant instanceof TLRPC.TL_channelParticipantCreator) {
                                data.creatorId = participantId;
                            }
                        }
                        data.put("Admin List", TextUtils.join("\n", adminList));
                        if (data.creatorId == 0 && chat.creator) {
                            data.creatorId = UserConfig.getInstance(account).getClientUserId();
                        }
                    } else if (result.participants != null) {
                        ArrayList<String> recent = new ArrayList<>();
                        for (TLRPC.ChannelParticipant participant : result.participants) {
                            if (participant == null) continue;
                            if (recent.size() >= 20) break;
                            long id = participant.peer != null ? participant.peer.user_id : participant.user_id;
                            TLRPC.User user = data.findUser(id);
                            String name = user == null ? Long.toString(id) : UserObject.getUserName(user);
                            recent.add(name + (participant.date > 0 ? " · " + formatTimestamp(participant.date) : ""));
                        }
                        data.put("Recent Joiners", TextUtils.join("\n", recent));
                        data.put("Visible Members", result.count);
                    }
                } else if (error != null && data.participantError.isEmpty()) {
                    data.participantError = readableError(error);
                }
            } catch (Throwable callbackError) {
                FileLog.e(callbackError);
                if (data.participantError.isEmpty()) data.participantError = "Unavailable";
            } finally {
                complete.run();
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static void requestAdminLog(int account, TLRPC.Chat chat, InspectorData data, Runnable complete) {
        TLRPC.TL_channels_getAdminLog log = new TLRPC.TL_channels_getAdminLog();
        log.channel = MessagesController.getInputChannel(chat);
        log.q = "";
        log.limit = 100;
        ConnectionsManager.getInstance(account).sendRequest(log, (response, error) -> {
            try {
                if (response instanceof TLRPC.TL_channels_adminLogResults) {
                    TLRPC.TL_channels_adminLogResults result = (TLRPC.TL_channels_adminLogResults) response;
                    if (result.users != null) data.mergeUsers(result.users);
                    if (result.events != null) {
                        data.events = new ArrayList<>();
                        for (TLRPC.TL_channelAdminLogEvent event : result.events) {
                            if (event != null) data.events.add(event);
                        }
                        if (!data.events.isEmpty()) data.firstEventDate = data.events.get(data.events.size() - 1).date;
                        ArrayList<String> details = new ArrayList<>();
                        for (TLRPC.TL_channelAdminLogEvent event : data.events) {
                            if (details.size() >= 12) break;
                            TLRPC.User actor = data.findUser(event.user_id);
                            String actorName = actor == null ? Long.toString(event.user_id) : UserObject.getUserName(actor);
                            String action = event.action == null ? "Event" : event.action.getClass().getSimpleName()
                                    .replace("TL_channelAdminLogEventAction", "");
                            details.add(action + " · " + actorName + (event.date > 0 ? " · " + formatTimestamp(event.date) : ""));
                        }
                        data.put("Recent Admin Events", TextUtils.join("\n", details));
                    }
                } else if (error != null) {
                    data.adminLogError = readableError(error);
                }
            } catch (Throwable callbackError) {
                FileLog.e(callbackError);
                data.adminLogError = "Unavailable";
            } finally {
                complete.run();
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static void requestHistory(int account, TLRPC.Chat chat, InspectorData data, Runnable complete) {
        TLRPC.InputPeer peer = inputPeer(chat);
        if (peer == null) {
            complete.run();
            return;
        }
        TLRPC.TL_messages_getHistory newest = new TLRPC.TL_messages_getHistory();
        newest.peer = peer;
        newest.offset_id = 0;
        newest.add_offset = 0;
        newest.limit = 1;
        newest.max_id = 0;
        newest.min_id = 0;
        newest.hash = 0;
        ConnectionsManager.getInstance(account).sendRequest(newest, (response, error) -> {
            boolean waitingForOldest = false;
            try {
                if (response instanceof TLRPC.messages_Messages) {
                    TLRPC.messages_Messages result = (TLRPC.messages_Messages) response;
                    int messageCount = result.count > 0 ? result.count : result.messages == null ? 0 : result.messages.size();
                    data.put("Message Count", messageCount);
                    if (result.messages != null && !result.messages.isEmpty()) {
                        TLRPC.Message message = result.messages.get(0);
                        if (message != null) {
                            data.lastMessageId = message.id;
                            data.lastMessageDate = message.date;
                            data.put("Last Message", "ID " + message.id + (message.date > 0 ? " · " + formatTimestamp(message.date) : ""));
                        }
                    }
                    if (data.lastMessageId > 0) {
                        TLRPC.TL_messages_getHistory oldest = new TLRPC.TL_messages_getHistory();
                        oldest.peer = inputPeer(chat);
                        oldest.offset_id = 1;
                        oldest.add_offset = -1;
                        oldest.limit = 1;
                        oldest.max_id = 0;
                        oldest.min_id = 0;
                        oldest.hash = 0;
                        waitingForOldest = true;
                        ConnectionsManager.getInstance(account).sendRequest(oldest, (response2, error2) -> {
                            try {
                                if (response2 instanceof TLRPC.messages_Messages) {
                                    TLRPC.messages_Messages result2 = (TLRPC.messages_Messages) response2;
                                    if (result2.messages != null && !result2.messages.isEmpty()) {
                                        TLRPC.Message message = result2.messages.get(0);
                                        if (message != null) {
                                            data.firstMessageId = message.id;
                                            data.firstMessageDate = message.date;
                                            data.put("First Message", "ID " + message.id + (message.date > 0 ? " · " + formatTimestamp(message.date) : ""));
                                        }
                                    }
                                }
                            } catch (Throwable callbackError) {
                                FileLog.e(callbackError);
                            } finally {
                                complete.run();
                            }
                        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
                    }
                }
            } catch (Throwable callbackError) {
                FileLog.e(callbackError);
                data.put("Message Count", "Unavailable");
            } finally {
                if (!waitingForOldest) complete.run();
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static void requestSearchCounters(int account, TLRPC.Chat chat, InspectorData data, Runnable complete) {
        TLRPC.InputPeer peer = inputPeer(chat);
        if (peer == null) {
            complete.run();
            return;
        }
        TLRPC.TL_messages_getSearchCounters request = new TLRPC.TL_messages_getSearchCounters();
        request.peer = peer;
        request.filters.add(new TLRPC.TL_inputMessagesFilterPhotos());
        request.filters.add(new TLRPC.TL_inputMessagesFilterVideo());
        request.filters.add(new TLRPC.TL_inputMessagesFilterRoundVideo());
        request.filters.add(new TLRPC.TL_inputMessagesFilterGif());
        request.filters.add(new TLRPC.TL_inputMessagesFilterDocument());
        request.filters.add(new TLRPC.TL_inputMessagesFilterMusic());
        request.filters.add(new TLRPC.TL_inputMessagesFilterVoice());
        request.filters.add(new TLRPC.TL_inputMessagesFilterRoundVoice());
        request.filters.add(new TLRPC.TL_inputMessagesFilterUrl());
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            try {
                if (response instanceof Vector) {
                    ArrayList<String> values = new ArrayList<>();
                    Vector<?> vector = (Vector<?>) response;
                    if (vector.objects != null) {
                        for (Object object : vector.objects) {
                            if (object instanceof TLRPC.TL_messages_searchCounter) {
                                TLRPC.TL_messages_searchCounter counter = (TLRPC.TL_messages_searchCounter) object;
                                String type = counterLabel(counter.filter);
                                values.add(type + " " + (counter.inexact ? "≥" : "") + counter.count);
                            }
                        }
                    }
                    if (!values.isEmpty()) data.put("Message And Media Counts", TextUtils.join(" · ", values));
                } else if (error != null) {
                    data.put("Message And Media Counts", readableError(error));
                }
            } catch (Throwable callbackError) {
                FileLog.e(callbackError);
                data.put("Message And Media Counts", "Unavailable");
            } finally {
                complete.run();
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static String counterLabel(TLRPC.MessagesFilter filter) {
        if (filter instanceof TLRPC.TL_inputMessagesFilterPhotos) return "Photos";
        if (filter instanceof TLRPC.TL_inputMessagesFilterVideo) return "Videos";
        if (filter instanceof TLRPC.TL_inputMessagesFilterRoundVideo) return "Round Videos";
        if (filter instanceof TLRPC.TL_inputMessagesFilterGif) return "GIFs";
        if (filter instanceof TLRPC.TL_inputMessagesFilterDocument) return "Files";
        if (filter instanceof TLRPC.TL_inputMessagesFilterMusic) return "Music";
        if (filter instanceof TLRPC.TL_inputMessagesFilterVoice) return "Voice Messages";
        if (filter instanceof TLRPC.TL_inputMessagesFilterRoundVoice) return "Round Voice";
        if (filter instanceof TLRPC.TL_inputMessagesFilterUrl) return "Links";
        return filter == null ? "Messages" : filter.getClass().getSimpleName().replace("TL_inputMessagesFilter", "");
    }

    private static void requestChatPhotoHistory(int account, TLRPC.Chat chat, InspectorData data, Runnable complete) {
        TLRPC.InputPeer peer = inputPeer(chat);
        if (peer == null) {
            complete.run();
            return;
        }
        TLRPC.TL_messages_search request = new TLRPC.TL_messages_search();
        request.peer = peer;
        request.q = "";
        request.filter = new TLRPC.TL_inputMessagesFilterChatPhotos();
        request.offset_id = 0;
        request.add_offset = 0;
        request.limit = 100;
        request.max_id = 0;
        request.min_id = 0;
        request.min_date = 0;
        request.max_date = 0;
        request.hash = 0;
        ConnectionsManager.getInstance(account).sendRequest(request, (response, error) -> {
            try {
                if (response instanceof TLRPC.messages_Messages) {
                    TLRPC.messages_Messages result = (TLRPC.messages_Messages) response;
                    int count = result.count > 0 ? result.count : result.messages == null ? 0 : result.messages.size();
                    data.put("Chat Photo Changes", count);
                } else if (error != null) {
                    data.put("Chat Photo Changes", readableError(error));
                }
            } catch (Throwable callbackError) {
                FileLog.e(callbackError);
                data.put("Chat Photo Changes", "Unavailable");
            } finally {
                complete.run();
            }
        }, ConnectionsManager.RequestFlagFailOnServerErrorsExceptFloodWait);
    }

    private static TLRPC.InputPeer inputPeer(TLRPC.Chat chat) {
        if (chat == null) return null;
        if (ChatObject.isChannel(chat)) {
            TLRPC.TL_inputPeerChannel peer = new TLRPC.TL_inputPeerChannel();
            peer.channel_id = chat.id;
            peer.access_hash = chat.access_hash;
            return peer;
        }
        TLRPC.TL_inputPeerChat peer = new TLRPC.TL_inputPeerChat();
        peer.chat_id = chat.id;
        return peer;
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
        int lastMessageId;
        int lastMessageDate;
        int firstMessageId;
        int firstMessageDate;
        String accountCreated = "";
        ArrayList<TLRPC.ChannelParticipant> admins = new ArrayList<>();
        ArrayList<Long> groupAdmins = new ArrayList<>();
        ArrayList<TLRPC.User> users = new ArrayList<>();
        ArrayList<TLRPC.TL_channelAdminLogEvent> events = new ArrayList<>();
        LinkedHashMap<String, String> extraRows = new LinkedHashMap<>();
        String participantError = "";
        String adminLogError = "";

        InspectorData(int account) {
            this.account = account;
        }

        synchronized void put(String key, Object value) {
            if (value != null && !TextUtils.isEmpty(String.valueOf(value))) extraRows.put(key, String.valueOf(value));
        }

        synchronized void mergeUsers(ArrayList<TLRPC.User> incoming) {
            if (incoming == null) return;
            for (TLRPC.User user : incoming) {
                if (user == null) continue;
                boolean found = false;
                for (TLRPC.User existing : users) {
                    if (existing.id == user.id) {
                        found = true;
                        break;
                    }
                }
                if (!found) users.add(user);
                MessagesController.getInstance(account).putUser(user, false);
            }
        }

        private synchronized TLRPC.User findUser(long id) {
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
                if (participant == null) continue;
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
        row.setGravity(Gravity.TOP);
        row.setPadding(0, AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4));
        TextView left = label(table.getContext(), key, secondary, 14);
        TextView right = label(table.getContext(), value == null ? "Unavailable" : value, primary, 15);
        left.setGravity(Gravity.LEFT | Gravity.TOP);
        right.setGravity(Gravity.RIGHT | Gravity.TOP);
        right.setMaxLines(8);
        right.setEllipsize(TextUtils.TruncateAt.END);
        right.setTextIsSelectable(true);
        row.addView(left, new LinearLayout.LayoutParams(0, -2, 0.42f));
        row.addView(right, new LinearLayout.LayoutParams(0, -2, 0.58f));
        table.addView(row);
    }
}
