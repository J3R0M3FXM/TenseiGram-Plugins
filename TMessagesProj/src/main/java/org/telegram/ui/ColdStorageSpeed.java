package org.telegram.ui;

import java.util.HashMap;

final class ColdStorageSpeed {
    private final HashMap<String, long[]> samples = new HashMap<>();
    void update(boolean upload, String path, long bytes, long now) {
        String key = (upload ? "u:" : "d:") + path;
        long[] old = samples.get(key);
        if (old == null || bytes < old[0]) { samples.put(key, new long[]{bytes, now, 0, upload ? 1 : 0}); return; }
        if (now <= old[1] || bytes == old[0]) return;
        long rate = Math.max(0, bytes - old[0]) * 1000 / (now - old[1]);
        samples.put(key, new long[]{bytes, now, rate, upload ? 1 : 0});
    }
    long rate(boolean upload, long now) {
        samples.entrySet().removeIf(e -> now - e.getValue()[1] > 3000);
        long total = 0;
        for (long[] sample : samples.values())
            if (sample[3] == (upload ? 1 : 0)) total += sample[2];
        return total;
    }
}
