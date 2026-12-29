package org.telegram.ui;

import java.io.*;
import org.telegram.ui.ColdStorageIndex.StorageItem;

public class ColdStorageHashesTest {
    public static void main(String[] args) throws Exception {
        ColdStorageIndex index = new ColdStorageIndex();
        StorageItem old = new StorageItem();
        old.name = "Receipt.pdf";
        old.sha256 = ColdStorageHashes.read(new ByteArrayInputStream("abc".getBytes("UTF-8")), null, old);
        assert old.size == 3;
        assert old.sha256.equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assert ColdStorageHashes.read(new ByteArrayInputStream(new byte[0]), null, null)
                .equals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
        byte[] large = new byte[1000000];
        java.util.Arrays.fill(large, (byte) 'a');
        ByteArrayOutputStream copied = new ByteArrayOutputStream();
        assert ColdStorageHashes.read(new ByteArrayInputStream(large), copied, null)
                .equals("cdc76e5c9914fb9281a1c7e284d73e67f1809a48a497200e046d39ccc7112cd0");
        assert java.util.Arrays.equals(large, copied.toByteArray());
        index.items.add(old);
        StorageItem fresh = old.duplicate();
        fresh.name = "Other.pdf";
        fresh.path = "Elsewhere";
        assert ColdStorageHashes.conflict(index, fresh) == old;
        assert ColdStorageHashes.conflict(index, old) == null;
        fresh.sha256 = "changed";
        assert ColdStorageHashes.conflict(index, fresh) == null;
        fresh.path = "";
        fresh.name = "receipt.pdf";
        assert ColdStorageHashes.conflict(index, fresh) == old;
        fresh.name = index.unique("", old.name, false);
        assert fresh.name.equals("Receipt (2).pdf");
        fresh.replaceId = old.id;
        fresh.remotePath = old.name + "\n#" + fresh.id;
        index.items.add(fresh);
        ColdStorageHashes.confirmed(index, fresh);
        assert old.trashed == 0;
        fresh.remoteId = 42;
        ColdStorageHashes.confirmed(index, fresh);
        assert old.trashed > 0 && fresh.name.equals(old.name);
        assert ColdStorageHashes.conflict(index, fresh) == null;
        ColdStorageIndex library = new ColdStorageIndex();
        StorageItem live = old.duplicate();
        live.remoteId = 77;
        library.items.add(live);
        StorageItem copy = live.duplicate();
        copy.name = "renamed";
        copy.path = "another folder";
        copy.trashed = 1;
        library.items.add(copy);
        StorageItem changed = copy.duplicate();
        changed.name = live.name;
        changed.path = live.path;
        changed.sha256 = ColdStorageHashes.read(new ByteArrayInputStream("abd".getBytes("UTF-8")), null, changed);
        assert !ColdStorageHashes.identical(live, changed);
        assert ColdStorageHashes.uploadConflict(library, changed) == live; // only a name conflict
        changed.trashed = 2;
        library.items.add(changed);
        StorageItem missing = copy.duplicate();
        missing.sha256 = "";
        missing.trashed = 3;
        library.items.add(missing);
        ColdStorageHashes.Audit report = new ColdStorageHashes.Audit(library);
        assert report.matches.size() == 1 && report.matches.get(copy.id) == live;
        assert report.unknown == 1 && report.unmatched == 1;
        assert copy.trashed == 1 && changed.trashed == 2 && missing.trashed == 3;
        StorageItem upload = copy.duplicate();
        assert ColdStorageHashes.uploadConflict(library, upload) == live;
        StorageItem legacy = live.duplicate();
        legacy.remoteId = 99;
        legacy.remotePath = live.fullPath() + "\n#" + legacy.id;
        legacy.replaceId = live.id;
        ColdStorageHashes.confirmed(library, legacy);
        assert live.trashed == 0 && legacy.replaceId.isEmpty();
        upload.size++;
        assert ColdStorageHashes.uploadConflict(library, upload) == null;
        upload.size--;
        live.remoteId = 0;
        assert ColdStorageHashes.uploadConflict(library, upload) == null;
        assert new ColdStorageHashes.Audit(library).matches.isEmpty();
        live.remoteId = 77;
        live.sha256 = "";
        assert new ColdStorageHashes.Audit(library).unknown == 3;
        System.out.println("Hash, copy, conflict and confirmed replacement checks passed");
    }
}
