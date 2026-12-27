package org.telegram.ui;

import java.util.ArrayList;
import java.util.Arrays;
import org.telegram.ui.ColdStorageIndex.StorageItem;

public class ColdStoragePlaylistTest {
    private static StorageItem file(String path, String name, String mime, int date, int size) {
        StorageItem file = new StorageItem();
        file.path = path;
        file.name = name;
        file.mime = mime;
        file.created = date;
        file.size = size;
        return file;
    }

    public static void main(String[] args) {
        assert ColdStoragePlaylist.following(0, 2, 0, false) == 1;
        assert ColdStoragePlaylist.following(1, 2, 0, false) == -1;
        assert ColdStoragePlaylist.following(1, 2, 1, false) == 0;
        assert ColdStoragePlaylist.following(1, 2, 2, false) == 1;
        assert ColdStoragePlaylist.following(1, 2, 1, true) == -1;
        assert ColdStoragePlaylist.following(0, 2, 2, true) == 1;
        StorageItem a = file("Music", "A.mp3", "audio/mpeg", 2, 3);
        StorageItem b = file("Music", "B.MP4", "application/octet-stream", 1, 5);
        StorageItem c = file("Music", "C", "video/webm", 3, 4);
        StorageItem deleted = file("Music", "deleted.mp3", "", 0, 0);
        deleted.trashed = 1;
        StorageItem folder = file("Music", "album.mp4", "", 0, 0);
        folder.folder = true;
        ArrayList<StorageItem> all = new ArrayList<>(Arrays.asList(c, b, deleted, folder, a,
                file("Music/Other", "child.mp3", "", 0, 0),
                file("Music 2", "other.mp4", "", 0, 0),
                file("Music", "art.jpg", "image/jpeg", 0, 0),
                file("Music", "notes.pdf", "application/pdf", 0, 0)));
        assert ColdStoragePlaylist.build(all, b, 0).equals(Arrays.asList(b, c, a));
        assert ColdStoragePlaylist.build(all, c, 1).equals(Arrays.asList(c, a, b));
        assert ColdStoragePlaylist.build(all, a, 2).equals(Arrays.asList(a, b, c));
        assert ColdStoragePlaylist.build(all, deleted, 0).isEmpty();
        for (int i = 0; i < 300; i++) all.add(file("Music", i + ".ogg", "", i, i));
        ArrayList<StorageItem> queue = ColdStoragePlaylist.build(all, b, 0);
        assert queue.get(0) == b && queue.size() == 303 && new java.util.HashSet<>(queue).size() == 303;
        System.out.println("PASS mixed media, all sort modes, rotation, folder boundaries and 303-file queue");
    }
}
