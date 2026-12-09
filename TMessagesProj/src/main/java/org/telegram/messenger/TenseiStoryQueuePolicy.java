package org.telegram.messenger;

/** Pure policy shared by the Android queue and host-side executable tests. */
public final class TenseiStoryQueuePolicy {
    public static final int MAX_JOBS = 15;
    public static final long MAX_BYTES = 512L * 1024 * 1024;
    public static final long MAX_FILE = 30L * 1024 * 1024;
    public static final long MAX_DELAY = 7L * 86400000;
    public static boolean validTime(long when, long now) {
        long delay = when - now;
        return delay >= 60000 && delay <= MAX_DELAY;
    }
    public static boolean hasRoom(int count, long used, long needed, long free) {
        return count >= 0 && count < MAX_JOBS && used >= 0 && needed > 0
            && needed <= MAX_BYTES && used <= MAX_BYTES - needed
            && free >= needed && free - needed >= 512L * 1024 * 1024;
    }
    public static boolean mayPublish(String state, long owner, long signedInOwner, long when, long now) {
        return "Pending".equals(state) && owner > 0 && owner == signedInOwner
            && now >= when && now - when <= 86400000;
    }
    private TenseiStoryQueuePolicy() {}
}
