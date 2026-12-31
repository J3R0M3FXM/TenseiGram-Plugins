package org.telegram.ui;

import java.io.*;
import java.security.MessageDigest;
import org.telegram.ui.ColdStorageIndex.StorageItem;

final class ColdStorageHashes {
    static String read(InputStream input, OutputStream output, StorageItem result) throws Exception {
        try (InputStream in = input) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[65536];
            long size = 0;
            for (int n; (n = in.read(buffer)) != -1;) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                digest.update(buffer, 0, n);
                if (output != null) output.write(buffer, 0, n);
                size += n;
            }
            if (result != null) result.size = size;
            return hex(digest.digest());
        }
    }

    static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(64);
        for (byte b : bytes) out.append(Character.forDigit((b & 255) >>> 4, 16))
                .append(Character.forDigit(b & 15, 16));
        return out.toString();
    }

    private static boolean known(StorageItem file) {
        if (file.folder || file.size < 0 || file.sha256.length() != 64) return false;
        for (int i = 0; i < 64; i++) {
            char c = file.sha256.charAt(i);
            if (!(c >= '0' && c <= '9' || c >= 'a' && c <= 'f')) return false;
        }
        return true;
    }

    static boolean identical(StorageItem a, StorageItem b) {
        return known(a) && !b.folder && a.size == b.size && a.sha256.equals(b.sha256);
    }

    static StorageItem uploadConflict(ColdStorageIndex index, StorageItem incoming) {
        StorageItem named = null;
        for (StorageItem file : index.items) {
            if (file == incoming || file.folder || file.trashed != 0) continue;
            if (file.remoteId > 0 && identical(file, incoming)) return file;
            if (file.path.equals(incoming.path) && file.name.equalsIgnoreCase(incoming.name)) named = file;
        }
        return named;
    }

    static final class Audit {
        final java.util.Map<String, StorageItem> matches = new java.util.HashMap<>();
        int unknown, unmatched;
        final java.util.Set<String> unverified = new java.util.HashSet<>();

        Audit(ColdStorageIndex index) {
            java.util.Map<String, StorageItem> live = new java.util.HashMap<>();
            java.util.Set<Long> missing = new java.util.HashSet<>();
            boolean unknownSize = false;
            for (StorageItem file : index.items) {
                if (file.folder || file.trashed != 0 || file.remoteId <= 0) continue;
                if (known(file)) live.put(file.size + ":" + file.sha256, file);
                else if (file.size <= 0) unknownSize = true;
                else missing.add(file.size);
            }
            for (StorageItem file : index.items) {
                if (file.folder || file.trashed == 0) continue;
                if (file.remoteId <= 0 || !known(file)) { unverified.add(file.id); unknown++; continue; }
                StorageItem match = live.get(file.size + ":" + file.sha256);
                if (match != null) matches.put(file.id, match);
                else if (unknownSize || missing.contains(file.size)) { unverified.add(file.id); unknown++; }
                else unmatched++;
            }
        }
    }

    static StorageItem conflict(ColdStorageIndex index, StorageItem incoming) {
        StorageItem named = index.find(incoming.path, incoming.name, false);
        if (named != null && named != incoming) return named;
        for (StorageItem item : index.items)
            if (item != incoming && !item.folder && item.trashed == 0
                    && !item.sha256.isEmpty() && item.sha256.equals(incoming.sha256)) return item;
        return null;
    }

    static void confirmed(ColdStorageIndex index, StorageItem incoming) {
        if (incoming.replaceId.isEmpty() || incoming.remoteId <= 0) return;
        for (StorageItem old : index.items) {
            if (old.id.equals(incoming.replaceId) && !identical(old, incoming) && !old.folder && old.trashed == 0 && incoming.trashed == 0
                    && old.path.equals(incoming.path) && old.fullPath().equals(incoming.remotePath.split("\n#")[0])) {
                index.trash(java.util.Collections.singletonList(old));
                incoming.name = old.name;
                incoming.starred |= old.starred;
                break;
            }
        }
        incoming.replaceId = "";
    }
}
