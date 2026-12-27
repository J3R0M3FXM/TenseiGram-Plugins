package org.telegram.messenger;

import java.util.HashSet;
import java.util.LinkedHashMap;

// Confined to fileLoaderQueue. One FIFO across upload and download operations per account.
final class ColdStorageTransfers {
    private final HashSet<Object> active = new HashSet<>();
    private final LinkedHashMap<Object, Runnable> waiting = new LinkedHashMap<>();

    void submit(Object key, Runnable start) {
        if (active.contains(key) || waiting.containsKey(key)) return;
        waiting.put(key, start);
        drain();
    }

    void release(Object key) {
        waiting.remove(key);
        if (active.remove(key)) drain();
    }

    private void drain() {
        while (active.size() < 10 && !waiting.isEmpty()) {
            Object key = waiting.keySet().iterator().next();
            Runnable start = waiting.remove(key);
            active.add(key);
            start.run();
        }
    }
}
