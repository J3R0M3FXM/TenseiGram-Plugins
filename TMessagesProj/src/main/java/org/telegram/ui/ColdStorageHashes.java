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
            if (old.id.equals(incoming.replaceId) && !old.folder && old.trashed == 0 && incoming.trashed == 0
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
