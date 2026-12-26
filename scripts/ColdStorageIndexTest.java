package org.telegram.ui;

import java.util.Arrays;
import org.telegram.ui.ColdStorageIndex.StorageItem;

// Run with javac -d <dir> ColdStorageIndex.java ColdStorageIndexTest.java, then java -ea.
public class ColdStorageIndexTest {
    public static void main(String[] args) {
        ColdStorageIndex index = new ColdStorageIndex();
        index.ensureFolders("Orders/Invoices");
        index.ensureFolders("Orders 2");
        StorageItem orders = index.find("", "Orders", true);
        StorageItem invoices = index.find("Orders", "invoices", true);
        StorageItem file = new StorageItem();
        file.name = "April.pdf";
        file.remoteId = 15;
        file.path = "Orders/Invoices";
        index.items.add(file);
        assert !index.transfer(Arrays.asList(orders), file.path, false);
        assert !index.rename(orders, "Orders 2");
        assert index.rename(orders, "Sales");
        assert file.path.equals("Sales/Invoices");
        assert index.transfer(Arrays.asList(orders, invoices, file), "", true);
        assert index.items.size() == 7;
        StorageItem copy = index.find("Sales (2)/Invoices", "April.pdf", false);
        assert copy != null && copy.remoteId == 15 && !copy.id.equals(file.id);
        assert index.transfer(Arrays.asList(file), file.path, true);
        assert index.find(file.path, "April (2).pdf", false) != null;
        assert index.transfer(Arrays.asList(orders, file), "Orders 2", false);
        assert file.path.equals("Orders 2/Sales/Invoices");
        index.trash(Arrays.asList(orders, invoices, file));
        assert orders.trashRoot && !file.trashRoot && orders.batch.equals(file.batch);
        assert copy.trashed == 0 && index.find(file.path, file.name, false) == null;
        index.ensureFolders("Orders 2/Sales");
        index.restore(orders);
        assert file.path.equals("Orders 2/Sales (2)/Invoices");
        assert file.trashed == 0 && !orders.trashRoot && file.batch.isEmpty();
        index.trash(Arrays.asList(file));
        index.trash(Arrays.asList(orders));
        index.restore(file);
        assert file.path.isEmpty() && orders.trashRoot;
        System.out.println("PASS tree operations, selection, collision handling, copy identity, trash and restore");
    }
}
