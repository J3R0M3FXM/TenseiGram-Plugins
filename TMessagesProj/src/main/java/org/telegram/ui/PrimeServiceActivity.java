package org.telegram.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.glass.GlassTabView;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * OneGram-owned native surface for the Prime services.
 *
 * This deliberately does not use Telegram's BotWebViewSheet. The service data
 * is fetched through the verified Prime gateway and rendered with Telegram's
 * native views, so the bottom-nav entries behave like normal OneGram screens.
 */
public class PrimeServiceActivity extends BaseFragment {
    public static final String ARG_MODE = "prime_mode";
    public static final String MODE_SHOP = "shop";
    public static final String MODE_ADMIN = "admin";

    private static final String AUTH_BASE = "https://auth.codespacelabs.online";
    private static final String GATEWAY = "https://prime-admin-gateway.jerome-businessplatform.workers.dev";
    private static final String PREFS = "prime_native_service";
    private static final String SESSION = "admin_session";
    private static final String PENDING_AUTH = "pending_auth_code";
    private static final String PENDING_RUNTIME_CHECK = "pending_runtime_check";
    private static final Pattern AUTH_CODE = Pattern.compile("^[a-fA-F0-9]{32}$");
    private static final int SERVICE_FOOTER_HEIGHT_DP = DialogsActivity.MAIN_TABS_HEIGHT;

    private static PrimeServiceActivity active;
    private static String pendingAuthCode;
    private static boolean pendingRuntimeCheck;
    private static String lastAuthCode;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private SharedPreferences preferences;
    private String mode;
    private LinearLayout content;
    private LinearLayout body;
    private LinearLayout results;
    private TextView resultCount;
    private TextView stateBadge;
    private EditText searchInput;
    private JSONArray loadedProducts = new JSONArray();
    private JSONArray loadedOrders = new JSONArray();
    private JSONObject loadedQueue = new JSONObject();
    private String selectedSection = "orders";
    private String selectedStatus = "All";
    private String searchQuery = "";
    private int visibleLimit = 40;
    private int requestGeneration;
    private String orderLoadError;
    private String queueLoadError;
    private TextView stateText;
    private TextView actionText;
    private int background;
    private int card;
    private int titleColor;
    private int subtitleColor;
    private int accent;
    private int divider;
    private int success;
    private int warning;
    private boolean dark;
    private boolean authInFlight;
    private boolean serviceLoading;
    private boolean runtimeLinkInFlight;
    private boolean runtimeCheckInFlight;
    private boolean waitingForRuntime;

    public PrimeServiceActivity(Bundle args) {
        super(args);
        mode = args != null ? args.getString(ARG_MODE, MODE_SHOP) : MODE_SHOP;
        if (!MODE_ADMIN.equals(mode)) {
            mode = MODE_SHOP;
        }
    }

    @Override
    public boolean isLightStatusBar() {
        return !TenseiTheme.isDark(getParentActivity());
    }

    public static boolean handleAuthIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) {
            return false;
        }
        Uri uri = intent.getData();
        if (uri == null || !"prime".equalsIgnoreCase(uri.getScheme())
                || !"auth".equalsIgnoreCase(uri.getHost())) {
            return false;
        }
        if ("/runtime-connected".equals(uri.getPath())) {
            if (active != null) {
                active.checkRuntimeConnection();
            } else {
                pendingRuntimeCheck = true;
                ApplicationLoader.applicationContext
                        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putBoolean(PENDING_RUNTIME_CHECK, true).apply();
            }
            return true;
        }
        if (!"/callback".equals(uri.getPath())) {
            return false;
        }
        String code = uri.getQueryParameter("code");
        if (TextUtils.isEmpty(code) || !AUTH_CODE.matcher(code).matches()) {
            return true;
        }
        code = code.toLowerCase(Locale.US);
        ApplicationLoader.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(PENDING_AUTH, code).apply();
        if (active != null) {
            active.acceptAuthCode(code);
        } else {
            pendingAuthCode = code;
        }
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        if (active == this) {
            active = null;
            lastAuthCode = null;
        }
        authInFlight = false;
        serviceLoading = false;
        runtimeLinkInFlight = false;
        runtimeCheckInFlight = false;
        requestGeneration++;
        executor.shutdownNow();
        super.onFragmentDestroy();
    }

    @Override
    public ActionBar createActionBar(Context context) {
        ActionBar bar = super.createActionBar(context);
        if (bar != null) {
            // Prime is opened from OneGram's bottom navigation.  Use the same
            // edge-to-edge native surface as the other custom screens instead
            // of adding a second Telegram-style toolbar above it.
            bar.setAddToContainer(false);
            bar.setVisibility(View.GONE);
        }
        return bar;
    }

    @Override
    public View createView(Context context) {
        active = this;
        preferences = ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        dark = TenseiTheme.isDark(context);
        background = TenseiTheme.getBgColor(context);
        card = TenseiTheme.getCardColor(context);
        titleColor = TenseiTheme.getTitleColor(context);
        subtitleColor = TenseiTheme.getSubtitleColor(context);
        accent = TenseiTheme.getSwitchTrackChecked(context);
        divider = TenseiTheme.getDividerColor(context);
        success = dark ? 0xff4bd28b : 0xff16845b;
        warning = dark ? 0xffffc56b : 0xffa56600;

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(background);
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        FrameLayout.LayoutParams scrollLp = LayoutHelper.createFrame(-1, -1);
        scrollLp.bottomMargin = AndroidUtilities.dp(DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS)
                + AndroidUtilities.navigationBarHeight;
        root.addView(scroll, scrollLp);

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(14), AndroidUtilities.statusBarHeight + AndroidUtilities.dp(6),
                AndroidUtilities.dp(14), AndroidUtilities.dp(32));
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        content.addView(buildHeader(context), margin(-1, -2, 0, 0, 0, 8));
        content.addView(buildHero(context), margin(-1, -2, 0, 0, 0, 10));

        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        content.addView(body, margin(-1, -2, 0, 0, 0, 0));

        FrameLayout.LayoutParams footerLp = LayoutHelper.createFrame(
                Math.min(328 + DialogsActivity.MAIN_TABS_MARGIN * 2, AndroidUtilities.displaySize.x / AndroidUtilities.density - 24),
                SERVICE_FOOTER_HEIGHT_DP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        footerLp.bottomMargin = AndroidUtilities.navigationBarHeight + AndroidUtilities.dp(DialogsActivity.MAIN_TABS_MARGIN);
        root.addView(buildFooter(context), footerLp);

        String pending = pendingAuthCode;
        pendingAuthCode = null;
        if (TextUtils.isEmpty(pending)) {
            pending = preferences.getString(PENDING_AUTH, "");
        }
        boolean runtimePending = pendingRuntimeCheck || preferences.getBoolean(PENDING_RUNTIME_CHECK, false);
        pendingRuntimeCheck = false;
        preferences.edit().remove(PENDING_AUTH).remove(PENDING_RUNTIME_CHECK).apply();

        fragmentView = root;
        if (!TextUtils.isEmpty(pending)) {
            acceptAuthCode(pending);
        } else if (runtimePending) {
            checkRuntimeConnection();
        } else {
            loadOrAuthenticate();
        }
        return root;
    }

    /**
     * Keep navigation attached to the screen footer while the service content
     * scrolls above it. The same native tab controls are used as the main
     * OneGram navigation, so Shop and Admin do not turn into a separate app.
     */
    private View buildFooter(Context context) {
        LinearLayout footer = new LinearLayout(context);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(AndroidUtilities.dp(4), 0, AndroidUtilities.dp(4), 0);
        footer.setBackground(cardBackground(28));
        footer.setElevation(AndroidUtilities.dp(6));

        GlassTabView[] tabs = new GlassTabView[] {
                GlassTabView.createMainTab(context, null, GlassTabView.TabAnimation.CHATS, R.string.MainTabsChats),
                GlassTabView.createMainTab(context, null, GlassTabView.TabAnimation.CONTACTS, R.string.MainTabsContacts),
                GlassTabView.createMainTab(context, null, GlassTabView.TabAnimation.SETTINGS, R.string.Settings),
                GlassTabView.createAvatar(context, null, super.getCurrentAccount(), R.string.MainTabsProfile),
                GlassTabView.createMainTab(context, null, GlassTabView.TabAnimation.GIFT, R.string.MainTabsShopfront),
                GlassTabView.createMainTab(context, null, GlassTabView.TabAnimation.WALLET, R.string.MainTabsAdmin)
        };
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            tabs[i].setSelected((index == 4 && MODE_SHOP.equals(mode))
                    || (index == 5 && MODE_ADMIN.equals(mode)), false);
            tabs[i].setOnClickListener(v -> onFooterTabClick(index));
            footer.addView(tabs[i], new LinearLayout.LayoutParams(0, -1, 1f));
        }
        return footer;
    }

    private void onFooterTabClick(int index) {
        if (index == 4) {
            switchServiceMode(MODE_SHOP);
        } else if (index == 5) {
            switchServiceMode(MODE_ADMIN);
        } else {
            returnToMainTab(index);
        }
    }

    private void switchServiceMode(String targetMode) {
        if (targetMode.equals(mode)) {
            return;
        }
        Bundle args = new Bundle();
        args.putString(ARG_MODE, targetMode);
        presentFragment(new PrimeServiceActivity(args), true);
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

    private View buildHeader(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout back = new FrameLayout(context);
        back.setBackground(Theme.createSimpleSelectorCircleDrawable(AndroidUtilities.dp(42),
                TenseiTheme.getIconBgColor(context), dark ? 0x24ffffff : 0x18000000));
        back.setClickable(true);
        back.setOnClickListener(v -> finishFragment());
        ImageView backIcon = new ImageView(context);
        backIcon.setImageResource(R.drawable.ic_ab_back);
        backIcon.setColorFilter(titleColor);
        back.addView(backIcon, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        row.addView(back, new LinearLayout.LayoutParams(AndroidUtilities.dp(42), AndroidUtilities.dp(42)));

        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(context, MODE_ADMIN.equals(mode) ? "PRIME Admin" : "PRIME Shop", 22, titleColor, true);
        TextView subtitle = text(context,
                MODE_ADMIN.equals(mode) ? "Operations and order status" : "Catalogue and stock",
                12, subtitleColor, false);
        titles.addView(title);
        titles.addView(subtitle, margin(-1, -2, 0, 1, 0, 0));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1f);
        titleLp.leftMargin = AndroidUtilities.dp(11);
        row.addView(titles, titleLp);

        TextView refresh = text(context, "↻", 25, titleColor, false);
        refresh.setGravity(Gravity.CENTER);
        refresh.setBackground(Theme.createSimpleSelectorCircleDrawable(AndroidUtilities.dp(42),
                TenseiTheme.getIconBgColor(context), dark ? 0x24ffffff : 0x18000000));
        refresh.setContentDescription("Refresh PRIME");
        refresh.setClickable(true);
        refresh.setOnClickListener(v -> reload());
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(AndroidUtilities.dp(42), AndroidUtilities.dp(42));
        refreshLp.leftMargin = AndroidUtilities.dp(7);
        row.addView(refresh, refreshLp);
        return row;
    }

    private View buildHero(Context context) {
        LinearLayout status = surface(context, 12);
        status.setOrientation(LinearLayout.VERTICAL);
        status.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        stateText = text(context, "Connecting…", 13, subtitleColor, false);
        row.addView(stateText, new LinearLayout.LayoutParams(0, -2, 1f));
        stateBadge = text(context, "", 12, subtitleColor, true);
        stateBadge.setVisibility(View.GONE);
        row.addView(stateBadge, new LinearLayout.LayoutParams(-2, -2));
        status.addView(row);
        actionText = action(context, "", accent);
        actionText.setMinHeight(AndroidUtilities.dp(44));
        actionText.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));
        status.addView(actionText, margin(-1, -2, 0, 10, 0, 0));
        actionText.setVisibility(View.GONE);
        return status;
    }

    @Override
    public void onResume() {
        super.onResume();
        active = this;
        if (waitingForRuntime && !runtimeCheckInFlight) checkRuntimeConnection();
    }

    private void loadOrAuthenticate() {
        String session = preferences != null ? preferences.getString(SESSION, "") : "";
        if (TextUtils.isEmpty(session)) {
            if (body != null) body.removeAllViews();
            if (stateText != null) stateText.setTextColor(subtitleColor);
            showAuthRequired();
        } else {
            if (stateText != null) stateText.setTextColor(subtitleColor);
            setState("Loading PRIME…", false, null);
            loadService(session);
        }
    }

    private void showAuthRequired() {
        setState("Connect your verified PRIME account once to use the native service.", true, "Connect PRIME");
        actionText.setOnClickListener(v -> startAuth());
    }

    private void showRuntimeRequired() {
        setState("Approve this Admin APK through Telegram to load PRIME.", true, "Connect through Telegram");
        actionText.setOnClickListener(v -> startRuntimeConnection());
    }

    private void startAuth() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(AUTH_BASE + "/login?native=1"));
            Context activity = getParentActivity();
            if (activity == null) throw new IllegalStateException("OneGram activity is unavailable");
            activity.startActivity(intent);
        } catch (Throwable e) {
            FileLog.e(e);
            showError("Could not open the PRIME sign-in page.");
        }
    }

    private void acceptAuthCode(String code) {
        if (TextUtils.isEmpty(code) || !AUTH_CODE.matcher(code).matches()) {
            return;
        }
        if (code.equals(lastAuthCode)) {
            return;
        }
        lastAuthCode = code;
        completeAuth(code);
    }

    private void completeAuth(String code) {
        if (authInFlight) {
            return;
        }
        authInFlight = true;
        setState("Finishing PRIME sign-in…", false, null);
        executor.execute(() -> {
            try {
                JSONObject result = requestJson(AUTH_BASE + "/exchange?code=" + Uri.encode(code), "GET", null, null);
                String session = result.optString("session", "");
                if (TextUtils.isEmpty(session)) {
                    throw new IllegalStateException("The PRIME sign-in code expired.");
                }
                preferences.edit().putString(SESSION, session).remove(PENDING_AUTH).apply();
                AndroidUtilities.runOnUIThread(() -> {
                    authInFlight = false;
                    if (active == this && fragmentView != null) {
                        loadService(session);
                    }
                });
            } catch (Throwable e) {
                AndroidUtilities.runOnUIThread(() -> {
                    authInFlight = false;
                    lastAuthCode = null;
                    if (preferences != null) {
                        preferences.edit().remove(PENDING_AUTH).apply();
                    }
                    if (active == this && fragmentView != null) {
                        showError("PRIME sign-in failed. Please try again.");
                        actionText.setText("Connect PRIME");
                        actionText.setVisibility(View.VISIBLE);
                        actionText.setOnClickListener(v -> startAuth());
                    }
                });
            }
        });
    }

    private void startRuntimeConnection() {
        if (runtimeLinkInFlight || serviceLoading || preferences == null) {
            return;
        }
        String session = preferences.getString(SESSION, "");
        if (TextUtils.isEmpty(session)) {
            showAuthRequired();
            return;
        }
        runtimeLinkInFlight = true;
        setState("Preparing the secure PRIME connection…", false, null);
        executor.execute(() -> {
            try {
                JSONObject result = requestJson(GATEWAY + "/v1/runtime/start", "POST", "{}", session);
                String url = result.optString("url", "");
                if (TextUtils.isEmpty(url) || !url.startsWith("https://t.me/primenetworkphbot?startapp=native_")) {
                    throw new IllegalStateException("The PRIME connection link was invalid.");
                }
                AndroidUtilities.runOnUIThread(() -> {
                    runtimeLinkInFlight = false;
                    if (active != this || fragmentView == null) {
                        return;
                    }
                    try {
                        waitingForRuntime = true;
                        setState("Approve this APK in Telegram, then return here.", true, "Check connection");
                        actionText.setOnClickListener(v -> checkRuntimeConnection());
                        Context activity = getParentActivity();
                        if (activity == null) throw new IllegalStateException("OneGram activity is unavailable");
                        activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                    } catch (Throwable error) {
                        waitingForRuntime = false;
                        FileLog.e(error);
                        showError("Could not open the PRIME connection page.");
                        actionText.setText("Connect through Telegram");
                        actionText.setVisibility(View.VISIBLE);
                        actionText.setOnClickListener(v -> startRuntimeConnection());
                    }
                });
            } catch (Throwable error) {
                AndroidUtilities.runOnUIThread(() -> {
                    runtimeLinkInFlight = false;
                    if (active != this || fragmentView == null) {
                        return;
                    }
                    if (isSessionExpired(error)) {
                        preferences.edit().remove(SESSION).apply();
                        showAuthRequired();
                    } else {
                        FileLog.e(error);
                        showError("Could not prepare the PRIME connection.");
                        actionText.setText("Retry connection");
                        actionText.setVisibility(View.VISIBLE);
                        actionText.setOnClickListener(v -> startRuntimeConnection());
                    }
                });
            }
        });
    }

    private void checkRuntimeConnection() {
        if (runtimeCheckInFlight || preferences == null) {
            return;
        }
        String session = preferences.getString(SESSION, "");
        if (TextUtils.isEmpty(session)) {
            showAuthRequired();
            return;
        }
        runtimeCheckInFlight = true;
        setState("Checking the PRIME connection…", false, null);
        executor.execute(() -> {
            try {
                JSONObject result = requestJson(GATEWAY + "/session", "GET", null, session);
                boolean authenticated = result.optBoolean("authenticated", false);
                boolean ready = result.optBoolean("runtimeReady", false);
                AndroidUtilities.runOnUIThread(() -> {
                    runtimeCheckInFlight = false;
                    if (active != this || fragmentView == null) {
                        return;
                    }
                    waitingForRuntime = false;
                    if (!authenticated) {
                        preferences.edit().remove(SESSION).apply();
                        showAuthRequired();
                    } else if (ready) {
                        loadOrAuthenticate();
                    } else {
                        showRuntimeRequired();
                    }
                });
            } catch (Throwable error) {
                AndroidUtilities.runOnUIThread(() -> {
                    runtimeCheckInFlight = false;
                    if (active != this || fragmentView == null) {
                        return;
                    }
                    if (isSessionExpired(error)) {
                        preferences.edit().remove(SESSION).apply();
                        showAuthRequired();
                    } else {
                        FileLog.e(error);
                        showError("Could not check the PRIME connection.");
                        actionText.setText("Check connection");
                        actionText.setVisibility(View.VISIBLE);
                        actionText.setOnClickListener(v -> checkRuntimeConnection());
                    }
                });
            }
        });
    }

    private void loadService(String session) {
        if (serviceLoading || executor.isShutdown()) return;
        serviceLoading = true;
        final int generation = ++requestGeneration;
        final boolean admin = MODE_ADMIN.equals(mode);
        setState("Loading PRIME…", false, null);
        executor.execute(() -> {
            try {
                Object catalog = rpc(session, "getCatalog", new JSONObject());
                if (!(catalog instanceof JSONArray) && !(catalog instanceof JSONObject
                        && ((JSONObject) catalog).optJSONArray("products") != null)) {
                    throw new IllegalStateException("Unexpected catalogue response");
                }
                Object orders = null;
                Object queue = null;
                String ordersError = null;
                String queueError = null;
                if (admin) {
                    try {
                        orders = rpc(session, "manageOrders", new JSONObject().put("action", "list"));
                    } catch (Exception error) {
                        if (isSessionExpired(error) || isRuntimeRequired(error)) throw error;
                        ordersError = "Orders could not be refreshed. Tap Refresh to retry.";
                    }
                }
                try {
                    queue = rpc(session, "getPublicOrderQueue", new JSONObject());
                } catch (Exception error) {
                    if (isSessionExpired(error) || isRuntimeRequired(error)) throw error;
                    queueError = "Queue is unavailable";
                }
                Object finalOrders = orders;
                Object finalQueue = queue;
                String finalOrdersError = ordersError;
                String finalQueueError = queueError;
                AndroidUtilities.runOnUIThread(() -> {
                    if (generation != requestGeneration || active != this || fragmentView == null) return;
                    serviceLoading = false;
                    orderLoadError = finalOrdersError;
                    queueLoadError = finalQueueError;
                    renderService(catalog, finalOrders, finalQueue);
                });
            } catch (Throwable error) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (generation != requestGeneration || active != this || fragmentView == null) return;
                    serviceLoading = false;
                    if (isSessionExpired(error)) {
                        preferences.edit().remove(SESSION).apply();
                        if (body != null) body.removeAllViews();
                        showAuthRequired();
                    } else if (isRuntimeRequired(error)) {
                        showRuntimeRequired();
                    } else {
                        showError("PRIME could not refresh. Check your connection.");
                        actionText.setText("Retry");
                        actionText.setVisibility(View.VISIBLE);
                        actionText.setOnClickListener(v -> loadOrAuthenticate());
                    }
                });
            }
        });
    }

    private static boolean isSessionExpired(Throwable error) {
        String message = String.valueOf(error != null ? error.getMessage() : "").toLowerCase(Locale.US);
        return message.contains("http 401") || message.contains("native_auth_required")
                || message.contains("admin authentication required")
                || message.contains("invalid or expired");
    }

    private static boolean isRuntimeRequired(Throwable error) {
        String message = String.valueOf(error != null ? error.getMessage() : "").toLowerCase(Locale.US);
        return message.contains("native_runtime_connect_required")
                || message.contains("connect this admin apk")
                || message.contains("native runtime service is not configured");
    }

    private void renderService(Object catalog, Object orders, Object queue) {
        loadedProducts = catalog instanceof JSONArray ? (JSONArray) catalog : new JSONArray();
        if (catalog instanceof JSONObject) {
            JSONArray products = ((JSONObject) catalog).optJSONArray("products");
            if (products != null) loadedProducts = products;
        }
        JSONObject orderResult = orders instanceof JSONObject ? (JSONObject) orders : new JSONObject();
        loadedOrders = orders instanceof JSONArray ? (JSONArray) orders : orderResult.optJSONArray("orders");
        if (loadedOrders == null) loadedOrders = new JSONArray();
        loadedQueue = queue instanceof JSONObject ? (JSONObject) queue : new JSONObject();
        body.removeAllViews();
        setState(orderLoadError == null && queueLoadError == null ? "Updated just now" : "Some data could not be refreshed", false, null);
        stateText.setTextColor(orderLoadError == null && queueLoadError == null ? success : warning);
        stateBadge.setText(orderLoadError == null && queueLoadError == null ? "Connected" : "Partial");
        stateBadge.setTextColor(orderLoadError == null && queueLoadError == null ? success : warning);
        stateBadge.setVisibility(View.VISIBLE);
        if (MODE_ADMIN.equals(mode)) {
            addMetricRow("Orders loaded", orderLoadError == null ? String.valueOf(loadedOrders.length()) : "—",
                    "In queue", queueLoadError == null ? String.valueOf(loadedQueue.optInt("ordersInQueue", 0)) : "—");
            LinearLayout sections = new LinearLayout(getParentActivity());
            addChoice(sections, "Orders", "orders".equals(selectedSection), () -> switchSection("orders"));
            addChoice(sections, "Catalogue", "catalogue".equals(selectedSection), () -> switchSection("catalogue"));
            body.addView(sections, margin(-1, 44, 0, 0, 0, 10));
        }
        searchInput = new EditText(getParentActivity());
        searchInput.setSingleLine(true);
        searchInput.setTextSize(15);
        searchInput.setTextColor(titleColor);
        searchInput.setHintTextColor(subtitleColor);
        searchInput.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0);
        searchInput.setBackground(cardBackground(12));
        searchInput.setHint(isOrderSection() ? "Search order number, customer or status" : "Search products or categories");
        searchInput.setText(searchQuery);
        searchInput.setContentDescription(searchInput.getHint());
        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                searchQuery = value.toString();
                visibleLimit = 40;
                renderResults();
            }
            public void afterTextChanged(Editable value) { }
        });
        body.addView(searchInput, margin(-1, 46, 0, 0, 0, 8));
        if (isOrderSection()) {
            LinearLayout statuses = new LinearLayout(getParentActivity());
            for (String status : new String[]{"All", "Pending", "Processing", "Completed"}) {
                addChoice(statuses, status, status.equals(selectedStatus), () -> {
                    selectedStatus = status;
                    searchQuery = searchInput.getText().toString();
                    renderService(loadedProducts, loadedOrders, loadedQueue);
                });
            }
            body.addView(statuses, margin(-1, 40, 0, 0, 0, 4));
        }
        resultCount = text(getParentActivity(), "", 13, subtitleColor, false);
        body.addView(resultCount, margin(-1, -2, 0, 6, 0, 8));
        results = new LinearLayout(getParentActivity());
        results.setOrientation(LinearLayout.VERTICAL);
        body.addView(results, margin(-1, -2, 0, 0, 0, 0));
        renderResults();
    }

    private boolean isOrderSection() {
        return MODE_ADMIN.equals(mode) && "orders".equals(selectedSection);
    }

    private void switchSection(String section) {
        if (section.equals(selectedSection)) return;
        selectedSection = section;
        searchQuery = "";
        visibleLimit = 40;
        renderService(loadedProducts, loadedOrders, loadedQueue);
    }

    private void addChoice(LinearLayout row, String label, boolean selected, Runnable click) {
        TextView choice = text(getParentActivity(), label, 13, selected ? accent : subtitleColor, selected);
        choice.setGravity(Gravity.CENTER);
        choice.setSingleLine(true);
        choice.setBackground(round(selected ? withAlpha(accent, dark ? 48 : 24) : card, AndroidUtilities.dp(10), 0));
        choice.setOnClickListener(v -> {
            InputMethodManager keyboard = (InputMethodManager) getParentActivity().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null && searchInput != null) keyboard.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
            click.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
        lp.setMargins(0, 0, AndroidUtilities.dp(4), 0);
        row.addView(choice, lp);
    }

    private void renderResults() {
        if (results == null) return;
        results.removeAllViews();
        LinearLayout previous = body;
        body = results;
        boolean orders = isOrderSection();
        JSONArray rows = orders ? loadedOrders : loadedProducts;
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);
        int matches = 0;
        int displayed = 0;
        for (int i = 0; i < rows.length(); i++) {
            JSONObject item = rows.optJSONObject(i);
            if (item == null) continue;
            String searchable;
            if (orders) {
                String status = item.optString("status", "Pending");
                if (!"All".equals(selectedStatus) && !status.toLowerCase(Locale.ROOT).contains(selectedStatus.toLowerCase(Locale.ROOT))) continue;
                searchable = item.optString("orderNumber") + " " + item.optString("id") + " " + status + " " + item.optString("customerName") + " " + item.optString("customer");
            } else {
                searchable = item.optString("name") + " " + item.optString("category");
            }
            if (!searchable.toLowerCase(Locale.ROOT).contains(query)) continue;
            matches++;
            if (displayed++ >= visibleLimit) continue;
            if (orders) addOrder(item); else addProduct(item);
        }
        if (orders && orderLoadError != null) {
            addEmpty(orderLoadError);
            resultCount.setText("Orders unavailable");
        } else {
            resultCount.setText(matches + (orders ? " orders" : " products") + (query.isEmpty() ? "" : " matching your search")
                    + (matches > visibleLimit ? " · Showing " + visibleLimit : ""));
            if (matches == 0) addEmpty(query.isEmpty() ? "No records in this view." : "No matches. Try another search.");
            if (matches > visibleLimit) addNativeCard("Show more", "Load the next 40 records", v -> {
                visibleLimit += 40;
                renderResults();
            });
        }
        body = previous;
    }

    private void addOrder(JSONObject order) {
        String number = order.optString("orderNumber", order.optString("id", "Order"));
        String customer = order.optString("customerName", "");
        String status = order.optString("status", "Pending");
        LinearLayout row = surface(getParentActivity(), 12);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12), AndroidUtilities.dp(12));
        LinearLayout details = new LinearLayout(getParentActivity());
        details.setOrientation(LinearLayout.VERTICAL);
        details.addView(text(getParentActivity(), number, 15, titleColor, true));
        if (!customer.isEmpty()) details.addView(text(getParentActivity(), customer, 13, subtitleColor, false));
        row.addView(details, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView state = text(getParentActivity(), status, 13, statusColor(status), true);
        state.setMaxWidth(AndroidUtilities.dp(116));
        row.addView(state);
        row.setOnClickListener(v -> showRecord(order, false));
        row.setFocusable(true);
        row.setContentDescription("Open order " + number + ", " + status);
        body.addView(row, margin(-1, -2, 0, 0, 0, 6));
    }

    private void showRecord(JSONObject record, boolean product) {
        StringBuilder detail = new StringBuilder();
        if (product) {
            appendDetail(detail, "Category", record.opt("category"));
            appendDetail(detail, "Price", record.has("price") ? money(record.optDouble("price")) : null);
            appendDetail(detail, "Stock", record.opt("stock"));
            appendDetail(detail, "Description", record.opt("description"));
            JSONArray variants = record.optJSONArray("variants");
            if (variants != null) {
                for (int i = 0; i < variants.length(); i++) {
                    JSONObject variant = variants.optJSONObject(i);
                    if (variant != null) appendDetail(detail, variant.optString("name", "Variant"),
                            variant.has("price") ? money(variant.optDouble("price")) : variant.optString("label"));
                }
            }
        } else {
            appendDetail(detail, "Status", record.opt("status"));
            appendDetail(detail, "Customer", record.opt("customerName"));
            appendDetail(detail, "Created", record.opt("createdAt"));
            appendDetail(detail, "Payment", record.opt("paymentStatus"));
            appendDetail(detail, "Payment method", record.opt("paymentMethod"));
            Object total = record.has("totalAmount") ? record.opt("totalAmount") : record.opt("total");
            appendDetail(detail, "Total", total instanceof Number ? money(((Number) total).doubleValue()) : total);
            appendDetail(detail, "Delivery", record.opt("deliveryMethod"));
            JSONArray items = record.optJSONArray("items");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item != null) appendDetail(detail, item.optString("name", item.optString("productName", "Item")),
                            "Quantity: " + item.optInt("quantity", 1) + (item.has("variant") ? " · " + item.optString("variant") : ""));
                }
            }
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(getParentActivity());
        dialog.setTitle(product ? record.optString("name", "Product") : record.optString("orderNumber", record.optString("id", "Order")));
        dialog.setMessage(detail.length() == 0 ? "No additional details were returned by PRIME." : detail.toString());
        dialog.setPositiveButton("Close", null);
        showDialog(dialog.create());
    }

    private static void appendDetail(StringBuilder detail, String label, Object value) {
        if (value == null || value == JSONObject.NULL || value.toString().trim().isEmpty()) return;
        if (detail.length() > 0) detail.append("\n\n");
        detail.append(label).append(": ").append(value);
    }

    private void addProduct(JSONObject product) {
        String name = product.optString("name", "Product");
        String category = product.optString("category", "PRIME");
        double price = product.optDouble("price", 0);
        int stock = product.optInt("stock", 0);
        Context context = getParentActivity();
        LinearLayout box = surface(context, 12);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(AndroidUtilities.dp(12), AndroidUtilities.dp(10), AndroidUtilities.dp(12), AndroidUtilities.dp(10));

        String image = product.optString("imageUrl", product.optString("image", ""));
        if (image.startsWith("https://")) {
            BackupImageView thumbnail = new BackupImageView(context);
            thumbnail.setRoundRadius(AndroidUtilities.dp(9));
            thumbnail.setImage(image, "44_44", round(withAlpha(accent, 24), AndroidUtilities.dp(9), 0));
            box.addView(thumbnail, new LinearLayout.LayoutParams(AndroidUtilities.dp(44), AndroidUtilities.dp(44)));
        }

        LinearLayout details = new LinearLayout(context);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(AndroidUtilities.dp(11), 0, AndroidUtilities.dp(8), 0);
        details.addView(text(context, name, 15, titleColor, true));
        TextView categoryView = text(context, category, 12, subtitleColor, true);
        categoryView.setLetterSpacing(.06f);
        details.addView(categoryView, margin(-1, -2, 0, 3, 0, 1));
        TextView stockView = text(context, product.has("stock") ? (stock > 0 ? stock + " in stock" : "Out of stock") : "Stock unavailable", 12, stock > 0 ? subtitleColor : warning, false);
        details.addView(stockView);
        box.addView(details, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout priceBox = new LinearLayout(context);
        priceBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        priceBox.setOrientation(LinearLayout.VERTICAL);
        TextView priceView = text(context, product.has("price") ? money(price) : "—", 14, titleColor, true);
        priceView.setGravity(Gravity.RIGHT);
        priceBox.addView(priceView);
        box.addView(priceBox, new LinearLayout.LayoutParams(-2, -2));
        box.setOnClickListener(v -> showRecord(product, true));
        box.setFocusable(true);
        box.setContentDescription("Open product " + name);
        body.addView(box, margin(-1, -2, 0, 0, 0, 6));
    }

    private void addMetricRow(String leftTitle, String leftValue, String rightTitle, String rightValue) {
        LinearLayout row = new LinearLayout(getParentActivity());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(metric(leftTitle, leftValue), new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1f);
        right.leftMargin = AndroidUtilities.dp(8);
        row.addView(metric(rightTitle, rightValue), right);
        body.addView(row, margin(-1, -2, 0, 0, 0, 8));
    }

    private View metric(String title, String value) {
        FrameLayout frame = new FrameLayout(getParentActivity());
        frame.setBackground(cardBackground(18));
        LinearLayout box = new LinearLayout(getParentActivity());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        TextView number = text(getParentActivity(), value, 20, titleColor, true);
        TextView label = text(getParentActivity(), title, 12, subtitleColor, false);
        box.addView(number);
        box.addView(label);
        frame.addView(box, new FrameLayout.LayoutParams(-1, -2));
        return frame;
    }

    private void addEmpty(String value) {
        addNativeCard(value, "", null);
    }

    private void addNativeCard(String title, String subtitle, View.OnClickListener listener) {
        Context context = getParentActivity();
        LinearLayout box = surface(context, 18);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(15), AndroidUtilities.dp(13), AndroidUtilities.dp(15), AndroidUtilities.dp(13));
        if (listener != null) {
            box.setClickable(true);
            box.setFocusable(true);
            box.setOnClickListener(listener);
        }
        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(text(context, title, 15, titleColor, true), new LinearLayout.LayoutParams(0, -2, 1f));
        if (listener != null) titleRow.addView(text(context, "›", 23, subtitleColor, false));
        box.addView(titleRow);
        if (!TextUtils.isEmpty(subtitle)) {
            box.addView(text(context, subtitle, 12, subtitleColor, false));
        }
        body.addView(box, margin(-1, -2, 0, 0, 0, 8));
    }

    private LinearLayout surface(Context context, int radiusDp) {
        LinearLayout box = new LinearLayout(context);
        box.setBackground(cardBackground(radiusDp));
        return box;
    }

    private GradientDrawable cardBackground(int radiusDp) {
        GradientDrawable drawable = round(card, AndroidUtilities.dp(radiusDp), 0);
        drawable.setStroke(AndroidUtilities.dp(1), dark ? 0xff263142 : 0x10000000);
        return drawable;
    }

    private int statusColor(String status) {
        String value = status == null ? "" : status.toLowerCase(Locale.US);
        if (value.contains("unpaid")) return warning;
        if (value.contains("cancel") || value.contains("reject") || value.contains("fail")) return dark ? 0xffff7d86 : 0xffc63e4d;
        if (value.contains("complete") || value.contains("paid") || value.contains("process")) return success;
        return warning;
    }

    private void reload() {
        if (authInFlight || serviceLoading) {
            return;
        }
        if (stateText != null) stateText.setTextColor(subtitleColor);
        loadOrAuthenticate();
    }

    private void setState(String message, boolean showAction, String action) {
        if (stateBadge != null) stateBadge.setVisibility(View.GONE);
        if (stateText != null) stateText.setText(message);
        if (actionText != null) {
            actionText.setVisibility(showAction ? View.VISIBLE : View.GONE);
            if (action != null) actionText.setText(action);
        }
    }

    private void showError(String message) {
        setState(message, false, null);
        if (stateText != null) stateText.setTextColor(0xffd04b4b);
    }

    private TextView action(Context context, String value, int color) {
        TextView view = text(context, value, 14, Color.WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setBackground(round(color, AndroidUtilities.dp(14), 0));
        return view;
    }

    private TextView text(Context context, String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(AndroidUtilities.bold());
        return view;
    }

    private LinearLayout.LayoutParams margin(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(width, height);
        if (height > 0) lp.height = AndroidUtilities.dp(height);
        lp.setMargins(AndroidUtilities.dp(left), AndroidUtilities.dp(top), AndroidUtilities.dp(right), AndroidUtilities.dp(bottom));
        return lp;
    }

    private static GradientDrawable round(int color, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        if (stroke > 0) drawable.setStroke(stroke, 0x22000000);
        return drawable;
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static String money(double value) {
        return NumberFormat.getCurrencyInstance(new Locale("en", "PH")).format(value);
    }

    private Object rpc(String session, String name, JSONObject input) throws Exception {
        JSONObject body = new JSONObject().put("name", name).put("input", input);
        JSONObject response = requestJson(GATEWAY + "/v1/rpc", "POST", body.toString(), session);
        if (response.has("error")) throw new IllegalStateException(response.optString("error"));
        return response.opt("data");
    }

    private static JSONObject requestJson(String urlValue, String method, String body, String session) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(urlValue).openConnection();
        try {
        connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod(method);
        connection.setConnectTimeout(15000);
        connection.setReadTimeout(30000);
        connection.setUseCaches(false);
        connection.setRequestProperty("Accept", "application/json");
        if (!TextUtils.isEmpty(session)) connection.setRequestProperty("Authorization", "Bearer " + session);
        if (body != null) {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            try (OutputStream stream = connection.getOutputStream()) {
                stream.write(bytes);
            }
        }
        int status = connection.getResponseCode();
        InputStream source = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
        StringBuilder result = new StringBuilder();
        if (source != null) {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(source, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) result.append(line);
            }
        }
        if (status < 200 || status >= 300) throw new IllegalStateException("HTTP " + status + " " + result);
        return new JSONObject(result.toString());
        } finally {
            connection.disconnect();
        }
    }
}
