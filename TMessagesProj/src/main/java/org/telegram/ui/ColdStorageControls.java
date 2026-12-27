package org.telegram.ui;

final class ColdStorageControls {
    static float clamp(float value, float low, float high) {
        return Math.max(low, Math.min(high, value));
    }

    static float pan(float offset, float media, float window, float zoom) {
        float bound = Math.max(0, (media * zoom - window) / 2);
        return clamp(offset, -bound, bound);
    }

    static long seek(long start, long duration, float distance, float width) {
        if (duration <= 0 || width <= 0) return start;
        long delta = Math.round(distance / width * Math.min(duration, 120000L));
        return Math.min(duration, Math.max(0L, start + delta));
    }

    static long[] range(String header, long size) {
        if (size <= 0) return null;
        if (header == null) return new long[]{0, size - 1};
        if (!header.matches("bytes=[0-9]*-[0-9]*")) return null;
        String[] parts = header.substring(6).split("-", -1);
        try {
            if (parts[0].isEmpty()) {
                long tail = Long.parseLong(parts[1]);
                return tail <= 0 ? null : new long[]{Math.max(0, size - tail), size - 1};
            }
            long start = Long.parseLong(parts[0]);
            long end = parts[1].isEmpty() ? size - 1 : Math.min(size - 1, Long.parseLong(parts[1]));
            return start > end ? null : new long[]{start, end};
        } catch (NumberFormatException error) { return null; }
    }
}
