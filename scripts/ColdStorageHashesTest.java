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
        System.out.println("Hash, copy, conflict and confirmed replacement checks passed");
    }
}
