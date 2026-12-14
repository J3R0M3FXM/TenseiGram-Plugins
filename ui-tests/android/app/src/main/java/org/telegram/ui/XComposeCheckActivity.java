package org.telegram.ui;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.*;
import java.io.*;
import org.json.JSONObject;
import org.telegram.ui.Components.XPostMediaBridge;

/** Offline composer fixture. No X login, upload, or real post is made. */
public class XComposeCheckActivity extends Activity {
  public WebView web;
  public File media;
  public static final String URL = "https://x.com/__onegram_x_draft/fixture/nonce";

  @Override
  public void onCreate(Bundle saved) {
    super.onCreate(saved);
    web = new WebView(this);
    web.getSettings().setJavaScriptEnabled(true);
    setContentView(web);
    String mode = getIntent().getStringExtra("mode");
    if (mode == null) mode = "photo";
    final String fixture = mode, mime = mode.equals("video") ? "video/mp4" : "image/jpeg";
    try {
      media = new File(getCacheDir(), "fixture-media");
      try (FileOutputStream out = new FileOutputStream(media)) {
        out.write(new byte[] {1, 2, 3, 4});
      }
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
    String body =
        "<main><div data-testid='tweetTextarea_0' contenteditable='true'>"
            + (mode.equals("different")
                ? "An existing draft"
                : mode.equals("blank") ? "" : "Cross-post caption")
            + "</div><input type='file' data-testid='fileInput' accept='image/*,video/*'><button"
            + " id='post' data-testid='tweetButton' onclick='window.posts++'>Post</button>"
            + (mode.equals("existing") ? "<div data-testid='attachments'><img></div>" : "")
            + "</main>";
    String stub =
        "<script>window.posts=0;window.attached=0;document.addEventListener('change',e=>{if(e.target.type==='file'){window.attached++;window.selected=e.target.files[0];if(!"
            + fixture.equals("pending")
            + "){let"
            + " previews=document.createElement('div');previews.dataset.testid='attachments';previews.innerHTML='<img"
            + " alt=\"media preview\">';document.body.appendChild(previews);}}});</script>";
    web.setWebViewClient(
        new WebViewClient() {
          @Override
          public WebResourceResponse shouldInterceptRequest(
              WebView view, WebResourceRequest request) {
            WebResourceResponse r =
                XPostMediaBridge.respond(
                    request.getUrl().toString(), request.getMethod(), URL, media, mime, true);
            return r != null
                ? r
                : new WebResourceResponse(
                    "text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
          }

          @Override
          public void onPageFinished(WebView view, String url) {
            try (InputStream in = getAssets().open("onegram-x-compose.js");
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
              byte[] b = new byte[8192];
              int n;
              while ((n = in.read(b)) != -1) out.write(b, 0, n);
              JSONObject config = new JSONObject();
              config.put("id", "fixture");
              config.put("caption", "Cross-post caption");
              config.put("mediaUrl", URL);
              config.put("name", fixture.equals("video") ? "post.mp4" : "post.jpg");
              config.put("mime", mime);
              web.evaluateJavascript(
                  out.toString("UTF-8")
                      + ";if(window.OneGramXCompose){window.OneGramXCompose("
                      + config
                      + ");if(window.OneGramXComposeBegin('fixture',4)){window.OneGramXComposeChunk('fixture','AQIDBA==');window.OneGramXComposeCommit('fixture');}}window.fixtureReady=true;",
                  null);
            } catch (Exception e) {
              throw new RuntimeException(e);
            }
          }
        });
    String base =
        mode.equals("login")
            ? "https://x.com/i/flow/login"
            : mode.equals("foreign")
                ? "https://attacker.test/compose/post"
                : "https://x.com/intent/tweet";
    web.loadDataWithBaseURL(
        base,
        "<!doctype html><html><body>" + body + stub + "</body></html>",
        "text/html",
        "UTF-8",
        base);
  }

  @Override
  public void onDestroy() {
    web.destroy();
    super.onDestroy();
  }
}
