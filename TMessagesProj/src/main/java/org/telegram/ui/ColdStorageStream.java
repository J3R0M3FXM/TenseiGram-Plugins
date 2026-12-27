package org.telegram.ui;

import android.net.Uri;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSpec;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

// Private playback source. No FileLoader, offline destination, or persistent media cache.
final class ColdStorageStream extends BaseDataSource {
    private final ConnectionsManager network;
    private final TLRPC.Document document;
    private final ColdStorageRanges ranges = new ColdStorageRanges(this::fetch);
    private Uri uri;

    ColdStorageStream(int account, TLRPC.Document document) {
        super(true);
        this.network = ConnectionsManager.getInstance(account);
        this.document = document;
    }

    @Override public long open(DataSpec spec) throws IOException {
        transferInitializing(spec);
        long length = ranges.open(document.size, spec.position, spec.length);
        uri = spec.uri;
        transferStarted(spec);
        return length;
    }

    @Override public Uri getUri() { return uri; }

    @Override public int read(byte[] buffer, int offset, int length) throws IOException {
        int n = ranges.read(buffer, offset, length);
        if (n > 0) bytesTransferred(n);
        return n;
    }

    @Override public void close() {
        ranges.close();
        if (uri != null) {
            uri = null;
            transferEnded();
        }
    }

    private byte[] fetch(long offset, int limit) throws IOException {
        TLRPC.TL_inputDocumentFileLocation location = new TLRPC.TL_inputDocumentFileLocation();
        location.id = document.id;
        location.access_hash = document.access_hash;
        location.file_reference = document.file_reference == null ? new byte[0] : document.file_reference;
        location.thumb_size = "";
        TLRPC.TL_upload_getFile request = new TLRPC.TL_upload_getFile();
        request.location = location;
        request.offset = offset;
        request.limit = limit;
        request.cdn_supported = false;
        CountDownLatch done = new CountDownLatch(1);
        byte[][] result = new byte[1][];
        int token = network.sendRequest(request, (response, error) -> {
            try {
                if (response instanceof TLRPC.TL_upload_file) {
                    TLRPC.TL_upload_file file = (TLRPC.TL_upload_file) response;
                    int length = file.bytes.remaining();
                    if (length > 0 && length <= limit) {
                        byte[] data = new byte[length];
                        file.bytes.readBytes(data, true);
                        result[0] = data;
                    }
                }
            } finally {
                done.countDown();
            }
        }, null, null, 0, document.dc_id, ConnectionsManager.ConnectionTypeDownload, true);
        try {
            if (!done.await(25, TimeUnit.SECONDS)) {
                network.cancelRequest(token, true);
                throw new IOException("Stream timed out");
            }
        } catch (InterruptedException interrupted) {
            network.cancelRequest(token, true);
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        }
        if (result[0] == null) throw new IOException("Media range unavailable");
        return result[0];
    }
}
