package org.telegram.ui;

import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.TenseiXCrossPost;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.XPostDraftStore;
import org.telegram.ui.Components.XPostMediaBridge;
import org.telegram.ui.Components.XWebPolicy;
import org.telegram.ui.Components.composer.MessagingUi;
import org.telegram.ui.Components.glass.GlassTabView;

/** The normal mobile X website, in an origin-isolated WebView with a native proprietary footer. */
public class XServiceActivity extends BaseFragment {
  private WebView web;
  private FrameLayout root;
  private ProprietaryFooterView footer;
  private LinearLayout navigation;
  private TextView error;
  private ProgressBar progress;
  private ValueCallback<Uri[]> fileChooser;
  private String mediaScript = "", composeScript = "", draftId;
  private volatile XPostDraftStore.Draft composeDraft;
  private final String mediaNonce = UUID.randomUUID().toString();
  private LinearLayout draftPanel;
  private TextView draftText;
  private int draftPanelHeightDp = 92;
  private FrameLayout.LayoutParams bodyLayout, progressLayout;
  private boolean draftWatching;
  private String injectedDraft, transferAttempt;
  private long documentGeneration;
  private MediaTransfer transfer;
  private static final int INLINE_MEDIA_LIMIT = 32 * 1024 * 1024;

  private static final class MediaTransfer {
    final long generation;
    final String id;
    final FileInputStream input;
    boolean closed;

    MediaTransfer(long generation, String id, FileInputStream input) {
      this.generation = generation;
      this.id = id;
      this.input = input;
    }

    synchronized void close() {
      if (closed) return;
      closed = true;
      try {
        input.close();
      } catch (Exception ignored) {
      }
    }
  }

  private final Runnable draftWatcher =
      new Runnable() {
        @Override
        public void run() {
          if (!draftWatching || web == null) return;
          refreshDraftPanel();
          pollComposeState();
          AndroidUtilities.runOnUIThread(this, 1500);
        }
      };

  public XServiceActivity() {
    super();
  }

  public XServiceActivity(String id) {
    super(draftArguments(id));
    draftId = id;
  }

  private static Bundle draftArguments(String id) {
    Bundle b = new Bundle();
    b.putString("x_draft_id", id);
    return b;
  }

  private long lastTouch;
  private Uri pendingDownload;
  private static final int X_FILE_REQUEST = 5484;

  @Override
  public ActionBar createActionBar(Context context) {
    ActionBar bar = super.createActionBar(context);
    bar.setAddToContainer(false);
    bar.setVisibility(View.GONE);
    return bar;
  }

  @Override
  public boolean isLightStatusBar() {
    return !Theme.isCurrentThemeDark();
  }

  @Override
  public View createView(Context context) {
    root = new FrameLayout(context);
    fragmentView = root;
    if (draftId == null && getArguments() != null) draftId = getArguments().getString("x_draft_id");
    web = new WebView(context);
    WebSettings settings = web.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setAllowFileAccess(false);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    if (Build.VERSION.SDK_INT >= 26) settings.setSafeBrowsingEnabled(true);
    CookieManager.getInstance().setAcceptCookie(true);
    int dockHeight =
        56 + ProprietaryFooterView.HEIGHT_DP + ProprietaryFooterView.NAVIGATION_HEADROOM_DP;
    FrameLayout.LayoutParams body = LayoutHelper.createFrame(-1, -1);
    body.topMargin = AndroidUtilities.statusBarHeight;
    body.bottomMargin = AndroidUtilities.dp(dockHeight);
    root.addView(web, body);
    bodyLayout = body;
    error = new TextView(context);
    error.setText("X could not load. Tap to retry.");
    error.setGravity(Gravity.CENTER);
    error.setVisibility(View.GONE);
    error.setOnClickListener(
        v -> {
          error.setVisibility(View.GONE);
          web.reload();
        });
    root.addView(error, new FrameLayout.LayoutParams(body));
    progress = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
    FrameLayout.LayoutParams loading = LayoutHelper.createFrame(-1, 2, Gravity.TOP);
    loading.topMargin = AndroidUtilities.statusBarHeight;
    root.addView(progress, loading);
    progressLayout = loading;
    createDraftPanel(context);
    FrameLayout dock = new FrameLayout(context);
    root.addView(dock, LayoutHelper.createFrame(-1, dockHeight, Gravity.BOTTOM));
    navigation = new LinearLayout(context);
    navigation.setGravity(Gravity.CENTER_VERTICAL);
    GlassTabView.TabAnimation[] icons = {
      GlassTabView.TabAnimation.CHATS,
      GlassTabView.TabAnimation.SETTINGS,
      GlassTabView.TabAnimation.PROFILE,
      GlassTabView.TabAnimation.X,
      GlassTabView.TabAnimation.WALLET,
      GlassTabView.TabAnimation.GIFT
    };
    int[] labels = {
      R.string.MainTabsChats,
      R.string.Settings,
      R.string.MainTabsProfile,
      R.string.MainTabsX,
      R.string.MainTabsAdmin,
      R.string.MainTabsShopfront
    };
    for (int i = 0; i < icons.length; i++) {
      final int index = i;
      GlassTabView tab =
          GlassTabView.createMainTab(context, getResourceProvider(), icons[i], labels[i]);
      tab.setSelected(i == 3, false);
      tab.setOnClickListener(v -> selectTab(index));
      navigation.addView(tab, new LinearLayout.LayoutParams(0, -1, 1f));
    }
    footer = ProprietaryFooterView.addBelowNavigation(dock, navigation, AndroidUtilities.dp(56));
    refreshTheme();
    try (InputStream input = context.getAssets().open("onegram-x-media.js");
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[8192];
      int count;
      while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
      mediaScript = output.toString("UTF-8");
    } catch (Exception exception) {
      FileLog.e(exception);
    }
    try (InputStream input = context.getAssets().open("onegram-x-compose.js");
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[8192];
      int count;
      while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
      composeScript = output.toString("UTF-8");
    } catch (Exception exception) {
      FileLog.e(exception);
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
      WebViewCompat.addDocumentStartJavaScript(
          web,
          mediaScript,
          new HashSet<>(
              Arrays.asList(
                  "https://x.com",
                  "https://*.x.com",
                  "https://twitter.com",
                  "https://*.twitter.com")));
    }
    web.setOnTouchListener(
        (view, event) -> {
          if (event.getActionMasked() == MotionEvent.ACTION_DOWN
              || event.getActionMasked() == MotionEvent.ACTION_UP)
            lastTouch = SystemClock.uptimeMillis();
          return false;
        });
    web.setWebViewClient(
        new WebViewClient() {
          @Override
          public WebResourceResponse shouldInterceptRequest(
              WebView view, WebResourceRequest request) {
            XPostDraftStore.Draft d = composeDraft;
            return XPostMediaBridge.respond(
                request.getUrl().toString(),
                request.getMethod(),
                d == null ? "" : mediaUrl(d),
                d == null ? null : TenseiXCrossPost.store().media(d),
                d == null ? "" : d.mime,
                d != null && ownsDraft(d) && "ready".equals(d.state));
          }

          @Override
          public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return route(request.getUrl(), request.isForMainFrame(), request.hasGesture());
          }

          @Override
          public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return route(Uri.parse(url), true, SystemClock.uptimeMillis() - lastTouch < 1500);
          }

          @Override
          public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            documentGeneration++;
            transferAttempt = null;
            injectedDraft = null;
            cancelTransfer();
            error.setVisibility(View.GONE);
            progress.setVisibility(View.VISIBLE);
          }

          @Override
          public void onPageFinished(WebView view, String url) {
            if (XWebPolicy.isXPage(url)) view.evaluateJavascript(mediaScript, null);
            progress.setVisibility(View.GONE);
            injectedDraft = null;
            injectCompose();
          }

          @Override
          public void onReceivedError(
              WebView view, WebResourceRequest request, WebResourceError failure) {
            if (request.isForMainFrame()) {
              error.setVisibility(View.VISIBLE);
              progress.setVisibility(View.GONE);
            }
          }
        });
    web.setWebChromeClient(
        new WebChromeClient() {
          @Override
          public void onProgressChanged(WebView view, int value) {
            progress.setProgress(value);
            progress.setVisibility(value < 100 ? View.VISIBLE : View.GONE);
          }

          @Override
          public boolean onShowFileChooser(
              WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            if (fileChooser != null) fileChooser.onReceiveValue(null);
            fileChooser = callback;
            XPostDraftStore.Draft d = composeDraft;
            if (d != null
                && ownsDraft(d)
                && "ready".equals(d.state)
                && XWebPolicy.isXPage(view.getUrl())
                && params.getMode() != FileChooserParams.MODE_SAVE) {
              cancelTransfer();
              transferAttempt = d.id + ":" + documentGeneration;
              view.evaluateJavascript(
                  "window.OneGramXNativePicker&&window.OneGramXNativePicker()", null);
              new AlertDialog.Builder(getParentActivity())
                  .setTitle("Attach Cross-Post Media")
                  .setMessage("Use the photo or video prepared for this X draft?")
                  .setPositiveButton(
                      "Use Prepared Media",
                      (dialog, which) -> {
                        if (fileChooser == callback) {
                          try {
                            if (!ownsDraft(d)) throw new IllegalStateException("Account changed");
                            Uri uri =
                                androidx.core.content.FileProvider.getUriForFile(
                                    getContext(),
                                    org.telegram.messenger.ApplicationLoader.getApplicationId()
                                        + ".provider",
                                    TenseiXCrossPost.store().media(d));
                            fileChooser = null;
                            callback.onReceiveValue(new Uri[] {uri});
                          } catch (Exception failure) {
                            FileLog.e(failure);
                            cancelFileChooser();
                            Toast.makeText(
                                    getContext(),
                                    "Prepared media is unavailable",
                                    Toast.LENGTH_SHORT)
                                .show();
                          }
                        }
                      })
                  .setNeutralButton(
                      "Choose Another File", (dialog, which) -> openFileChooser(params))
                  .setNegativeButton("Cancel", (dialog, which) -> cancelFileChooser())
                  .setOnCancelListener(dialog -> cancelFileChooser())
                  .show();
            } else openFileChooser(params);
            return true;
          }
        });
    refreshDraftPanel();
    web.loadUrl(
        composeDraft != null ? XWebPolicy.composeUrl(composeDraft.caption) : "https://x.com/home");
    return root;
  }

  private boolean ownsDraft(XPostDraftStore.Draft d) {
    return d.account == currentAccount
        && UserConfig.getInstance(currentAccount).getClientUserId() == d.owner;
  }

  private String mediaUrl(XPostDraftStore.Draft d) {
    return "https://x.com/__onegram_x_draft/" + d.id + "/" + mediaNonce;
  }

  private void openFileChooser(WebChromeClient.FileChooserParams params) {
    try {
      startActivityForResult(params.createIntent(), X_FILE_REQUEST);
    } catch (Exception failure) {
      cancelFileChooser();
    }
  }

  private void cancelFileChooser() {
    if (fileChooser != null) {
      ValueCallback<Uri[]> callback = fileChooser;
      fileChooser = null;
      callback.onReceiveValue(null);
    }
  }

  private void createDraftPanel(Context context) {
    draftPanel = new LinearLayout(context);
    draftPanel.setOrientation(LinearLayout.VERTICAL);
    draftPanel.setPadding(
        AndroidUtilities.dp(8), AndroidUtilities.dp(4), AndroidUtilities.dp(8), 0);
    float fontScale =
        context.getResources().getDisplayMetrics().scaledDensity
            / context.getResources().getDisplayMetrics().density;
    draftPanelHeightDp = Math.max(108, (int) (50 * fontScale + 58));
    FrameLayout.LayoutParams panel = LayoutHelper.createFrame(-1, draftPanelHeightDp, Gravity.TOP);
    panel.topMargin = AndroidUtilities.statusBarHeight;
    root.addView(draftPanel, panel);
    draftText = new TextView(context);
    draftText.setTextSize(13);
    draftText.setMaxLines(3);
    draftPanel.addView(
        draftText, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(48 * fontScale)));
    LinearLayout buttons = new LinearLayout(context);
    draftPanel.addView(buttons, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(42)));
    String[] labels = {"Load in X", "Caption", "Drafts", "Done"};
    for (int i = 0; i < labels.length; i++) {
      final int index = i;
      TextView button =
          MessagingUi.action(
              context,
              labels[i],
              null,
              new MessagingUi.Colors(
                  0,
                  getThemedColor(Theme.key_windowBackgroundWhite),
                  getThemedColor(Theme.key_dialogTextBlack),
                  getThemedColor(Theme.key_windowBackgroundWhiteGrayText),
                  getThemedColor(Theme.key_divider),
                  0,
                  getThemedColor(Theme.key_windowBackgroundWhiteBlueText)),
              false);
      button.setTextSize(12);
      button.setPadding(0, 0, 0, 0);
      buttons.addView(button, new LinearLayout.LayoutParams(0, -1, 1));
      button.setOnClickListener(
          v -> {
            if (index == 0) {
              if (composeDraft == null) {
                showDrafts();
                return;
              }
              if (!"ready".equals(composeDraft.state)) TenseiXCrossPost.retry(composeDraft);
              cancelTransfer();
              injectedDraft = null;
              transferAttempt = null;
              web.loadUrl(XWebPolicy.composeUrl(composeDraft.caption));
            } else if (index == 1 && composeDraft != null) {
              ((ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE))
                  .setPrimaryClip(ClipData.newPlainText("X caption", composeDraft.caption));
              Toast.makeText(context, "Caption copied", Toast.LENGTH_SHORT).show();
            } else if (index == 2) showDrafts();
            else if (index == 3 && composeDraft != null) {
              final XPostDraftStore.Draft d = composeDraft;
              new AlertDialog.Builder(getParentActivity())
                  .setTitle("Finish This OneGram Draft?")
                  .setMessage(
                      "Remove the local media draft from OneGram? Posts and drafts on X are not"
                          + " deleted.")
                  .setPositiveButton(
                      "Remove",
                      (dialog, which) -> {
                        try {
                          TenseiXCrossPost.store()
                              .close(d.id, currentAccount, getUserConfig().getClientUserId());
                        } catch (Exception e) {
                          FileLog.e(e);
                        }
                        cancelTransfer();
                        transferAttempt = null;
                        composeDraft = null;
                        draftId = null;
                        injectedDraft = null;
                        refreshDraftPanel();
                        web.loadUrl("https://x.com/home");
                      })
                  .setNegativeButton("Cancel", null)
                  .show();
            }
          });
    }
  }

  private void showDrafts() {
    ArrayList<XPostDraftStore.Draft> drafts =
        TenseiXCrossPost.store().list(currentAccount, getUserConfig().getClientUserId());
    if (drafts.isEmpty()) {
      Toast.makeText(getContext(), "No OneGram X drafts on this device", Toast.LENGTH_SHORT).show();
      return;
    }
    CharSequence[] items = new CharSequence[drafts.size()];
    for (int i = 0; i < items.length; i++) {
      XPostDraftStore.Draft d = drafts.get(i);
      String caption = d.caption.replace('\n', ' ');
      if (caption.length() > 48) caption = caption.substring(0, 48) + "…";
      items[i] =
          ("video/mp4".equals(d.mime) ? "Video" : "Photo")
              + " · "
              + d.state
              + " · "
              + (caption.isEmpty() ? "No caption" : caption);
    }
    new AlertDialog.Builder(getParentActivity())
        .setTitle("OneGram Drafts · Saved on This Device")
        .setItems(
            items,
            (dialog, which) -> {
              cancelTransfer();
              transferAttempt = null;
              composeDraft = drafts.get(which);
              draftId = composeDraft.id;
              injectedDraft = null;
              refreshDraftPanel();
              if (!"ready".equals(composeDraft.state)) TenseiXCrossPost.retry(composeDraft);
              web.loadUrl(XWebPolicy.composeUrl(composeDraft.caption));
            })
        .show();
  }

  private void refreshDraftPanel() {
    if (draftPanel == null) return;
    if (draftId != null) {
      XPostDraftStore.Draft d =
          TenseiXCrossPost.store().get(draftId, currentAccount, getUserConfig().getClientUserId());
      composeDraft = d != null && !"closed".equals(d.state) ? d : null;
    }
    int count =
        TenseiXCrossPost.store().list(currentAccount, getUserConfig().getClientUserId()).size();
    boolean visible = composeDraft != null || count > 0;
    draftPanel.setVisibility(visible ? View.VISIBLE : View.GONE);
    int top =
        AndroidUtilities.statusBarHeight + (visible ? AndroidUtilities.dp(draftPanelHeightDp) : 0);
    if (bodyLayout.topMargin != top) {
      bodyLayout.topMargin = top;
      web.setLayoutParams(bodyLayout);
      FrameLayout.LayoutParams e = (FrameLayout.LayoutParams) error.getLayoutParams();
      e.topMargin = top;
      error.setLayoutParams(e);
      progressLayout.topMargin = top;
      progress.setLayoutParams(progressLayout);
    }
    if (composeDraft == null)
      draftText.setText(count + " OneGram drafts on this device. Tap Drafts to load one in X.");
    else if (!"ready".equals(composeDraft.state))
      draftText.setText("Preparing local media. Tap Load in X to retry.");

    injectCompose();
  }

  private void injectCompose() {
    XPostDraftStore.Draft d = composeDraft;
    if (web == null
        || d == null
        || !ownsDraft(d)
        || !"ready".equals(d.state)
        || !XWebPolicy.isXPage(web.getUrl())
        || d.id.equals(injectedDraft)
        || composeScript.isEmpty()) return;
    try {
      JSONObject config = new JSONObject();
      config.put("id", d.id);
      config.put("mediaUrl", mediaUrl(d));
      config.put("mime", d.mime);
      config.put("name", TenseiXCrossPost.store().media(d).getName());
      config.put("caption", d.caption);
      web.evaluateJavascript(
          composeScript
              + ";window.OneGramXCompose&&window.OneGramXCompose("
              + config.toString()
              + ");",
          null);
      injectedDraft = d.id;
      draftText.setText("OneGram draft loaded. Preparing caption and media in X…");
    } catch (Exception error) {
      FileLog.e(error);
    }
  }

  private void cancelTransfer() {
    if (transfer != null) {
      transfer.close();
      transfer = null;
    }
  }

  private boolean validTransfer(MediaTransfer value) {
    return web != null
        && value.generation == documentGeneration
        && composeDraft != null
        && value.id.equals(composeDraft.id)
        && ownsDraft(composeDraft)
        && !value.closed;
  }

  private void pollComposeState() {
    XPostDraftStore.Draft d = composeDraft;
    if (web == null
        || d == null
        || !ownsDraft(d)
        || !"ready".equals(d.state)
        || !XWebPolicy.isXPage(web.getUrl())) return;
    final long page = documentGeneration;
    web.evaluateJavascript(
        "window.OneGramXComposeStatus?window.OneGramXComposeStatus():null",
        value -> {
          if (web == null
              || page != documentGeneration
              || composeDraft == null
              || !d.id.equals(composeDraft.id)
              || !ownsDraft(d)) return;
          try {
            if ("null".equals(value)) return;
            JSONObject state = new JSONObject(value);
            if (!d.id.equals(state.optString("id"))) return;
            String status = state.optString("status");
            if (state.optBoolean("preview")) {
              draftText.setText(
                  "Media preview is visible in X. Review caption and account, then tap Post. Done"
                      + " clears only the OneGram draft.");
              return;
            }
            if ("existing-draft".equals(status)) {
              draftText.setText(
                  "X has a different composer draft. Review or clear it first; OneGram will not"
                      + " overwrite it.");
              return;
            }
            if ("waiting-composer".equals(status)) {
              draftText.setText(
                  "Sign in to X and open its composer. This draft is stored in OneGram, not X's"
                      + " Drafts.");
              return;
            }
            if ("receiving".equals(status)) {
              draftText.setText("Attaching local media to X…");
              return;
            }
            if ("waiting-preview".equals(status) || "use-photo-button".equals(status)) {
              draftText.setText(
                  "Waiting for X's media preview. If needed, tap X's photo button and choose Use"
                      + " Prepared Media. Text-only posting is blocked for this draft.");
              return;
            }
            startMediaTransfer(d, page);
          } catch (Exception e) {
            FileLog.e(e);
          }
        });
  }

  private void startMediaTransfer(XPostDraftStore.Draft d, long page) {
    String key = d.id + ":" + page;
    if (key.equals(transferAttempt)) return;
    transferAttempt = key;
    File file = TenseiXCrossPost.store().media(d);
    if (file.length() > INLINE_MEDIA_LIMIT) {
      draftText.setText(
          "Large video: tap X's photo/video button, then Use Prepared Media. Wait for X's preview"
              + " before posting.");
      return;
    }
    cancelTransfer();
    web.evaluateJavascript(
        "window.OneGramXComposeBegin(" + JSONObject.quote(d.id) + "," + file.length() + ")",
        result -> {
          if (!"true".equals(result) || web == null || page != documentGeneration || !ownsDraft(d))
            return;
          Utilities.globalQueue.postRunnable(
              () -> {
                try {
                  MediaTransfer next = new MediaTransfer(page, d.id, new FileInputStream(file));
                  AndroidUtilities.runOnUIThread(
                      () -> {
                        if (web == null
                            || page != documentGeneration
                            || composeDraft == null
                            || !d.id.equals(composeDraft.id)
                            || !ownsDraft(d)) {
                          next.close();
                          return;
                        }
                        transfer = next;
                        readMediaChunk(next);
                      });
                } catch (Exception e) {
                  FileLog.e(e);
                }
              });
        });
  }

  private void readMediaChunk(MediaTransfer value) {
    Utilities.globalQueue.postRunnable(
        () -> {
          if (!validTransfer(value)) {
            value.close();
            return;
          }
          try {
            byte[] buffer = new byte[65536];
            int size = value.input.read(buffer);
            String chunk =
                size < 0
                    ? null
                    : android.util.Base64.encodeToString(
                        buffer, 0, size, android.util.Base64.NO_WRAP);
            AndroidUtilities.runOnUIThread(
                () -> {
                  if (!validTransfer(value)) {
                    value.close();
                    return;
                  }
                  if (chunk == null) {
                    value.close();
                    transfer = null;
                    web.evaluateJavascript(
                        "window.OneGramXComposeCommit(" + JSONObject.quote(value.id) + ")",
                        ignored -> pollComposeState());
                  } else
                    web.evaluateJavascript(
                        "window.OneGramXComposeChunk("
                            + JSONObject.quote(value.id)
                            + ","
                            + JSONObject.quote(chunk)
                            + ")",
                        accepted -> {
                          if ("true".equals(accepted)) readMediaChunk(value);
                          else {
                            value.close();
                            transfer = null;
                            draftText.setText(
                                "Tap X's photo button and choose Use Prepared Media. Wait for the"
                                    + " preview before posting.");
                          }
                        });
                });
          } catch (Exception e) {
            value.close();
            FileLog.e(e);
          }
        });
  }

  private boolean route(Uri uri, boolean mainFrame, boolean gesture) {
    if ("onegram-x-download".equals(uri.getScheme())) {
      if (mainFrame
          && gesture
          && SystemClock.uptimeMillis() - lastTouch < 2000
          && XWebPolicy.isXPage(web.getUrl())) download(uri);
      return true;
    }
    if (!mainFrame) return false;
    if (XWebPolicy.isXPage(uri.toString())) return false;
    if ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))
      Browser.openUrl(getParentActivity(), uri);
    return true;
  }

  private void download(Uri action) {
    String url = action.getQueryParameter("url"),
        username = action.getQueryParameter("username"),
        postId = action.getQueryParameter("postId");
    int mediaIndex, mediaCount;
    try {
      mediaIndex = Integer.parseInt(action.getQueryParameter("mediaIndex"));
      mediaCount = Integer.parseInt(action.getQueryParameter("mediaCount"));
    } catch (Exception invalid) {
      return;
    }
    if (!XWebPolicy.hasPostId(postId)
        || mediaCount < 1
        || mediaCount > 100
        || mediaIndex < 0
        || mediaIndex >= mediaCount) return;
    if (!XWebPolicy.isMedia(url)) return;
    if (!XWebPolicy.hasAuthor(username)) {
      Toast.makeText(
              getContext(), "The X author is still loading. Try again shortly.", Toast.LENGTH_SHORT)
          .show();
      return;
    }
    if (Build.VERSION.SDK_INT < 29
        && getContext().checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      pendingDownload = action;
      getParentActivity()
          .requestPermissions(
              new String[] {android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 5485);
      return;
    }
    try {
      Uri uri = Uri.parse(url);
      String extension =
          "video.twimg.com".equals(uri.getHost()) ? "mp4" : uri.getQueryParameter("format");
      if (extension == null) {
        String path = uri.getPath();
        int dot = path.lastIndexOf('.');
        extension = dot >= 0 ? path.substring(dot + 1) : "jpg";
      }
      extension = extension.toLowerCase(Locale.ROOT);
      if (!Arrays.asList("mp4", "jpg", "jpeg", "png", "webp", "gif").contains(extension))
        extension = "jpg";
      String filename = XWebPolicy.fileName(username, postId, mediaIndex, mediaCount, extension);
      DownloadManager.Request request = new DownloadManager.Request(uri);
      request.setTitle(filename);
      request.setDescription("X media");
      request.setMimeType(
          "mp4".equals(extension)
              ? "video/mp4"
              : "image/" + ("jpg".equals(extension) ? "jpeg" : extension));
      request.setNotificationVisibility(
          DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
      request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename);
      request.addRequestHeader("User-Agent", web.getSettings().getUserAgentString());
      String cookies = CookieManager.getInstance().getCookie(url);
      if (cookies != null && !cookies.isEmpty()) request.addRequestHeader("Cookie", cookies);
      ((DownloadManager) getContext().getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(request);
      Toast.makeText(getContext(), "Downloading " + filename, Toast.LENGTH_SHORT).show();
    } catch (Exception failure) {
      FileLog.e(failure);
      Toast.makeText(getContext(), "The media could not be downloaded.", Toast.LENGTH_SHORT).show();
    }
  }

  private void selectTab(int index) {
    if (index == 3) return;
    if (index >= 4) {
      Bundle args = new Bundle();
      args.putString(
          PrimeServiceActivity.ARG_MODE,
          index == 4 ? PrimeServiceActivity.MODE_ADMIN : PrimeServiceActivity.MODE_SHOP);
      PrimeServiceActivity service = new PrimeServiceActivity(args);
      service.setCurrentAccount(currentAccount);
      presentFragment(service, true);
      return;
    }
    if (getParentActivity() instanceof LaunchActivity) {
      for (BaseFragment fragment :
          ((LaunchActivity) getParentActivity()).getActionBarLayout().getFragmentStack()) {
        if (fragment instanceof MainTabsActivity) {
          MainTabsActivity main = (MainTabsActivity) fragment;
          finishFragment();
          AndroidUtilities.runOnUIThread(() -> main.selectMainTabFromService(index), 220);
          return;
        }
      }
    }
    finishFragment();
  }

  private void refreshTheme() {
    int surface = getThemedColor(Theme.key_windowBackgroundWhite),
        text = getThemedColor(Theme.key_dialogTextBlack);
    if (root != null) root.setBackgroundColor(surface);
    if (navigation != null) {
      navigation.setBackgroundColor(surface);
      for (int i = 0; i < navigation.getChildCount(); i++)
        ((GlassTabView) navigation.getChildAt(i)).updateColorsLottie();
    }
    if (error != null) {
      error.setTextColor(text);
      error.setBackgroundColor(surface);
    }
    if (draftPanel != null) {
      draftPanel.setBackgroundColor(surface);
      draftText.setTextColor(text);
    }
    if (footer != null) footer.setThemeColors(surface, text, Theme.isCurrentThemeDark());
  }

  @Override
  public ArrayList<ThemeDescription> getThemeDescriptions() {
    ArrayList<ThemeDescription> values = super.getThemeDescriptions();
    ThemeDescription.ThemeDescriptionDelegate refresh = this::refreshTheme;
    for (int key :
        new int[] {
          Theme.key_windowBackgroundWhite,
          Theme.key_dialogTextBlack,
          Theme.key_glass_tabSelected,
          Theme.key_glass_tabUnselected,
          Theme.key_glass_tabSelectedText
        }) values.add(new ThemeDescription(null, 0, null, null, null, refresh, key));
    return values;
  }

  @Override
  public void onRequestPermissionsResultFragment(int request, String[] permissions, int[] results) {
    super.onRequestPermissionsResultFragment(request, permissions, results);
    if (request == 5485) {
      Uri action = pendingDownload;
      pendingDownload = null;
      if (results.length > 0
          && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
          && action != null) download(action);
    }
  }

  @Override
  public void onActivityResultFragment(int request, int result, Intent data) {
    super.onActivityResultFragment(request, result, data);
    if (request == X_FILE_REQUEST && fileChooser != null) {
      fileChooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
      fileChooser = null;
    }
  }

  @Override
  public boolean onBackPressed(boolean invoked) {
    if (web != null && web.canGoBack()) {
      if (invoked) web.goBack();
      return false;
    }
    return super.onBackPressed(invoked);
  }

  @Override
  public void onPause() {
    draftWatching = false;
    AndroidUtilities.cancelRunOnUIThread(draftWatcher);
    super.onPause();
    if (web != null) web.onPause();
    CookieManager.getInstance().flush();
  }

  @Override
  public void onResume() {
    super.onResume();
    if (web != null) web.onResume();
    refreshTheme();
    if (!draftWatching) {
      draftWatching = true;
      draftWatcher.run();
    }
  }

  @Override
  public void onFragmentDestroy() {
    cancelTransfer();
    draftWatching = false;
    AndroidUtilities.cancelRunOnUIThread(draftWatcher);
    if (fileChooser != null) {
      fileChooser.onReceiveValue(null);
      fileChooser = null;
    }
    if (web != null) {
      web.stopLoading();
      AndroidUtilities.removeFromParent(web);
      web.destroy();
      web = null;
    }
    super.onFragmentDestroy();
  }
}
