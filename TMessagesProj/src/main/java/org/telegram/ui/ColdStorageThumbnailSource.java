package org.telegram.ui;

import android.media.MediaDataSource;
import android.net.Uri;
import android.os.SystemClock;
import androidx.media3.datasource.DataSpec;
import org.telegram.tgnet.TLRPC;
import java.io.IOException;

// Random access for a missing video preview, using the same memory-only transport
// as playback. Never download an original to disk just to obtain a thumbnail.
final class ColdStorageThumbnailSource extends MediaDataSource {
    private final ColdStorageStream stream;
    private final long size;
    private final long deadline = SystemClock.elapsedRealtime() + 8000;
    private volatile boolean closed;
    private long position = -1;
    private int remaining = 8 * 1024 * 1024;

    ColdStorageThumbnailSource(int account, TLRPC.Document document) {
        stream = new ColdStorageStream(account, document);
        size = document.size;
    }

    @Override public synchronized int readAt(long offset, byte[] buffer, int start, int count) throws IOException {
        if (closed || SystemClock.elapsedRealtime() > deadline || remaining <= 0) throw new IOException("Thumbnail read limit");
        if (start < 0 || count < 0 || start > buffer.length - count) throw new IOException("Invalid thumbnail buffer");
        if (offset < 0) throw new IOException("Invalid thumbnail position");
        if (count == 0) return 0;
        if (offset >= size) return -1;
        if (position != offset) {
            stream.close();
            stream.open(new DataSpec.Builder().setUri(Uri.parse("memory://thumbnail"))
                    .setPosition(offset).setLength(size - offset).build());
            if (closed) { stream.close(); throw new IOException("Thumbnail closed"); }
            position = offset;
        }
        int read = stream.read(buffer, start, Math.min(count, remaining));
        if (read > 0) { position += read; remaining -= read; }
        return read;
    }

    @Override public long getSize() { return size; }
    @Override public void close() { closed = true; stream.close(); }
}
