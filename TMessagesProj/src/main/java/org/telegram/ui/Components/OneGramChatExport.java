package org.telegram.ui.Components;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import org.telegram.messenger.ConnectionsManager;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Small, bounded JSON history export used by the profile overflow menu. */
public final class OneGramChatExport {
    public static final int REQUEST_CODE = 7391;
    private static Pending pending;
    private OneGramChatExport() { }

    public static void launch(Activity activity, int account, long dialogId) {
        if (activity == null || dialogId == 0) return;
        pending = new Pending(account, dialogId);
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "OneGram_Chat_" + Math.abs(dialogId) + ".json");
        activity.startActivityForResult(intent, REQUEST_CODE);
    }

    public static boolean onActivityResult(Activity activity, int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_CODE || pending == null) return false;
        Pending request = pending;
        pending = null;
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        Uri destination = data.getData();
        TLRPC.TL_messages_getHistory history = new TLRPC.TL_messages_getHistory();
        history.peer = MessagesController.getInstance(request.account).getInputPeer(request.dialogId);
        history.limit = 100;
        history.max_id = 0;
        history.min_id = 0;
        ConnectionsManager.getInstance(request.account).sendRequest(history, (response, error) -> {
            if (!(response instanceof TLRPC.messages_Messages)) {
                show(activity, "Could Not Export Chat History");
                return;
            }
            TLRPC.messages_Messages messages = (TLRPC.messages_Messages) response;
            String json = toJson(request.dialogId, messages.messages);
            try (OutputStream out = activity.getContentResolver().openOutputStream(destination)) {
                if (out == null) throw new Exception("No output stream");
                out.write(json.getBytes(StandardCharsets.UTF_8));
                out.flush();
                show(activity, "Chat History Exported");
            } catch (Exception e) {
                show(activity, "Could Not Write Export");
            }
        });
        return true;
    }

    private static String toJson(long dialogId, java.util.ArrayList<TLRPC.Message> messages) {
        StringBuilder out = new StringBuilder(Math.min(1024 * 1024, 128 + messages.size() * 180));
        out.append("{\"dialog_id\":").append(dialogId).append(",\"messages\":[");
        for (int i = 0; i < messages.size(); i++) {
            if (i > 0) out.append(',');
            TLRPC.Message message = messages.get(i);
            out.append("{\"id\":").append(message.id)
                .append(",\"date\":").append(message.date)
                .append(",\"text\":\"").append(escape(message.message)).append("\"}");
        }
        return out.append("]}").toString();
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t");
    }

    private static void show(Activity activity, String text) {
        activity.runOnUiThread(() -> Toast.makeText(activity, text, Toast.LENGTH_SHORT).show());
    }

    private static final class Pending {
        final int account; final long dialogId;
        Pending(int account, long dialogId) { this.account = account; this.dialogId = dialogId; }
    }
}
