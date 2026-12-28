package org.telegram.ui;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.pdf.PdfRenderer;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.util.LruCache;
import android.widget.FrameLayout;
import android.widget.ImageView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.BackupImageView;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

final class ColdStoragePreviews {
    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    // Cached thumbnails must not wait behind a video frame decoder or network.
    private final ExecutorService diskWorker = Executors.newSingleThreadExecutor();
    private final Set<ColdStorageThumbnailSource> remoteReads = ConcurrentHashMap.newKeySet();
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };
    private volatile int generation;

    void reset() { generation++; }

    void close() {
        reset();
        worker.shutdownNow();
        diskWorker.shutdownNow();
        for (ColdStorageThumbnailSource source : remoteReads) source.close();
        remoteReads.clear();
        cache.evictAll();
    }

    private void execute(ExecutorService executor, Runnable job) {
        try { executor.execute(job); } catch (RejectedExecutionException closed) { /* View was closed. */ }
    }

    void bind(FrameLayout tile, String key, String kind, Uri source, TLRPC.Message message, int account, long owner) {
        if (worker.isShutdown()) return;
        String identity = owner + ":" + key;
        ColdStorageThumbnailCache disk = new ColdStorageThumbnailCache(
                ApplicationLoader.applicationContext.getCacheDir(), owner);
        ImageView view = new ImageView(tile.getContext());
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        tile.addView(view, new FrameLayout.LayoutParams(-1, -1));
        Bitmap known = cache.get(identity);
        if (known != null) { view.setImageBitmap(known); return; }
        int ticket = generation;
        execute(diskWorker, () -> {
            if (ticket != generation) return;
            try {
                byte[] bytes = disk.get(key);
                Bitmap image = bytes == null ? null : BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (image != null) {
                    deliver(view, identity, image, ticket);
                    return;
                }
                if (bytes != null) disk.remove(key); // Regenerate corrupt entries.
                execute(worker, () -> {
                    if (ticket != generation) return;
                    try {
                        Bitmap generated = source == null ? null : read(source, kind);
                        TLRPC.Document doc = message == null ? null : MessageObject.getDocument(message);
                        if (generated == null && doc != null && thumbnail(doc) == null)
                            generated = readRemote(doc, account, kind);
                        if (generated != null) {
                            Bitmap small = bounded(generated);
                            remember(disk, key, small);
                            deliver(view, identity, small, ticket);
                        } else if (message != null) AndroidUtilities.runOnUIThread(() -> {
                            if (ticket == generation) bindRemote(tile, identity, key, kind, message, account, disk, ticket);
                        });
                    } catch (OutOfMemoryError ignored) { cache.evictAll(); }
                });
            } catch (OutOfMemoryError ignored) { cache.evictAll(); }
        });
    }

    private void deliver(ImageView view, String key, Bitmap image, int ticket) {
        if (worker.isShutdown()) return;
        cache.put(key, image);
        AndroidUtilities.runOnUIThread(() -> {
            if (ticket == generation) view.setImageBitmap(image);
        });
    }

    private Bitmap bounded(Bitmap image) {
        float scale = Math.min(1f, 384f / Math.max(image.getWidth(), image.getHeight()));
        return Bitmap.createScaledBitmap(image, Math.max(1, Math.round(image.getWidth() * scale)),
                Math.max(1, Math.round(image.getHeight() * scale)), true);
    }

    private void remember(ColdStorageThumbnailCache disk, String key, Bitmap image) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (image.compress(Bitmap.CompressFormat.JPEG, 85, bytes)) disk.put(key, bytes.toByteArray());
    }

    private TLRPC.PhotoSize thumbnail(TLRPC.Document doc) {
        TLRPC.PhotoSize full = FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 320, false, null, true);
        return full != null ? full : FileLoader.getClosestPhotoSizeWithSize(doc.thumbs, 320);
    }

    private void bindRemote(FrameLayout tile, String identity, String key, String kind, TLRPC.Message message,
                            int account, ColdStorageThumbnailCache disk, int ticket) {
        if (worker.isShutdown()) return;
        TLRPC.Document doc = MessageObject.getDocument(message);
        TLRPC.PhotoSize thumb = doc == null ? null : thumbnail(doc);
        if (thumb == null) return;
        BackupImageView preview = new BackupImageView(tile.getContext());
        preview.getImageReceiver().setCurrentAccount(account);
        preview.getImageReceiver().setDelegate((receiver, set, isThumb, memCache) -> {
            if (!set || ticket != generation || worker.isShutdown()) return;
            Bitmap image = receiver.getBitmap();
            if (image == null || image.isRecycled()) return;
            try {
                Bitmap small = bounded(image);
                // ImageLoader owns its bitmap. Retain a separate small snapshot.
                if (small == image) small = image.copy(Bitmap.Config.ARGB_8888, false);
                if (small == null) return;
                Bitmap snapshot = small;
                cache.put(identity, snapshot);
                execute(diskWorker, () -> remember(disk, key, snapshot));
                receiver.setDelegate(null);
            } catch (OutOfMemoryError ignored) { cache.evictAll(); }
        });
        tile.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        preview.setImage(ImageLocation.getForDocument(thumb, doc), "160_120",
                (android.graphics.drawable.Drawable) null, new MessageObject(account, message, false, false));
        // An advertised server thumbnail may itself be unavailable or corrupt.
        // Retry from a bounded memory-only read instead of leaving a blank tile.
        preview.postDelayed(() -> {
            if (ticket != generation || worker.isShutdown() || !preview.isAttachedToWindow()
                    || preview.getImageReceiver().getBitmap() != null
                    || !("image".equals(kind) || "video".equals(kind))) return;
            execute(worker, () -> {
                if (ticket != generation) return;
                try {
                    Bitmap generated = readRemote(doc, account, kind);
                    if (generated == null) return;
                    Bitmap small = bounded(generated);
                    remember(disk, key, small);
                    cache.put(identity, small);
                    AndroidUtilities.runOnUIThread(() -> {
                        if (ticket == generation && preview.getImageReceiver().getBitmap() == null) {
                            preview.getImageReceiver().setDelegate(null);
                            preview.setImageBitmap(small);
                        }
                    });
                } catch (OutOfMemoryError ignored) { cache.evictAll(); }
            });
        }, 2500);
    }

    private Bitmap readRemote(TLRPC.Document document, int account, String kind) {
        if (!("video".equals(kind) || "image".equals(kind)) || Build.VERSION.SDK_INT < 23) return null;
        ColdStorageThumbnailSource source = new ColdStorageThumbnailSource(account, document);
        remoteReads.add(source);
        try {
            if (worker.isShutdown()) return null;
            if ("video".equals(kind)) {
                MediaMetadataRetriever decoder = new MediaMetadataRetriever();
                try {
                    decoder.setDataSource(source);
                    return frame(decoder);
                } finally { decoder.release(); }
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(input(source), null, opts);
            opts.inJustDecodeBounds = false;
            opts.inSampleSize = 1;
            while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 640) opts.inSampleSize *= 2;
            return BitmapFactory.decodeStream(input(source), null, opts);
        } catch (Exception unavailable) { return null; }
        finally { remoteReads.remove(source); source.close(); }
    }

    private InputStream input(ColdStorageThumbnailSource source) {
        return new InputStream() {
            long offset;
            @Override public int read() throws java.io.IOException {
                byte[] one = new byte[1];
                return read(one, 0, 1) < 0 ? -1 : one[0] & 255;
            }
            @Override public int read(byte[] buffer, int start, int length) throws java.io.IOException {
                int count = source.readAt(offset, buffer, start, length);
                if (count > 0) offset += count;
                return count;
            }
        };
    }

    private Bitmap frame(MediaMetadataRetriever decoder) {
        for (long time : new long[]{1000000, 0, -1}) {
            try {
                Bitmap image = Build.VERSION.SDK_INT >= 27
                        ? decoder.getScaledFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 384, 288)
                        : decoder.getFrameAtTime(time, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                if (image != null) return image;
            } catch (RuntimeException unavailable) { /* Try another frame. */ }
        }
        return null;
    }

    private Bitmap read(Uri uri, String kind) {
        Context context = ApplicationLoader.applicationContext;
        ContentResolver resolver = context.getContentResolver();
        if (Build.VERSION.SDK_INT >= 29 && !"pdf".equals(kind)) {
            try {
                Bitmap thumb = resolver.loadThumbnail(uri, new android.util.Size(384, 288), null);
                if (thumb != null) return thumb;
            } catch (Exception ignored) {}
        }
        try {
            if ("image".equals(kind)) {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                try (InputStream in = resolver.openInputStream(uri)) {
                    BitmapFactory.decodeStream(in, null, opts);
                }
                opts.inJustDecodeBounds = false;
                opts.inSampleSize = 1;
                while (Math.max(opts.outWidth, opts.outHeight) / opts.inSampleSize > 640) opts.inSampleSize *= 2;
                try (InputStream in = resolver.openInputStream(uri)) {
                    return BitmapFactory.decodeStream(in, null, opts);
                }
            }
            if ("video".equals(kind)) {
                MediaMetadataRetriever decoder = new MediaMetadataRetriever();
                try {
                    decoder.setDataSource(context, uri);
                    return frame(decoder);
                } finally { decoder.release(); }
            }
            if ("pdf".equals(kind) && Build.VERSION.SDK_INT >= 21) {
                try (ParcelFileDescriptor fd = resolver.openFileDescriptor(uri, "r");
                     PdfRenderer pdf = new PdfRenderer(fd);
                     PdfRenderer.Page page = pdf.openPage(0)) {
                    float scale = 384f / Math.max(page.getWidth(), page.getHeight());
                    Bitmap result = Bitmap.createBitmap(Math.max(1, Math.round(page.getWidth() * scale)),
                            Math.max(1, Math.round(page.getHeight() * scale)), Bitmap.Config.ARGB_8888);
                    result.eraseColor(0xffffffff);
                    page.render(result, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    return result;
                }
            }
        } catch (Exception ignored) { /* Unsupported or unavailable originals retain the type icon. */ }
        return null;
    }
}
