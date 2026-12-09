package org.telegram.messenger;

import android.widget.Toast;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import java.io.File;
import java.util.ArrayList;

/** Native copies for accessible restricted messages; never silently replace media with its caption. */
public class TenseiForwardCopy {
    public static boolean isRestricted(MessageObject mo) { return mo != null && mo.messageOwner != null && mo.messageOwner.noforwards; }
    public static boolean isSourceRestricted(int account, MessageObject mo) {
        return isRestricted(mo) || mo != null && MessagesController.getInstance(account).isPeerNoForwards(mo.getDialogId());
    }
    public static boolean hasRestricted(int account, ArrayList<MessageObject> messages) {
        if (!TenseiConfig.allowForward || messages == null) return false;
        for (MessageObject mo : messages) if (isSourceRestricted(account, mo)) return true;
        return false;
    }
    public static ArrayList<MessageObject> splitRestricted(int account, ArrayList<MessageObject> messages) {
        if (!hasRestricted(account, messages)) return messages;
        ArrayList<MessageObject> result = new ArrayList<>();
        for (MessageObject mo : messages) if (!isSourceRestricted(account, mo)) result.add(mo);
        return result;
    }
    public static void copyRestricted(int account, ArrayList<MessageObject> messages, long peer, boolean notify, int scheduleDate) {
        SendMessagesHelper.SendMessageParams options = new SendMessagesHelper.SendMessageParams();
        options.peer = peer; options.notify = notify; options.scheduleDate = scheduleDate;
        copyRestricted(account, messages, options, false);
    }
    public static void copyRestricted(int account, ArrayList<MessageObject> messages, SendMessagesHelper.SendMessageParams options, boolean hideCaption) {
        if (messages == null || !TenseiConfig.allowForward) return;
        for (MessageObject mo : messages) {
            try {
                if (!copyOne(account, mo, options, hideCaption)) notice("Download The Full Media First, Then Forward It Again");
            } catch (Exception error) { notice("Unable To Prepare This Message For Forwarding"); }
        }
    }
    private static void notice(String text) { AndroidUtilities.runOnUIThread(() -> Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_LONG).show()); }
    private static void applyOptions(SendMessagesHelper.SendMessageParams p, SendMessagesHelper.SendMessageParams options) {
        p.replyToTopMsg = options.replyToTopMsg; p.scheduleRepeatPeriod = options.scheduleRepeatPeriod;
        p.payStars = options.payStars; p.monoForumPeer = options.monoForumPeer; p.suggestionParams = options.suggestionParams;
    }
    private static boolean copyOne(int account, MessageObject mo, SendMessagesHelper.SendMessageParams options, boolean hideCaption) throws Exception {
        if (mo == null || mo.messageOwner == null || mo.isSecretMedia() || mo.isVoiceOnce() || mo.isRoundOnce()
                || mo.needDrawBluredPreview() || mo.type == MessageObject.TYPE_PAID_MEDIA) return false;
        TLRPC.MessageMedia media = MessageObject.getMedia(mo.messageOwner);
        String caption = hideCaption ? null : mo.caption == null ? mo.messageOwner.message : mo.caption.toString();
        ArrayList<TLRPC.MessageEntity> entities = hideCaption ? null : mo.messageOwner.entities;
        SendMessagesHelper.SendMessageParams p;
        if (media instanceof TLRPC.TL_messageMediaDocument) {
            if (!(media.document instanceof TLRPC.TL_document) || mo.isSticker() || mo.isAnimatedSticker()) return false;
            if (!OneGramDownloads.complete(account, mo)) return false;
            File path = OneGramDownloads.file(account, mo);
            SerializedData out = new SerializedData(media.document.getObjectSize());
            media.document.serializeToStream(out);
            SerializedData in = new SerializedData(out.toByteArray());
            TLRPC.TL_document fresh = (TLRPC.TL_document) TLRPC.Document.TLdeserialize(in, in.readInt32(true), true);
            out.cleanup(); in.cleanup();
            // Zero access hash selects Telegram's normal upload path. Source metadata stays untouched.
            fresh.id = 0; fresh.access_hash = 0; fresh.file_reference = new byte[0]; fresh.dc_id = 0;
            p = SendMessagesHelper.SendMessageParams.of(fresh, null, path.getAbsolutePath(), options.peer, null, options.replyToTopMsg,
                    caption, entities, null, null, options.notify, options.scheduleDate, options.scheduleRepeatPeriod, 0, mo, null, false);
        } else if (media instanceof TLRPC.TL_messageMediaPhoto && media.photo instanceof TLRPC.TL_photo) {
            // Keep source context so an expired photo reference can be refreshed by FileRefController.
            File path = OneGramDownloads.complete(account, mo) ? OneGramDownloads.file(account, mo) : null;
            p = SendMessagesHelper.SendMessageParams.of((TLRPC.TL_photo) media.photo, path == null ? null : path.getAbsolutePath(), options.peer,
                    null, options.replyToTopMsg, caption, entities, null, null, options.notify, options.scheduleDate, options.scheduleRepeatPeriod, 0, mo, false);
        } else if (media == null || media instanceof TLRPC.TL_messageMediaEmpty || media instanceof TLRPC.TL_messageMediaWebPage) {
            String text = mo.messageOwner.message;
            if (text == null || text.isEmpty()) return false;
            TLRPC.WebPage web = media instanceof TLRPC.TL_messageMediaWebPage ? media.webpage : null;
            p = SendMessagesHelper.SendMessageParams.of(text, options.peer, null, options.replyToTopMsg, web, web != null,
                    mo.messageOwner.entities, null, null, options.notify, options.scheduleDate, options.scheduleRepeatPeriod, null, false);
        } else return false;
        if (media instanceof TLRPC.TL_messageMediaDocument) {
            p.params = new java.util.HashMap<>();
            p.params.put("onegram_keep_source", "1");
        }
        applyOptions(p, options);
        SendMessagesHelper.getInstance(account).sendMessage(p);
        return true;
    }
}
