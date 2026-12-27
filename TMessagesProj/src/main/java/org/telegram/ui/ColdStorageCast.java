package org.telegram.ui;

import android.net.Uri;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSourceInputStream;
import androidx.media3.datasource.DataSpec;
import com.google.android.gms.cast.MediaInfo;
import com.google.android.gms.cast.MediaLoadOptions;
import com.google.android.gms.cast.MediaMetadata;
import com.google.android.gms.cast.MediaSeekOptions;
import com.google.android.gms.cast.MediaStatus;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;
import fi.iki.elonen.NanoHTTPD;
import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.UUID;

// A short-lived, receiver-specific media route. No credentials, file names or cloud IDs in the URL.
final class ColdStorageCast extends NanoHTTPD {
    private final String path = "/" + UUID.randomUUID();
    private final String receiver, mime;
    private final Uri uri;
    private final long size;
    private final DataSource.Factory source;
    private final RemoteMediaClient client;
    private final CastSession session;
    private volatile boolean closed;
    private String url;
    private boolean loaded;
    private long pendingPosition;
    private final long started = android.os.SystemClock.elapsedRealtime();

    ColdStorageCast(CastSession session, Uri uri, DataSource.Factory source,
                    ColdStorageIndex.StorageItem item, long start, boolean autoplay, float speed) throws IOException {
        super(0);
        this.uri = uri;
        this.source = source;
        this.session = session;
        this.client = session.getRemoteMediaClient();
        this.size = item.size;
        InetAddress device = session.getCastDevice().getIpAddress();
        if (device == null || client == null || size <= 0) throw new IOException();
        receiver = device.getHostAddress();
        String detected = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                item.name.substring(item.name.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.ROOT));
        mime = item.mime != null && item.mime.matches("(video|audio)/[a-zA-Z0-9.+_-]+") ? item.mime :
                detected == null ? "application/octet-stream" : detected;
        String address;
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(device, 8009);
            address = socket.getLocalAddress().getHostAddress();
        }
        pendingPosition = start;
        try {
            start(SOCKET_READ_TIMEOUT, true);
            url = "http://" + address + ":" + getListeningPort() + path;
            MediaMetadata metadata = new MediaMetadata(mime.startsWith("audio/") ?
                    MediaMetadata.MEDIA_TYPE_MUSIC_TRACK : MediaMetadata.MEDIA_TYPE_MOVIE);
            metadata.putString(MediaMetadata.KEY_TITLE, item.name);
            MediaInfo info = new MediaInfo.Builder(url).setContentType(mime).setMetadata(metadata)
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED).build();
            client.load(info, new MediaLoadOptions.Builder().setAutoplay(autoplay).setPlayPosition(start).setPlaybackRate(speed).build());
        } catch (Exception error) {
            stop();
            throw new IOException(error);
        }
    }

    private boolean ownsMedia() {
        MediaInfo info = client.getMediaInfo();
        return info != null && url.equals(info.getContentId());
    }

    boolean lost() {
        if (!session.isConnected()) return true;
        if (ownsMedia()) {
            if (client.getIdleReason() == MediaStatus.IDLE_REASON_ERROR) return true;
            if (client.isPlaying() || client.isPaused() || client.isBuffering()) loaded = true;
        } else if (loaded) return true;
        return !loaded && android.os.SystemClock.elapsedRealtime() - started > 20000;
    }

    boolean finished() { return loaded && client.getIdleReason() == MediaStatus.IDLE_REASON_FINISHED; }
    boolean playing() { return client.isPlaying() || client.isBuffering(); }
    long position() {
        if (loaded && ownsMedia()) pendingPosition = client.getApproximateStreamPosition();
        return pendingPosition;
    }
    void seek(long value) {
        if (ownsMedia()) client.seek(new MediaSeekOptions.Builder().setPosition(value).build());
    }
    void toggle() {
        if (!ownsMedia()) return;
        if (playing()) client.pause(); else client.play();
    }
    void speed(float value) { if (ownsMedia()) client.setPlaybackRate(value); }
    void volume(float value) { if (ownsMedia()) client.setStreamVolume(value); }
    float volume() {
        MediaStatus status = client.getMediaStatus();
        return status == null ? 1f : (float) status.getStreamVolume();
    }

    void release() {
        closed = true;
        try {
            if (session.isConnected() && ownsMedia() && !finished()) client.stop();
        } catch (IllegalStateException disconnected) {
            // The receiver has already disconnected.
        }
        new Thread(this::stop, "CloseMediaRoute").start();
    }

    @Override public Response serve(IHTTPSession request) {
        if (closed || !path.equals(request.getUri()) || !receiver.equals(request.getRemoteIpAddress()))
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "");
        if (request.getMethod() == Method.OPTIONS) {
            Response response = newFixedLengthResponse("");
            response.addHeader("Access-Control-Allow-Origin", "*");
            response.addHeader("Access-Control-Allow-Headers", "Range");
            response.addHeader("Access-Control-Allow-Methods", "GET, HEAD, OPTIONS");
            return response;
        }
        if (request.getMethod() != Method.GET && request.getMethod() != Method.HEAD)
            return newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, "text/plain", "");
        String range = request.getHeaders().get("range");
        long[] bounds = ColdStorageControls.range(range, size);
        if (bounds == null) {
            Response response = newFixedLengthResponse(Response.Status.RANGE_NOT_SATISFIABLE, "text/plain", "");
            response.addHeader("Content-Range", "bytes */" + size);
            return response;
        }
        long length = bounds[1] - bounds[0] + 1;
        DataSpec spec = new DataSpec.Builder().setUri(uri).setPosition(bounds[0]).setLength(length).build();
        DataSourceInputStream bytes = new DataSourceInputStream(source.createDataSource(), spec);
        Response response = newFixedLengthResponse(range == null ? Response.Status.OK :
                Response.Status.PARTIAL_CONTENT, mime, bytes, length);
        response.addHeader("Accept-Ranges", "bytes");
        response.addHeader("Cache-Control", "no-store");
        response.addHeader("Access-Control-Allow-Origin", "*");
        if (range != null) response.addHeader("Content-Range", "bytes " + bounds[0] + "-" + bounds[1] + "/" + size);
        return response;
    }
}
