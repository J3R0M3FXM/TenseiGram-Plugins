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
            bar.setBackButtonImage(R.drawable.ic_ab_back);
            bar.setTitle(MODE_ADMIN.equals(mode) ? "PRIME Admin" : "PRIME Shop");
            bar.setAllowOverlayTitle(false);
            bar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
                @Override
                public void onItemClick(int id) {
                    if (id == -1) {
                        finishFragment();
                    }
                }
            });
        }
        return bar;
    }

    @Override
    public View createView(Context context) {
        active = this;
        preferences = ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        background = TenseiTheme.getBgColor(context);
        card = TenseiTheme.getCardColor(context);
        titleColor = TenseiTheme.getTitleColor(context);
        subtitleColor = TenseiTheme.getSubtitleColor(context);
        accent = TenseiTheme.getSwitchTrackChecked(context);
        divider = TenseiTheme.getDividerColor(context);

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(background);
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, LayoutHelper.createFrame(-1, -1));

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(14), AndroidUtilities.dp(16), AndroidUtilities.dp(32));
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        TextView eyebrow = text(context, "PRIME SERVICE", 11, accent, true);
        eyebrow.setLetterSpacing(.14f);
        content.addView(eyebrow, margin(-1, -2, 0, 0, 0, 6));

        TextView heading = text(context, MODE_ADMIN.equals(mode) ? "Admin workspace" : "Shopfront", 27, titleColor, true);
        content.addView(heading, margin(-1, -2, 0, 0, 0, 3));

        TextView description = text(context,
                MODE_ADMIN.equals(mode)
                        ? "Native PRIME controls inside OneGram."
                        : "Browse the PRIME catalogue from a native OneGram screen.",
                14, subtitleColor, false);
        content.addView(description, margin(-1, -2, 0, 0, 0, 16));

        stateText = text(context, "", 14, subtitleColor, false);
        stateText.setGravity(Gravity.CENTER);
        content.addView(stateText, margin(-1, -2, 0, 0, 0, 8));

        actionText = action(context, "", accent);
        content.addView(actionText, margin(-1, AndroidUtilities.dp(48), 0, 0, 0, 12));
        actionText.setVisibility(View.GONE);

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
                Object catalog = rpc(session, "getCatalog", new JSONObject());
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
        body.removeAllViews();
        setState("Connected to PRIME", false, null);
        if (stateText != null) {
            stateText.setTextColor(accent);
            stateText.setPadding(0, 0, 0, AndroidUtilities.dp(12));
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
        addMetricRow("Available products", String.valueOf(products.length()), "Orders in queue", String.valueOf(q.optInt("ordersInQueue", 0)));
        addSection("Catalogue");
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
        addSection("Operations");
        addNativeCard("Catalogue", "Manage PRIME products and stock", v -> reload());
        addNativeCard("Orders", "Review live orders and payment state", v -> reload());
        addNativeCard("Native connection", "Verified gateway session is active", null);
        addSection("Recent orders");
        if (orderRows.length() == 0) {
            addEmpty("No orders are waiting for review.");
        } else {
            for (int i = 0; i < Math.min(orderRows.length(), 8); i++) {
                JSONObject order = orderRows.optJSONObject(i);
                if (order == null) continue;
                String number = order.optString("orderNumber", order.optString("id", "Order"));
                String status = order.optString("status", "Pending");
                addNativeCard(number, status, null);
            }
        }
    }

    private void addProduct(JSONObject product) {
        String name = product.optString("name", "Product");
        String category = product.optString("category", "PRIME");
        double price = product.optDouble("price", 0);
        int stock = product.optInt("stock", 0);
        addNativeCard(name, category + "  ·  " + money(price) + "  ·  " + stock + " in stock", null);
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
        LinearLayout box = new LinearLayout(getParentActivity());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        box.setBackground(round(card, AndroidUtilities.dp(16), 0));
        TextView number = text(getParentActivity(), value, 23, titleColor, true);
        TextView label = text(getParentActivity(), title, 12, subtitleColor, false);
        box.addView(number);
        box.addView(label);
        return box;
    }

    private void addSection(String label) {
        TextView section = text(getParentActivity(), label, 15, titleColor, true);
        body.addView(section, margin(-1, -2, 0, 0, AndroidUtilities.dp(4), 7));
    }

    private void addEmpty(String value) {
        addNativeCard(value, "", null);
    }

    private void addNativeCard(String title, String subtitle, View.OnClickListener listener) {
        LinearLayout box = new LinearLayout(getParentActivity());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(15), AndroidUtilities.dp(13), AndroidUtilities.dp(15), AndroidUtilities.dp(13));
        box.setBackground(round(card, AndroidUtilities.dp(16), 0));
        if (listener != null) {
            box.setClickable(true);
            box.setFocusable(true);
            box.setBackground(Theme.getSelectorDrawable(false));
            box.setOnClickListener(listener);
        }
        box.addView(text(getParentActivity(), title, 15, titleColor, true));
        if (!TextUtils.isEmpty(subtitle)) {
            box.addView(text(getParentActivity(), subtitle, 12, subtitleColor, false));
        }
        body.addView(box, margin(-1, -2, 0, 0, 0, 8));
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
