package org.telegram.ui;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;

// Small previews only; originals and playback buffers never enter this cache.
final class ColdStorageThumbnailCache {
    static final int MAX_ENTRY = 512 * 1024;
    static final long MAX_BYTES = 32L * 1024 * 1024;
    private final File directory;
    private final long budget;

    ColdStorageThumbnailCache(File root, long owner) { this(root, owner, MAX_BYTES); }

    ColdStorageThumbnailCache(File root, long owner, long budget) {
        directory = new File(root, "cold-storage-thumbnails-v1/" + owner);
        this.budget = budget;
    }

    private File file(String key) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder name = new StringBuilder();
            for (byte value : digest) name.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
            return new File(directory, name + ".jpg");
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    synchronized byte[] get(String key) {
        File file = file(key);
        if (!file.isFile()) return null;
        if (file.length() <= 0 || file.length() > MAX_ENTRY) { file.delete(); return null; }
        try (InputStream in = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (out.size() + count > MAX_ENTRY) { file.delete(); return null; }
                out.write(buffer, 0, count);
            }
            file.setLastModified(System.currentTimeMillis());
            return out.toByteArray();
        } catch (IOException unavailable) { return null; }
    }

    synchronized void remove(String key) { file(key).delete(); }

    synchronized void put(String key, byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_ENTRY || bytes.length > budget) return;
        if (!directory.isDirectory() && !directory.mkdirs()) return;
        File temporary = null;
        try {
            temporary = File.createTempFile("thumb-", ".tmp", directory);
            try (OutputStream out = new FileOutputStream(temporary)) { out.write(bytes); }
            if (!temporary.renameTo(file(key))) return;
            File[] files = directory.listFiles((dir, name) -> name.endsWith(".jpg"));
            if (files == null) return;
            Arrays.sort(files, Comparator.comparingLong(File::lastModified));
            long used = 0;
            for (File entry : files) used += entry.length();
            for (File entry : files) {
                if (used <= budget) break;
                long size = entry.length();
                if (entry.delete()) used -= size;
            }
        } catch (IOException ignored) {
            // Cache failure must not prevent browsing or playback.
        } finally { if (temporary != null) temporary.delete(); }
    }
}
