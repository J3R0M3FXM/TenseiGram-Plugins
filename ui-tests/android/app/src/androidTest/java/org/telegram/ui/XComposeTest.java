package org.telegram.ui;

import static org.junit.Assert.*;

import android.content.Intent;
import android.webkit.WebResourceResponse;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.concurrent.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.telegram.ui.Components.XPostMediaBridge;

@RunWith(AndroidJUnit4.class)
public class XComposeTest {
  private XComposeCheckActivity activity;

  private String js(String code) throws Exception {
    CountDownLatch done = new CountDownLatch(1);
    String[] value = {null};
    InstrumentationRegistry.getInstrumentation()
        .runOnMainSync(
            () ->
                activity.web.evaluateJavascript(
                    code,
                    r -> {
                      value[0] = r;
                      done.countDown();
                    }));
    assertTrue(done.await(30, TimeUnit.SECONDS));
    return value[0];
  }

  private ActivityScenario<XComposeCheckActivity> open(String mode) throws Exception {
    Intent intent =
        new Intent(
            InstrumentationRegistry.getInstrumentation().getTargetContext(),
            XComposeCheckActivity.class);
    intent.putExtra("mode", mode);
    ActivityScenario<XComposeCheckActivity> scenario = ActivityScenario.launch(intent);
    scenario.onActivity(a -> activity = a);
    long end = System.currentTimeMillis() + 30000;
    while (System.currentTimeMillis() < end && !"true".equals(js("window.fixtureReady===true")))
      Thread.sleep(100);
    assertEquals("true", js("window.fixtureReady===true"));
    return scenario;
  }

  @Test
  public void photoAndVideoAttachToComposerButNeverClickPost() throws Exception {
    for (String mode : new String[] {"photo", "video", "blank"})
      try (ActivityScenario<XComposeCheckActivity> scenario = open(mode)) {
        long end = System.currentTimeMillis() + 15000;
        while (System.currentTimeMillis() < end && !"1".equals(js("window.attached")))
          Thread.sleep(100);
        assertEquals("1", js("window.attached"));
        assertEquals("0", js("window.posts"));
        assertEquals(
            "true",
            js(
                "window.selected.size===4&&window.selected.type==='"
                    + (mode.equals("video") ? "video/mp4" : "image/jpeg")
                    + "'"));
        assertEquals(
            "true",
            js(
                "document.querySelector('[data-testid=tweetTextarea_0]').textContent==='Cross-post"
                    + " caption'"));
        js("window.OneGramXCompose({id:'fixture',mediaUrl:'unused'})");
        assertEquals("1", js("window.attached"));
      }
  }

  @Test
  public void loginForeignOriginsExistingMediaAndOtherDraftsAreUntouched() throws Exception {
    for (String mode : new String[] {"login", "foreign", "existing", "different"})
      try (ActivityScenario<XComposeCheckActivity> scenario = open(mode)) {
        Thread.sleep(200);
        assertEquals("0", js("window.attached"));
        assertEquals("0", js("window.posts"));
        if (mode.equals("different"))
          assertEquals(
              "true",
              js(
                  "document.querySelector('[data-testid=tweetTextarea_0]').textContent==='An"
                      + " existing draft'"));
      }
  }

  @Test
  public void postIsBlockedUntilMediaPreviewExists() throws Exception {
    try (ActivityScenario<XComposeCheckActivity> scenario = open("pending")) {
      js("document.getElementById('post').click()");
      assertEquals("0", js("window.posts"));
      js(
          "let p=document.createElement('div');p.dataset.testid='attachments';p.innerHTML='<img>';document.body.appendChild(p)");
      assertEquals("0", js("window.posts"));
      js("document.getElementById('post').click()");
      assertEquals("1", js("window.posts"));
    }
  }

  @Test
  public void mediaBridgeRequiresMatchingNonceOwnerAndReadMethod() throws Exception {
    try (ActivityScenario<XComposeCheckActivity> scenario = open("photo")) {
      for (String[] request :
          new String[][] {
            {XComposeCheckActivity.URL, "POST"}, {XComposeCheckActivity.URL + "wrong", "GET"}
          }) {
        WebResourceResponse r =
            XPostMediaBridge.respond(
                request[0],
                request[1],
                XComposeCheckActivity.URL,
                activity.media,
                "image/jpeg",
                true);
        assertEquals(404, r.getStatusCode());
      }
      assertEquals(
          404,
          XPostMediaBridge.respond(
                  XComposeCheckActivity.URL,
                  "GET",
                  XComposeCheckActivity.URL,
                  activity.media,
                  "image/jpeg",
                  false)
              .getStatusCode());
      assertEquals(
          404,
          XPostMediaBridge.respond(
                  XComposeCheckActivity.URL,
                  "GET",
                  XComposeCheckActivity.URL,
                  activity.media,
                  "image/svg+xml",
                  true)
              .getStatusCode());
      assertNull(
          XPostMediaBridge.respond(
              "https://x.com/home",
              "GET",
              XComposeCheckActivity.URL,
              activity.media,
              "image/jpeg",
              true));
    }
  }
}
