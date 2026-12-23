package org.telegram.ui;

import android.content.res.AssetManager;
import android.net.Uri;
import android.webkit.WebResourceResponse;
import org.json.JSONObject;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Manifest-only app assets, restricted to the HTTPS origin issued by Telegram for the PRIME bot. */
final class PrimeAppAssets {
    static final int UI_BUILD = 7313;
    static final String ASSET_BASE = "/__onegram_ui/7313/";
    private final AssetManager manager;
    private final Map<String, String> mimeTypes = new HashMap<>();
    private volatile Uri telegramUrl;

    PrimeAppAssets(AssetManager manager) {
        this.manager = manager;
        try (InputStream in = manager.open("prime-ui/manifest.json")) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) bytes.write(buffer, 0, n);
            JSONObject files = new JSONObject(bytes.toString("UTF-8")).getJSONObject("files");
            Iterator<String> keys = files.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                mimeTypes.put(key, files.getJSONObject(key).getString("mime"));
            }
        } catch (Exception ignored) {
            // Missing or damaged assets cannot silently load a different application.
        }
    }

    String readIndex() {
        try (InputStream in = manager.open("prime-ui/index.html")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192]; int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        } catch (Exception error) { throw new IllegalStateException("PRIME UI bundle unavailable", error); }
    }

    boolean bindTelegramUrl(String value) {
        Uri uri = value == null ? null : Uri.parse(value);
        if (uri == null || !"https".equals(uri.getScheme()) || uri.getHost() == null
                || uri.getUserInfo() != null || !mimeTypes.containsKey("/index.html")) return false;
        telegramUrl = uri;
        return true;
    }

    boolean sameOrigin(Uri uri) {
        Uri trusted = telegramUrl;
        return trusted != null && uri != null && "https".equals(uri.getScheme())
                && trusted.getHost().equalsIgnoreCase(uri.getHost())
                && trusted.getPort() == uri.getPort() && uri.getUserInfo() == null;
    }

    WebResourceResponse intercept(Uri uri, boolean mainFrame, String method) {
        Uri trusted = telegramUrl;
        if (trusted == null || uri == null || !"GET".equals(method)
                || !"https".equals(uri.getScheme()) || uri.getHost() == null
                || !trusted.getHost().equalsIgnoreCase(uri.getHost())
                || trusted.getPort() != uri.getPort() || uri.getUserInfo() != null) return null;
        String path = uri.getPath();
        if (path == null || path.contains("..") || path.contains("\\") || path.indexOf('\0') >= 0) return null;
        if (mainFrame && (path.equals(trusted.getPath()) || path.equals("/") || path.equals("/admin")
                || path.equals("/admin/") || path.equals("/index.html"))) path = "/index.html";
        if (path.startsWith(ASSET_BASE)) path = "/" + path.substring(ASSET_BASE.length());
        String mime = mimeTypes.get(path);
        // RPC calls, uploads and media URLs outside the manifest remain normal HTTPS requests.
        if (mime == null) return null;
        try {
            InputStream stream = manager.open("prime-ui" + path);
            Map<String, String> headers = new HashMap<>();
            headers.put("Cache-Control", "no-store");
            headers.put("X-Content-Type-Options", "nosniff");
            return new WebResourceResponse(mime, "UTF-8", 200, "OK", headers, stream);
        } catch (Exception ignored) {
            return new WebResourceResponse("text/plain", "UTF-8", 503, "Unavailable", new HashMap<>(),
                new ByteArrayInputStream("PRIME assets unavailable. Restart or update OneGram.".getBytes(StandardCharsets.UTF_8)));
        }
    }
}
