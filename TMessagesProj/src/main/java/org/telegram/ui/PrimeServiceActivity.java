package org.telegram.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebResourceResponse;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RetainedServiceSessions;
import org.telegram.ui.Components.glass.GlassTabView;
import org.telegram.ui.Stars.StarsController;
import org.telegram.ui.bots.BotWebViewSheet;
import org.telegram.ui.web.BotWebViewContainer;

/**
 * Original PRIME application bundled inside the OneGram tab, using Telegram's native Mini App
 * bridge.
 */
public class PrimeServiceActivity extends BaseFragment {
  public static final String ARG_MODE = "prime_mode";
  public static final String MODE_SHOP = "shop", MODE_ADMIN = "admin";
  private static final String BOT = "primenetworkphbot";
  private static final int SERVICE_FOOTER_HEIGHT_DP = DialogsActivity.MAIN_TABS_HEIGHT;
  private final String mode;
  private int card;
  private BotWebViewContainer web;
  private TextView status;
  private FrameLayout dock;
  private LinearLayout footerNavigation;
  private ProprietaryFooterView proprietaryFooter;
  private boolean splashVisible = true;
  private PrimeAppAssets assets;
  private long botId, queryId;
  private int requestId, generation;
  private int recipientRequestId;
  private long recipientRequestedAt;
  private boolean destroyed, closingConfirmation;
  private static PrimeServiceActivity active;
  private static final RetainedServiceSessions<PrimeServiceActivity> sessions =
      new RetainedServiceSessions<>(PrimeServiceActivity::disposeSession);
  private PrimeServiceActivity controller, sessionHost;
  private android.app.Activity sessionActivity;
  private long sessionOwner;

  public static void clearActivitySessions(android.app.Activity activity) {
    sessions.clearActivity(activity);
  }

  public static void clearAccountSessions(int account) {
    sessions.clearAccount(account);
  }

  private boolean ownsSession() {
    return !destroyed
        && sessionOwner != 0
        && UserConfig.getInstance(currentAccount).getClientUserId() == sessionOwner
        && sessionActivity != null
        && !sessionActivity.isDestroyed();
  }

  private PrimeServiceActivity visibleHost() {
    return sessionHost != null && !sessionHost.isFinished ? sessionHost : null;
  }

  public PrimeServiceActivity(Bundle args) {
    super(args);
    mode = args != null && MODE_ADMIN.equals(args.getString(ARG_MODE)) ? MODE_ADMIN : MODE_SHOP;
  }

  public static boolean handleAuthIntent(Intent intent) {
    Uri uri = intent == null ? null : intent.getData();
    if (uri == null
        || !Intent.ACTION_VIEW.equals(intent.getAction())
        || !"prime".equalsIgnoreCase(uri.getScheme())
        || !"auth".equalsIgnoreCase(uri.getHost())) return false;
    if (!"/callback".equals(uri.getPath()) && !"/runtime-connected".equals(uri.getPath()))
      return false;
    // Old auth callbacks can only request a fresh Telegram-authenticated session.
    if (active != null) active.connect();
    return true;
  }

  @Override
  public ActionBar createActionBar(Context context) {
    ActionBar bar = super.createActionBar(context);
    bar.setAddToContainer(false);
    bar.setVisibility(View.GONE);
    return bar;
  }

  @Override
  public boolean isLightStatusBar() {
    return true;
  }

  @Override
  public View createView(Context context) {
    active = this;
    // PRIME Shop/Admin are a fixed-light surface even when the surrounding
    // OneGram client is using its dark account theme.
    card = Color.WHITE;
    FrameLayout root = new FrameLayout(context);
    root.setBackgroundColor(card);
    controller =
        sessions.acquire(
            getParentActivity(),
            currentAccount,
            getUserConfig().getClientUserId(),
            mode,
            () -> this);
    boolean reused = controller.web != null;
    if (!reused) {
      sessionOwner = getUserConfig().getClientUserId();
      sessionActivity = getParentActivity();
      sessionHost = this;
      assets = new PrimeAppAssets(context.getAssets());
      web =
          new BotWebViewContainer(context, getResourceProvider(), card, true) {
            @Override
            public void invalidateViewPortHeight(boolean stable, boolean force) {
              if (getWebView() == null || getHeight() <= 0) return;
              try {
                JSONObject viewport = new JSONObject();
                viewport.put("height", getHeight() / AndroidUtilities.density);
                viewport.put("is_state_stable", stable);
                viewport.put("is_expanded", true);
                notifyEvent("viewport_changed", viewport);
              } catch (Exception ignored) {
              }
            }

            @Override
            protected void onSizeChanged(int w, int h, int oldw, int oldh) {
              super.onSizeChanged(w, h, oldw, oldh);
              invalidateViewPortHeight(true, true);
            }

            @Override
            protected void onErrorShown(boolean shown, int code, String description) {
              if (shown) AndroidUtilities.runOnUIThread(() -> fail());
            }

            @Override
            protected String bundledAppHtml() {
              try {
                return assets.readIndex();
              } catch (Exception error) {
                AndroidUtilities.runOnUIThread(() -> fail());
                return "<!doctype html><html><body>PRIME UI bundle unavailable. Tap reconnect or"
                    + " update OneGram.</body></html>";
              }
            }

            @Override
            protected boolean onTrustedAppEvent(String type, String data) {
              if ("onegram_composer_done".equals(type)) {
                AndroidUtilities.runOnUIThread(() -> finishComposer(data));
                return true;
              }
              if ("onegram_composer_ready".equals(type)) {
                AndroidUtilities.runOnUIThread(() -> {
                  composerReady = true;
                  deliverBroadcastDraft();
                });
                return true;
              }
              if ("onegram_print_slip".equals(type)) {
                AndroidUtilities.runOnUIThread(() -> {
                  if (MODE_ADMIN.equals(mode) && ownsSession() && visibleHost() == active && active != null)
                    PrimeSlipPrinter.show(sessionActivity, data);
                });
                return true;
              }
              if ("onegram_resolve_user".equals(type)) {
                resolvePosRecipient(data);
                return true;
              }
              if (!"onegram_ui_state".equals(type)) return false;
              try {
                JSONObject state = new JSONObject(data);
                if (state.optInt("build") == PrimeAppAssets.UI_BUILD) {
                  splashVisible = state.optBoolean("splash", true);
                  updateNavigationForSplash();
                }
              } catch (Exception ignored) {
              }
              return true;
            }

            @Override
            protected WebResourceResponse interceptAppAsset(
                Uri uri, boolean mainFrame, String method) {
              PrimeServiceActivity host = sessionHost;
              if (host != null && host == active && MODE_ADMIN.equals(mode) && ownsSession()
                  && !mainFrame && "GET".equals(method) && assets.sameOrigin(uri)) {
                String nonce = host.composerNonce;
                java.io.File file = host.composerMedia;
                if (file != null && nonce != null && ("/__composer/" + nonce).equals(uri.getPath())) {
                  try {
                    String mime = file.getName().endsWith(".mp4") ? "video/mp4" : "image/jpeg";
                    WebResourceResponse response = new WebResourceResponse(mime, null, new java.io.FileInputStream(file));
                    response.setResponseHeaders(java.util.Collections.singletonMap("Cache-Control", "no-store"));
                    return response;
                  } catch (java.io.IOException ignored) { return null; }
                }
              }
              return assets.intercept(uri, mainFrame, method);
            }
          };
      web.setParentActivity(getParentActivity());
      web.setDelegate(new PrimeDelegate());
    } else {
      web = controller.web;
      assets = controller.assets;
      splashVisible = controller.splashVisible;
      closingConfirmation = controller.closingConfirmation;
      controller.sessionHost = this;
      AndroidUtilities.removeFromParent(web);
      web.setParentActivity(getParentActivity());
    }
    FrameLayout.LayoutParams body = LayoutHelper.createFrame(-1, -1);
    body.topMargin = AndroidUtilities.statusBarHeight;
    // ActionBarLayout already consumes the system navigation inset.
    body.bottomMargin = 0;
    root.addView(web, body);
    status = new TextView(context);
    status.setGravity(Gravity.CENTER);
    status.setTextColor(0xff17212b);
    status.setBackgroundColor(card);
    status.setTextSize(16);
    status.setPadding(AndroidUtilities.dp(24), 0, AndroidUtilities.dp(24), 0);
    status.setOnClickListener(v -> connect());
    root.addView(status, new FrameLayout.LayoutParams(body));
    dock = new FrameLayout(context);
    dock.setVisibility(View.GONE);
    dock.setBackgroundColor(card);
    dock.setPadding(0, 0, 0, 0);
    if (MODE_ADMIN.equals(mode)) {
      proprietaryFooter =
          ProprietaryFooterView.addBelowNavigation(
              dock, buildFooter(context), AndroidUtilities.dp(SERVICE_FOOTER_HEIGHT_DP));
      root.addView(
          dock,
          LayoutHelper.createFrame(
              -1,
              SERVICE_FOOTER_HEIGHT_DP
                  + ProprietaryFooterView.HEIGHT_DP
                  + ProprietaryFooterView.NAVIGATION_HEADROOM_DP,
              Gravity.BOTTOM));
    } // Shop owns its six navigation buttons; never stack the OneGram dock below it.
    fragmentView = root;
    refreshNativeTheme();
    if (reused) {
      controller.status = status;
      controller.dock = dock;
      controller.footerNavigation = footerNavigation;
      controller.proprietaryFooter = proprietaryFooter;
      status.setVisibility(controller.failedSession ? View.VISIBLE : View.GONE);
      if (controller.failedSession)
        status.setText("PRIME connection needs attention. Tap to reconnect.");
      controller.updateNavigationForSplash();
      controller.deliverBroadcastDraft();
    } else connect();
    return root;
  }

  private void refreshNativeTheme() {
    final int text = 0xff17212b;
    card = Color.WHITE;
    if (fragmentView != null) fragmentView.setBackgroundColor(card);
    if (dock != null) dock.setBackgroundColor(card);
    if (status != null) {
      status.setBackgroundColor(card);
      status.setTextColor(text);
    }
    if (proprietaryFooter != null)
      proprietaryFooter.setThemeColors(card, text, Theme.isCurrentThemeDark());
    if (footerNavigation != null) {
      footerNavigation.setBackgroundColor(card);
      for (int i = 0; i < footerNavigation.getChildCount(); i++) {
        View child = footerNavigation.getChildAt(i);
        if (child instanceof GlassTabView) ((GlassTabView) child).updateColorsLottie();
      }
    }
  }

  @Override
  public ArrayList<ThemeDescription> getThemeDescriptions() {
    ArrayList<ThemeDescription> descriptions = super.getThemeDescriptions();
    ThemeDescription.ThemeDescriptionDelegate refresh = this::refreshNativeTheme;
    for (int key :
        new int[] {
          Theme.key_windowBackgroundWhite,
          Theme.key_dialogTextBlack,
          Theme.key_telegram_color,
          Theme.key_glass_tabUnselected,
          Theme.key_glass_tabSelected,
          Theme.key_glass_tabSelectedText
        }) {
      descriptions.add(new ThemeDescription(null, 0, null, null, null, refresh, key));
    }
    return descriptions;
  }

  private void updateNavigationForSplash() {
    if (dock == null || web == null) return;
    boolean showDock = MODE_ADMIN.equals(mode) && !splashVisible;
    dock.setVisibility(showDock ? View.VISIBLE : View.GONE);
    FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) web.getLayoutParams();
    params.bottomMargin =
        showDock
            ? AndroidUtilities.dp(
                SERVICE_FOOTER_HEIGHT_DP
                    + ProprietaryFooterView.HEIGHT_DP
                    + ProprietaryFooterView.NAVIGATION_HEADROOM_DP)
            : 0;
    web.setLayoutParams(params);
    if (status != null) status.setLayoutParams(new FrameLayout.LayoutParams(params));
  }

  // Deliver drafts only to a ready, authenticated admin surface on the same account.
  private boolean composerReady;
  private JSONObject composerPost;
  private volatile java.io.File composerMedia;
  private volatile String composerNonce;
  private Runnable composerComplete;

  private boolean temporaryComposerMedia;

  void setComposerPost(JSONObject post, java.io.File file, boolean temporary, Runnable complete) throws org.json.JSONException {
    composerNonce = java.util.UUID.randomUUID().toString();
    composerMedia = file;
    temporaryComposerMedia = temporary;
    composerComplete = complete;
    composerPost = post.put("nonce", composerNonce);
  }

  private void finishComposer(String data) {
    PrimeServiceActivity host = visibleHost();
    if (!MODE_ADMIN.equals(mode) || !ownsSession() || host == null || host != active
        || host.composerNonce == null) return;
    try {
      JSONObject result = new JSONObject(data);
      if (!host.composerNonce.equals(result.optString("nonce"))) return;
      if (result.optBoolean("sent") && host.composerComplete != null) host.composerComplete.run();
      host.clearComposer();
      host.finishFragment();
    } catch (org.json.JSONException ignored) {}
  }

  private void clearComposer() {
    composerPost = null;
    composerNonce = null;
    if (temporaryComposerMedia && composerMedia != null) composerMedia.delete();
    temporaryComposerMedia = false;
    composerMedia = null;
    composerComplete = null;
  }

  private void deliverBroadcastDraft() {
    PrimeServiceActivity host = visibleHost();
    if (!composerReady || !MODE_ADMIN.equals(mode) || !ownsSession() || host == null
        || host != active || web == null || host.getArguments() == null) return;
    if (host.composerPost != null) {
      web.notifyEvent("onegram_broadcast_draft", host.composerPost);
      host.composerPost = null;
      return;
    }
    Bundle args = host.getArguments();
    if (!args.containsKey("broadcastTarget")) return;
    try {
      JSONObject draft = new JSONObject();
      draft.put("target", args.getString("broadcastTarget"));
      draft.put("message", args.getString("broadcastText"));
      web.notifyEvent("onegram_broadcast_draft", draft);
      args.remove("broadcastTarget");
      args.remove("broadcastText");
    } catch (org.json.JSONException error) {
      org.telegram.messenger.FileLog.e(error);
    }
  }

  private void resolvePosRecipient(String data) {
    if (!MODE_ADMIN.equals(mode) || !ownsSession() || web == null) return;
    try {
      JSONObject request = new JSONObject(data);
      String nonce = request.optString("nonce"), username = request.optString("username");
      if (!nonce.matches("[a-zA-Z0-9_-]{8,80}") || !username.matches("[a-zA-Z][a-zA-Z0-9_]{0,31}"))
        return;
      long now = android.os.SystemClock.uptimeMillis();
      if (recipientRequestId != 0 || now - recipientRequestedAt < 1000) {
        resolvedRecipient(nonce, "", "Wait a moment, then retry the Telegram lookup.");
        return;
      }
      recipientRequestedAt = now;
      final int attempt = generation;
      TLRPC.TL_contacts_resolveUsername req = new TLRPC.TL_contacts_resolveUsername();
      req.username = username;
      recipientRequestId =
          ConnectionsManager.getInstance(currentAccount)
              .sendRequest(
                  req,
                  (response, error) ->
                      AndroidUtilities.runOnUIThread(
                          () -> {
                            recipientRequestId = 0;
                            if (!ownsSession() || attempt != generation || web == null) return;
                            if (error == null
                                && response instanceof TLRPC.TL_contacts_resolvedPeer) {
                              TLRPC.TL_contacts_resolvedPeer peer =
                                  (TLRPC.TL_contacts_resolvedPeer) response;
                              if (peer.peer != null && peer.peer.user_id > 0) {
                                getMessagesController().putUsers(peer.users, false);
                                resolvedRecipient(nonce, Long.toString(peer.peer.user_id), "");
                                return;
                              }
                            }
                            resolvedRecipient(
                                nonce,
                                "",
                                "Telegram could not resolve this user handle. Check it or enter the"
                                    + " numeric user ID.");
                          }));
    } catch (Exception ignored) {
    }
  }

  private void resolvedRecipient(String nonce, String userId, String error) {
    if (web == null || !ownsSession()) return;
    try {
      JSONObject result = new JSONObject();
      result.put("nonce", nonce);
      result.put("userId", userId);
      if (!error.isEmpty()) result.put("error", error);
      web.notifyEvent("onegram_user_resolved", result);
    } catch (Exception ignored) {
    }
  }

  private boolean failedSession;

  private void connect() {
    if (controller != null && controller != this) {
      controller.connect();
      return;
    }
    if (!ownsSession() || web == null) return;
    failedSession = false;
    composerReady = false;
    splashVisible = true;
    updateNavigationForSplash();
    final int attempt = ++generation;
    if (requestId != 0)
      ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);
    AndroidUtilities.cancelRunOnUIThread(keepSession);
    if (status != null) {
      status.setVisibility(View.VISIBLE);
      status.setText("Connecting securely to PRIME…");
    }
    TLRPC.TL_contacts_resolveUsername req = new TLRPC.TL_contacts_resolveUsername();
    req.username = BOT;
    requestId =
        ConnectionsManager.getInstance(currentAccount)
            .sendRequest(
                req,
                (response, error) ->
                    AndroidUtilities.runOnUIThread(
                        () -> {
                          if (!ownsSession() || attempt != generation) return;
                          requestId = 0;
                          if (!(response instanceof TLRPC.TL_contacts_resolvedPeer)) {
                            fail();
                            return;
                          }
                          TLRPC.TL_contacts_resolvedPeer resolved =
                              (TLRPC.TL_contacts_resolvedPeer) response;
                          MessagesController.getInstance(currentAccount)
                              .putUsers(resolved.users, false);
                          MessagesController.getInstance(currentAccount)
                              .putChats(resolved.chats, false);
                          TLRPC.User bot =
                              MessagesController.getInstance(currentAccount)
                                  .getUser(resolved.peer.user_id);
                          if (bot == null || !bot.bot) {
                            fail();
                            return;
                          }
                          botId = bot.id;
                          web.setBotUser(bot);
                          requestApp(attempt);
                        }));
  }

  private void requestApp(int attempt) {
    TLRPC.TL_messages_requestMainWebView req = new TLRPC.TL_messages_requestMainWebView();
    req.bot = MessagesController.getInstance(currentAccount).getInputUser(botId);
    req.peer = MessagesController.getInstance(currentAccount).getInputPeer(botId);
    req.platform = "android";
    req.start_param = mode;
    req.flags |= 2;
    req.theme_params = new TLRPC.TL_dataJSON();
    req.theme_params.data = BotWebViewSheet.makeThemeParams(getResourceProvider()).toString();
    req.flags |= 1;
    requestId =
        ConnectionsManager.getInstance(currentAccount)
            .sendRequest(
                req,
                (response, error) ->
                    AndroidUtilities.runOnUIThread(
                        () -> {
                          if (!ownsSession() || attempt != generation) return;
                          requestId = 0;
                          if (!(response instanceof TLRPC.TL_webViewResultUrl)) {
                            fail();
                            return;
                          }
                          TLRPC.TL_webViewResultUrl result = (TLRPC.TL_webViewResultUrl) response;
                          if (!assets.bindTelegramUrl(result.url)) {
                            fail();
                            return;
                          }
                          queryId = result.query_id;
                          failedSession = false;
                          if (status != null) status.setVisibility(View.GONE);
                          // Never synthesize initData or substitute an Admin session for a
                          // customer.
                          web.loadUrl(currentAccount, result.url, true);
                          if (queryId != 0)
                            AndroidUtilities.runOnUIThread(
                                PrimeServiceActivity.this.keepSession, 60_000);
                        }));
  }

  private final Runnable keepSession =
      () -> {
        if (!ownsSession() || queryId == 0) return;
        final int attempt = generation;
        TLRPC.TL_messages_prolongWebView req = new TLRPC.TL_messages_prolongWebView();
        req.bot = MessagesController.getInstance(currentAccount).getInputUser(botId);
        req.peer = MessagesController.getInstance(currentAccount).getInputPeer(botId);
        req.query_id = queryId;
        requestId =
            ConnectionsManager.getInstance(currentAccount)
                .sendRequest(
                    req,
                    (response, error) ->
                        AndroidUtilities.runOnUIThread(
                            () -> {
                              if (!ownsSession() || attempt != generation) return;
                              requestId = 0;
                              if (error != null) {
                                fail();
                                return;
                              }
                              AndroidUtilities.runOnUIThread(
                                  PrimeServiceActivity.this.keepSession, 60_000);
                            }));
      };

  private void fail() {
    failedSession = true;
    if (status != null) {
      status.setText("PRIME could not connect.\nTap to reconnect securely.");
      status.setVisibility(View.VISIBLE);
    }
  }

  private void closeApp() {
    if (!closingConfirmation) {
      finishFragment();
      return;
    }
    new AlertDialog.Builder(getParentActivity())
        .setTitle("Leave PRIME?")
        .setMessage("You may have unsaved changes.")
        .setPositiveButton("Leave", (dialog, which) -> finishFragment())
        .setNegativeButton("Stay", null)
        .show();
  }

  @Override
  public boolean onBackPressed(boolean invoked) {
    if (web != null && web.isBackButtonVisible()) {
      if (invoked) web.onBackPressed();
      return false;
    }
    if (web != null && web.getWebView() != null && web.getWebView().canGoBack()) {
      if (invoked) web.getWebView().goBack();
      return false;
    }
    if (closingConfirmation) {
      if (invoked) closeApp();
      return false;
    }
    return super.onBackPressed(invoked);
  }

  @Override
  public void onPause() {
    super.onPause();
    if (web != null && web.getWebView() != null) web.getWebView().onPause();
  }

  @Override
  public void onResume() {
    super.onResume();
    refreshNativeTheme();
    if (web != null && web.getWebView() != null) web.getWebView().onResume();
  }

  @Override
  public void onFragmentDestroy() {
    clearComposer();
    if (active == this) active = null;
    PrimeServiceActivity owner = controller == null ? this : controller;
    if (owner.sessionHost == this) {
      owner.sessionHost = null;
      AndroidUtilities.removeFromParent(owner.web);
      owner.status = null;
      owner.dock = null;
      owner.footerNavigation = null;
      owner.proprietaryFooter = null;
    }
    if (!owner.ownsSession()) owner.disposeSession();
    super.onFragmentDestroy();
  }

  private void disposeSession() {
    if (destroyed) return;
    destroyed = true;
    generation++;
    if (recipientRequestId != 0)
      ConnectionsManager.getInstance(currentAccount).cancelRequest(recipientRequestId, true);
    AndroidUtilities.cancelRunOnUIThread(keepSession);
    if (requestId != 0)
      ConnectionsManager.getInstance(currentAccount).cancelRequest(requestId, true);
    if (web != null) {
      AndroidUtilities.removeFromParent(web);
      web.destroyWebView();
      web = null;
    }
    sessionHost = null;
    sessionActivity = null;
    status = null;
    dock = null;
    footerNavigation = null;
    proprietaryFooter = null;
  }

  private class PrimeDelegate implements BotWebViewContainer.Delegate {
    @Override
    public void onCloseRequested(Runnable callback) {
      PrimeServiceActivity host = visibleHost();
      if (host != null) host.closeApp();
    }

    @Override
    public void onWebAppSetupClosingBehavior(boolean value) {
      closingConfirmation = value;
      if (visibleHost() != null) visibleHost().closingConfirmation = value;
    }

    @Override
    public void onWebAppSwipingBehavior(boolean value) {}

    @Override
    public void onWebAppSetActionBarColor(int key, int color, boolean override) {}

    @Override
    public void onWebAppSetBackgroundColor(int color) {
      if (web != null) web.setBackgroundColor(color);
    }

    @Override
    public void onWebAppExpand() {}

    @Override
    public void onSetBackButtonVisible(boolean value) {}

    @Override
    public void onSetSettingsButtonVisible(boolean value) {}

    @Override
    public void onSetupMainButton(
        boolean visible,
        boolean enabled,
        String text,
        long emoji,
        int color,
        int textColor,
        boolean progress,
        boolean shine) {}

    @Override
    public void onSetupSecondaryButton(
        boolean visible,
        boolean enabled,
        String text,
        long emoji,
        int color,
        int textColor,
        boolean progress,
        boolean shine,
        String position) {}

    @Override
    public void onWebAppSwitchInlineQuery(TLRPC.User bot, String query, List<String> types) {
      PrimeServiceActivity host = visibleHost();
      if (host == null) return;
      org.telegram.messenger.browser.Browser.openUrl(
          host.getParentActivity(),
          "https://t.me/" + UserObject.getPublicUsername(bot) + "?start=" + Uri.encode(query));
    }

    @Override
    public void onWebAppOpenInvoice(TLRPC.InputInvoice invoice, String slug, TLObject response) {
      PrimeServiceActivity host = visibleHost();
      if (host == null) return;
      if (response instanceof TLRPC.TL_payments_paymentFormStars) {
        StarsController.getInstance(currentAccount)
            .openPaymentForm(
                null,
                invoice,
                (TLRPC.TL_payments_paymentFormStars) response,
                () -> {},
                value -> web.onInvoiceStatusUpdate(slug, value));
        return;
      }
      PaymentFormActivity form = null;
      if (response instanceof TLRPC.PaymentForm) {
        TLRPC.PaymentForm data = (TLRPC.PaymentForm) response;
        MessagesController.getInstance(currentAccount).putUsers(data.users, false);
        form = new PaymentFormActivity(data, slug, host);
      } else if (response instanceof TLRPC.PaymentReceipt) {
        form = new PaymentFormActivity((TLRPC.PaymentReceipt) response);
      }
      if (form != null) {
        form.setPaymentFormCallback(
            value -> web.onInvoiceStatusUpdate(slug, value.name().toLowerCase(Locale.ROOT)));
        host.presentFragment(form);
      }
    }
  }

  private View buildFooter(Context context) {
    LinearLayout footer = new LinearLayout(context);
    footerNavigation = footer;
    footer.setOrientation(LinearLayout.HORIZONTAL);
    footer.setGravity(Gravity.CENTER_VERTICAL);
    footer.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), 0);
    footer.setBackgroundColor(card);
    footer.setElevation(0);

    GlassTabView[] tabs =
        new GlassTabView[] {
          GlassTabView.createMainTab(
              context, null, GlassTabView.TabAnimation.CHATS, R.string.MainTabsChats),
          GlassTabView.createMainTab(
              context, null, GlassTabView.TabAnimation.SETTINGS, R.string.Settings),
          GlassTabView.createMainTab(
              context,
              getResourceProvider(),
              GlassTabView.TabAnimation.PROFILE,
              R.string.MainTabsProfile),
          GlassTabView.createMainTab(
              context, getResourceProvider(), GlassTabView.TabAnimation.X, R.string.MainTabsX),
          GlassTabView.createMainTab(
              context, null, GlassTabView.TabAnimation.WALLET, R.string.MainTabsAdmin),
          GlassTabView.createMainTab(
              context, null, GlassTabView.TabAnimation.GIFT, R.string.MainTabsShopfront)
        };
    for (int i = 0; i < tabs.length; i++) {
      final int index = i;
      tabs[i].setSelected(index == 4, false);
      tabs[i].setOnClickListener(v -> onFooterTabClick(index));
      footer.addView(tabs[i], new LinearLayout.LayoutParams(0, -1, 1f));
    }
    return footer;
  }

  private void onFooterTabClick(int index) {
    if (index == 5) switchServiceMode(MODE_SHOP);
    else if (index == 3) presentFragment(new XServiceActivity(), true);
    else if (index < 3) returnToMainTab(index);
  }

  private void switchServiceMode(String targetMode) {
    if (targetMode.equals(mode)) {
      return;
    }
    Bundle args = new Bundle();
    args.putString(ARG_MODE, targetMode);
    PrimeServiceActivity next = new PrimeServiceActivity(args);
    next.setCurrentAccount(currentAccount);
    presentFragment(next, true);
  }

  private void returnToMainTab(int position) {
    Context parent = getParentActivity();
    if (parent instanceof LaunchActivity) {
      LaunchActivity launch = (LaunchActivity) parent;
      java.util.List<BaseFragment> stack = launch.getActionBarLayout().getFragmentStack();
      for (int i = stack.size() - 1; i >= 0; i--) {
        BaseFragment fragment = stack.get(i);
        if (fragment instanceof MainTabsActivity) {
          MainTabsActivity main = (MainTabsActivity) fragment;
          finishFragment();
          AndroidUtilities.runOnUIThread(() -> main.selectMainTabFromService(position), 220);
          return;
        }
      }
    }
    finishFragment();
  }
}
