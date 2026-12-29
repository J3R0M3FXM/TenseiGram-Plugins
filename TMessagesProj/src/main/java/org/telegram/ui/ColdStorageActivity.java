package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;

import android.net.Uri;

import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;


import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import android.graphics.Typeface;

import java.io.File;
import androidx.core.content.FileProvider;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.NotificationCenter;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ColdStorageIndex.StorageItem;

public class ColdStorageActivity extends BaseFragment implements NotificationCenter.NotificationCenterDelegate {
    private static final int REQUEST_FILES = 4101;
    private static final String PREFS = "onegram_cold_storage";
    private static final String ITEMS_KEY = "items";
    private static final String VIEW_MODE_KEY = "view_mode";
    private static final int STATUS_UPLOADING = 0;
    private static final int STATUS_UPLOADED = 1;
    private static final int STATUS_FAILED = 2;

    private final ColdStorageIndex index = new ColdStorageIndex();
    private final ArrayList<StorageItem> items = index.items;
    private SharedPreferences preferences;
    private LinearLayout list;
    private TextView pathView;
    private ColdStorageSurface surface;
    private EditText searchView;
    private TextView selectionInfo;
    private LinearLayout selectionBar;
    private String currentPath = "";
    private String query = "";
    private String categoryFilter = "";
    private int card;
    private int titleColor;
    private int subtitleColor;
    private int accent;
    private boolean dark;
    private boolean selectionMode;
    private boolean gridMode;
    private static final String[] TABS = {"Files", "Recent", "Starred", "Transfers", "Offline", "Trash"};
    private static final String[] SORTS = {"Name", "Newest", "Largest"};
    private static final String[] TYPES = {"All Types", "Folders", "Video", "Audio", "Images", "Documents", "APKs", "Archives", "Other"};
    private static final String[] KEYS = {"", "folder", "video", "audio", "image", "document", "apk", "archive", "other"};
    private final ArrayList<StorageItem> visible = new ArrayList<>();
    private int section, sort, limit = 60;
    private LinearLayout actions;
    private ScrollView browser;
    private Typeface regular, strong, heading;
    private final ArrayList<StorageItem> selectedItems = new ArrayList<>();

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        owner = UserConfig.getInstance(currentAccount).getClientUserId();
        if (owner == 0) return false;
        for (int event : events) getNotificationCenter().addObserver(this, event);
        hasOwnBackground = true;
        return true;
    }

    @Override
    public boolean isLightStatusBar() {
        return androidx.core.graphics.ColorUtils.calculateLuminance(Theme.getColor(Theme.key_actionBarDefault)) > .7;
    }

    @Override
    public View createView(Context context) {
        dark = Theme.isCurrentThemeDark();
        surface = new ColdStorageSurface(context, dark);
        card = surface.paper;
        titleColor = surface.ink;
        subtitleColor = surface.muted;
        accent = surface.blue;
        preferences = context.getSharedPreferences(PREFS + "_" + owner, Context.MODE_PRIVATE);
        hidden.addAll(preferences.getStringSet("hidden", Collections.emptySet()));
        gridMode = preferences.getBoolean(VIEW_MODE_KEY, false);
        regular = surface.regular;
        strong = surface.bold;
        heading = surface.heading;
        sort = preferences.getInt("storage_sort", 0);
        if (sort < 0 || sort >= SORTS.length) sort = 0;
        selectionMode = false;
        selectedItems.clear();
        loadItems();
        SharedPreferences legacy = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!legacy.contains("migrated") && legacy.contains(ITEMS_KEY) && !preferences.contains(ITEMS_KEY)) {
            // Legacy builds used a shared index. Do not expose its entries to another signed-in account.
            if (UserConfig.getActivatedAccountsCount() == 1) {
                preferences.edit().putString(ITEMS_KEY, legacy.getString(ITEMS_KEY, "[]")).apply();
                legacy.edit().putBoolean("migrated", true).apply();
                loadItems();
            }
        }

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("Cold Storage");
        actionBar.setBackgroundColor(Theme.getColor(Theme.key_actionBarDefault));
        actionBar.setItemsColor(Theme.getColor(Theme.key_actionBarDefaultIcon), false);
        actionBar.setTitleColor(Theme.getColor(Theme.key_actionBarDefaultTitle));
        if (actionBar.getTitleTextView() != null) actionBar.getTitleTextView().setTypeface(heading);
        actionBar.setItemsBackgroundColor(Theme.getColor(Theme.key_actionBarDefaultSelector), false);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1 && ColdStorageActivity.this.onBackPressed(true)) finishFragment();
            }
        });
        browser = surface.browser;
        list = surface.list;
        actions = surface.nav;
        pathView = surface.path;
        for (int i = 0; i < surface.tabs.length; i++) {
            final int position = i;
            surface.tabTarget(i).setOnClickListener(v -> navigate(position, ""));
        }
        ((View) surface.summary.getParent()).setOnClickListener(v -> storageDetails());
        surface.sync.setOnClickListener(v -> sync(0));
        surface.syncState(syncing, false);
        surface.shared.setOnClickListener(v -> sharing().manage());
        surface.upload.setOnClickListener(v -> pickFiles());
        surface.newFolder.setOnClickListener(v -> createFolder());
        searchView = surface.search;
        searchView.setText(query);
        searchView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s == null ? "" : s.toString().trim().toLowerCase();
                refresh();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        surface.filter.setOnClickListener(v -> chooseType());
        surface.sort.setOnClickListener(v -> showDialog(new ColdStorageDialog(surface)
                .setTitle("Sort by").setItems(SORTS, (d, which) -> {
                    sort = which;
                    preferences.edit().putInt("storage_sort", sort).apply();
                    refresh();
                }).create()));
        surface.viewMode.setOnClickListener(v -> {
            gridMode = !gridMode;
            preferences.edit().putBoolean(VIEW_MODE_KEY, gridMode).apply();
            render();
        });
        surface.select.setOnClickListener(v -> { selectionMode = true; render(); });
        selectionBar = new LinearLayout(context);
        selectionBar.setBackgroundColor(card);
        selectionInfo = button(selectionBar, "", this::exitSelection);
        selectionInfo.setContentDescription("Cancel Selection");
        button(selectionBar, "Select All", this::selectAllVisible);
        button(selectionBar, "Actions", () -> options(new ArrayList<>(selectedItems))).setTextColor(accent);
        shareButton=button(selectionBar,"Share",()->{
            if(section!=5 && !selectedItems.isEmpty()) sharing().share(new ArrayList<>(selectedItems),items);
        });
        ((TextView)shareButton).setTextColor(accent);
        surface.addView(selectionBar);
        fragmentView = surface;
        render();
        surface.post(speedTick);
        sync(0);
        return surface;
    }

    private TextView button(LinearLayout parent, String label, Runnable click) {
        TextView control = text(parent.getContext(), label, 14, titleColor, true);
        control.setGravity(Gravity.CENTER);
        control.setMinHeight(AndroidUtilities.dp(48));
        control.setOnClickListener(v -> click.run());
        parent.addView(control, lp(0, -2, 0, 0, 0, 0, 1));
        return control;
    }

    private void refresh() {
        limit = 60;
        browser.scrollTo(0, 0);
        render();
    }

    private void navigate(int tab, String path) {
        section = tab;
        currentPath = path;
        categoryFilter = "";
        selectedItems.clear();
        selectionMode = false;
        searchView.setText("");
        AndroidUtilities.hideKeyboard(searchView);
        searchView.clearFocus();
    }

    private void up() {
        navigate(0, currentPath.substring(0, Math.max(0, currentPath.lastIndexOf('/'))));
    }

    @Override public boolean onBackPressed(boolean invoked) {
        if (!super.onBackPressed(invoked)) return false;
        if (selectionMode) { if (invoked) exitSelection(); }
        else if (!query.isEmpty() || !categoryFilter.isEmpty()) { if (invoked) navigate(section, currentPath); }
        else if (!currentPath.isEmpty()) { if (invoked) up(); }
        else if (section != 0) { if (invoked) navigate(0, ""); }
        else return true;
        return false;
    }

    private void chooseType() {
        String[] labels = TYPES.clone();
        for (int i = 0; i < KEYS.length; i++) {
            int count = 0;
            long bytes = 0;
            for (StorageItem item : items) {
                if (matches(item, KEYS[i])) { count++; bytes += Math.max(0, item.size); }
            }
            labels[i] += "  ·  " + count + (bytes > 0 ? "  ·  " + formatSize(bytes) : "");
        }
        showDialog(new ColdStorageDialog(surface).setTitle("Filter by Type")
                .setItems(labels, (d, which) -> { categoryFilter = KEYS[which]; refresh(); }).create());
    }

    private String categoryKey(StorageItem item) {
        String mime = item.mime == null ? "" : item.mime.toLowerCase();
        String name = item.name == null ? "" : item.name.toLowerCase();
        if (mime.startsWith("video/")) return "video";
        if (mime.startsWith("audio/")) return "audio";
        if (mime.startsWith("image/")) return "image";
        if (name.endsWith(".apk")) return "apk";
        if (name.endsWith(".zip") || name.endsWith(".rar") || name.endsWith(".7z") || name.endsWith(".tar") || name.endsWith(".gz")) return "archive";
        if (mime.contains("pdf") || mime.contains("text") || mime.contains("document") || name.endsWith(".doc") || name.endsWith(".docx") || name.endsWith(".txt") || name.endsWith(".pdf") || name.endsWith(".xls") || name.endsWith(".xlsx")) return "document";
        return "other";
    }

    private static final String MARKER = "[Cold Storage] ";
    private static final int EXPORT = 4102;
    private final java.util.Set<String> hidden = new java.util.HashSet<>();
    private final java.util.Set<String> active = new java.util.HashSet<>();
    private final java.util.Map<String, ArrayList<Runnable>> downloads = new java.util.HashMap<>();
    private ArrayList<StorageItem> exportItems;
    private static final class DownloadBatch {
        final Uri tree;
        final ColdStorageBatch choices = new ColdStorageBatch();

        DownloadBatch(Uri tree) {
            this.tree = tree;
        }
    }

    private final java.util.HashMap<String, DownloadBatch> destinations = new java.util.HashMap<>();
    private final java.util.Set<String> localWorkers = new java.util.HashSet<>();
    private final java.util.Map<String, ColdStorageTransfer> downloadControls = new java.util.HashMap<>();
    private final java.util.Map<String, Runnable> downloadCallbacks = new java.util.HashMap<>();
    private final java.util.Map<String, ColdStorageSurface.Entry> rowControls = new java.util.HashMap<>();
    private final java.util.ArrayDeque<Runnable> pendingDownloads = new java.util.ArrayDeque<>();

    private void chooseDestination(ArrayList<StorageItem> selection) {
        exportItems = new ArrayList<>(selection);
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), EXPORT);
        } catch (Exception error) {
            exportItems = null;
            showNotice("Unable to open folder picker");
        }
    }

    private void drainDownloads() {
        int remaining = pendingDownloads.size();
        while (attached() && destinations.size() < 10 && !pendingDownloads.isEmpty() && remaining-- > 0)
            pendingDownloads.removeFirst().run();
    }

    private void finishDownload(StorageItem item) {
        localWorkers.remove(item.id);
        downloadControls.remove(item.id);
        downloadCallbacks.remove(item.id);
        active.remove(item.id);
        pausedTransfers.remove(item.id);
        if (destinations.remove(item.id) != null)
            AndroidUtilities.runOnUIThread(this::drainDownloads, 0);
    }

    private long owner;
    private boolean syncing, closed;

    private boolean attached() {
        return !closed && getParentActivity() != null && owner != 0
                && UserConfig.getInstance(currentAccount).getClientUserId() == owner;
    }

    @Override public void onFragmentDestroy() {
        AndroidUtilities.cancelRunOnUIThread(redraw);
        AndroidUtilities.cancelRunOnUIThread(flushChanges);
        if (dirty || syncChanged) persistItems();
        closed = true;
        if (player != null) player.dismiss();
        player = null;
        for (int event : events) getNotificationCenter().removeObserver(this, event);
        if (surface != null) surface.removeCallbacks(speedTick);
        for (ColdStorageTransfer transfer : downloadControls.values()) transfer.cancel();
        downloads.clear();
        previews.close();
        previewMessages.clear();
        super.onFragmentDestroy();
    }

    private final ColdStoragePreviews previews = new ColdStoragePreviews();
    private final java.util.Map<Integer, TLRPC.Message> previewMessages = new java.util.HashMap<>();
    private final java.util.Map<String, String> uploadPaths = new java.util.HashMap<>();
    private final java.util.Map<String, String> downloadNames = new java.util.HashMap<>();
    private final java.util.Map<StorageItem, TextView> statusViews = new java.util.HashMap<>();
    private final java.util.Map<StorageItem, android.widget.ProgressBar> bars = new java.util.HashMap<>();

    private void bindPreview(StorageItem item, FrameLayout tile) {
        if (item.folder) return;
        String kind = categoryKey(item);
        String lower = item.name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".pdf")) kind = "pdf";
        else if (lower.matches(".*[.](jpg|jpeg|png|webp|heic|gif)")) kind = "image";
        else if (lower.matches(".*[.](mp4|mov|mkv|webm)")) kind = "video";
        TLRPC.Message message = previewMessages.get(item.remoteId);
        boolean local = kind.equals("image") || kind.equals("video") || kind.equals("pdf");
        previews.bind(tile, item.id + ":" + item.size + ":" + item.created, kind,
                local ? source(item) : null, message, currentAccount, owner);
    }

    private void watchUpload(TLRPC.Message message) {
        if (message.message == null || !message.message.startsWith(MARKER) || message.id >= 0) return;
        String path = message.message.substring(MARKER.length());
        pending.put(message.id, path);
        for (StorageItem item : items)
            if (item.remoteId == 0 && path.equals(item.remotePath)) {
                item.status = STATUS_UPLOADED;
                if (getFileLoader().isStorageTransferPaused(message.attachPath, true)) pausedTransfers.add(item.id);
            }
        if (!TextUtils.isEmpty(message.attachPath)) uploadPaths.put(path, message.attachPath);
    }

    private void refreshControls() {
        for (StorageItem item : visible) {
            ColdStorageSurface.Entry row = rowControls.get(item.id);
            if (row != null && !item.folder) refreshControl(item, row);
        }
    }

    private void trackTransfers() {
        for (TLRPC.Message message : getSendMessagesHelper().getActiveUploadsForDialog(owner)) watchUpload(message);
        for (StorageItem item : statusViews.keySet()) {
            String location = active.contains(item.id) ? downloadNames.get(item.id) : uploadPaths.get(item.remotePath);
            if (location == null) continue;
            long[] bytes = org.telegram.messenger.ImageLoader.getInstance().getFileProgressSizes(location);
            if (bytes != null && bytes.length >= 2) progress(item, bytes[0], bytes[1]);
        }
        refreshControls();
    }

    private final java.util.Set<String> pausedTransfers = new java.util.HashSet<>();
    private String speedLabel(long bytes) { return bytes <= 0 ? "0 B" : formatSize(bytes); }
    private final ColdStorageSpeed transferSpeed = new ColdStorageSpeed();
    private final Runnable speedTick = new Runnable() {
        public void run() {
            if (!attached() || surface == null) return;
            long now = android.os.SystemClock.elapsedRealtime();
            surface.transferSpeed.setText("↑ " + speedLabel(transferSpeed.rate(true, now)) + "/s    ·    ↓ "
                    + speedLabel(transferSpeed.rate(false, now)) + "/s");
            surface.postDelayed(this, 1000);
        }
    };

    private void progress(StorageItem item, long done, long total) {
        if (pausedTransfers.contains(item.id)) return;
        if (total <= 0 || done < 0 || item.trashed != 0) return;
        TextView label = statusViews.get(item);
        if (label == null) return;
        int percent = (int) Math.min(100, (done * 100.0) / total);
        label.setText(gridMode ? percent + "%" : (active.contains(item.id) ? "Downloading " : "Uploading ") + percent + "%  ·  "
                + (done == 0 ? "0 B" : formatSize(done)) + " / " + formatSize(total));
        android.widget.ProgressBar bar = bars.get(item);
        if (bar != null) {
            bar.setVisibility(View.VISIBLE);
            bar.setProgress(percent);
        }
    }

    private void bindProgress(StorageItem item, TextView label, LinearLayout parent) {
        if (item.trashed != 0 || (!active.contains(item.id) && (item.remoteId != 0 || item.status == STATUS_FAILED))) return;
        statusViews.put(item, label);
        android.widget.ProgressBar bar = new android.widget.ProgressBar(parent.getContext(), null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setVisibility(View.GONE);
        parent.addView(bar, lp(-1, 6, 0, 2, 0, 0));
        bars.put(item, bar);
    }

    private final java.util.Map<Integer, String> pending = new java.util.HashMap<>();
    private final int[] events = { NotificationCenter.coldStoragePreparationFailed, NotificationCenter.messageReceivedByServer,
            NotificationCenter.didReceiveNewMessages, NotificationCenter.messageSendError,
            NotificationCenter.fileLoaded, NotificationCenter.fileLoadFailed,
            NotificationCenter.sendingMessagesChanged, NotificationCenter.fileUploadProgressChanged,
            NotificationCenter.fileLoadProgressChanged };

    @Override public void didReceivedNotification(int event, int account, Object... args) {
        if (account != currentAccount || !attached() || preferences == null) return;
        if (event == NotificationCenter.coldStoragePreparationFailed) {
            if (args.length == 0 || !(args[0] instanceof String)) return;
            String caption = (String) args[0];
            for (StorageItem item : items) {
                if (item.remoteId == 0 && (MARKER + item.remotePath).equals(caption)) {
                    item.status = STATUS_FAILED;
                    item.error = "Unable to prepare the source file";
                }
            }
            saveItems(); render(); return;
        }
        if (event == NotificationCenter.sendingMessagesChanged) {
            trackTransfers();
            return;
        }
        if (event == NotificationCenter.fileUploadProgressChanged || event == NotificationCenter.fileLoadProgressChanged) {
            if (args.length < 3 || !(args[0] instanceof String) || !(args[1] instanceof Number)
                    || !(args[2] instanceof Number)) return;
            boolean upload = event == NotificationCenter.fileUploadProgressChanged;
            for (StorageItem item : statusViews.keySet()) {
                if (upload == active.contains(item.id)) continue;
                String location = upload ? uploadPaths.get(item.remotePath) : downloadNames.get(item.id);
                if (args[0].equals(location)) {
                    transferSpeed.update(upload, location, ((Number) args[1]).longValue(), android.os.SystemClock.elapsedRealtime());
                    if (!pausedTransfers.contains(item.id)) progress(item, ((Number) args[1]).longValue(), ((Number) args[2]).longValue());
                }
            }
            return;
        }
        if (event == NotificationCenter.didReceiveNewMessages) {
            if (args.length > 1 && Long.valueOf(owner).equals(args[0]) && args[1] instanceof ArrayList) {
                for (Object value : (ArrayList<?>) args[1]) {
                    if (!(value instanceof MessageObject)) continue;
                    MessageObject object = (MessageObject) value;
                    watchUpload(object.messageOwner);
                    if (object.messageOwner.id < 0 && pending.containsKey(object.messageOwner.id)) render();
                    if (merge(object.messageOwner)) { saveItems(); render(); }

                }
            }
            return;
        }
        if (event == NotificationCenter.messageSendError) {
            String path = pending.remove(args[0]);
            if (path != null) {
                uploadPaths.remove(path);
                for (StorageItem entry : items) {
                    if (entry.remoteId == 0 && path.equals(entry.remotePath)) entry.status = STATUS_FAILED;
                }
                saveItems();
                render();
            }
            return;
        }
        if (event == NotificationCenter.messageReceivedByServer) {
            pending.remove(args[0]);
            if (args.length > 2 && args[2] instanceof TLRPC.Message && merge((TLRPC.Message) args[2])) {
                saveItems();
                render();
            }
            return;
        }
        ArrayList<Runnable> waiting = downloads.remove((String) args[0]);
        if (waiting != null) for (Runnable callback : waiting) callback.run();
    }

    private boolean syncChanged;
    private void sync(int offset) {
        if (!attached() || (offset == 0 && syncing)) return;
        syncing = true;
        surface.syncState(true, false);
        TLRPC.TL_messages_search search = new TLRPC.TL_messages_search();
        search.peer = getMessagesController().getInputPeer(owner);
        search.q = "Cold Storage";
        search.saved_reaction = null;
        search.filter = new TLRPC.TL_inputMessagesFilterEmpty();
        search.limit = 80;
        search.offset_id = offset;
        int request = getConnectionsManager().sendRequest(search, (response, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (!attached()) return;
                    if (error == null && response instanceof TLRPC.messages_Messages) {
                        TLRPC.messages_Messages page = (TLRPC.messages_Messages) response;
                        boolean changed = false;
                        int last = 0;
                        for (TLRPC.Message message : page.messages) {
                            changed |= merge(message);
                            last = message.id;
                        }
                        syncChanged |= changed;
                        if (last > 0 && (offset == 0 || last < offset) && page.messages.size() >= search.limit) {
                            sync(last);
                            return;
                        }
                        java.util.HashSet<String> live = new java.util.HashSet<>();
                        for (TLRPC.Message message : getSendMessagesHelper().getActiveUploadsForDialog(owner))
                            if (message.message != null) live.add(message.message);
                        boolean repaired = false;
                        for (StorageItem item : items) {
                            if (!item.folder && item.remoteId == 0 && item.status != STATUS_FAILED
                                    && System.currentTimeMillis() - item.created > 300000
                                    && !live.contains(MARKER + item.remotePath)
                                    && !org.telegram.messenger.ColdStorageUploadFiles.isPreparing(MARKER + item.remotePath)) {
                                item.status = STATUS_FAILED;
                                item.error = "No active upload or cloud confirmation found";
                                repaired = true;
                            }
                        }
                        syncChanged |= repaired;
                        preferences.edit().putLong("checked", System.currentTimeMillis()).apply();
                        surface.syncState(false, false);
                    } else surface.syncState(false, true);
                    if (syncChanged) { syncChanged = false; saveItems(); render(); }
                    syncing = false;
                }));
        getConnectionsManager().bindRequestToGuid(request, classGuid);
    }

    private boolean merge(TLRPC.Message message) {
        if (message.id <= 0 || MessageObject.getDialogId(message) != owner || message.fwd_from != null
                || message.message == null || !message.message.startsWith(MARKER)
                || hidden.contains(String.valueOf(message.id))) return false;
        TLRPC.Document document = MessageObject.getDocument(message);
        if (document == null) return false;
        String key = message.message.substring(MARKER.length());
        String path = key.replaceFirst("\\n#[0-9a-f-]{36}$", "");
        if (path.isEmpty() || path.length() > 1024 || path.endsWith("/") || path.contains("//")
                || path.startsWith("/") || path.split("/").length > 64) return false;
        boolean previewAdded = previewMessages.put(message.id, message) == null;
        StorageItem match = null;
        for (StorageItem item : items) {
            if (item.remoteId == message.id) match = item;
            if (!item.folder && item.remoteId == 0 && key.equals(item.remotePath)
                    && (key.endsWith("#" + item.id) || item.size <= 0 || item.size == document.size)
                    && (match == null || Math.abs(item.created - message.date * 1000L)
                    < Math.abs(match.created - message.date * 1000L))) match = item;
        }
        if (match == null) {
            match = new StorageItem();
            int slash = path.lastIndexOf('/');
            match.path = index.ensureFolders(slash < 0 ? "" : path.substring(0, slash));
            match.name = index.unique(match.path, path.substring(slash + 1), false);
            match.created = message.date * 1000L;
            match.remotePath = key;
            items.add(match);
        }
        for (StorageItem item : items) {
            if (item == match || (item.remoteId == 0 && !item.folder && key.equals(item.remotePath) && !key.equals(path))) {
                uploadPaths.remove(item.remotePath);
                pausedTransfers.remove(item.id);
                item.remoteId = message.id;
                item.status = STATUS_UPLOADED;
                if (item.size != document.size) {
                    item.sha256 = "";
                    item.replaceId = "";
                }
                item.size = document.size;
                item.error = "";
                if (document.mime_type != null) item.mime = document.mime_type;
            }
        }
        ColdStorageHashes.confirmed(index, match);
        return true;
    }

    private File offline(StorageItem item) {
        File dir = new File(ApplicationLoader.applicationContext.getFilesDir(), "cold-storage/" + owner);
        return new File(dir, item.id);
    }

    private Uri source(StorageItem item) {
        File file = offline(item);
        if (file.isFile()) return FileProvider.getUriForFile(ApplicationLoader.applicationContext,
                ApplicationLoader.getApplicationId() + ".provider", file);
        return TextUtils.isEmpty(item.uri) ? null : Uri.parse(item.uri);
    }

    private ColdStoragePlayer player;

    private void openPlayer(StorageItem first) {
        ArrayList<StorageItem> queue = ColdStoragePlaylist.build(items, first, section == 1 ? 1 : sort);
        if (queue.isEmpty()) return;
        ColdStoragePlayer session = new ColdStoragePlayer(getParentActivity(), surface, queue, this::loadTrack, this::bindPreview);
        if (showDialog(session, dialog -> {
            if (player == session) player = null;
        }) != null) {
            player = session;
            session.play(0);
        }
    }

    private void loadTrack(StorageItem item) {
        ColdStoragePlayer session = player;
        if (!attached() || session == null) return;
        if (item.trashed != 0 || !items.contains(item)) {
            session.ready(item, null);
            return;
        }
        if (offline(item).isFile() || item.remoteId <= 0 && hasLocalSource(item)) {
            session.ready(item, source(item));
            return;
        }
        if (item.remoteId <= 0) {
            session.ready(item, null);
            return;
        }
        // Resolve metadata only. The player requests byte ranges as it reads and seeks.
        int requestGeneration = session.requestGeneration();
        TLRPC.TL_messages_getMessages request = new TLRPC.TL_messages_getMessages();
        request.id.add(item.remoteId);
        int token = getConnectionsManager().sendRequest(request, (result, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (!attached() || player != session || !session.current(item, requestGeneration)) return;
                    TLRPC.Document stream = null;
                    if (result instanceof TLRPC.messages_Messages) {
                        for (TLRPC.Message message : ((TLRPC.messages_Messages) result).messages) {
                            TLRPC.Document doc = MessageObject.getDocument(message);
                            if (message.id != item.remoteId || MessageObject.getDialogId(message) != owner
                                    || !(MARKER + item.remotePath).equals(message.message) || doc == null
                                    || doc.size <= 0 || doc.mime_type == null) continue;
                            stream = doc;
                            break;
                        }
                    }
                    if (stream == null) session.unavailable(item, requestGeneration,
                            error == null ? "CLOUD_FILE_UNAVAILABLE" : error.text);
                    else session.stream(item, currentAccount, stream);
                }));
        getConnectionsManager().bindRequestToGuid(token, classGuid);
    }

    private void access(StorageItem item, String action) {
        if ((action.equals("Download") || action.equals("Keep Offline")) && item.remoteId <= 0) {
            showNotice("Wait for upload confirmation before downloading."); return;
        }
        if (action.equals("Open") && ColdStoragePlaylist.playable(item)) {
            openPlayer(item);
            return;
        }
        if (action.equals("Download") && !destinations.containsKey(item.id)) {
            chooseDestination(new ArrayList<>(java.util.Collections.singletonList(item)));
            return;
        }
        if (active.contains(item.id)) { showNotice("Transfer in progress"); return; }
        ColdStorageTransfer transfer = downloadControls.get(item.id);
        if (transfer == null) { transfer = new ColdStorageTransfer(); downloadControls.put(item.id, transfer); }
        final ColdStorageTransfer control = transfer;
        if (!action.equals("Verify") && (!action.equals("Download") || item.remoteId <= 0 || offline(item).isFile()) && hasLocalSource(item)) {
            if (action.equals("Keep Offline")) copy(item, source(item), "");
            else { if (!action.equals("Download")) finishDownload(item); deliver(item, action); }
            return;
        }
        if (item.remoteId <= 0) {
            finishDownload(item);
            showNotice("No readable copy yet. Sync and try again.");
            sync(0);
            return;
        }
        active.add(item.id);
        render();
        TLRPC.TL_messages_getMessages request = new TLRPC.TL_messages_getMessages();
        request.id.add(item.remoteId);
        int token = getConnectionsManager().sendRequest(request, (result, error) ->
                AndroidUtilities.runOnUIThread(() -> {
                    if (!attached() || downloadControls.get(item.id) != control || control.cancelled) return;
                    if (result instanceof TLRPC.messages_Messages) {
                        for (TLRPC.Message m : ((TLRPC.messages_Messages) result).messages) {
                            TLRPC.Document doc = MessageObject.getDocument(m);
                            if (m.id != item.remoteId || MessageObject.getDialogId(m) != owner || doc == null
                                    || !(MARKER + item.remotePath).equals(m.message)) continue;
                            Runnable verify = hashReady.remove(item.id);
                            if (verify != null) {
                                finishDownload(item);
                                render();
                                int account = currentAccount;
                                hashInput(item, () -> new androidx.media3.datasource.DataSourceInputStream(
                                        new ColdStorageStream(account, doc),
                                        new androidx.media3.datasource.DataSpec(Uri.parse("memory://verify/" + item.id))), verify);
                                return;
                            }
                            previewMessages.put(item.remoteId, m);
                            File file = getFileLoader().getPathToAttach(doc);
                            Runnable ready = () -> {
                                if (downloadControls.get(item.id) != control || control.cancelled) return;
                                if (!file.isFile() || file.length() != doc.size) {
                                    transferFailed(item);
                                } else if (action.equals("Download")) {
                                    downloadNames.remove(item.id);
                                    render();
                                    checkDownload(item, destinations.get(item.id), Uri.fromFile(file));
                                } else copy(item, Uri.fromFile(file), action);
                            };
                            if (file.isFile() && file.length() == doc.size) ready.run();
                            else {
                                String name = FileLoader.getAttachFileName(doc);
                                downloadNames.put(item.id, name);
                                ArrayList<Runnable> listeners = downloads.get(name);
                                if (listeners == null) downloads.put(name, listeners = new ArrayList<>());
                                listeners.add(ready);
                                downloadCallbacks.put(item.id, ready);
                                getFileLoader().setStorageTransferPaused(name, false, control.paused);
                                getFileLoader().loadFile(doc, new MessageObject(currentAccount, m, false, false),
                                        FileLoader.PRIORITY_HIGH, 0);
                                if (control.paused) getFileLoader().setStorageTransferPaused(name, false, true);
                                refreshControls();
                            }
                            return;
                        }
                    }
                    transferFailed(item);
                }));
        getConnectionsManager().bindRequestToGuid(token, classGuid);
    }

    private void transferFailed(StorageItem item) {
        finishDownload(item);
        if (hashReady.remove(item.id) != null) finishCheck();
        active.remove(item.id);
        downloadNames.remove(item.id);
        showNotice("File unavailable. Check the connection and available space, then retry.");
        render();
    }

    private void copy(StorageItem item, Uri input, String next) {
        final ColdStorageTransfer control = downloadControls.computeIfAbsent(item.id, id -> new ColdStorageTransfer());
        localWorkers.add(item.id);
        active.add(item.id);
        render();
        File dest = offline(item);
        android.content.ContentResolver resolver = ApplicationLoader.applicationContext.getContentResolver();
        new Thread(() -> {
            File temp = new File(dest.getParentFile(), item.id + ".part");
            try {
                dest.getParentFile().mkdirs();
                java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
                long total = 0, lastUpdate = 0;
                try (java.io.InputStream in = control.wrap(resolver.openInputStream(input));
                     java.io.OutputStream out = new java.io.FileOutputStream(temp)) {
                    byte[] buffer = new byte[65536];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        digest.update(buffer, 0, read);
                        out.write(buffer, 0, read);
                        total += read;
                        long now = android.os.SystemClock.elapsedRealtime();
                        if (now - lastUpdate >= 150 || total == item.size) {
                            lastUpdate = now;
                            long copied = total;
                            AndroidUtilities.runOnUIThread(() -> {
                                if (attached() && active.contains(item.id)) progress(item, copied, item.size);
                            });
                        }
                    }
                }
                if (item.size > 0 && total != item.size) throw new java.io.IOException();
                String hash = ColdStorageHashes.hex(digest.digest());
                if (!item.sha256.isEmpty() && !hash.equals(item.sha256)) throw new java.io.IOException();
                control.check();
                if (!temp.renameTo(dest)) throw new java.io.IOException();
                AndroidUtilities.runOnUIThread(() -> {
                    if (!attached()) return;
                    finishDownload(item);
                    downloadNames.remove(item.id);
                    if (!items.contains(item)) { finishDownload(item); dest.delete(); return; }
                    item.sha256 = hash;
                    saveItems();
                    render();
                    if (next.isEmpty() || next.equals("Keep Offline")) showNotice("Available offline");
                    else if (item.trashed == 0 && (!isPaused() || next.equals("Download"))) deliver(item, next);
                    else finishDownload(item);
                });
            } catch (Exception error) {
                temp.delete();
                AndroidUtilities.runOnUIThread(() -> { if (attached()) { if (control.cancelled) { finishDownload(item); render(); } else transferFailed(item); } });
            }
        }, "ColdStorageCopy").start();
    }

    private void deliver(StorageItem item, String action) {
        try {
            Uri uri = source(item);
            String type = TextUtils.isEmpty(item.mime) ? "application/octet-stream" : item.mime;
            if (action.equals("Download")) {
                checkDownload(item, destinations.get(item.id), uri);
                return;
            }
            Intent intent = new Intent(action.equals("Share") ? Intent.ACTION_SEND : Intent.ACTION_VIEW);
            if (action.equals("Share")) {
                intent.setType(type);
                intent.putExtra(Intent.EXTRA_STREAM, uri);
                intent.setClipData(android.content.ClipData.newRawUri(item.name, uri));
            } else intent.setDataAndType(uri, type);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivity(action.equals("Share") ? Intent.createChooser(intent, "Share File") : intent);
        } catch (Exception error) { showNotice("No compatible app available"); }
    }

    private void pickFiles() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(intent, REQUEST_FILES);
        } catch (Exception e) {
            Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
            fallback.setType("*/*");
            fallback.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            startActivityForResult(fallback, REQUEST_FILES);
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        super.onActivityResultFragment(requestCode, resultCode, data);
        if (requestCode == EXPORT) {
            ArrayList<StorageItem> batch = exportItems;
            exportItems = null;
            if (resultCode == Activity.RESULT_OK && data != null && data.getData() != null && batch != null && attached()) {
                DownloadBatch destination = new DownloadBatch(data.getData());
                for (StorageItem file : batch) {
                    if (file.folder || file.remoteId <= 0 || file.trashed != 0 || downloadControls.containsKey(file.id)) continue;
                    ColdStorageTransfer control = new ColdStorageTransfer();
                    downloadControls.put(file.id, control);
                    pendingDownloads.add(new Runnable() {
                        public void run() {
                            if (control.cancelled || downloadControls.get(file.id) != control) return;
                            if (control.paused) { pendingDownloads.addLast(this); return; }
                            destinations.put(file.id, destination);
                            access(file, "Download");
                        }
                    });
                }
                render();
                drainDownloads();
            }
            return;
        }
        if (requestCode != REQUEST_FILES || resultCode != Activity.RESULT_OK || data == null) {
            return;
        }
        ArrayList<Uri> selected = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                selected.add(data.getClipData().getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            selected.add(data.getData());
        }
        if (selected.isEmpty()) return;
        ColdStorageBatch choices = new ColdStorageBatch();
        for (Uri uri : selected) {
            if (uri == null || !"content".equals(uri.getScheme())) continue;
            try {
                getParentActivity().getContentResolver().takePersistableUriPermission(uri,
                        data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
            } catch (Exception ignored) {
            }
            StorageItem item = itemFromUri(uri);
            if (item == null) continue;
            checkUpload(item, choices);
        }
    }

    private final java.util.ArrayDeque<Runnable> checks = new java.util.ArrayDeque<>();
    private final java.util.HashMap<String, Runnable> hashReady = new java.util.HashMap<>();

    private void enqueueCheck(Runnable job) {
        checks.add(job);
        if (checks.size() == 1) runCheck();
    }

    private void runCheck() {
        if (!attached() || checks.isEmpty()) return;
        if (syncing || isPaused() || player != null) {
            AndroidUtilities.runOnUIThread(this::runCheck, 250);
            return;
        }
        checks.getFirst().run();
    }

    private StorageItem checkingDownload;

    private void finishCheck() {
        if (checkingDownload != null) {
            finishDownload(checkingDownload);
            checkingDownload = null;
            render();
        }
        checks.removeFirst();
        if (!checks.isEmpty()) AndroidUtilities.runOnUIThread(this::runCheck, 180);
    }

    private interface Work { void run() throws Exception; }

    private void background(Work work, Runnable done, String failure) {
        new Thread(() -> {
            try {
                work.run();
                AndroidUtilities.runOnUIThread(() -> { if (attached()) done.run(); });
            } catch (Exception e) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (!attached()) return;
                    ColdStorageTransfer control = checkingDownload == null ? null : downloadControls.get(checkingDownload.id);
                    if (control == null || !control.cancelled) showNotice(failure);
                    finishCheck();
                    render();
                });
            }
        }, "ColdStorageSHA256").start();
    }

    private interface HashInput { java.io.InputStream open() throws java.io.IOException; }

    private void hashFile(StorageItem file, Uri uri, Runnable done) {
        hashInput(file, () -> ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri), done);
    }

    private void hashInput(StorageItem file, HashInput input, Runnable done) {
        StorageItem result = new StorageItem();
        background(() -> {
            result.sha256 = ColdStorageHashes.read(input.open(), null, result);
            if (file.remoteId > 0 && result.size != file.size) throw new java.io.IOException();
        }, () -> {
            file.sha256 = result.sha256;
            file.size = result.size;
            if (file.remoteId > 0) {
                for (StorageItem other : items)
                    if (other.remoteId == file.remoteId) other.sha256 = file.sha256;
            }
            if (items.contains(file)) saveItems();
            done.run();
        }, "Could not verify " + file.name + ". Transfer skipped.");
    }

    private void fillHashes(StorageItem incoming, ColdStorageBatch choices) {
        for (StorageItem file : items) {
            if (file == incoming || file.folder || file.trashed != 0 || !file.sha256.isEmpty()
                    || file.status == STATUS_FAILED && file.remoteId == 0
                    || incoming != null && file.size > 0 && file.size != incoming.size) continue;
            if (active.contains(file.id)) {
                showNotice("Wait for the current transfer and retry.");
                finishCheck();
                return;
            }
            Runnable next = () -> fillHashes(incoming, choices);
            if (file.remoteId > 0 && !offline(file).isFile()) {
                hashReady.put(file.id, next);
                access(file, "Verify");
            } else hashFile(file, source(file), next);
            return;
        }
        if (incoming == null) {
            showNotice("SHA-256 checks complete");
            finishCheck();
            return;
        }
        StorageItem existing = ColdStorageHashes.uploadConflict(index, incoming);
        if (existing == null) queueUpload(incoming, incoming.name, null);
        else resolveConflict(incoming, existing, index, incoming.path, choices,
                (name, replace) -> queueUpload(incoming, name, replace));
    }

    private void checkUpload(StorageItem item, ColdStorageBatch choices) {
        enqueueCheck(() -> {
            showNotice("Checking " + item.name);
            // Uploads use known hashes only. Backfilling missing hashes can read
            // every same-size cloud file in full before sending a single byte.
            // Keep that work in the explicit Generate Hashes action.
            hashFile(item, Uri.parse(item.uri), () -> {
                StorageItem existing = ColdStorageHashes.uploadConflict(index, item);
                if (existing == null) queueUpload(item, item.name, null);
                else resolveConflict(item, existing, index, item.path, choices,
                        (name, replace) -> queueUpload(item, name, replace));
            });
        });
    }

    private void queueUpload(StorageItem item, String name, StorageItem replace) {
        if (item.remoteId != 0 || item.trashed != 0 || replace != null &&
                (!items.contains(replace) || replace.trashed != 0 || !name.equals(replace.name))) {
            showNotice("File changed. Try again.");
            finishCheck();
            return;
        }
        item.replaceId = replace == null ? "" : replace.id;
        if (replace != null && (!item.path.equals(replace.path) || !item.name.equalsIgnoreCase(replace.name)
                || replace.remoteId <= 0 || ColdStorageHashes.identical(item, replace))) {
            item.replaceId = "";
            finishCheck();
            return;
        }
        item.name = replace == null ? name : index.unique(item.path, name, false);
        item.remotePath = (replace == null ? item.fullPath() : replace.fullPath()) + "\n#" + item.id;
        item.status = STATUS_UPLOADING;
        item.error = "";
        if (!items.contains(item)) items.add(item);
        saveItems();
        render();
        ArrayList<Uri> uris = new ArrayList<>();
        uris.add(Uri.parse(item.uri));
        ArrayList<StorageItem> batch = new ArrayList<>();
        batch.add(item);
        uploadToCloud(uris, batch);
        finishCheck();
    }

    private interface Decision { void save(String name, StorageItem replace); }

    private void resolveConflict(StorageItem incoming, StorageItem existing, ColdStorageIndex target,
                                 String path, ColdStorageBatch choices, Decision decision) {
        boolean same = target == index ? ColdStorageHashes.identical(incoming, existing)
                : !incoming.sha256.isEmpty() && incoming.sha256.equals(existing.sha256);
        if (target == index && same) {
            if (choices.duplicateChoice != null) {
                applyConflict(choices.duplicateChoice, incoming, existing, target, path, decision);
                return;
            }
            android.widget.CheckBox repeat = new android.widget.CheckBox(getParentActivity());
            repeat.setText("Apply to exact duplicates in this batch");
            repeat.setTextColor(titleColor);
            ColdStorageDialog duplicate = new ColdStorageDialog(surface)
                    .setTitle("Exact duplicate")
                    .setMessage(incoming.name + " matches " + existing.fullPath() + " (same size and SHA-256).")
                    .setView(repeat);
            duplicate.setItems(new CharSequence[]{"Skip", "Keep both"}, (d, i) -> {
                ColdStorageBatch.Action choice = i == 0 ? ColdStorageBatch.Action.SKIP : ColdStorageBatch.Action.RENAME;
                if (repeat.isChecked()) choices.duplicateChoice = choice;
                applyConflict(choice, incoming, existing, target, path, decision);
            }).setOnCancelListener(d -> finishCheck());
            if (showDialog(duplicate.create()) == null) finishCheck();
            return;
        }
        if (target == index && existing.remoteId <= 0) {
            decision.save(target.unique(path, incoming.name, false), null);
            return;
        }
        ColdStorageBatch.Action remembered = choices.remembered(same);
        if (remembered != null) {
            applyConflict(remembered, incoming, existing, target, path, decision);
            return;
        }
        android.widget.CheckBox all = new android.widget.CheckBox(getParentActivity());
        all.setText("Apply to all files");
        all.setTextSize(16);
        all.setTextColor(titleColor);
        all.setButtonTintList(android.content.res.ColorStateList.valueOf(accent));
        all.setMinHeight(AndroidUtilities.dp(48));
        LinearLayout row = new LinearLayout(getParentActivity());
        row.setPadding(AndroidUtilities.dp(16), 0, AndroidUtilities.dp(16), AndroidUtilities.dp(8));
        row.addView(all, new LinearLayout.LayoutParams(-1, -2));
        ColdStorageDialog prompt = new ColdStorageDialog(surface)
                .setTitle(same ? "Duplicate File" : "File Name in Use")
                .setMessage(incoming.name + (same ? " has the same SHA-256 as " : existing.sha256.isEmpty() ? " has the same name as " : " has different contents from ")
                        + existing.fullPath() + (existing.sha256.isEmpty() ? " (contents not yet verified)." : ".")).setView(row);
        prompt.setItems(new CharSequence[]{"Overwrite Existing", "Rename New File", "Skip"}, (d, i) -> {
            ColdStorageBatch.Action action = ColdStorageBatch.Action.values()[i];
            if (all.isChecked()) choices.remember(action, same);
            applyConflict(action, incoming, existing, target, path, decision);
        }).setOnCancelListener(d -> finishCheck());
        if (showDialog(prompt.create()) == null) finishCheck();
    }

    private void applyConflict(ColdStorageBatch.Action action, StorageItem incoming, StorageItem existing,
                               ColdStorageIndex target, String path, Decision decision) {
        switch (action) {
            case OVERWRITE: decision.save(existing.name, existing); break;
            case RENAME: decision.save(target == index && target.find(path, incoming.name, false) == null
                    ? incoming.name : ColdStorageBatch.copyName(target, path, incoming.name), null); break;
            case SKIP: finishCheck(); break;
        }
    }

    private void checkDownload(StorageItem item, DownloadBatch destination, Uri input) {
        if (destination == null) { finishDownload(item); return; }
        final ColdStorageTransfer control = downloadControls.computeIfAbsent(item.id, id -> new ColdStorageTransfer());
        localWorkers.add(item.id);
        active.add(item.id);
        enqueueCheck(() -> {
            checkingDownload = item;
            if (control.cancelled) { finishCheck(); render(); return; }
            showNotice("Checking the destination folder");
            StorageItem result = new StorageItem();
            ColdStorageDestination[] folder = new ColdStorageDestination[1];
            StorageItem[] match = new StorageItem[1];
            background(() -> {
                android.content.ContentResolver resolver = ApplicationLoader.applicationContext.getContentResolver();
                result.name = item.name;
                result.sha256 = ColdStorageHashes.read(control.wrap(resolver.openInputStream(input)), null, result);
                if (!item.sha256.isEmpty() && !item.sha256.equals(result.sha256)) throw new java.io.IOException();
                folder[0] = new ColdStorageDestination(resolver, destination.tree);
                folder[0].gate = control::check;
                match[0] = folder[0].scan(result);
            }, () -> {
                item.sha256 = result.sha256;
                saveItems();
                Decision save = (name, replace) -> {
                    if (control.cancelled) { finishCheck(); render(); return; }
                    showNotice("Saving " + name);
                    background(() -> folder[0].save(item, input, name, replace), () -> {
                        showNotice("Download saved");
                        finishCheck();
                    }, "Unable to verify or save the download. Check the folder.");
                };
                if (match[0] == null) save.save(item.name, null);
                else resolveConflict(item, match[0], folder[0].files, "", destination.choices, save);
            }, "Could not verify the file or folder. Download skipped.");
        });
    }

    private StorageItem itemFromUri(Uri uri) {
        StorageItem item = new StorageItem();
        item.uri = uri.toString();
        item.path = currentPath;
        item.mime = getParentActivity().getContentResolver().getType(uri);
        item.name = uri.getLastPathSegment();
        try (Cursor cursor = getParentActivity().getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIndex >= 0 && !TextUtils.isEmpty(cursor.getString(nameIndex))) item.name = cursor.getString(nameIndex);
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) item.size = cursor.getLong(sizeIndex);
            }
        } catch (Exception ignored) {
        }
        if (TextUtils.isEmpty(item.name)) item.name = "file-" + System.currentTimeMillis();
        item.name = item.name.replace("/", "_").replace('\n', ' ').trim();
        if (item.name.isEmpty()) item.name = "File";
        item.created = System.currentTimeMillis();
        item.folder = false;
        item.status = STATUS_UPLOADING;
        item.error = "";
        return item;
    }

    private void uploadToCloud(ArrayList<Uri> uris, ArrayList<StorageItem> uploadItems) {
        if (owner == 0 || UserConfig.getInstance(currentAccount).getClientUserId() != owner) return;
        int queued = 0;
        int failed = 0;
        try {
            AccountInstance account = AccountInstance.getInstance(currentAccount);
            long self = UserConfig.getInstance(currentAccount).getClientUserId();
            for (int i = 0; i < uris.size(); i++) {
                StorageItem item = uploadItems.get(i);
                String marker = MARKER + item.remotePath;
                if (marker.length() > 1024 || item.remotePath.split("/").length > 64) {
                    item.status = STATUS_FAILED;
                    item.error = "Shorten the file or folder name";
                    failed++;
                    continue;
                }
                ArrayList<Uri> one = new ArrayList<>();
                one.add(uris.get(i));
                try {
                    SendMessagesHelper.prepareSendingDocuments(account, null, null, one, marker, null, self,
                            null, null, null, null, null, true, 0, null, null, 0, false, 0);
                    item.status = STATUS_UPLOADING;
                    item.error = "";
                    queued++;
                } catch (Exception e) {
                    item.status = STATUS_FAILED;
                    item.error = shortError(e);
                    failed++;
                }
            }
            saveItems();
            render();
            showNotice("Queued: " + queued + "  ·  Failed: " + failed);
        } catch (Exception e) {
            for (StorageItem item : uploadItems) {
                item.status = STATUS_FAILED;
                item.error = shortError(e);
            }
            saveItems();
            render();
            showNotice("Upload Failed");
        }
    }

    private String shortError(Exception error) {
        return "Could not start upload";
    }

    private void createFolder() {
        EditText input = new EditText(getParentActivity());
        input.setSingleLine(true);
        input.setHint("Folder Name");
        input.setTextColor(titleColor);
        input.setHintTextColor(subtitleColor);
        LinearLayout box = new LinearLayout(getParentActivity());
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(4), AndroidUtilities.dp(20), 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        showDialog(new ColdStorageDialog(surface).setTitle("New Folder").setView(box)
                .setPositiveButton("Create", (dialog, which) -> {
                    String name = input.getText().toString().trim().replace("/", "_");
                    if (TextUtils.isEmpty(name)) return;
                    if (index.find(currentPath, name, true) != null) {
                        showNotice("A Folder With That Name Already Exists");
                        return;
                    }
                    StorageItem folder = new StorageItem();
                    folder.name = name;
                    folder.path = currentPath;
                    folder.folder = true;
                    folder.created = System.currentTimeMillis();
                    items.add(folder);
                    saveItems();
                    navigate(0, currentPath);
                }).setNegativeButton("Cancel", null).create());
    }

    private boolean matches(StorageItem item, String type) {
        if (section == 5 ? !item.trashRoot : item.trashed != 0) return false;
        if (section == 4 && (item.folder || !offline(item).isFile())) return false;
        if (section == 0 && query.isEmpty() && !currentPath.equals(item.path)) return false;
        if (section == 1 && item.folder) return false;
        if (section == 2 && !item.starred) return false;
        if (section == 3 && (item.folder || (item.remoteId > 0 && !active.contains(item.id) && !downloadControls.containsKey(item.id)))) return false;
        if (!type.isEmpty() && !type.equals(item.folder ? "folder" : categoryKey(item))) return false;
        return query.isEmpty() || item.fullPath().toLowerCase().contains(query);
    }

    private boolean redrawPending;
    private final Runnable redraw = () -> {
        redrawPending = false;
        renderNow();
    };

    private void render() {
        if (!redrawPending && attached()) {
            redrawPending = true;
            AndroidUtilities.runOnUIThread(redraw, 32);
        }
    }

    private ColdStorageHashes.Audit trashAudit;

    private void showTrashAudit() {
        if (trashAudit == null) return;
        long bytes=0;
        for(StorageItem item:items)if(item.trashed!=0&&!item.folder)bytes+=Math.max(0,item.size);
        String checked=android.text.format.DateFormat.format("MMM d, h:mm a",System.currentTimeMillis()).toString();
        ScrollView report=new ScrollView(getParentActivity());
        report.addView(surface.audit(trashAudit.matches.size(),trashAudit.unmatched,trashAudit.unknown,
                bytes==0?"0 B":formatSize(bytes),checked));
        showDialog(new ColdStorageDialog(surface).setTitle("Trash Audit").setView(report)
                .setPositiveButton("Done",null).create());
    }

    private void renderNow() {
        if (list == null || !attached()) return;
        int files = 0, folders = 0, failed = 0, transfers = 0;
        long bytes = 0;
        ArrayList<StorageItem> results = new ArrayList<>();
        for (StorageItem item : items) {
            if (!item.folder && item.trashed == 0) {
                files++;
                bytes += Math.max(0, item.size);
                if (item.status == STATUS_FAILED) failed++;
                if (item.remoteId == 0 || active.contains(item.id) || downloadControls.containsKey(item.id)) transfers++;
            }
            if (item.folder && item.trashed == 0) folders++;
            if (matches(item, categoryFilter)) results.add(item);
        }
        surface.totals(bytes > 0 ? formatSize(bytes) : "0 B", files, folders);
        int order = section == 1 ? 1 : sort;
        String type = TYPES[0];
        for (int i = 1; i < KEYS.length; i++) if (KEYS[i].equals(categoryFilter)) type = TYPES[i];
        surface.state(section, gridMode, type, SORTS[order], transfers, failed > 0);
        boolean filtered = !categoryFilter.isEmpty() || !query.isEmpty();
        String location = filtered ? "Clear Filters" : currentPath.isEmpty() ? (section == 0 ? "My Files" : TABS[section]) : "‹  " + currentPath.replace("/", "  /  ");
        trashAudit = section == 5 ? new ColdStorageHashes.Audit(index) : null;
        if (trashAudit != null && !filtered) location = "Trash Audit  ›";
        pathView.setText(location);
        if (trashAudit != null && !filtered) pathView.setOnClickListener(v -> showTrashAudit());
        else if (!filtered && currentPath.isEmpty()) pathView.setOnClickListener(v -> storageDetails());
        else pathView.setOnClickListener(v -> { if (filtered) navigate(section,currentPath); else up(); });
        pathView.setTextColor(filtered || !currentPath.isEmpty() ? accent : titleColor);
        Collections.sort(results, (a, b) -> ColdStoragePlaylist.compare(a, b, order, gridMode));
        visible.clear();
        visible.addAll(results.subList(0, Math.min(limit, results.size())));
        selectedItems.retainAll(visible);
        updateSelectionBar();
        previews.reset();
        rowControls.clear();
        statusViews.clear();
        bars.clear();
        list.removeAllViews();
        if (visible.isEmpty()) {
            String[] empty = {"This folder is empty. Use Upload or New Folder to add files.",
                    "Recent files will appear here.", "Open a file or folder menu and choose Star.",
                    "No pending transfers.", "Choose Keep Offline from a file menu to use it without a connection.",
                    "Trash is empty. Removed items stay here until you restore or remove them."};
            TextView message = text(getParentActivity(), filtered ? "No matches. Clear the filters or try another name." : empty[section], 15, subtitleColor, false);
            message.setGravity(Gravity.CENTER);
            list.addView(message, lp(-1, -2, 28, 48, 28, 24));
            return;
        }
        View left = null;
        for (StorageItem item : visible) {
            if (item.folder || !gridMode) surface.addRow(entry(item, false));
            else if (left == null) left = entry(item, true);
            else {
                surface.addPair(left, entry(item, true));
                left = null;
            }
        }
        if (left != null) surface.addPair(left, null);
        trackTransfers();
        if (results.size() > visible.size()) {
            TextView next = text(getParentActivity(), "Show More  ·  " + visible.size() + " of " + results.size(), 14, accent, true);
            next.setGravity(Gravity.CENTER);
            next.setOnClickListener(v -> { limit += 60; render(); });
            list.addView(next, lp(-1, 52, 0, 0, 0, 0));
        }
    }

    private View entry(StorageItem item, boolean grid) {
        String meta = item.folder ? ColdStorageSurface.count(folderCount(item), "item") : formatSize(item.size);
        if (!grid && item.created > 0) meta += "  ·  " + android.text.format.DateFormat.format("MMM d, yyyy", item.created);
        if (!grid && !item.path.isEmpty() && (section != 0 || !query.isEmpty())) meta += "  ·  " + item.path;
        String state = item.folder ? "" : statusLabel(item);
        if (grid && item.trashed == 0 && item.status == STATUS_FAILED) state = "Failed";
        if (grid && item.remoteId > 0 && !active.contains(item.id) && !downloadControls.containsKey(item.id) && item.trashed == 0 && offline(item).isFile()) state = "Offline";
        ColdStorageSurface.Entry view = surface.new Entry(grid, item.folder, selectionMode,
                selectedItems.contains(item), item.starred, item.name, meta, state, statusColor(item), section != 5);
        if (item.folder) surface.folderIcon(view.tile);
        else {
            view.tile.addView(icon(getParentActivity(), fileIcon(item), accent, 26),
                    new FrameLayout.LayoutParams(AndroidUtilities.dp(26), AndroidUtilities.dp(26), Gravity.CENTER));
            bindPreview(item, view.tile);
            bindProgress(item, view.status, (LinearLayout) view.status.getParent());
            rowControls.put(item.id, view);

        }
        view.more.setOnClickListener(v -> {
            if (selectionMode) toggleSelection(item); else showItemMenu(item);
        });
        view.root.setOnClickListener(v -> {
            if (selectionMode) toggleSelection(item);
            else if (section == 5 || item.status == STATUS_FAILED) showItemMenu(item);
            else if (item.folder) navigate(0, item.fullPath());
            else access(item, "Open");
        });
        view.root.setOnLongClickListener(v -> { enterSelection(item); return true; });
        return view.root;
    }

    private int statusColor(StorageItem item) {
        if (item.trashed > 0) return subtitleColor;
        if (item.status == STATUS_FAILED) return Theme.getColor(Theme.key_text_RedRegular);
        if (item.remoteId == 0 || active.contains(item.id)) return accent;
        return Theme.getColor(Theme.key_windowBackgroundWhiteGreenText);
    }

    private String statusLabel(StorageItem item) {
        if (item.trashed > 0) return trashAudit != null && trashAudit.matches.containsKey(item.id)
                ? "Exact match" : trashAudit == null ? "In Trash"
                : trashAudit.unverified.contains(item.id) ? "Unverified" : "No match found";
        TextView view = statusViews.get(item);
        if (view != null && bars.get(item).getVisibility() == View.VISIBLE) return view.getText().toString();
        if (isTransferPaused(item)) return "Paused";
        if (active.contains(item.id)) return "Transferring…";
        if (downloadControls.containsKey(item.id)) return "Download queued";
        if (item.status == STATUS_UPLOADING) return "Preparing upload…";
        if (item.status == STATUS_FAILED) {
            return item.error.equals("Cancelled by user") ? "Upload cancelled" : item.error.startsWith("Shorten") ? "Shorten the file or folder name" : "Upload failed · Retry from menu";
        }
        return (item.remoteId > 0 ? "Synced" : "Awaiting confirmation")
                + (offline(item).isFile() ? "  ·  Offline" : "");
    }

    private void enterSelection(StorageItem item) {
        selectionMode = true;
        if (!selectedItems.contains(item)) selectedItems.add(item);
        updateSelectionBar();
        render();
    }

    private void toggleSelection(StorageItem item) {
        if (selectedItems.contains(item)) selectedItems.remove(item);
        else selectedItems.add(item);
        if (selectedItems.isEmpty()) {
            if(sharing!=null)sharing.cancelAdd();
            selectionMode = false;
        }
        updateSelectionBar();
        render();
    }

    private View shareButton;
    private void updateSelectionBar() {
        if(shareButton!=null)shareButton.setVisibility(section==5?View.GONE:View.VISIBLE);
        if (selectionBar == null) return;
        actions.setVisibility(selectionMode ? View.GONE : View.VISIBLE);
        surface.commands.setVisibility(selectionMode ? View.GONE : View.VISIBLE);
        surface.select.setVisibility(selectionMode ? View.GONE : View.VISIBLE);
        selectionBar.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        if (selectionInfo != null) selectionInfo.setText("Cancel (" + selectedItems.size() + ")");
    }

    private void exitSelection() {
        if(sharing!=null)sharing.cancelAdd();
        selectionMode = false;
        selectedItems.clear();
        updateSelectionBar();
        render();
    }

    private void selectAllVisible() {
        if (!selectionMode) return;
        selectedItems.clear();
        selectedItems.addAll(visible);
        updateSelectionBar();
        render();
    }

    private int fileIcon(StorageItem item) {
        switch (categoryKey(item)) {
            case "video": return R.drawable.msg_video;
            case "audio": return R.drawable.msg_filled_data_music;
            case "image": return R.drawable.msg_photos;
            case "archive": return R.drawable.msg_archive;
            default: return R.drawable.msg_filehq;
        }
    }

    private String fileType(StorageItem item) {
        String mime = item.mime == null ? "" : item.mime;
        if (mime.startsWith("video/")) return "Video";
        if (mime.startsWith("audio/")) return "Audio";
        if (mime.startsWith("image/")) return "Image";
        int dot = item.name == null ? -1 : item.name.lastIndexOf('.');
        if (dot > 0 && dot < item.name.length() - 1) return item.name.substring(dot + 1).toUpperCase();
        return "File";
    }

    private interface Choice { void accept(String label); }

    private void menu(String title, ArrayList<String> labels, Choice choice) {
        showDialog(new ColdStorageDialog(surface).setTitle(title)
                .setItems(labels.toArray(new CharSequence[0]), (d, which) -> choice.accept(labels.get(which)))
                .setNegativeButton("Cancel", null).create());
    }

    private void compactMenu(String title, ArrayList<String> labels, Choice choice) {
        AlertDialog[] dialog = new AlertDialog[1];
        View body = surface.actionPanel(labels, action -> {
            if (dialog[0] != null) dialog[0].dismiss();
            choice.accept(action);
        });
        dialog[0] = new ColdStorageDialog(surface).setTitle(title).setView(body)
                .setNegativeButton("Close", null).create();
        showDialog(dialog[0]);
    }

    private boolean uploadRunning(StorageItem item) {
        return item.remoteId == 0 && item.status != STATUS_FAILED &&
                (item.status == STATUS_UPLOADING || uploadPaths.containsKey(item.remotePath)
                || org.telegram.messenger.ColdStorageUploadFiles.isPreparing(MARKER + item.remotePath));
    }

    private boolean isTransferPaused(StorageItem item) {
        String path = transferLocation(item);
        ColdStorageTransfer control = downloadControls.get(item.id);
        return pausedTransfers.contains(item.id) || (control != null && control.paused)
                || (item.remoteId == 0 && org.telegram.messenger.ColdStorageUploadFiles.isPaused(MARKER + item.remotePath))
                || (path != null && getFileLoader().isStorageTransferPaused(path, item.remoteId == 0));
    }

    private ArrayList<String> fileActions(StorageItem item) {
        return ColdStorageActions.forFile(item.remoteId > 0, !TextUtils.isEmpty(item.uri) || offline(item).isFile(), uploadRunning(item),
                downloadControls.containsKey(item.id) || active.contains(item.id) || transferLocation(item) != null && item.remoteId > 0,
                isTransferPaused(item), item.status == STATUS_FAILED, offline(item).isFile());
    }

    private void refreshControl(StorageItem item, ColdStorageSurface.Entry row) {
        if (item.trashed != 0) { row.download.setVisibility(View.GONE); return; }
        boolean upload = item.remoteId == 0;
        boolean running = upload ? uploadRunning(item) : downloadControls.containsKey(item.id)
                || active.contains(item.id) || transferLocation(item) != null;
        boolean paused = running && isTransferPaused(item);
        String title = running ? (paused ? "Resume " : "Pause ") + (upload ? "Upload" : "Download")
                : !upload ? "Download" : TextUtils.isEmpty(item.uri) ? "Check Confirmation"
                : item.status == STATUS_FAILED ? "Retry Upload" : "Upload";
        if (title.equals(row.download.getTag())) return;
        row.download.setTag(title);
        if (running) surface.transferControl(row, upload, paused, () -> setTransferPaused(item, !isTransferPaused(item)));
        else if (!upload) surface.fileControl(row, title, ColdStorageSurface.DOWN, () -> access(item, "Download"));
        else if (TextUtils.isEmpty(item.uri)) surface.fileControl(row, title, ColdStorageSurface.CYCLE, () -> sync(0));
        else surface.fileControl(row, title, ColdStorageSurface.UP, () -> retryUpload(item));
    }

    private void setTransferPaused(StorageItem item, boolean pause) {
        if (pause) pausedTransfers.add(item.id); else pausedTransfers.remove(item.id);
        if (item.remoteId == 0) org.telegram.messenger.ColdStorageUploadFiles.setPaused(MARKER + item.remotePath, pause);
        ColdStorageTransfer control = downloadControls.get(item.id);
        if (control != null) control.pause(pause);
        String transfer = transferLocation(item);
        if (transfer != null) getFileLoader().setStorageTransferPaused(transfer, item.remoteId == 0, pause);
        if (!pause && item.remoteId > 0 && control == null && !active.contains(item.id)) {
            chooseDestination(new ArrayList<>(java.util.Collections.singletonList(item)));
        }
        if (!pause) drainDownloads();
        render();
    }

    private void cancelTransfer(StorageItem item) {
        if (item.remoteId == 0) {
            org.telegram.messenger.ColdStorageUploadFiles.cancel(MARKER + item.remotePath);
            pending.entrySet().removeIf(entry -> item.remotePath.equals(entry.getValue()));
            for (TLRPC.Message message : getSendMessagesHelper().getActiveUploadsForDialog(owner)) {
                if ((MARKER + item.remotePath).equals(message.message))
                    getSendMessagesHelper().cancelSendingMessage(new MessageObject(currentAccount, message, false, false));
            }
            String uploadPath = uploadPaths.remove(item.remotePath);
            if (uploadPath != null) getFileLoader().setStorageTransferPaused(uploadPath, true, false);
            item.status = STATUS_FAILED;
            item.error = "Cancelled by user";
            pausedTransfers.remove(item.id);
            saveItems();
        } else {
            ColdStorageTransfer control = downloadControls.get(item.id);
            if (control != null) control.cancel();
            String name = transferLocation(item);
            downloadNames.remove(item.id);
            Runnable callback = downloadCallbacks.remove(item.id);
            ArrayList<Runnable> listeners = downloads.get(name);
            if (listeners != null) listeners.remove(callback);
            if (name != null && (listeners == null || listeners.isEmpty())) {
                downloads.remove(name);
                TLRPC.Message message = previewMessages.get(item.remoteId);
                TLRPC.Document doc = message == null ? null : MessageObject.getDocument(message);
                if (doc != null) getFileLoader().cancelLoadFile(doc, false);
                getFileLoader().setStorageTransferPaused(name, false, false);
            }
            // Copy/export workers retain their token until their finally block completes.
            if (!localWorkers.contains(item.id)) finishDownload(item);
        }
        render();
    }

    private String transferLocation(StorageItem item) {
        if (active.contains(item.id)) return downloadNames.get(item.id);
        if (item.remoteId == 0) return uploadPaths.get(item.remotePath);
        TLRPC.Message message = previewMessages.get(item.remoteId);
        TLRPC.Document document = message == null ? null : MessageObject.getDocument(message);
        String path = document == null ? null : FileLoader.getAttachFileName(document);
        return getFileLoader().isStorageTransferPaused(path, false) ? path : null;
    }

    private void showItemMenu(StorageItem item) {
        options(new ArrayList<>(java.util.Collections.singletonList(item)));
    }

    private ColdStorageSharing sharing;
    private ColdStorageSharing sharing() {
        if (sharing == null) sharing = new ColdStorageSharing(getParentActivity(), currentAccount, owner, this::attached, surface,
                () -> { navigate(0,""); selectionMode=true; render(); showNotice("Select media, then tap Share"); },
                id -> { android.os.Bundle args=new android.os.Bundle(); args.putLong("chat_id",id); presentFragment(new ChatActivity(args)); });
        return sharing;
    }

    private void options(ArrayList<StorageItem> selected) {
        final ArrayList<StorageItem> selection = new ArrayList<>(selected);
        if (selection.isEmpty()) { showNotice("Select at least one item"); return; }
        StorageItem first = selection.get(0);
        boolean single = selection.size() == 1;
        ArrayList<String> labels = new ArrayList<>();
        if (section == 5) {
            labels.add("Restore");
            labels.add("Remove from Library");
        } else {
            for (StorageItem file : selection) {
                if (file.folder) continue;
                for (String action : fileActions(file)) {
                    if (!single && (action.equals("Open") || action.equals("Share") || action.equals("Remove Offline Copy"))) continue;
                    if (!labels.contains(action)) labels.add(action);
                }
            }
            labels.add("Create Collection");
            labels.add("Shared Collections");
            labels.add("Move to Folder");
            labels.add("Make a Copy");
            if (single) labels.add("Rename");
            labels.add(single && first.starred ? "Unstar" : "Star");
            if (!single) labels.add("Unstar");
            labels.add("Move to Trash");
        }
        if (single) labels.add("Details");
        compactMenu(single ? first.name : selection.size() + " Selected", labels, action -> {
            if (action.startsWith("Pause ") || action.startsWith("Resume ") || action.startsWith("Cancel ")) {
                for (StorageItem item : selection) if (!item.folder && fileActions(item).contains(action)) {
                    if (action.startsWith("Cancel ")) cancelTransfer(item);
                    else setTransferPaused(item, action.startsWith("Pause "));
                }
                return;
            }
            if (action.equals("Upload") || action.equals("Retry Upload")) {
                for (StorageItem item : selection) if (!item.folder && fileActions(item).contains(action)) retryUpload(item);
                return;
            }
            if (action.equals("Save Offline") || action.equals("Download")) {
                ArrayList<StorageItem> eligible = new ArrayList<>();
                for (StorageItem item : selection) if (!item.folder && fileActions(item).contains(action)) eligible.add(item);
                exitSelection();
                if (action.equals("Download")) chooseDestination(eligible);
                else for (StorageItem item : eligible) access(item, "Keep Offline");
                return;
            }
            switch (action) {
                case "Create Collection": sharing().share(selection, items); return;
                case "Shared Collections": sharing().manage(); return;
                case "Check Confirmation": sync(0); return;
                case "Move to Folder":
                case "Make a Copy":
                    chooseFolder(selection, action.equals("Make a Copy"));
                    return;
                case "Star":
                case "Unstar":
                    for (StorageItem item : selection) item.starred = action.equals("Star");
                    break;
                case "Restore":
                    for (StorageItem item : selection) index.restore(item);
                    showNotice("Restored to Files");
                    break;
                case "Move to Trash":
                case "Remove from Library":
                    confirmRemoval(selection, section == 5);
                    return;
                case "Details": details(first); return;
                case "Rename": rename(first); return;
                case "Remove Offline Copy":
                    if (first.remoteId == 0 && TextUtils.isEmpty(first.uri)) {
                        showNotice("Sync before removing the only available copy.");
                        return;
                    }
                    if (!offline(first).delete()) showNotice("Could not remove offline copy");
                    break;
                default: access(first, action); return;
            }
            saveItems();
            exitSelection();
        });
    }

    private void chooseFolder(ArrayList<StorageItem> selection, boolean copy) {
        ArrayList<String> paths = new ArrayList<>();
        ArrayList<StorageItem> roots = index.roots(selection);
        for (StorageItem item : items) {
            if (item.folder && item.trashed == 0 && index.allowed(roots, item.fullPath())) paths.add(item.fullPath());
        }
        Collections.sort(paths, String.CASE_INSENSITIVE_ORDER);
        paths.add(0, "");
        ArrayList<String> labels = new ArrayList<>();
        for (String path : paths) labels.add(path.isEmpty() ? "My Files" : "My Files / " + path);
        menu(copy ? "Copy to" : "Move to", labels, label -> {
            String destination = paths.get(labels.indexOf(label));
            if (!index.transfer(selection, destination, copy)) return;
            saveItems();
            navigate(0, destination);
        });
    }

    private void confirmRemoval(ArrayList<StorageItem> selection, boolean purge) {
        showDialog(new ColdStorageDialog(surface)
                .setTitle(purge ? "Remove from Library?" : "Move to Trash?")
                .setMessage(purge ? "Remove these entries and their offline copies on this device. Cloud originals are retained. This cannot be undone."
                        : "Selected items and folder contents can be restored from Trash on this device.")
                .setPositiveButton(purge ? "Remove" : "Move to Trash", (d, which) -> {
                    if (purge) {
                        java.util.Set<String> batches = new java.util.HashSet<>();
                        for (StorageItem item : selection) if (item.trashRoot) batches.add(item.batch);
                        for (StorageItem item : new ArrayList<>(items)) {
                            if (!batches.contains(item.batch)) continue;
                            if (item.remoteId > 0) hidden.add(String.valueOf(item.remoteId));
                            offline(item).delete();
                            items.remove(item);
                        }
                    } else index.trash(selection);
                    saveItems();
                    exitSelection();
                }).setNegativeButton("Cancel", null).create());
    }

    private void details(StorageItem item) {
        long bytes = Math.max(0,item.size), localBytes = offline(item).length();
        int files = 0, folders = 0;
        if (item.folder) {
            bytes = 0; localBytes = 0;
            for (StorageItem child : items) {
                if (!item.contains(child) || child.trashed != 0) continue;
                if (child.folder) folders++;
                else { files++; bytes += Math.max(0,child.size); localBytes += offline(child).length(); }
            }
        }
        ArrayList<String> labels = new ArrayList<>(), values = new ArrayList<>();
        labels.add("Location"); values.add("My Files / " + item.fullPath());
        labels.add("Added"); values.add(android.text.format.DateFormat.format("MMM d, yyyy · h:mm a", item.created).toString());
        labels.add("Available offline"); values.add(localBytes == 0 ? "0 B" : formatSize(localBytes));
        if (!item.folder) {
            labels.add("Status"); values.add(statusLabel(item));
            labels.add("SHA-256"); values.add(item.sha256.isEmpty() ? "Pending verification" : item.sha256);
        }
        if (item.trashed > 0) {
            if (trashAudit != null && trashAudit.matches.containsKey(item.id)) {
                labels.add("Matches"); values.add(trashAudit.matches.get(item.id).fullPath());
            }
            labels.add("Trashed"); values.add(android.text.format.DateFormat.format("MMM d, yyyy", item.trashed).toString());
        }
        ScrollView scroll = new ScrollView(getParentActivity());
        scroll.addView(surface.itemDetails(bytes == 0 ? "0 B" : formatSize(bytes),
                item.folder ? ColdStorageSurface.count(files,"file") + "  ·  " + ColdStorageSurface.count(folders,"folder") : fileType(item),
                labels.toArray(new String[0]), values.toArray(new String[0])));
        showDialog(new ColdStorageDialog(surface).setTitle(item.name)
                .setView(scroll).setPositiveButton("Done", null).create());
    }

    private void storageDetails() {
        long offlineBytes = 0, bytes = 0;
        long[] sizes = new long[5];
        int pendingCount = 0, folders = 0, synced = 0, failed = 0, files = 0;
        for (StorageItem item : items) {
            if (item.folder) { if (item.trashed == 0) folders++; continue; }
            offlineBytes += offline(item).length();
            if (item.trashed > 0) continue;
            files++;
            if (item.remoteId > 0) synced++;
            else if (item.status == STATUS_FAILED) failed++;
            else pendingCount++;
            int bucket;
            switch (categoryKey(item)) {
                case "video": bucket = 0; break;
                case "image": bucket = 1; break;
                case "audio": bucket = 2; break;
                case "document": bucket = 3; break;
                default: bucket = 4;
            }
            sizes[bucket] += Math.max(0, item.size);
            bytes += Math.max(0, item.size);
        }
        String[] values = new String[sizes.length];
        for (int i = 0; i < sizes.length; i++) values[i] = formatSize(sizes[i]);
        long checked = preferences.getLong("checked", 0);
        String last = checked == 0 ? "Pending" : android.text.format.DateFormat.format("MMM d, h:mm a", checked).toString();
        String counts = ColdStorageSurface.count(files, "file") + "  ·  " + ColdStorageSurface.count(folders, "folder");
        LinearLayout report = surface.breakdown(bytes == 0 ? "0 B" : formatSize(bytes), counts,
                new String[]{"Videos", "Images", "Audio", "Documents", "Other"}, sizes, values,
                offlineBytes == 0 ? "0 B" : formatSize(offlineBytes), last, synced, pendingCount, failed);
        TextView sharedLink=surface.dialogText("Shared Collections  ›",true);
        sharedLink.setPadding(0,0,0,0);
        report.addView(sharedLink,-1,-2);
        AlertDialog storageDialog=new ColdStorageDialog(surface).setTitle("Storage Details")
                .setView(report).setNeutralButton("Generate Hashes", (dialog, which) ->
                        AndroidUtilities.runOnUIThread(() -> {
                            if (attached()) showDialog(new ColdStorageDialog(surface)
                                    .setTitle("Generate SHA-256 Hashes")
                                    .setMessage("Checking older files may require downloading them. Continue?")
                                    .setPositiveButton("Continue", (d, i) -> enqueueCheck(() -> fillHashes(null, new ColdStorageBatch())))
                                    .setNegativeButton("Cancel", null).create());
                        }, 180)).setPositiveButton("Done", null).create();
        sharedLink.setOnClickListener(v->{storageDialog.dismiss();sharing().manage();});
        showDialog(storageDialog);
    }

    private void retryUpload(StorageItem item) {
        if (item.folder || TextUtils.isEmpty(item.uri)) {
            item.status = STATUS_FAILED;
            item.error = "File source unavailable";
            saveItems();
            render();
            showNotice("Upload Failed: File Source Unavailable");
            return;
        }
        Uri uri = Uri.parse(item.uri);
        if (!hasLocalSource(item)) {
            item.status = STATUS_FAILED;
            item.error = "File source unavailable";
            saveItems();
            render();
            showNotice("Upload Failed: File Source Unavailable");
            return;
        }
        checkUpload(item, new ColdStorageBatch());
    }

    private void rename(StorageItem item) {
        EditText input = new EditText(getParentActivity());
        input.setSingleLine(true);
        input.setText(item.name);
        input.setTextColor(titleColor);
        LinearLayout box = new LinearLayout(getParentActivity());
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(4), AndroidUtilities.dp(20), 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        showDialog(new ColdStorageDialog(surface).setTitle("Rename").setView(box)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = input.getText().toString().trim().replace("/", "_");
                    if (TextUtils.isEmpty(name) || name.equals(item.name)) return;
                    if (!index.rename(item, name)) {
                        showNotice("That name is already in use.");
                        return;
                    }
                    saveItems();
                    render();
                }).setNegativeButton("Cancel", null).create());
    }

    private boolean hasLocalSource(StorageItem item) {
        try (ParcelFileDescriptor descriptor = getParentActivity().getContentResolver()
                .openFileDescriptor(source(item), "r")) {
            return descriptor != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    private int folderCount(StorageItem folder) {
        int count = 0;
        for (StorageItem item : items) if (item.batch.equals(folder.batch) && folder.contains(item)) count++;
        return count;
    }

    private void loadItems() {
        items.clear();
        try {
            JSONArray array = new JSONArray(preferences.getString(ITEMS_KEY, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object == null) continue;
                StorageItem item = new StorageItem();
                item.name = object.optString("name", "file");
                item.path = object.optString("path", "");
                item.uri = object.optString("uri", "");
                item.mime = object.optString("mime", "");
                item.size = object.optLong("size", 0);
                item.created = object.optLong("created", 0);
                item.id = object.optString("id", item.id);
                if (!item.id.matches("[0-9a-f-]{36}")) item.id = java.util.UUID.randomUUID().toString();
                item.remoteId = object.optInt("remoteId", 0);
                item.sha256 = object.optString("sha256", "");
                item.replaceId = object.optString("replaceId", "");
                item.remotePath = object.optString("remotePath", item.fullPath());
                item.trashed = object.optLong("trashed", 0);
                item.trashRoot = object.optBoolean("trashRoot", false);
                item.batch = object.optString("batch", "");
                item.starred = object.optBoolean("starred", false);
                item.folder = object.optBoolean("folder", false);
                item.status = object.optInt("status", STATUS_UPLOADED);
                item.error = object.optString("error", "");
                if (item.status < STATUS_UPLOADING || item.status > STATUS_FAILED) item.status = STATUS_UPLOADED;
                if (item.status == STATUS_UPLOADING) {
                    item.status = STATUS_FAILED;
                    item.error = "Upload Interrupted";
                }
                items.add(item);
            }
        } catch (Exception ignored) {
        }
    }

    private boolean dirty;
    private final Runnable flushChanges = this::persistItems;

    private void saveItems() {
        if (!dirty) {
            dirty = true;
            AndroidUtilities.runOnUIThread(flushChanges, 250);
        }
    }

    private void persistItems() {
        dirty = false;
        JSONArray array = new JSONArray();
        try {
            for (StorageItem item : items) {
                JSONObject object = new JSONObject();
                object.put("name", item.name);
                object.put("path", item.path);
                object.put("uri", item.uri);
                object.put("mime", item.mime);
                object.put("size", item.size);
                object.put("created", item.created);
                object.put("id", item.id);
                object.put("remoteId", item.remoteId);
                object.put("sha256", item.sha256);
                object.put("replaceId", item.replaceId);
                object.put("remotePath", item.remotePath);
                object.put("trashed", item.trashed);
                object.put("batch", item.batch);
                object.put("trashRoot", item.trashRoot);
                object.put("starred", item.starred);
                object.put("folder", item.folder);
                object.put("status", item.status);
                object.put("error", item.error == null ? "" : item.error);
                array.put(object);
            }
        } catch (Exception ignored) {
            showNotice("Could not save library changes");
            return;
        }
        preferences.edit().putStringSet("hidden", new java.util.HashSet<>(hidden)).putString(ITEMS_KEY, array.toString()).apply();
    }

    private void showNotice(String message) {
        if (!attached()) return;
        android.widget.Toast.makeText(getParentActivity(), message, android.widget.Toast.LENGTH_SHORT).show();
    }

    private ImageView icon(Context context, int resource, int tint, int sizeDp) {
        ImageView view = new ImageView(context);
        view.setImageResource(resource);
        view.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        view.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN));
        view.setLayoutParams(new LinearLayout.LayoutParams(AndroidUtilities.dp(sizeDp), AndroidUtilities.dp(sizeDp)));
        return view;
    }

    private TextView text(Context context, String value, float size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(bold ? strong : regular);
        return view;
    }

    private LinearLayout.LayoutParams lp(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size(width), size(height));
        params.setMargins(AndroidUtilities.dp(left), AndroidUtilities.dp(top), AndroidUtilities.dp(right), AndroidUtilities.dp(bottom));
        return params;
    }

    private LinearLayout.LayoutParams lp(int width, int height, int left, int top, int right, int bottom, float weight) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size(width), size(height), weight);
        params.setMargins(AndroidUtilities.dp(left), AndroidUtilities.dp(top), AndroidUtilities.dp(right), AndroidUtilities.dp(bottom));
        return params;
    }

    private int size(int value) {
        if (value == -1) return LinearLayout.LayoutParams.MATCH_PARENT;
        if (value == -2) return LinearLayout.LayoutParams.WRAP_CONTENT;
        return AndroidUtilities.dp(value);
    }

    private String formatSize(long bytes) {
        if (bytes <= 0) return "size unknown";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return new DecimalFormat("0.0").format(bytes / 1024.0) + " KB";
        if (bytes < 1024L * 1024L * 1024L) return new DecimalFormat("0.0").format(bytes / (1024.0 * 1024.0)) + " MB";
        return new DecimalFormat("0.0").format(bytes / (1024.0 * 1024.0 * 1024.0)) + " GB";
    }
}
