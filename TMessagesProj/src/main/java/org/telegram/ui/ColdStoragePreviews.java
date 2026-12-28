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
import org.telegram.messenger.ImageLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.tgnet.TLRPC;


import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class ColdStoragePreviews {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };
    private volatile int generation;
    private volatile ColdStorageStream active;

    void reset() { generation++; ColdStorageStream source = active; if (source != null) source.close(); }

    void release(String key) { cache.remove(key); }

    void close() {
        reset();
        worker.shutdownNow();
        cache.evictAll();
    }

    void bind(FrameLayout tile, String key, String kind, Uri source, TLRPC.Message message, int account) {
        if (worker.isShutdown() || source == null && message == null) return;
        ImageView view = new ImageView(tile.getContext());
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        tile.addView(view, new FrameLayout.LayoutParams(-1, -1));
        Bitmap known = cache.get(key);
        if (known != null) { view.setImageBitmap(known); return; }
        int ticket = generation;
        worker.execute(() -> {
            if (ticket != generation) return;
            try {
                Bitmap image = source == null ? readCloud(message, account, ticket) : read(source, kind);
                if (image == null) return;
                if (ticket != generation) return;
                cache.put(key, image);
                AndroidUtilities.runOnUIThread(() -> {
                    if (ticket == generation) view.setImageBitmap(image);
                });
            } catch (OutOfMemoryError ignored) { cache.evictAll(); }
        });
    }

    private Bitmap readCloud(TLRPC.Message message, int account, int ticket) {
        TLRPC.Document document = message == null ? null : MessageObject.getDocument(message);
        if (document == null || document.thumbs == null) return null;
        TLRPC.PhotoSize thumbnail = FileLoader.getClosestPhotoSizeWithSize(document.thumbs, 320);
        if (thumbnail != null && !(thumbnail instanceof TLRPC.TL_photoStrippedSize)
                && thumbnail.size > 0 && thumbnail.size <= 256 * 1024) {
            byte[] encoded = new byte[thumbnail.size];
            ColdStorageStream stream = null;
            try {
                if (ticket != generation) return null;
                stream = ColdStorageStream.thumbnail(account, document, thumbnail); active = stream;
                if (ticket != generation) return null;
                try (androidx.media3.datasource.DataSourceInputStream input = new androidx.media3.datasource.DataSourceInputStream(
                        stream, new androidx.media3.datasource.DataSpec(Uri.parse("memory://thumbnail")))) {
                    int read = 0;
                    while (read < encoded.length) {
                        if (ticket != generation) return null;
                        int count = input.read(encoded, read, encoded.length - read);
                        if (count <= 0) break;
                        read += count;
                    }
                    if (read > 0) return BitmapFactory.decodeByteArray(encoded, 0, read);
                }
            } catch (Exception ignored) {
                // Inline previews remain available if the network thumbnail is unavailable.
            } finally {
                java.util.Arrays.fill(encoded, (byte) 0);
                if (stream != null) stream.close();
                if (active == stream) active = null;
            }
        }
        for (TLRPC.PhotoSize thumb : document.thumbs) {
            if (thumb instanceof TLRPC.TL_photoStrippedSize) {
                return ImageLoader.getStrippedPhotoBitmap(thumb.bytes, "b");
            }
            if (thumb instanceof TLRPC.TL_photoCachedSize && thumb.bytes != null) {
                return BitmapFactory.decodeByteArray(thumb.bytes, 0, thumb.bytes.length);
            }
        }
        return null;
    }

    private Bitmap read(Uri uri, String kind) {
        Context context = ApplicationLoader.applicationContext;
        ContentResolver resolver = context.getContentResolver();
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
                    if (Build.VERSION.SDK_INT >= 27)
                        return decoder.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 384, 288);
                    return decoder.getFrameAtTime(0);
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
