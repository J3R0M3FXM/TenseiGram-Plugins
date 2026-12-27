package org.telegram.ui;

import org.telegram.ui.ColdStorageBatch.Action;
import org.telegram.ui.ColdStorageIndex.StorageItem;

public class ColdStorageBatchTest {
    public static void main(String[] args) {
        ColdStorageBatch uploads = new ColdStorageBatch();
        ColdStorageBatch downloads = new ColdStorageBatch();
        assert uploads.remembered(true) == null;
        uploads.remember(Action.SKIP, true);
        assert uploads.remembered(true) == Action.SKIP;
        assert uploads.remembered(false) == Action.SKIP;
        assert downloads.remembered(true) == null;
        downloads.remember(Action.RENAME, false);
        assert downloads.remembered(true) == Action.RENAME;
        assert downloads.remembered(false) == Action.RENAME;
        uploads.remember(Action.OVERWRITE, true);
        assert uploads.remembered(true) == Action.OVERWRITE;
        assert uploads.remembered(false) == null;
        uploads.remember(Action.OVERWRITE, false);
        assert uploads.remembered(false) == Action.OVERWRITE;
        assert new ColdStorageBatch().remembered(false) == null;

        ColdStorageIndex index = new ColdStorageIndex();
        assert ColdStorageBatch.copyName(index, "", "Invoice.pdf").equals("Invoice (2).pdf");
        StorageItem prior = new StorageItem();
        prior.name = "invoice (2).PDF";
        index.items.add(prior);
        index.ensureFolders("Invoice (3).pdf");
        assert ColdStorageBatch.copyName(index, "", "Invoice.pdf").equals("Invoice (4).pdf");
        assert ColdStorageBatch.copyName(index, "Other", "Invoice.pdf").equals("Invoice (2).pdf");
        assert ColdStorageBatch.copyName(index, "", "archive.tar.gz").equals("archive.tar (2).gz");
        assert ColdStorageBatch.copyName(index, "", "注文書").equals("注文書 (2)");
        assert ColdStorageBatch.copyName(index, "", ".config").equals(".config (2)");
        System.out.println("PASS batch isolation, conflict choices, overwrite protection and copy names");
    }
}
