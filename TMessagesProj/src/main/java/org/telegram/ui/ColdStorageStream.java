package org.telegram.ui;

import android.net.Uri;
import androidx.media3.datasource.BaseDataSource;
import androidx.media3.datasource.DataSpec;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.LinkedHashMap;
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
    private final ColdStorageRanges ranges = new ColdStorageRanges(this::fetch);
    private final Object lock = new Object();
    // At most 1 MiB ahead in RAM. Native Telegram requests use both download
    // connections; the decoder no longer pays one round trip per 256 KiB.
    static final int REQUEST_WINDOW = 4;
    private final LinkedHashMap<Long, Pending> pending = new LinkedHashMap<>();
    private long readEnd;
    private int connection;
    private volatile boolean closed = true;
    private Uri uri;

    ColdStorageStream(int account, TLRPC.Document document) {
        super(true);
        this.network = ConnectionsManager.getInstance(account);
        this.document = document;
    }

    @Override public long open(DataSpec spec) throws IOException {
        transferInitializing(spec);
        long length = ranges.open(document.size, spec.position, spec.length);
        synchronized (lock) {
            readEnd = spec.position + length;
            closed = false;
            uri = spec.uri;
        }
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
        ArrayList<Pending> requests;
        synchronized (lock) {
            closed = true;
            requests = new ArrayList<>(pending.values());
            pending.clear();
            for (Pending request : requests) wipe(request);
        }
        // Unblock the loader BEFORE acquiring the range-reader monitor.
        for (Pending request : requests) {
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

    private static void wipe(Pending request) {
        if (request.data != null) Arrays.fill(request.data, (byte) 0);
        request.data = null;
    }

    private byte[] fetch(long offset, int limit) throws IOException {
        ArrayList<Pending> obsolete = new ArrayList<>();
        ArrayList<Long> offsets = new ArrayList<>();
        ArrayList<Pending> starts = new ArrayList<>();
        Pending current;
        synchronized (lock) {
            if (closed) throw new InterruptedIOException("Media stream closed");
            // A partial response may need a second request inside the same block.
            // Retain its already requested following blocks, discard stale seeks.
            long next = offset + limit;
            var iterator = pending.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                if (entry.getKey() != offset && (entry.getKey() < next
                        || entry.getKey() >= next + (REQUEST_WINDOW - 1L) * ColdStorageRanges.BLOCK)) {
                    obsolete.add(entry.getValue());
                    wipe(entry.getValue());
                    iterator.remove();
                }
            }
            for (int i = 0; i < REQUEST_WINDOW; i++) {
                long start = i == 0 ? offset : next + (i - 1L) * ColdStorageRanges.BLOCK;
                if (start >= readEnd) break;
                if (!pending.containsKey(start)) {
                    Pending request = new Pending();
                    pending.put(start, request);
                    starts.add(request);
                    offsets.add(start);
                }
            }
            current = pending.get(offset);
            if (current == null) throw new Failure("MEDIA_RANGE_UNAVAILABLE");
        }
        for (Pending request : obsolete) { request.done.countDown(); cancel(request); }
        try {
            for (int i = 0; i < starts.size(); i++) {
                long start = offsets.get(i);
                begin(start, i == 0 && start == offset ? limit
                        : ColdStorageRanges.BLOCK - (int) (start % ColdStorageRanges.BLOCK), starts.get(i));
            }
            if (!current.done.await(25, TimeUnit.SECONDS)) {
                cancel(current);
                throw new Failure("MEDIA_REQUEST_TIMEOUT");
            }
            synchronized (lock) {
                if (closed || pending.get(offset) != current) throw new InterruptedIOException("Media stream closed");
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
                if (pending.get(offset) == current) pending.remove(offset);
                wipe(current);
            }
        }
    }

    private void begin(long offset, int limit, Pending current) {
        int type;
        synchronized (lock) {
            if (closed || pending.get(offset) != current) return;
            type = (connection++ & 1) == 0 ? ConnectionsManager.ConnectionTypeDownload
                    : ConnectionsManager.ConnectionTypeDownload2;
        }
        TLRPC.TL_inputDocumentFileLocation location = new TLRPC.TL_inputDocumentFileLocation();
        location.id = document.id;
        location.access_hash = document.access_hash;
        location.file_reference = document.file_reference == null ? new byte[0] : document.file_reference;
        location.thumb_size = "";
        TLRPC.TL_upload_getFile request = new TLRPC.TL_upload_getFile();
        request.location = location;
        request.offset = offset;
        request.limit = limit;
        request.precise = true;
        request.cdn_supported = false;
        int token = network.sendRequest(request, (response, error) -> {
            try {
                synchronized (lock) {
                    if (closed || pending.get(offset) != current) return;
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
                    if (!closed && pending.get(offset) == current) current.error = "MEDIA_RESPONSE_INVALID";
                }
            } finally {
                current.done.countDown();
            }
        }, null, null, 0, document.dc_id, type, true);
        boolean cancelled;
        synchronized (lock) {
            current.token = token;
            cancelled = closed || pending.get(offset) != current;
        }
        if (cancelled) cancel(current);
    }
}
