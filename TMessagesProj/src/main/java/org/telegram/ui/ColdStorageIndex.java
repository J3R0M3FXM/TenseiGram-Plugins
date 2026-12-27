package org.telegram.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// The tree is a device-local view. Multiple entries can reference the same cloud file.
final class ColdStorageIndex {
    static final class StorageItem {
        String name = "", path = "", uri = "", mime = "", error = "";
        String sha256 = "", replaceId = "";
        String id = UUID.randomUUID().toString(), batch = "", remotePath = "";
        boolean folder, starred, trashRoot;
        long size, created, trashed;
        int status = 1, remoteId;

        String fullPath() {
            return path.isEmpty() ? name : path + "/" + name;
        }

        boolean contains(StorageItem other) {
            return folder && (other.path.equals(fullPath()) || other.path.startsWith(fullPath() + "/"));
        }

        StorageItem duplicate() {
            StorageItem copy = new StorageItem();
            copy.name = name;
            copy.path = path;
            copy.uri = uri;
            copy.mime = mime;
            copy.folder = folder;
            copy.created = System.currentTimeMillis();
            copy.size = size;
            copy.status = status;
            copy.remoteId = remoteId;
            copy.remotePath = remotePath;
            copy.sha256 = sha256;
            copy.error = error;
            return copy;
        }
    }

    final ArrayList<StorageItem> items = new ArrayList<>();

    StorageItem find(String path, String name, boolean folder) {
        for (StorageItem item : items) {
            if (item.trashed == 0 && item.folder == folder && item.path.equals(path)
                    && item.name.equalsIgnoreCase(name)) return item;
        }
        return null;
    }

    String unique(String path, String name, boolean folder) {
        int dot = folder ? -1 : name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        String candidate = name;
        for (int i = 2; find(path, candidate, folder) != null; i++) {
            candidate = base + " (" + i + ")" + extension;
        }
        return candidate;
    }

    ArrayList<StorageItem> roots(List<StorageItem> selection) {
        ArrayList<StorageItem> result = new ArrayList<>();
        outer: for (StorageItem item : selection) {
            for (StorageItem parent : selection) {
                if (parent != item && parent.contains(item) && parent.trashed == 0) continue outer;
            }
            result.add(item);
        }
        return result;
    }

    boolean allowed(List<StorageItem> roots, String destination) {
        for (StorageItem item : roots) {
            if (item.folder && (destination.equals(item.fullPath()) ||
                    destination.startsWith(item.fullPath() + "/"))) return false;
        }
        return true;
    }

    private ArrayList<StorageItem> tree(StorageItem root) {
        ArrayList<StorageItem> result = new ArrayList<>();
        result.add(root);
        for (StorageItem child : items) {
            if (child != root && child.batch.equals(root.batch) && root.contains(child)) result.add(child);
        }
        return result;
    }

    private void place(StorageItem root, String path, String name, boolean copy) {
        String old = root.fullPath();
        String next = path.isEmpty() ? name : path + "/" + name;
        for (StorageItem source : tree(root)) {
            StorageItem item = copy ? source.duplicate() : source;
            if (source == root) {
                item.path = path;
                item.name = name;
            } else {
                item.path = next + source.path.substring(old.length());
            }
            item.batch = "";
            item.trashed = 0;
            item.trashRoot = false;
            if (copy) items.add(item);
        }
    }

    boolean rename(StorageItem item, String name) {
        StorageItem conflict = find(item.path, name, item.folder);
        if (conflict != null && conflict != item) return false;
        place(item, item.path, name, false);
        return true;
    }

    boolean transfer(List<StorageItem> selection, String path, boolean copy) {
        ArrayList<StorageItem> roots = roots(selection);
        if (!allowed(roots, path)) return false;
        for (StorageItem item : roots) {
            if (!copy && item.path.equals(path)) continue;
            place(item, path, unique(path, item.name, item.folder), copy);
        }
        return true;
    }

    void trash(List<StorageItem> selection) {
        for (StorageItem root : roots(selection)) {
            String group = UUID.randomUUID().toString();
            for (StorageItem item : tree(root)) {
                item.batch = group;
                item.trashed = System.currentTimeMillis();
                item.trashRoot = item == root;
            }
        }
    }

    void restore(StorageItem root) {
        String path = root.path;
        int slash = path.lastIndexOf('/');
        if (!path.isEmpty() && find(slash < 0 ? "" : path.substring(0, slash),
                path.substring(slash + 1), true) == null) path = "";
        place(root, path, unique(path, root.name, root.folder), false);
    }

    String ensureFolders(String path) {
        String parent = "";
        for (String name : path.split("/")) {
            if (name.isEmpty()) continue;
            StorageItem folder = find(parent, name, true);
            if (folder == null) {
                folder = new StorageItem();
                folder.folder = true;
                folder.name = name;
                folder.path = parent;
                folder.created = System.currentTimeMillis();
                items.add(folder);
            }
            parent = folder.fullPath();
        }
        return parent;
    }
}
