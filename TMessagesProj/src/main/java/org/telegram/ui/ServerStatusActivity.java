package org.telegram.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Native OneGram replacement for the ExteraGram Server Status plugin.
 *
 * The screen deliberately measures real connection time.  The old plugin
 * generated a random media throughput value after opening a socket; this
 * implementation reports only what it actually measured.
 */
public class ServerStatusActivity extends BaseFragment {

    private static final int TAB_NETWORK = 0;
    private static final int TAB_MEDIA = 1;
    private static final int TAB_WEB = 2;
    private static final int CONNECT_TIMEOUT_MS = 4000;
    private static final int WEB_TIMEOUT_MS = 5000;

    private static final Endpoint[] NETWORK_ENDPOINTS = new Endpoint[]{
            Endpoint.tcp("DC 1 (Miami)", "149.154.175.50", 0xFF329AFE),
            Endpoint.tcp("DC 2 (Amsterdam)", "149.154.167.51", 0xFF8B31FD),
            Endpoint.tcp("DC 3 (Miami)", "149.154.175.100", 0xFFDA5653),
            Endpoint.tcp("DC 4 (Amsterdam)", "149.154.167.91", 0xFFF7B139),
            Endpoint.tcp("DC 5 (Singapore)", "91.108.56.115", 0xFF4BD199)
    };

    private static final Endpoint[] MEDIA_ENDPOINTS = new Endpoint[]{
            Endpoint.tcp("Media DC 1", "149.154.175.50", 0xFF329AFE),
            Endpoint.tcp("Media DC 2", "149.154.167.51", 0xFF8B31FD),
            Endpoint.tcp("Media DC 3", "149.154.175.100", 0xFFDA5653),
            Endpoint.tcp("Media DC 4", "149.154.167.91", 0xFFF7B139),
            Endpoint.tcp("Media DC 5", "91.108.56.115", 0xFF4BD199)
    };

    private static final Endpoint[] WEB_ENDPOINTS = new Endpoint[]{
            Endpoint.header("Websites"),
            Endpoint.web("Telegram", "https://telegram.org", 0xFF2AABEE),
            Endpoint.web("FAQ", "https://telegram.org/faq", 0xFF2AABEE),
            Endpoint.web("Documentation", "https://core.telegram.org", 0xFF2AABEE),
            Endpoint.web("Cloudflare", "https://1.1.1.1", 0xFFF48120),
            Endpoint.web("GitHub", "https://github.com", 0xFF8B949E),
            Endpoint.web("Google DNS", "https://8.8.8.8", 0xFF4285F4),
            Endpoint.header("Telegram Platforms"),
            Endpoint.web("Telegram Core", "https://my.telegram.org", 0xFF2AABEE),
            Endpoint.web("Translations", "https://translations.telegram.org", 0xFF2AABEE),
            Endpoint.web("Contest", "https://contest.com", 0xFF2AABEE),
            Endpoint.web("Ads", "https://ads.telegram.org", 0xFF2AABEE),
            Endpoint.web("Gateway", "https://gateway.telegram.org", 0xFF2AABEE),
            Endpoint.header("Services"),
            Endpoint.web("Telegraph", "https://telegra.ph", 0xFF2AABEE),
            Endpoint.web("Fragment", "https://fragment.com", 0xFF2AABEE),
            Endpoint.web("Quiz Directory", "https://quiz.directory", 0xFF2AABEE)
    };

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicInteger runGeneration = new AtomicInteger();
    private final List<RowView> rowViews = Collections.synchronizedList(new ArrayList<>());

    private int currentTab = TAB_NETWORK;
    private volatile boolean checking;
    private LinearLayout content;
    private LinearLayout rowsContainer;
    private LinearLayout tabsContainer;
    private TextView checkButton;
    private TextView tabDescription;
    private boolean lastIsDark;
    private boolean themeInitialized;

    private static final class Endpoint {
        final String name;
        final String target;
        final boolean web;
        final boolean header;
        final int color;

        private Endpoint(String name, String target, boolean web, boolean header, int color) {
            this.name = name;
            this.target = target;
            this.web = web;
            this.header = header;
            this.color = color;
        }

        static Endpoint tcp(String name, String target, int color) {
            return new Endpoint(name, target, false, false, color);
        }

        static Endpoint web(String name, String target, int color) {
            return new Endpoint(name, target, true, false, color);
        }

        static Endpoint header(String name) {
            return new Endpoint(name, "", false, true, 0);
        }
    }

    private static final class RowView {
        final Endpoint endpoint;
        final View row;
        final View dot;
        final TextView status;

        RowView(Endpoint endpoint, View row, View dot, TextView status) {
            this.endpoint = endpoint;
            this.row = row;
            this.dot = dot;
            this.status = status;
        }
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        hasOwnBackground = true;
        return true;
    }

    @Override
    public void onFragmentDestroy() {
        checking = false;
        runGeneration.incrementAndGet();
        executor.shutdownNow();
        super.onFragmentDestroy();
    }

    @Override
    public ActionBar createActionBar(Context context) {
        ActionBar bar = super.createActionBar(context);
        if (bar != null) {
            bar.setAddToContainer(false);
            bar.setVisibility(View.GONE);
        }
        return bar;
    }

    @Override
    public boolean isLightStatusBar() {
        return !TenseiTheme.isDark(getParentActivity());
    }

    @Override
    public View createView(Context context) {
        if (actionBar != null) {
            actionBar.setAddToContainer(false);
            actionBar.setVisibility(View.GONE);
        }

        final boolean dark = TenseiTheme.isDark(context);
        lastIsDark = dark;
        themeInitialized = true;
        final int background = TenseiTheme.getBgColor(context);
        final int card = TenseiTheme.getCardColor(context);
        final int titleColor = TenseiTheme.getTitleColor(context);
        final int subtitleColor = TenseiTheme.getSubtitleColor(context);
        final int iconBackground = TenseiTheme.getIconBgColor(context);
        final int divider = TenseiTheme.getDividerColor(context);
        final int accent = TenseiTheme.getSwitchTrackChecked(context);

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(background);

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, LayoutHelper.createFrame(-1, -1));

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(14), AndroidUtilities.statusBarHeight + AndroidUtilities.dp(8),
                AndroidUtilities.dp(14), AndroidUtilities.dp(30));
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        FrameLayout back = new FrameLayout(context);
        back.setClickable(true);
        back.setFocusable(true);
        back.setBackground(Theme.createSimpleSelectorCircleDrawable(AndroidUtilities.dp(44), iconBackground,
                dark ? 0x22FFFFFF : 0x18000000));
        ImageView backIcon = new ImageView(context);
        backIcon.setImageResource(R.drawable.ic_ab_back);
        backIcon.setColorFilter(titleColor);
        backIcon.setScaleType(ImageView.ScaleType.CENTER);
        back.addView(backIcon, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        back.setOnClickListener(v -> finishFragment());
        LinearLayout.LayoutParams backLp = LayoutHelper.createLinear(44, 44);
        backLp.bottomMargin = AndroidUtilities.dp(12);
        content.addView(back, backLp);

        TextView title = new TextView(context);
        title.setText("Server Status");
        title.setTextSize(26);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(titleColor);
        content.addView(title, LayoutHelper.createLinear(-1, -2));

        tabDescription = new TextView(context);
        tabDescription.setTextSize(13.5f);
        tabDescription.setTextColor(subtitleColor);
        tabDescription.setText("Response time for Telegram data centers.");
        LinearLayout.LayoutParams descLp = LayoutHelper.createLinear(-1, -2);
        descLp.topMargin = AndroidUtilities.dp(4);
        descLp.bottomMargin = AndroidUtilities.dp(16);
        content.addView(tabDescription, descLp);

        tabsContainer = new LinearLayout(context);
        tabsContainer.setOrientation(LinearLayout.HORIZONTAL);
        tabsContainer.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(tabsContainer, LayoutHelper.createLinear(-1, 42));
        addTab(context, "Network", TAB_NETWORK, titleColor, subtitleColor, accent, card, dark);
        addTab(context, "Media Servers", TAB_MEDIA, titleColor, subtitleColor, accent, card, dark);
        addTab(context, "Web Services", TAB_WEB, titleColor, subtitleColor, accent, card, dark);

        checkButton = new TextView(context);
        checkButton.setTextSize(15);
        checkButton.setTypeface(AndroidUtilities.bold());
        checkButton.setTextColor(Color.WHITE);
        checkButton.setGravity(Gravity.CENTER);
        checkButton.setClickable(true);
        checkButton.setFocusable(true);
        checkButton.setOnClickListener(v -> toggleChecks());
        LinearLayout.LayoutParams checkLp = LayoutHelper.createLinear(-1, 48);
        checkLp.topMargin = AndroidUtilities.dp(14);
        checkLp.bottomMargin = AndroidUtilities.dp(14);
        content.addView(checkButton, checkLp);

        rowsContainer = new LinearLayout(context);
        rowsContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(rowsContainer, LayoutHelper.createLinear(-1, -2));

        fragmentView = root;
        styleButton(accent, dark);
        rebuildRows(context, card, titleColor, subtitleColor, divider, dark);
        return root;
    }

    private void addTab(Context context, String text, int tab, int titleColor, int subtitleColor,
                        int accent, int card, boolean dark) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(13.5f);
        view.setGravity(Gravity.CENTER);
        view.setSingleLine(true);
        view.setPadding(AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8), 0);
        view.setOnClickListener(v -> {
            if (checking) {
                stopChecks();
            }
            currentTab = tab;
            updateTabs(titleColor, subtitleColor, accent, card, dark);
            updateDescription();
            rebuildRows(context, card, titleColor, subtitleColor, TenseiTheme.getDividerColor(context), dark);
        });
        tabsContainer.addView(view, LayoutHelper.createLinear(0, 42, 1f));
    }

    private void updateTabs(int titleColor, int subtitleColor, int accent, int card, boolean dark) {
        for (int i = 0; i < tabsContainer.getChildCount(); i++) {
            TextView view = (TextView) tabsContainer.getChildAt(i);
            boolean selected = i == currentTab;
            view.setTextColor(selected ? Color.WHITE : subtitleColor);
            view.setBackground(roundBackground(selected ? accent : card, AndroidUtilities.dp(14),
                    selected ? 0 : (dark ? 0xFF242C38 : 0xFFE7E9EE), selected ? 0 : AndroidUtilities.dp(1)));
        }
    }

    private void updateDescription() {
        if (tabDescription == null) {
            return;
        }
        if (currentTab == TAB_NETWORK) {
            tabDescription.setText("Response time for Telegram data centers.");
        } else if (currentTab == TAB_MEDIA) {
            tabDescription.setText("Direct reachability of Telegram media data centers.");
        } else {
            tabDescription.setText("HTTP response time for Telegram and common web services.");
        }
    }

    private void rebuildRows(Context context, int card, int titleColor, int subtitleColor, int divider, boolean dark) {
        if (rowsContainer == null) {
            return;
        }
        rowsContainer.removeAllViews();
        rowViews.clear();
        Endpoint[] endpoints = currentTab == TAB_NETWORK ? NETWORK_ENDPOINTS
                : currentTab == TAB_MEDIA ? MEDIA_ENDPOINTS : WEB_ENDPOINTS;

        LinearLayout cardLayout = new LinearLayout(context);
        cardLayout.setOrientation(LinearLayout.VERTICAL);
        cardLayout.setBackground(roundBackground(card, AndroidUtilities.dp(20),
                dark ? 0xFF242C38 : 0, dark ? AndroidUtilities.dp(1) : 0));
        rowsContainer.addView(cardLayout, LayoutHelper.createLinear(-1, -2));

        for (Endpoint endpoint : endpoints) {
            if (endpoint.header) {
                TextView header = new TextView(context);
                header.setText(endpoint.name);
                header.setTextSize(12);
                header.setTypeface(AndroidUtilities.bold());
                header.setTextColor(subtitleColor);
                header.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(16), AndroidUtilities.dp(18), AndroidUtilities.dp(8));
                cardLayout.addView(header, LayoutHelper.createLinear(-1, -2));
                continue;
            }
            RowView row = createRow(context, endpoint, titleColor, subtitleColor, divider, dark);
            rowViews.add(row);
            cardLayout.addView(row.row);
        }
        updateTabs(titleColor, subtitleColor, TenseiTheme.getSwitchTrackChecked(context), card, dark);
        updateDescription();
        styleButton(TenseiTheme.getSwitchTrackChecked(context), dark);
    }

    private RowView createRow(Context context, Endpoint endpoint, int titleColor, int subtitleColor,
                              int divider, boolean dark) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(16), AndroidUtilities.dp(12), AndroidUtilities.dp(16), AndroidUtilities.dp(12));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(Theme.getSelectorDrawable(false));

        View dot = new View(context);
        dot.setBackground(roundBackground(endpoint.color, AndroidUtilities.dp(6), 0, 0));
        row.addView(dot, LayoutHelper.createLinear(12, 12));

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams labelsLp = LayoutHelper.createLinear(0, -2, 1f);
        labelsLp.leftMargin = AndroidUtilities.dp(14);
        row.addView(labels, labelsLp);

        TextView name = new TextView(context);
        name.setText(endpoint.name);
        name.setTextSize(15.5f);
        name.setTypeface(AndroidUtilities.bold());
        name.setTextColor(titleColor);
        labels.addView(name, LayoutHelper.createLinear(-1, -2));

        TextView target = new TextView(context);
        target.setText(endpoint.target.replace("https://", "").replace("http://", ""));
        target.setTextSize(12.5f);
        target.setTextColor(subtitleColor);
        labels.addView(target, LayoutHelper.createLinear(-1, -2));

        TextView status = new TextView(context);
        status.setText("Waiting");
        status.setTextSize(12.5f);
        status.setTextColor(subtitleColor);
        labels.addView(status, LayoutHelper.createLinear(-1, -2));

        ImageView more = new ImageView(context);
        more.setImageResource(R.drawable.ic_tensei_chevron);
        more.setColorFilter(TenseiTheme.getChevronColor(context));
        more.setScaleType(ImageView.ScaleType.CENTER);
        row.addView(more, LayoutHelper.createLinear(18, 26));

        RowView rowView = new RowView(endpoint, row, dot, status);
        row.setOnClickListener(v -> showEndpointOptions(rowView));
        return rowView;
    }

    private void styleButton(int accent, boolean dark) {
        if (checkButton == null) {
            return;
        }
        checkButton.setText(checking ? "Stop Checks" : "Check " + tabName());
        checkButton.setBackground(roundBackground(checking ? 0xFFE34B4B : accent, AndroidUtilities.dp(14),
                dark ? 0x33FFFFFF : 0x12000000, AndroidUtilities.dp(1)));
    }

    private String tabName() {
        return currentTab == TAB_NETWORK ? "Network" : currentTab == TAB_MEDIA ? "Media Servers" : "Web Services";
    }

    private void toggleChecks() {
        if (checking) {
            stopChecks();
        } else {
            startChecks();
        }
    }

    private void startChecks() {
        if (checking || getParentActivity() == null) {
            return;
        }
        checking = true;
        final int generation = runGeneration.incrementAndGet();
        final Endpoint[] endpoints = currentTab == TAB_NETWORK ? NETWORK_ENDPOINTS
                : currentTab == TAB_MEDIA ? MEDIA_ENDPOINTS : WEB_ENDPOINTS;
        updateRows("Waiting", null, false);
        styleButton(TenseiTheme.getSwitchTrackChecked(getContext()), TenseiTheme.isDark(getContext()));
        executor.submit(() -> {
            for (Endpoint endpoint : endpoints) {
                if (!isCurrent(generation)) {
                    break;
                }
                updateRow(endpoint, "Checking", null, true);
                CheckResult result = endpoint.web ? checkWeb(endpoint.target) : checkTcp(endpoint.target);
                if (!isCurrent(generation)) {
                    break;
                }
                updateRow(endpoint, result.online ? "Online" : result.message, result.millis, result.online);
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (runGeneration.get() == generation) {
                    checking = false;
                    styleButton(TenseiTheme.getSwitchTrackChecked(getContext()), TenseiTheme.isDark(getContext()));
                }
            });
        });
    }

    private void stopChecks() {
        checking = false;
        runGeneration.incrementAndGet();
        updateRows("Waiting", null, false);
        if (getContext() != null) {
            styleButton(TenseiTheme.getSwitchTrackChecked(getContext()), TenseiTheme.isDark(getContext()));
        }
    }

    private boolean isCurrent(int generation) {
        return checking && runGeneration.get() == generation;
    }

    private void updateRows(String message, Long millis, boolean online) {
        AndroidUtilities.runOnUIThread(() -> {
            synchronized (rowViews) {
                for (RowView row : rowViews) {
                    setStatus(row, message, millis, online, false);
                }
            }
        });
    }

    private void updateRow(Endpoint endpoint, String message, Long millis, boolean online) {
        AndroidUtilities.runOnUIThread(() -> {
            synchronized (rowViews) {
                for (RowView row : rowViews) {
                    if (row.endpoint == endpoint) {
                        setStatus(row, message, millis, online, "Checking".equals(message));
                        break;
                    }
                }
            }
        });
    }

    private void setStatus(RowView row, String message, Long millis, boolean online, boolean active) {
        String text = message;
        if (millis != null && online) {
            text = message + " · " + millis + " ms";
        }
        row.status.setText(text);
        if (active) {
            row.status.setTextColor(0xFFB07C00);
        } else if (online && "Online".equals(message)) {
            row.status.setTextColor(0xFF2E9B62);
        } else if ("Waiting".equals(message)) {
            row.status.setTextColor(TenseiTheme.getSubtitleColor(row.status.getContext()));
        } else {
            row.status.setTextColor(0xFFE04F5F);
        }
    }

    private CheckResult checkTcp(String host) {
        long start = System.nanoTime();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, 443), CONNECT_TIMEOUT_MS);
            return CheckResult.online(elapsedMillis(start));
        } catch (Exception e) {
            return CheckResult.offline(errorMessage(e));
        }
    }

    private CheckResult checkWeb(String address) {
        long start = System.nanoTime();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(address).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(WEB_TIMEOUT_MS);
            connection.setReadTimeout(WEB_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("User-Agent", "OneGram-ServerStatus/1.0");
            int response = connection.getResponseCode();
            if (response >= 200 && response < 500) {
                return CheckResult.online(elapsedMillis(start));
            }
            return CheckResult.offline("HTTP " + response);
        } catch (Exception e) {
            return CheckResult.offline(errorMessage(e));
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private void showEndpointOptions(RowView row) {
        if (getParentActivity() == null) {
            return;
        }
        ArrayList<String> options = new ArrayList<>();
        options.add("Check Again");
        if (row.endpoint.web) {
            options.add("Open Link");
        }
        options.add("Copy Address");
        String[] values = options.toArray(new String[0]);
        new AlertDialog.Builder(getParentActivity())
                .setTitle(row.endpoint.name)
                .setItems(values, (dialog, which) -> {
                    String action = values[which];
                    if ("Check Again".equals(action)) {
                        checkSingle(row.endpoint);
                    } else if ("Open Link".equals(action)) {
                        Browser.openUrl(getParentActivity(), row.endpoint.target);
                    } else if ("Copy Address".equals(action)) {
                        AndroidUtilities.addToClipboard(row.endpoint.target);
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void checkSingle(Endpoint endpoint) {
        if (checking) {
            return;
        }
        final int generation = runGeneration.incrementAndGet();
        checking = true;
        styleButton(TenseiTheme.getSwitchTrackChecked(getContext()), TenseiTheme.isDark(getContext()));
        updateRow(endpoint, "Checking", null, true);
        executor.submit(() -> {
            CheckResult result = endpoint.web ? checkWeb(endpoint.target) : checkTcp(endpoint.target);
            if (runGeneration.get() != generation) {
                return;
            }
            updateRow(endpoint, result.online ? "Online" : result.message, result.millis, result.online);
            AndroidUtilities.runOnUIThread(() -> {
                if (runGeneration.get() == generation) {
                    checking = false;
                    styleButton(TenseiTheme.getSwitchTrackChecked(getContext()), TenseiTheme.isDark(getContext()));
                }
            });
        });
    }

    private static long elapsedMillis(long start) {
        return Math.max(1, (System.nanoTime() - start) / 1000000L);
    }

    private static String errorMessage(Exception exception) {
        if (exception instanceof java.net.SocketTimeoutException) {
            return "Timed Out";
        }
        String message = exception.getMessage();
        if (message == null || message.length() == 0) {
            return "Unavailable";
        }
        int newline = message.indexOf('\n');
        return newline > 0 ? message.substring(0, newline) : message;
    }

    private static final class CheckResult {
        final boolean online;
        final Long millis;
        final String message;

        private CheckResult(boolean online, Long millis, String message) {
            this.online = online;
            this.millis = millis;
            this.message = message;
        }

        static CheckResult online(long millis) {
            return new CheckResult(true, millis, "Online");
        }

        static CheckResult offline(String message) {
            return new CheckResult(false, null, message);
        }
    }

    private GradientDrawable roundBackground(int color, int radius, int strokeColor, int strokeWidth) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        if (strokeWidth > 0) {
            drawable.setStroke(strokeWidth, strokeColor);
        }
        return drawable;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!themeInitialized) {
            return;
        }
        boolean dark = TenseiTheme.isDark(getContext());
        if (dark != lastIsDark && fragmentView != null && fragmentView.getParent() instanceof ViewGroup) {
            lastIsDark = dark;
            ViewGroup parent = (ViewGroup) fragmentView.getParent();
            int index = parent.indexOfChild(fragmentView);
            ViewGroup.LayoutParams params = fragmentView.getLayoutParams();
            parent.removeView(fragmentView);
            parent.addView(createView(getContext()), index, params);
            checkSystemBarColors();
        }
    }
}
