package org.telegram.messenger;

import android.content.Context;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import java.io.File;
import java.util.*;

/** Native download controls. Documents use Telegram's inventory; explicit photos add bounded metadata. */
public final class OneGramDownloads {
    private static final HashMap<String, ArrayList<MessageObject>> PHOTOS = new HashMap<>();
    private static final HashSet<String> COMPLETED_PHOTOS = new HashSet<>();
    private static final LinkedHashSet<String> CANCELLED = new LinkedHashSet<>();
    private static final LinkedHashSet<String> PAUSED = new LinkedHashSet<>();
    private static String scope(int account) { return account + "_" + UserConfig.getInstance(account).getClientUserId(); }
    private static String key(int account, MessageObject m) { return scope(account) + "_" + m.getDialogId() + "_" + m.getId(); }
    private static ArrayList<MessageObject> photos(int account) {
        String scope = scope(account);
        if (PHOTOS.containsKey(scope)) return PHOTOS.get(scope);
        ArrayList<MessageObject> list = new ArrayList<>();
        try {
            String json = ApplicationLoader.applicationContext.getSharedPreferences("onegram_download_photos", Context.MODE_PRIVATE).getString(scope, "[]");
            if (json.length() <= 1048576) {
                JSONArray entries = new JSONArray(json);
                for (int i = 0; i < Math.min(128, entries.length()); i++) {
                    JSONObject entry = entries.getJSONObject(i);
                    byte[] bytes = Base64.decode(entry.getString("message"), Base64.NO_WRAP);
                    if (bytes.length > 131072) continue;
                    SerializedData data = new SerializedData(bytes);
                    TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false); data.cleanup();
                    if (message != null) {
                        MessageObject object = new MessageObject(account, message, false, true); list.add(object);
                        if (entry.optBoolean("complete", false)) COMPLETED_PHOTOS.add(key(account, object));
                    }
                }
            }
        } catch (Exception ignored) { }
        PHOTOS.keySet().removeIf(old -> old.startsWith(account + "_") && !old.equals(scope));
        COMPLETED_PHOTOS.removeIf(old -> old.startsWith(account + "_") && !old.startsWith(scope + "_"));
        PHOTOS.put(scope, list); return list;
    }
    private static void persistPhotos(int account) {
        JSONArray entries = new JSONArray(); int total = 2;
        for (MessageObject m : photos(account)) {
            if (entries.length() >= 128) break;
            if (m.messageOwner.getObjectSize() > 131072) continue;
            SerializedData data = new SerializedData(m.messageOwner.getObjectSize());
            m.messageOwner.serializeToStream(data);
            String encoded = Base64.encodeToString(data.toByteArray(), Base64.NO_WRAP); data.cleanup();
            if (total + encoded.length() + 40 > 1048576) break;
            try { entries.put(new JSONObject().put("message", encoded).put("complete", COMPLETED_PHOTOS.contains(key(account, m)))); }
            catch (Exception ignored) { continue; }
            total += encoded.length() + 40;
        }
        // One bounded record for each current account slot; never reuse an old user's inventory.
        android.content.SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences("onegram_download_photos", Context.MODE_PRIVATE);
        android.content.SharedPreferences.Editor edit = prefs.edit();
        for (String old : prefs.getAll().keySet()) if (old.startsWith(account + "_") && !old.equals(scope(account))) edit.remove(old);
        edit.putString(scope(account), entries.toString()).apply();
        HashSet<String> keep = new HashSet<>();for(MessageObject m:photos(account))keep.add(key(account,m));
        COMPLETED_PHOTOS.removeIf(old -> old.startsWith(scope(account)+"_") && !keep.contains(old));
    }
    public static TLRPC.PhotoSize photoSize(MessageObject m) {
        TLRPC.MessageMedia media = MessageObject.getMedia(m.messageOwner);
        return media == null || media.photo == null ? null : FileLoader.getClosestPhotoSizeWithSize(media.photo.sizes, AndroidUtilities.getPhotoSize(true), false, null, true);
    }
    public static File file(int account, MessageObject m) {
        if (m.messageOwner.attachPath != null && !m.messageOwner.attachPath.isEmpty()) {
            File f = new File(m.messageOwner.attachPath); if (f.isFile()) return f;
        }
        File f = FileLoader.getInstance(account).getPathToMessage(m.messageOwner);
        if (f != null && f.isFile()) return f;
        return FileLoader.getInstance(account).getPathToMessage(m.messageOwner, true, true);
    }
    public static boolean complete(int account, MessageObject m) {
        File f = file(account, m);
        return f != null && f.isFile() && f.length() > 0 && (m.getDocument() == null || m.getDocument().size <= 0 || f.length() == m.getDocument().size);
    }
    public static String fileName(MessageObject m) {
        return m.getDocument() != null ? FileLoader.getAttachFileName(m.getDocument()) : FileLoader.getAttachFileName(photoSize(m));
    }
    public static boolean loading(int account, MessageObject m) { return FileLoader.getInstance(account).isLoadingFile(fileName(m)); }
    public static boolean cancelled(int account, MessageObject m) { return CANCELLED.contains(key(account, m)); }
    public static boolean paused(int account, MessageObject m) { return PAUSED.contains(key(account, m)); }
    public static ArrayList<MessageObject> list(int account) {
        LinkedHashMap<String, MessageObject> result = new LinkedHashMap<>();
        DownloadController dc = DownloadController.getInstance(account);
        for (MessageObject m : dc.downloadingFiles) if (m != null && m.getDocument() != null) result.put(key(account, m), m);
        for (MessageObject m : photos(account)) result.put(key(account, m), m);
        for (MessageObject m : dc.recentDownloadingFiles) if (m != null && m.getDocument() != null) result.put(key(account, m), m);
        return new ArrayList<>(result.values());
    }
    public static boolean pending(int account, MessageObject m) {
        if (complete(account, m)) return false;
        if (m.getDocument() == null) return !COMPLETED_PHOTOS.contains(key(account, m));
        for (MessageObject p : DownloadController.getInstance(account).downloadingFiles) if (key(account, p).equals(key(account, m))) return true;
        return false;
    }
    public static void markComplete(int account, MessageObject m) {
        PAUSED.remove(key(account,m));
        if (m.getDocument() == null && COMPLETED_PHOTOS.add(key(account, m))) persistPhotos(account);
    }
    public static void track(int account, MessageObject m) {
        CANCELLED.remove(key(account,m)); PAUSED.remove(key(account,m));
        if (m.getDocument() != null) {
            boolean known = false;
            for (MessageObject item : list(account)) if (key(account, item).equals(key(account, m))) known = true;
            if (!known) {
                m.putInDownloadsStore = true;
                DownloadController.getInstance(account).startDownloadFile(m.getDocument(), m);
                if (complete(account,m)) DownloadController.getInstance(account).onDownloadComplete(m);
            }
        } else {
            ArrayList<MessageObject> list = photos(account); boolean known = false;
            for (MessageObject item : list) if (key(account, item).equals(key(account, m))) known = true;
            if (!known) { list.add(0, m); while(list.size()>128)list.remove(list.size()-1); }
            if (complete(account,m)) COMPLETED_PHOTOS.add(key(account,m));
            persistPhotos(account);
        }
    }
    public static void resume(int account, MessageObject m) {
        CANCELLED.remove(key(account, m)); PAUSED.remove(key(account,m));
        if (complete(account, m)) return;
        m.putInDownloadsStore = true;
        DownloadController.getInstance(account).recentDownloadingFiles.removeIf(p -> key(account, p).equals(key(account, m)));
        COMPLETED_PHOTOS.remove(key(account, m));
        if (m.getDocument() != null) FileLoader.getInstance(account).loadFile(m.getDocument(), m, FileLoader.PRIORITY_NORMAL, 0);
        else {
            ArrayList<MessageObject> list = photos(account); boolean found = false;
            for (MessageObject p : list) if (key(account, p).equals(key(account, m))) found = true;
            if (!found) { list.add(0, m); while (list.size() > 128) list.remove(list.size()-1); }
            persistPhotos(account);
            TLRPC.PhotoSize photo = photoSize(m);
            if (photo != null) FileLoader.getInstance(account).loadFile(ImageLocation.getForPhoto(photo, MessageObject.getMedia(m.messageOwner).photo), m, "jpg", FileLoader.PRIORITY_NORMAL, 0);
        }
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.onDownloadingFilesChanged);
    }
    public static void pause(int account, MessageObject m) {
        if (complete(account, m)) return;
        PAUSED.add(key(account,m)); while(PAUSED.size()>512)PAUSED.remove(PAUSED.iterator().next());
        if (m.getDocument() != null) FileLoader.getInstance(account).cancelLoadFile(m.getDocument(), false);
        else if (photoSize(m) != null) FileLoader.getInstance(account).cancelLoadFile(photoSize(m), false);
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.onDownloadingFilesChanged);
    }
    public static void cancel(int account, MessageObject m) {
        if (!pending(account, m)) return; // Cancel never deletes completed files.
        PAUSED.remove(key(account,m));
        CANCELLED.add(key(account, m)); while (CANCELLED.size() > 512) CANCELLED.remove(CANCELLED.iterator().next());
        if (m.getDocument() != null) {
            FileLoader.getInstance(account).cancelLoadFile(m.getDocument(), true);
            DownloadController.getInstance(account).onDownloadFail(m, 1);
        } else {
            if (photoSize(m) != null) FileLoader.getInstance(account).cancelLoadFile(photoSize(m), true);
            photos(account).removeIf(p -> key(account, p).equals(key(account, m))); persistPhotos(account);
        }
        NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.onDownloadingFilesChanged);
    }
    public static void bulk(int account, int action) {
        for (MessageObject m : list(account)) {
            if (!pending(account, m)) continue;
            if (action == 0) pause(account, m); else if (action == 1) resume(account, m); else cancel(account, m);
        }
    }
}
