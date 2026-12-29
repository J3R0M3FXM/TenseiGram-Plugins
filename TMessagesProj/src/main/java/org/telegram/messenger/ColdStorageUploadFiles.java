package org.telegram.messenger;

import android.net.Uri;
import java.io.File;
import java.util.HashSet;
import java.util.concurrent.Semaphore;


// Only opaque providers need staging. Limit those copies to one active file;
// ordinary readable local sources are uploaded directly by SendMessagesHelper.
public final class ColdStorageUploadFiles {
    public static final class Control {
        public volatile boolean paused, cancelled, dispatched;
    }
    private static final java.util.concurrent.ConcurrentHashMap<String, Control> controls = new java.util.concurrent.ConcurrentHashMap<>();
    private static final ThreadLocal<Control> current = new ThreadLocal<>();
    public static boolean isPreparing(String caption) {
        Control c = controls.get(caption);
        return c != null && !c.cancelled && !c.dispatched;
    }
    public static boolean isPaused(String caption) { Control c=controls.get(caption); return c!=null && c.paused && !c.cancelled; }
    public static void setPaused(String caption, boolean paused) { Control c=controls.get(caption); if(c!=null)c.paused=paused; }
    public static void cancel(String caption) { Control c=controls.get(caption); if(c!=null)c.cancelled=true; }
    static Control queued(String caption) {
        if(caption==null || !caption.startsWith("[Cold Storage] "))return null;
        Control c=new Control(), old=controls.put(caption,c);
        if(old!=null)old.cancelled=true;
        return c;
    }
    static void enter(Control c) { if(c==null)current.remove();else current.set(c); }
    static Control current() { return current.get(); }
    static void finished(String caption) { current.remove(); }
    static final DispatchQueue queue = new DispatchQueue("coldStoragePreparation");
    private static final ThreadLocal<String> prepared = new ThreadLocal<>();
    private static final Semaphore slot = new Semaphore(1);
    private static final HashSet<String> owned = new HashSet<>();

    static final class Deferred extends RuntimeException {}

    static String prepare(Uri uri, String extension) {
        boolean reserved = false;
        try {
            reserved = slot.tryAcquire();
            if (!reserved) throw new Deferred();
            String copied = MediaController.copyFileToCache(uri, extension);
            if (copied == null) return null;
            File source = new File(copied);
            File directory = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), "cold-storage-upload-staging/" + java.util.UUID.randomUUID());
            if (!directory.isDirectory() && !directory.mkdirs()) { source.delete(); return null; }
            File target = new File(directory, source.getName());
            if (!source.renameTo(target)) { source.delete(); return null; }
            synchronized (owned) { owned.add(target.getAbsolutePath()); }
            prepared.set(target.getAbsolutePath());
            reserved = false; // Released only after acknowledgement or failure.
            return target.getAbsolutePath();
        } finally { if (reserved) slot.release(); }
    }

    static void finishPreparation(boolean failed) {
        String path = prepared.get();
        prepared.remove();
        if (failed) release(path);
    }

    static void release(String path) {
        if (path == null) return;
        boolean reserved;
        synchronized (owned) { reserved = owned.remove(path); }
        File staged = new File(path);
        if (!reserved) {
            // Recover our own staging files after a process restart, without
            // treating any ordinary source or downloaded media as disposable.
            try {
                File root = new File(FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE), "cold-storage-upload-staging").getCanonicalFile();
                File parent = staged.getCanonicalFile().getParentFile();
                if (parent == null || !parent.getName().matches("[0-9a-f-]{36}") || !root.equals(parent.getParentFile())) return;
            } catch (java.io.IOException unavailable) { return; }
        }
        if (staged.delete()) staged.getParentFile().delete();
        if (reserved) slot.release();
    }
}
