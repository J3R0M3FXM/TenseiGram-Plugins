package org.telegram.ui;

import android.net.Uri;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

// One file owns one lease. End/skip/close cancels every source before the next file opens.
final class ColdStoragePlaybackLease implements DataSource.Factory {
    private final DataSource.Factory factory;
    private final LinkedHashSet<Source> sources = new LinkedHashSet<>();
    private volatile boolean closed;
    ColdStoragePlaybackLease(DataSource.Factory factory) { this.factory = factory; }

    @Override public synchronized DataSource createDataSource() {
        if (closed) throw new IllegalStateException("Playback session closed");
        Source source = new Source(factory.createDataSource()); sources.add(source); return source;
    }
    void close() {
        ArrayList<Source> release;
        synchronized (this) { closed = true; release = new ArrayList<>(sources); sources.clear(); }
        for (Source source : release) try { source.close(); } catch (IOException ignored) { }
    }
    synchronized int activeSources() { return sources.size(); }
    private void requireOpen() throws InterruptedIOException { if (closed) throw new InterruptedIOException("Playback session closed"); }

    private final class Source implements DataSource {
        final DataSource delegate;
        Source(DataSource delegate) { this.delegate = delegate; }
        public void addTransferListener(TransferListener listener) { delegate.addTransferListener(listener); }
        public long open(DataSpec spec) throws IOException {
            requireOpen();
            try { long length = delegate.open(spec); requireOpen(); return length; }
            catch (IOException | RuntimeException failed) { delegate.close(); throw failed; }
        }
        public int read(byte[] data, int offset, int count) throws IOException {
            requireOpen(); int read = delegate.read(data, offset, count);
            if (closed) { if (read > 0) Arrays.fill(data, offset, offset + read, (byte) 0); requireOpen(); }
            return read;
        }
        public Uri getUri() { return delegate.getUri(); }
        public Map<String, List<String>> getResponseHeaders() { return delegate.getResponseHeaders(); }
        public void close() throws IOException { delegate.close(); }
    }
}
