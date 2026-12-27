package org.telegram.messenger;

import java.util.ArrayList;

public class ColdStorageTransfersTest {
    public static void main(String[] args) {
        ColdStorageTransfers queue = new ColdStorageTransfers();
        ArrayList<Integer> starts = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            int key = i;
            queue.submit(key, () -> starts.add(key));
            queue.submit(key, () -> { throw new AssertionError(); });
        }
        assert starts.size() == 10;
        queue.release(10);
        queue.release(3);
        queue.release(3);
        assert starts.size() == 11 && starts.get(10) == 11;
        for (int i = 0; i < 100; i++) {
            assert starts.size() <= i + 11;
            queue.release(i);
        }
        assert starts.size() == 99 && !starts.contains(10);
        System.out.println("10-slot FIFO, refill, duplicate submission and cancellation checks passed");
    }
}
