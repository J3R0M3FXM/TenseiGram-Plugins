package org.telegram.ui;

import android.net.Uri;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSpec;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

// Private playback source. No FileLoader, offline destination, or persistent media cache.
final class ColdStorageStream extends BaseDataSource {
    static final class Failure extends IOException {
        final String code;
        Failure(String code) { super("Telegram media request failed: " + safeCode(code)); this.code = safeCode(code); }
    }

    static String safeCode(String value) {
        return value != null && value.matches("[A-Z][A-Z0-9_]{0,63}") ? value : "MEDIA_REQUEST_FAILED";
    }

    private static final class Pending {
        final CountDownLatch done = new CountDownLatch(1);
        int token;
        boolean cancelled;
        byte[] data;
        String error;
    }

    private final ConnectionsManager network;
    private final TLRPC.Document document;
    private final String thumbnail;
    private final long size;
    private final ColdStorageRanges ranges = new ColdStorageRanges(this::fetch);
    private final Object lock = new Object();
    private Pending pending;
    private volatile boolean closed = true;
    private Uri uri;

    ColdStorageStream(int account, TLRPC.Document document) {
        this(account, document, "", document.size);
    }

    static ColdStorageStream thumbnail(int account, TLRPC.Document document, TLRPC.PhotoSize thumbnail) {
        if (thumbnail == null || thumbnail.type == null || !thumbnail.type.matches("[A-Za-z0-9]{1,16}")
                || thumbnail.size <= 0 || thumbnail.size > 256 * 1024) throw new IllegalArgumentException("Invalid thumbnail");
        return new ColdStorageStream(account, document, thumbnail.type, thumbnail.size);
    }

    private ColdStorageStream(int account, TLRPC.Document document, String thumbnail, long size) {
        super(true);
        this.network = ConnectionsManager.getInstance(account);
        this.document = document;
        this.thumbnail = thumbnail; this.size = size;
    }

    @Override public long open(DataSpec spec) throws IOException {
        transferInitializing(spec);
        long length = ranges.open(size, spec.position, spec.length);
        closed = false;
        uri = spec.uri;
        transferStarted(spec);
        return length;
    }

    @Override public Uri getUri() { synchronized (lock) { return uri; } }

    @Override public int read(byte[] buffer, int offset, int length) throws IOException {
        if (closed) throw new InterruptedIOException("Media stream closed");
        int n = ranges.read(buffer, offset, length);
        synchronized (lock) {
            if (closed) throw new InterruptedIOException("Media stream closed");
            if (n > 0) bytesTransferred(n);
        }
        return n;
    }

    @Override public void close() {
        Pending request;
        synchronized (lock) {
            closed = true;
            request = pending;
            pending = null;
            if (request != null && request.data != null) {
                Arrays.fill(request.data, (byte) 0);
                request.data = null;
            }
        }
        // Unblock the loader BEFORE acquiring the range-reader monitor.
        if (request != null) {
            request.done.countDown();
            cancel(request);
        }
        ranges.close();
        synchronized (lock) {
            if (uri != null) {
                uri = null;
                transferEnded();
            }
        }
    }

    private void cancel(Pending request) {
        int token;
        synchronized (lock) {
            if (request.token == 0 || request.cancelled) return;
            request.cancelled = true;
            token = request.token;
        }
        network.cancelRequest(token, true);
    }

    private byte[] fetch(long offset, int limit) throws IOException {
        Pending current = new Pending();
        synchronized (lock) {
            if (closed) throw new InterruptedIOException("Media stream closed");
            if (pending != null) throw new IOException("Concurrent media read");
            pending = current;
        }
        TLRPC.TL_inputDocumentFileLocation location = new TLRPC.TL_inputDocumentFileLocation();
        location.id = document.id;
        location.access_hash = document.access_hash;
        location.file_reference = document.file_reference == null ? new byte[0] : document.file_reference;
        location.thumb_size = thumbnail;
        TLRPC.TL_upload_getFile request = new TLRPC.TL_upload_getFile();
        request.location = location;
        request.offset = offset;
        request.limit = limit;
        request.precise = true;
        request.cdn_supported = false;
        try {
            int token = network.sendRequest(request, (response, error) -> {
                try {
                    synchronized (lock) {
                        if (closed || pending != current) return;
                        if (error != null) current.error = safeCode(error.text);
                        else if (response instanceof TLRPC.TL_upload_file) {
                            TLRPC.TL_upload_file file = (TLRPC.TL_upload_file) response;
                            int length = file.bytes == null ? 0 : file.bytes.remaining();
                            if (length > 0 && length <= limit) {
                                byte[] data = new byte[length];
                                file.bytes.readBytes(data, true);
                                current.data = data;
                            } else current.error = "MEDIA_RANGE_EMPTY";
                        } else current.error = "MEDIA_RESPONSE_UNEXPECTED";
                    }
                } catch (Exception invalid) {
                    synchronized (lock) {
                        if (!closed && pending == current) current.error = "MEDIA_RESPONSE_INVALID";
                    }
                } finally {
                    current.done.countDown();
                }
            }, null, null, 0, document.dc_id, ConnectionsManager.ConnectionTypeDownload, true);
            boolean cancelled;
            synchronized (lock) {
                current.token = token;
                cancelled = closed || pending != current;
            }
            if (cancelled) cancel(current);
            if (!current.done.await(25, TimeUnit.SECONDS)) {
                cancel(current);
                throw new Failure("MEDIA_REQUEST_TIMEOUT");
            }
            synchronized (lock) {
                if (closed || pending != current) throw new InterruptedIOException("Media stream closed");
                if (current.error != null) throw new Failure(current.error);
                if (current.data == null) throw new Failure("MEDIA_RANGE_UNAVAILABLE");
                byte[] result = current.data;
                current.data = null;
                return result;
            }
        } catch (InterruptedException interrupted) {
            cancel(current);
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Media read interrupted");
        } finally {
            synchronized (lock) {
                if (pending == current) pending = null;
                if (current.data != null) {
                    Arrays.fill(current.data, (byte) 0);
                    current.data = null;
                }
            }
        }
    }
}
