package org.telegram.messenger;

import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;
import org.json.JSONArray;
import org.json.JSONObject;

import android.net.Uri;

import java.io.File;
import org.telegram.tgnet.tl.TL_keyboard;

import java.util.ArrayList;

/** Native OneGram Secretary. It uses the signed-in Telegram account directly. */
public final class TenseiSecretary implements NotificationCenter.NotificationCenterDelegate {
    private static final TenseiSecretary INSTANCE = new TenseiSecretary();
    private final boolean[] registered = new boolean[UserConfig.MAX_ACCOUNT_COUNT];
    private SharedPreferences prefs;

    private TenseiSecretary() {
    }

    public static void initialize() {
        INSTANCE.init();
    }

    public static void setEnabled(boolean enabled) {
        TenseiConfig.secretaryEnabled = enabled;
        TenseiConfig.save();
        INSTANCE.init();
    }

    private synchronized void init() {
        if (ApplicationLoader.applicationContext == null) return;
        prefs = ApplicationLoader.applicationContext.getSharedPreferences("tensei_secretary", 0);
        for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
            try {
                if (!UserConfig.getInstance(account).isClientActivated() || registered[account]) continue;
                NotificationCenter.getInstance(account).addObserver(this, NotificationCenter.didReceiveNewMessages);
                registered[account] = true;
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id != NotificationCenter.didReceiveNewMessages || !TenseiConfig.secretaryEnabled) return;
        if (args == null || args.length < 3 || Boolean.TRUE.equals(args[2])) return;
        if (!(args[1] instanceof ArrayList)) return;
        ArrayList<?> messages = (ArrayList<?>) args[1];
        for (Object value : messages) {
            if (!(value instanceof MessageObject)) continue;
            maybeReply(account, (MessageObject) value);
        }
    }

    private void maybeReply(int account, MessageObject message) {
        try {
            if (message.messageOwner == null || message.messageOwner.out
                    || message.messageOwner.action != null || message.getDialogId() <= 0) return;
            long dialogId = message.getDialogId();
            long now = System.currentTimeMillis();
            long last = prefs == null ? 0 : prefs.getLong(key(account, dialogId), 0);
            long cooldown = Math.max(1, TenseiConfig.secretaryCooldownHours) * 60L * 60L * 1000L;
            if (last > 0 && now - last < cooldown) return;
            String kind = TenseiConfig.secretaryContentType == null ? "text" : TenseiConfig.secretaryContentType.trim();
            String mediaPath = TenseiConfig.secretaryMediaPath == null ? "" : TenseiConfig.secretaryMediaPath.trim();
            String caption = TenseiConfig.secretaryCaption == null ? "" : TenseiConfig.secretaryCaption.trim();
            String text = TenseiConfig.secretaryMessage == null ? "" : TenseiConfig.secretaryMessage.trim();
            if ("photo".equals(kind)) {
                if (TextUtils.isEmpty(mediaPath)) return;
                final String path = mediaPath;
                final Uri uri = path.startsWith("content://") || path.startsWith("file://")
                        ? Uri.parse(path) : Uri.fromFile(new File(path));
                AndroidUtilities.runOnUIThread(() -> SendMessagesHelper.prepareSendingPhoto(
                        AccountInstance.getInstance(account), null, uri, dialogId, null, null, null,
                        caption, null, null, null, 0, null, true, 0, 0, null));
            } else if ("video".equals(kind)) {
                if (TextUtils.isEmpty(mediaPath)) return;
                final String path = mediaPath;
                AndroidUtilities.runOnUIThread(() -> SendMessagesHelper.prepareSendingVideo(
                        AccountInstance.getInstance(account), path, null, null, null, dialogId, null, null, null, null, null,
                        0, null, true, 0, 0, false, false, caption, null, 0, 0));
            } else {
                if (TextUtils.isEmpty(text)) return;
                TLRPC.TL_replyInlineMarkup markup = createMarkup();
                SendMessagesHelper.SendMessageParams params = SendMessagesHelper.SendMessageParams.of(text, dialogId);
                params.replyMarkup = markup;
                params.notify = true;
                SendMessagesHelper.getInstance(account).sendMessage(params);
            }
            if (prefs != null) prefs.edit().putLong(key(account, dialogId), now).apply();
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private static String key(int account, long dialogId) {
        return "welcome_" + account + "_" + dialogId;
    }

    private static TLRPC.TL_replyInlineMarkup createMarkup() {
        TLRPC.TL_replyInlineMarkup markup = new TLRPC.TL_replyInlineMarkup();
        try {
            JSONArray buttons = new JSONArray(TenseiConfig.secretaryButtonsJson == null ? "[]" : TenseiConfig.secretaryButtonsJson);
            for (int i = 0; i < buttons.length(); i++) {
                JSONObject item = buttons.optJSONObject(i);
                if (item != null) addButton(markup, item.optString("text"), item.optString("url"));
            }
        } catch (Exception ignored) {
            addButton(markup, TenseiConfig.secretaryButtonOneText, TenseiConfig.secretaryButtonOneUrl);
            addButton(markup, TenseiConfig.secretaryButtonTwoText, TenseiConfig.secretaryButtonTwoUrl);
        }
        return markup.rows.isEmpty() ? null : markup;
    }

    private static void addButton(TLRPC.TL_replyInlineMarkup markup, String rawText, String rawUrl) {
        String text = rawText == null ? "" : rawText.trim();
        String url = rawUrl == null ? "" : rawUrl.trim();
        if (TextUtils.isEmpty(text) || TextUtils.isEmpty(url)) return;
        if (!(url.startsWith("https://") || url.startsWith("http://") || url.startsWith("tg://"))) return;
        if (markup.rows.isEmpty()) markup.rows.add(new TL_keyboard.TL_keyboardInlineButtonRow());
        TL_keyboard.TL_keyboardInlineButton button = new TL_keyboard.TL_keyboardInlineButton();
        button.text = text;
        TL_keyboard.TL_inlineButtonTypeUrl type = new TL_keyboard.TL_inlineButtonTypeUrl();
        type.url = url;
        button.type = type;
        markup.rows.get(0).buttons.add(button);
    }
}
