package org.telegram.ui;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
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
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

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
    private static PrimeServiceActivity active;
    private static String pendingAuthCode;
    private static boolean pendingRuntimeCheck;
    private static String lastAuthCode;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private SharedPreferences preferences;
    private String mode;
    private LinearLayout content;
    private LinearLayout body;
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
    private Object loadedCatalog;
    private Object loadedOrders;
    private Object loadedQueue;
    private int cartCount;
    private double cartTotal;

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
        root.addView(scroll, LayoutHelper.createFrame(-1, -1));

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        // MainTabsActivity owns the fixed bottom navigation. Keep the last
        // service card above it instead of adding a second service footer.
        content.setPadding(AndroidUtilities.dp(14), AndroidUtilities.statusBarHeight + AndroidUtilities.dp(6),
                AndroidUtilities.dp(14), AndroidUtilities.dp(DialogsActivity.MAIN_TABS_HEIGHT_WITH_MARGINS
                        + DialogsActivity.MAIN_TABS_MARGIN + 24) + AndroidUtilities.navigationBarHeight);
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        content.addView(buildHeader(context), margin(-1, -2, 0, 0, 0, 12));
        content.addView(buildHero(context), margin(-1, -2, 0, 0, 0, 14));

        body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        content.addView(body, margin(-1, -2, 0, 0, 0, 0));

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

    private void returnToMainTab(int position) {
        Context parent = getParentActivity();
        if (parent instanceof LaunchActivity) {
            LaunchActivity launch = (LaunchActivity) parent;
            java.util.List<BaseFragment> stack = launch.getActionBarLayout().getFragmentStack();
            for (int i = stack.size() - 1; i >= 0; i--) {
                BaseFragment fragment = stack.get(i);
                if (fragment instanceof MainTabsActivity) {
                    MainTabsActivity main = (MainTabsActivity) fragment;
                    // This activity is a pager child now. Do not finish the
                    // host fragment; simply select the requested real tab.
                    main.selectMainTabFromService(position);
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
        back.setOnClickListener(v -> returnToMainTab(0));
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
        titles.addView(subtitle, margin(-1, -2, 0, AndroidUtilities.dp(1), 0, 0));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1f);
        titleLp.leftMargin = AndroidUtilities.dp(11);
        row.addView(titles, titleLp);

        TextView modeBadge = text(context, MODE_ADMIN.equals(mode) ? "ADMIN" : "SHOP", 10, accent, true);
        modeBadge.setGravity(Gravity.CENTER);
        modeBadge.setLetterSpacing(.08f);
        modeBadge.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(7), AndroidUtilities.dp(10), AndroidUtilities.dp(7));
        modeBadge.setBackground(round(withAlpha(accent, dark ? 42 : 24), AndroidUtilities.dp(10), 0));
        row.addView(modeBadge, new LinearLayout.LayoutParams(-2, -2));

        TextView refresh = text(context, "↻", 25, titleColor, false);
        refresh.setGravity(Gravity.CENTER);
        refresh.setBackground(Theme.createSimpleSelectorCircleDrawable(AndroidUtilities.dp(42),
                TenseiTheme.getIconBgColor(context), dark ? 0x24ffffff : 0x18000000));
        refresh.setClickable(true);
        refresh.setOnClickListener(v -> reload());
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(AndroidUtilities.dp(42), AndroidUtilities.dp(42));
        refreshLp.leftMargin = AndroidUtilities.dp(7);
        row.addView(refresh, refreshLp);
        return row;
    }

    private View buildHero(Context context) {
        LinearLayout hero = new LinearLayout(context);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(16));
        GradientDrawable heroBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{dark ? 0xff172844 : 0xffe9f0ff, dark ? 0xff111722 : 0xffffffff});
        heroBg.setCornerRadius(AndroidUtilities.dp(24));
        heroBg.setStroke(AndroidUtilities.dp(1), dark ? 0xff2a3b59 : 0xffdce6fa);
        hero.setBackground(heroBg);

        TextView eyebrow = text(context, "PRIME  •  NATIVE", 10, dark ? 0xffa9c7ff : accent, true);
        eyebrow.setLetterSpacing(.12f);
        hero.addView(eyebrow, margin(-1, -2, 0, 0, 0, 8));

        TextView heading = text(context, MODE_ADMIN.equals(mode) ? "Operations, at a glance" : "Your PRIME catalogue",
                25, titleColor, true);
        hero.addView(heading, margin(-1, -2, 0, 0, 0, 4));
        hero.addView(text(context, MODE_ADMIN.equals(mode)
                        ? "Review the catalogue, order status and gateway health in OneGram."
                        : "Browse the available catalogue and stock in OneGram.",
                13, subtitleColor, false), margin(-1, -2, 0, 0, 0, 15));

        LinearLayout status = new LinearLayout(context);
        status.setGravity(Gravity.CENTER_VERTICAL);
        TextView dot = text(context, "●", 13, accent, true);
        status.addView(dot, new LinearLayout.LayoutParams(AndroidUtilities.dp(18), -2));
        stateText = text(context, "", 13, subtitleColor, true);
        status.addView(stateText, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView live = text(context, "LIVE", 10, success, true);
        live.setGravity(Gravity.CENTER);
        live.setLetterSpacing(.08f);
        live.setPadding(AndroidUtilities.dp(9), AndroidUtilities.dp(5), AndroidUtilities.dp(9), AndroidUtilities.dp(5));
        live.setBackground(round(withAlpha(success, dark ? 42 : 24), AndroidUtilities.dp(9), 0));
        status.addView(live, new LinearLayout.LayoutParams(-2, -2));
        hero.addView(status, margin(-1, -2, 0, 0, 0, 0));

        actionText = action(context, "", accent);
        actionText.setMinHeight(AndroidUtilities.dp(44));
        actionText.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(10), AndroidUtilities.dp(16), AndroidUtilities.dp(10));
        hero.addView(actionText, margin(-1, -2, 0, AndroidUtilities.dp(14), 0, 0));
        actionText.setVisibility(View.GONE);
        return hero;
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
        if (serviceLoading) {
            return;
        }
        serviceLoading = true;
        executor.execute(() -> {
            try {
                Object catalog = rpc(session, MODE_ADMIN.equals(mode) ? "manageProducts" : "getCatalog",
                        MODE_ADMIN.equals(mode) ? new JSONObject().put("action", "list") : new JSONObject());
                Object orders = null;
                Object queue = null;
                if (MODE_ADMIN.equals(mode)) {
                    orders = rpc(session, "manageOrders", new JSONObject().put("action", "list"));
                }
                queue = rpc(session, "getPublicOrderQueue", new JSONObject());
                Object finalOrders = orders;
                Object finalQueue = queue;
                AndroidUtilities.runOnUIThread(() -> {
                    serviceLoading = false;
                    if (active == this && fragmentView != null) {
                        renderService(catalog, finalOrders, finalQueue);
                    }
                });
            } catch (Throwable e) {
                AndroidUtilities.runOnUIThread(() -> {
                    serviceLoading = false;
                    if (active != this || fragmentView == null) {
                        return;
                    }
                    if (isSessionExpired(e)) {
                        preferences.edit().remove(SESSION).apply();
                        if (body != null) body.removeAllViews();
                        showAuthRequired();
                    } else if (isRuntimeRequired(e)) {
                        showRuntimeRequired();
                    } else {
                        FileLog.e(e);
                        showError("PRIME could not load this native workspace.");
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
        loadedCatalog = catalog;
        loadedOrders = orders;
        loadedQueue = queue;
        body.removeAllViews();
        setState("Connected to PRIME", false, null);
        if (stateText != null) {
            stateText.setTextColor(success);
        }
        if (MODE_ADMIN.equals(mode)) {
            renderAdmin(catalog, orders, queue);
        } else {
            renderShop(catalog, queue);
        }
    }

    private void renderShop(Object catalog, Object queue) {
        JSONArray products = catalog instanceof JSONArray ? (JSONArray) catalog : new JSONArray();
        JSONObject q = queue instanceof JSONObject ? (JSONObject) queue : new JSONObject();
        addMetricRow("Products", String.valueOf(products.length()), "In queue", String.valueOf(q.optInt("ordersInQueue", 0)));
        if (cartCount > 0) {
            addNativeCard("Cart  •  " + cartCount + " item" + (cartCount == 1 ? "" : "s"),
                    money(cartTotal) + " ready for checkout", v -> showCart());
        }
        addSection("Catalogue preview", products.length() + " products available now");
        if (products.length() == 0) {
            addEmpty("No active products are available right now.");
            return;
        }
        for (int i = 0; i < products.length(); i++) {
            JSONObject product = products.optJSONObject(i);
            if (product != null) addProduct(product);
        }
    }

    private void renderAdmin(Object catalog, Object orders, Object queue) {
        JSONArray products = catalog instanceof JSONArray ? (JSONArray) catalog : new JSONArray();
        JSONObject orderResult = orders instanceof JSONObject ? (JSONObject) orders : new JSONObject();
        JSONArray orderRows = orderResult.optJSONArray("orders");
        if (orderRows == null) orderRows = new JSONArray();
        JSONObject q = queue instanceof JSONObject ? (JSONObject) queue : new JSONObject();
        addMetricRow("Products", String.valueOf(products.length()), "Orders", String.valueOf(orderRows.length()));
        addMetricRow("Queue", String.valueOf(q.optInt("ordersInQueue", 0)), "Processing", String.valueOf(q.optInt("ordersInProcessing", 0)));
        addSection("Admin workspace", "Choose an operational area");
        addAdminModule("Orders", "Review, update and dispatch orders", "manageOrders", orderRows.length());
        addAdminModule("Products", "Edit the live catalogue and variants", "manageProducts", products.length());
        addAdminModule("Inventory", "Inspect stock and reservations", "manageProducts", products.length());
        addAdminModule("Customers", "Accounts, credits and customer history", "manageCustomers", -1);
        addAdminModule("Fulfillment", "Warehouses, couriers and delivery rates", "manageWarehouses", -1);
        addAdminModule("Payments", "Payment methods and receipt review", "managePaymentMethods", -1);
        addAdminModule("Promos", "Vouchers and checkout rules", "managePromos", -1);
        addAdminModule("Media", "Customer gallery and media assets", "manageVideos", -1);
        addAdminModule("Secretary", "Telegram automation and broadcasts", "manageAutomation", -1);
        addNativeCard("Native connection", "Verified gateway session is active", null);
        addSection("Recent orders", Math.min(orderRows.length(), 5) + " latest records");
        if (orderRows.length() == 0) {
            addEmpty("No orders are waiting for review.");
        } else {
            for (int i = 0; i < Math.min(orderRows.length(), 8); i++) {
                JSONObject order = orderRows.optJSONObject(i);
                if (order == null) continue;
                String number = order.optString("orderNumber", order.optString("id", "Order"));
                String status = order.optString("status", "Pending");
                addOrderCard(number, status);
            }
        }
    }

    private void addProduct(JSONObject product) {
        String name = product.optString("name", "Product");
        String category = product.optString("category", "PRIME");
        double price = product.optDouble("price", 0);
        int stock = product.optInt("stock", 0);
        Context context = getParentActivity();
        LinearLayout box = surface(context, 18);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(13), AndroidUtilities.dp(14), AndroidUtilities.dp(13));

        TextView icon = text(context, category.length() > 0 ? category.substring(0, 1).toUpperCase(Locale.US) : "P",
                16, Color.WHITE, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(round(accent, AndroidUtilities.dp(14), 0));
        box.addView(icon, new LinearLayout.LayoutParams(AndroidUtilities.dp(42), AndroidUtilities.dp(42)));

        LinearLayout details = new LinearLayout(context);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setPadding(AndroidUtilities.dp(11), 0, AndroidUtilities.dp(8), 0);
        details.addView(text(context, name, 15, titleColor, true));
        TextView categoryView = text(context, category.toUpperCase(Locale.US), 10, accent, true);
        categoryView.setLetterSpacing(.06f);
        details.addView(categoryView, margin(-1, -2, 0, AndroidUtilities.dp(3), 0, 1));
        TextView stockView = text(context, stock + " in stock", 12, stock > 0 ? subtitleColor : warning, false);
        details.addView(stockView);
        box.addView(details, new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout priceBox = new LinearLayout(context);
        priceBox.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        priceBox.setOrientation(LinearLayout.VERTICAL);
        TextView priceView = text(context, money(price), 14, titleColor, true);
        priceView.setGravity(Gravity.RIGHT);
        priceBox.addView(priceView);
        TextView add = text(context, stock > 0 ? "+" : "—", 20, stock > 0 ? accent : subtitleColor, true);
        add.setGravity(Gravity.CENTER);
        add.setPadding(AndroidUtilities.dp(8), 0, 0, 0);
        priceBox.addView(add, new LinearLayout.LayoutParams(AndroidUtilities.dp(28), AndroidUtilities.dp(32)));
        box.addView(priceBox, new LinearLayout.LayoutParams(AndroidUtilities.dp(82), -2));
        box.setClickable(true);
        box.setFocusable(true);
        box.setOnClickListener(v -> {
            if (stock > 0) {
                showProduct(product);
            }
        });
        body.addView(box, margin(-1, -2, 0, 0, 0, 8));
    }

    private void showProduct(JSONObject product) {
        Context context = getParentActivity();
        if (context == null) return;
        String name = product.optString("name", "Product");
        String category = product.optString("category", "PRIME");
        double price = product.optDouble("price", 0);
        int stock = product.optInt("stock", 0);
        String description = product.optString("description", "Available from the PRIME catalogue.");
        String message = category.toUpperCase(Locale.US) + "\n\n" + description
                + "\n\n" + money(price) + "  •  " + stock + " in stock";
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(name);
        builder.setMessage(message);
        builder.setNegativeButton("Close", null);
        builder.setPositiveButton("Add to cart", (dialog, which) -> {
            cartCount++;
            cartTotal += price;
            renderService(loadedCatalog, loadedOrders, loadedQueue);
        });
        builder.show();
    }

    private void showCart() {
        Context context = getParentActivity();
        if (context == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("PRIME cart");
        builder.setMessage(cartCount + " item" + (cartCount == 1 ? "" : "s") + "\nTotal: " + money(cartTotal)
                + "\n\nCheckout is kept inside OneGram. Connect the verified PRIME account to continue.");
        builder.setNegativeButton("Keep shopping", null);
        builder.setPositiveButton("Clear cart", (dialog, which) -> {
            cartCount = 0;
            cartTotal = 0;
            renderService(loadedCatalog, loadedOrders, loadedQueue);
        });
        builder.show();
    }

    private void addAdminModule(String title, String subtitle, String rpcName, int count) {
        String detail = subtitle;
        if (count >= 0) {
            detail += "  •  " + count + " available";
        }
        addNativeCard(title, detail, v -> openAdminModule(title, rpcName));
    }

    private void openAdminModule(String title, String rpcName) {
        if (preferences == null || body == null) return;
        String session = preferences.getString(SESSION, "");
        if (TextUtils.isEmpty(session)) {
            showAuthRequired();
            return;
        }
        body.removeAllViews();
        setState("Loading " + title + "…", false, null);
        addNativeCard("‹  Admin workspace", "Return to the native dashboard", v -> renderService(loadedCatalog, loadedOrders, loadedQueue));
        addSection(title, "Native PRIME gateway data");
        executor.execute(() -> {
            try {
                JSONObject input = new JSONObject().put("action", "list");
                Object result = rpc(session, rpcName, input);
                AndroidUtilities.runOnUIThread(() -> {
                    if (active != this || fragmentView == null) return;
                    setState("Connected to PRIME", false, null);
                    if (stateText != null) stateText.setTextColor(success);
                    renderAdminRows(title, result);
                });
            } catch (Throwable error) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (active != this || fragmentView == null) return;
                    FileLog.e(error);
                    showError("Could not load " + title + ".");
                    addNativeCard("Retry", "Ask the PRIME gateway again", v -> openAdminModule(title, rpcName));
                });
            }
        });
    }

    private void renderAdminRows(String title, Object result) {
        JSONArray rows = new JSONArray();
        if (result instanceof JSONArray) {
            rows = (JSONArray) result;
        } else if (result instanceof JSONObject) {
            JSONObject object = (JSONObject) result;
            String[] keys = {"orders", "products", "customers", "warehouses", "couriers", "methods",
                    "videos", "items", "notifications", "tickets", "data"};
            for (String key : keys) {
                JSONArray candidate = object.optJSONArray(key);
                if (candidate != null) {
                    rows = candidate;
                    break;
                }
            }
            if (rows.length() == 0 && object.length() > 0) rows.put(object);
        }
        addSection(title, rows.length() + " records");
        if (rows.length() == 0) {
            addEmpty("No records are available for this workspace.");
            return;
        }
        for (int i = 0; i < Math.min(rows.length(), 40); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) {
                addNativeCard(String.valueOf(rows.opt(i)), "", null);
                continue;
            }
            String label = row.optString("orderNumber", row.optString("name",
                    row.optString("title", row.optString("id", "Record " + (i + 1)))));
            String status = row.optString("status", row.optString("category",
                    row.optString("description", "PRIME record")));
            addNativeCard(label, status, null);
        }
        if (rows.length() > 40) addEmpty("Showing the first 40 records.");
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
        View stripe = new View(getParentActivity());
        stripe.setBackground(round(accent, AndroidUtilities.dp(3), 0));
        frame.addView(stripe, new FrameLayout.LayoutParams(AndroidUtilities.dp(34), AndroidUtilities.dp(3), Gravity.TOP | Gravity.LEFT));
        LinearLayout box = new LinearLayout(getParentActivity());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        TextView number = text(getParentActivity(), value, 24, titleColor, true);
        TextView label = text(getParentActivity(), title, 12, subtitleColor, false);
        box.addView(number);
        box.addView(label);
        frame.addView(box, new FrameLayout.LayoutParams(-1, -2));
        return frame;
    }

    private void addSection(String label) {
        addSection(label, "");
    }

    private void addSection(String label, String detail) {
        LinearLayout row = new LinearLayout(getParentActivity());
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView section = text(getParentActivity(), label.toUpperCase(Locale.US), 12, accent, true);
        section.setLetterSpacing(.08f);
        row.addView(section, new LinearLayout.LayoutParams(0, -2, 1f));
        if (!TextUtils.isEmpty(detail)) {
            TextView hint = text(getParentActivity(), detail, 11, subtitleColor, false);
            hint.setGravity(Gravity.RIGHT);
            row.addView(hint, new LinearLayout.LayoutParams(-2, -2));
        }
        body.addView(row, margin(-1, -2, 0, AndroidUtilities.dp(8), 0, 7));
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

    private void addOrderCard(String number, String status) {
        Context context = getParentActivity();
        LinearLayout box = surface(context, 17);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        LinearLayout textBox = new LinearLayout(context);
        textBox.setOrientation(LinearLayout.VERTICAL);
        textBox.addView(text(context, number, 14, titleColor, true));
        textBox.addView(text(context, "PRIME order", 11, subtitleColor, false));
        box.addView(textBox, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView statusView = text(context, status, 10, statusColor(status), true);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(AndroidUtilities.dp(9), AndroidUtilities.dp(6), AndroidUtilities.dp(9), AndroidUtilities.dp(6));
        statusView.setBackground(round(withAlpha(statusColor(status), dark ? 42 : 24), AndroidUtilities.dp(9), 0));
        box.addView(statusView, new LinearLayout.LayoutParams(-2, -2));
        body.addView(box, margin(-1, -2, 0, 0, 0, 7));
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
        if (value.contains("complete") || value.contains("paid") || value.contains("process")) return success;
        if (value.contains("cancel") || value.contains("reject") || value.contains("fail")) return dark ? 0xffff7d86 : 0xffc63e4d;
        return warning;
    }

    private void reload() {
        if (authInFlight || serviceLoading) {
            return;
        }
        body.removeAllViews();
        if (stateText != null) stateText.setTextColor(subtitleColor);
        loadOrAuthenticate();
    }

    private void setState(String message, boolean showAction, String action) {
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
        lp.setMargins(left, top, right, bottom);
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
        connection.disconnect();
        if (status < 200 || status >= 300) throw new IllegalStateException("HTTP " + status + " " + result);
        return new JSONObject(result.toString());
    }
}
