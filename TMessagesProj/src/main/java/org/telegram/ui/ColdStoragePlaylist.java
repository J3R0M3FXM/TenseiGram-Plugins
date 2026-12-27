package org.telegram.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import org.telegram.ui.ColdStorageIndex.StorageItem;

final class ColdStoragePlaylist {
    static boolean playable(StorageItem item) {
        if (item.folder || item.trashed != 0) return false;
        String type = item.mime == null ? "" : item.mime.toLowerCase(Locale.ROOT);
        if (type.startsWith("audio/") || type.startsWith("video/")) return true;
        if (!type.isEmpty() && !type.equals("application/octet-stream") && !type.equals("application/ogg")) return false;
        return item.name.toLowerCase(Locale.ROOT).matches(".*\\.(mp4|m4v|mkv|webm|mov|3gp|avi|mp3|aac|m4a|ogg|opus|wav|flac|oga|amr)");
    }

    static int following(int current, int count, int repeat, boolean failed) {
        if (count == 0 || current < 0 || current >= count) return -1;
        if (!failed && repeat == 2) return current;
        if (current + 1 < count) return current + 1;
        return !failed && repeat == 1 ? 0 : -1;
    }

    static int compare(StorageItem a, StorageItem b, int order, boolean grid) {
        if (grid && a.folder != b.folder) return a.folder ? -1 : 1;
        if (order == 1 && a.created != b.created) return Long.compare(b.created, a.created);
        if (order == 2 && a.size != b.size) return Long.compare(b.size, a.size);
        if (a.folder != b.folder) return a.folder ? -1 : 1;
        return a.name.compareToIgnoreCase(b.name);
    }

    static ArrayList<StorageItem> build(Iterable<StorageItem> items, StorageItem first, int order) {
        ArrayList<StorageItem> queue = new ArrayList<>();
        for (StorageItem item : items)
            if (first.path.equals(item.path) && playable(item)) queue.add(item);
        Collections.sort(queue, (a, b) -> compare(a, b, order, false));
        int start = queue.indexOf(first);
        if (start < 0) queue.clear();
        else Collections.rotate(queue, -start);
        return queue;
    }
}
