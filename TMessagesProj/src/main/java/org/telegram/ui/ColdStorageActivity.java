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
import android.os.Bundle;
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

/**
 * Native OneGram file vault. Files are uploaded to the account's Saved
 * Messages dialog, while this screen keeps a small local folder index so the
 * experience stays fast and does not depend on a webview.
 */
public class ColdStorageActivity extends BaseFragment {
    private static final int REQUEST_FILES = 4101;
    private static final String PREFS = "onegram_cold_storage";
    private static final String ITEMS_KEY = "items";
    private static final String VIEW_MODE_KEY = "view_mode";
    private static final int STATUS_UPLOADING = 0;
    private static final int STATUS_UPLOADED = 1;
    private static final int STATUS_FAILED = 2;

    private final ArrayList<StorageItem> items = new ArrayList<>();
    private SharedPreferences preferences;
    private LinearLayout list;
    private TextView pathView;
    private TextView summaryView;
    private EditText searchView;
    private TextView selectionInfo;
    private TextView viewModeButton;
    private LinearLayout selectionBar;
    private String currentPath = "";
    private String query = "";
    private String categoryFilter = "";
    private int background;
    private int card;
    private int titleColor;
    private int subtitleColor;
    private int accent;
    private boolean dark;
    private boolean selectionMode;
    private boolean gridMode;
    private static final String[] TABS = {"Files", "Recent", "Starred", "Failed"};
    private static final String[] SORTS = {"Name", "Newest", "Largest"};
    private static final String[] TYPES = {"All Types", "Folders", "Video", "Audio", "Images", "Documents", "APKs", "Archives", "Other"};
    private static final String[] KEYS = {"", "folder", "video", "audio", "image", "document", "apk", "archive", "other"};
    private final TextView[] tabs = new TextView[TABS.length];
    private final ArrayList<StorageItem> visible = new ArrayList<>();
    private int section, sort, limit = 60;
    private TextView filterButton, sortButton;
    private LinearLayout actions;
    private ScrollView browser;
    private Typeface regular, strong, heading;
    private final ArrayList<StorageItem> selectedItems = new ArrayList<>();

    private static final class StorageItem {
        String name;
        String path;
        String uri;
        String mime;
        long size;
        long created;
        boolean folder, starred;
        int status = STATUS_UPLOADED;
        String error = "";

        String fullPath() {
            return TextUtils.isEmpty(path) ? name : path + "/" + name;
        }
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        hasOwnBackground = true;
        return true;
    }

    @Override
    public boolean isLightStatusBar() {
        return !TenseiTheme.isDark(getParentActivity());
    }

    @Override
    public View createView(Context context) {
        dark = TenseiTheme.isDark(context);
        background = TenseiTheme.getBgColor(context);
        card = TenseiTheme.getCardColor(context);
        titleColor = TenseiTheme.getTitleColor(context);
        subtitleColor = TenseiTheme.getSubtitleColor(context);
        accent = TenseiTheme.getSwitchTrackChecked(context);
        preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        gridMode = preferences.getBoolean(VIEW_MODE_KEY, false);
        regular = Typeface.createFromAsset(context.getAssets(), "fonts/Lato-Regular.ttf");
        strong = Typeface.createFromAsset(context.getAssets(), "fonts/Lato-Bold.ttf");
        heading = Typeface.createFromAsset(context.getAssets(), "fonts/RobotoCondensed-Variable.ttf");
        sort = preferences.getInt("storage_sort", 0);
        if (sort < 0 || sort >= SORTS.length) sort = 0;
        selectionMode = false;
        selectedItems.clear();
        loadItems();

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("Cold Storage");
        actionBar.setBackgroundColor(background);
        actionBar.setItemsColor(titleColor, false);
        actionBar.setItemsBackgroundColor(Theme.getColor(Theme.key_actionBarDefaultSelector), false);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override public void onItemClick(int id) {
                if (id == -1 && ColdStorageActivity.this.onBackPressed(true)) finishFragment();
            }
        });
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(background);
        LinearLayout nav = new LinearLayout(context);
        nav.setBackgroundColor(card);
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
            tabs[i] = button(nav, TABS[i], () -> navigate(index, ""));
        }
        root.addView(nav);
        browser = new ScrollView(context);
        root.addView(browser, lp(-1, 0, 0, 0, 0, 0, 1));
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        browser.addView(content);
        LinearLayout totals = new LinearLayout(context);
        totals.setGravity(Gravity.CENTER_VERTICAL);
        summaryView = text(context, "", 13, subtitleColor, false);
        totals.addView(summaryView, lp(0, -2, 14, 0, 0, 0, 1));
        TextView cloud = text(context, "Saved Messages", 14, accent, true);
        cloud.setGravity(Gravity.CENTER);
        cloud.setOnClickListener(v -> openCloudVault());
        totals.addView(cloud, lp(-2, 48, 6, 0, 14, 0));
        content.addView(totals);
        searchView = new EditText(context);
        searchView.setSingleLine(true);
        searchView.setTextSize(14);
        searchView.setTextColor(titleColor);
        searchView.setHintTextColor(subtitleColor);
        searchView.setHint("Search all folders");
        searchView.setCompoundDrawablesWithIntrinsicBounds(R.drawable.msg_search, 0, 0, 0);
        searchView.setCompoundDrawablePadding(AndroidUtilities.dp(10));
        searchView.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0);
        searchView.setBackgroundColor(card);
        searchView.setTypeface(regular);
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
        content.addView(searchView, lp(-1, 48, 12, 0, 12, 0));
        LinearLayout tools = new LinearLayout(context);
        filterButton = button(tools, "", this::chooseType);
        sortButton = button(tools, "", () -> showDialog(new AlertDialog.Builder(getParentActivity())
                .setTitle("Sort by").setItems(SORTS, (d, which) -> {
                    sort = which;
                    preferences.edit().putInt("storage_sort", sort).apply();
                    refresh();
                }).create()));
        viewModeButton = button(tools, "", () -> {
            gridMode = !gridMode;
            preferences.edit().putBoolean(VIEW_MODE_KEY, gridMode).apply();
            render();
        });
        button(tools, "Select", () -> { selectionMode = true; render(); });
        content.addView(tools);
        pathView = text(context, "", 17, titleColor, false);
        pathView.setTypeface(heading);
        pathView.setGravity(Gravity.CENTER_VERTICAL);
        pathView.setSingleLine(true);
        pathView.setEllipsize(TextUtils.TruncateAt.START);
        pathView.setOnClickListener(v -> {
            if (!query.isEmpty() || !categoryFilter.isEmpty()) navigate(section, currentPath);
            else if (!currentPath.isEmpty()) up();
        });
        content.addView(pathView, lp(-1, 48, 14, 0, 14, 0));
        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        content.addView(list);
        actions = new LinearLayout(context);
        actions.setBackgroundColor(card);
        button(actions, "New Folder", this::createFolder);
        TextView upload = button(actions, "Upload Files", this::pickFiles);
        upload.setBackgroundColor(accent);
        upload.setTextColor(Color.WHITE);
        root.addView(actions);
        selectionBar = new LinearLayout(context);
        selectionBar.setBackgroundColor(card);
        selectionInfo = button(selectionBar, "", this::exitSelection);
        selectionInfo.setContentDescription("Cancel Selection");
        button(selectionBar, "Select All", this::selectAllVisible);
        button(selectionBar, "Remove", this::deleteSelected).setTextColor(dark ? 0xffff9090 : 0xffb3261e);
        root.addView(selectionBar);
        fragmentView = root;
        render();
        return root;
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
                if (matches(item, KEYS[i])) { count++; bytes += item.size; }
            }
            labels[i] += "  ·  " + count + (bytes > 0 ? "  ·  " + formatSize(bytes) : "");
        }
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Filter by Type")
                .setItems(labels, (d, which) -> { categoryFilter = KEYS[which]; refresh(); }).create());
    }

    private int categoryTint(String key) {
        if (dark) return 0xff243448;
        switch (key) {
            case "image": return 0xffe4f0ff;
            case "video": return 0xffeee6ff;
            case "document": return 0xffe0f5ed;
            case "audio": return 0xffffe9e4;
            case "folder": return 0xffe8f1fb;
            case "apk": return 0xffe5efff;
            case "archive": return 0xfffff0dc;
            default: return 0xffeef1f5;
        }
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

    private void openCloudVault() {
        try {
            Bundle args = new Bundle();
            args.putLong("dialog_id", UserConfig.getInstance(currentAccount).getClientUserId());
            presentFragment(new ChatActivity(args));
        } catch (Exception e) {
            showNotice("Cloud vault is not available");
        }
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
        ArrayList<Uri> uploadUris = new ArrayList<>();
        ArrayList<StorageItem> uploadItems = new ArrayList<>();
        for (Uri uri : selected) {
            try {
                getParentActivity().getContentResolver().takePersistableUriPermission(uri,
                        data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION));
            } catch (Exception ignored) {
            }
            StorageItem item = itemFromUri(uri);
            if (item == null) continue;
            if (find(currentPath, item.name, false) != null) {
                item.name = uniqueName(item.name, currentPath);
            }
            items.add(item);
            uploadUris.add(uri);
            uploadItems.add(item);
        }
        saveItems();
        navigate(0, currentPath);
        if (!uploadUris.isEmpty()) {
            // Let the user see the explicit Uploading state before the send queue runs.
            list.postDelayed(() -> uploadToCloud(uploadUris, uploadItems), 180);
        }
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
        item.name = item.name.replace("/", "_").trim();
        item.created = System.currentTimeMillis();
        item.folder = false;
        item.status = STATUS_UPLOADING;
        item.error = "";
        return item;
    }

    private void uploadToCloud(ArrayList<Uri> uris, ArrayList<StorageItem> uploadItems) {
        int queued = 0;
        int failed = 0;
        try {
            AccountInstance account = AccountInstance.getInstance(currentAccount);
            long self = UserConfig.getInstance(currentAccount).getClientUserId();
            for (int i = 0; i < uris.size(); i++) {
                StorageItem item = uploadItems.get(i);
                String marker = "[Cold Storage] " + item.fullPath();
                ArrayList<Uri> one = new ArrayList<>();
                one.add(uris.get(i));
                try {
                    SendMessagesHelper.prepareSendingDocuments(account, null, null, one, marker, null, self,
                            null, null, null, null, null, true, 0, null, null, 0, false, 0);
                    item.status = STATUS_UPLOADED;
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
            showNotice("Submitted: " + queued + "  ·  Failed: " + failed);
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
        String message = error == null ? "Upload error" : error.getMessage();
        if (TextUtils.isEmpty(message)) message = "Upload error";
        message = message.replace('\n', ' ').trim();
        return message.length() > 42 ? message.substring(0, 42) + "…" : message;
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
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("New Folder").setView(box)
                .setPositiveButton("Create", (dialog, which) -> {
                    String name = input.getText().toString().trim().replace("/", "_");
                    if (TextUtils.isEmpty(name)) return;
                    if (find(currentPath, name, true) != null) {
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
        if (section == 0 && query.isEmpty() && !currentPath.equals(item.path)) return false;
        if (section == 1 && item.folder) return false;
        if (section == 2 && !item.starred) return false;
        if (section == 3 && (item.folder || item.status != STATUS_FAILED)) return false;
        if (!type.isEmpty() && !type.equals(item.folder ? "folder" : categoryKey(item))) return false;
        return query.isEmpty() || item.fullPath().toLowerCase().contains(query);
    }

    private void render() {
        if (list == null || getParentActivity() == null) return;
        int files = 0, failed = 0;
        long bytes = 0;
        ArrayList<StorageItem> results = new ArrayList<>();
        for (StorageItem item : items) {
            if (!item.folder) {
                files++;
                bytes += item.size;
                if (item.status == STATUS_FAILED) failed++;
            }
            if (matches(item, categoryFilter)) results.add(item);
        }
        summaryView.setText((files == 0 ? "0 B" : formatSize(bytes)) + " indexed  ·  " + files + (files == 1 ? " file" : " files"));
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setSelected(i == section);
            tabs[i].setTextColor(i == section ? accent : titleColor);
            tabs[i].setBackgroundColor(i == section ? selectedColor() : Color.TRANSPARENT);
        }
        tabs[3].setText(failed == 0 ? "Failed" : "Failed (" + failed + ")");
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(categoryFilter)) filterButton.setText(TYPES[i]);
        int order = section == 1 ? 1 : sort;
        sortButton.setText(SORTS[order]);
        sortButton.setEnabled(section != 1);
        sortButton.setAlpha(section == 1 ? 0.65f : 1f);
        viewModeButton.setText(gridMode ? "List View" : "Grid View");
        boolean filtered = !categoryFilter.isEmpty() || !query.isEmpty();
        String location = filtered ? "Clear Filters" : currentPath.isEmpty() ? TABS[section] : "‹  " + currentPath.replace("/", "  /  ");
        pathView.setText(location + "   ·   " + results.size());
        pathView.setTextColor(filtered || !currentPath.isEmpty() ? accent : titleColor);
        Collections.sort(results, (a, b) -> {
            if (order == 1 && a.created != b.created) return Long.compare(b.created, a.created);
            if (order == 2 && a.size != b.size) return Long.compare(b.size, a.size);
            if (a.folder != b.folder) return a.folder ? -1 : 1;
            return a.name.compareToIgnoreCase(b.name);
        });
        visible.clear();
        visible.addAll(results.subList(0, Math.min(limit, results.size())));
        selectedItems.retainAll(visible);
        updateSelectionBar();
        list.removeAllViews();
        if (visible.isEmpty()) {
            String[] empty = {"This folder is empty. Upload files or create a folder below.",
                    "Recent files will appear here.", "Open a file or folder menu and choose Star.",
                    "No failed submissions. Check Saved Messages for delivery status."};
            TextView message = text(getParentActivity(), filtered ? "No matches. Clear the filters or try another name." : empty[section], 15, subtitleColor, false);
            message.setGravity(Gravity.CENTER);
            list.addView(message, lp(-1, -2, 28, 48, 28, 24));
            return;
        }
        if (gridMode) {
            for (int i = 0; i < visible.size(); i += 2) {
                LinearLayout row = new LinearLayout(getParentActivity());
                row.setGravity(Gravity.TOP);
                row.addView(gridItem(visible.get(i)), lp(0, -2, 0, 0, 4, 6, 1));
                if (i + 1 < visible.size()) {
                    row.addView(gridItem(visible.get(i + 1)), lp(0, -2, 4, 0, 0, 6, 1));
                } else {
                    row.addView(new View(getParentActivity()), lp(0, 1, 4, 0, 0, 0, 1));
                }
                list.addView(row, lp(-1, -2, 0, 0, 0, 0));
            }
        } else {
            for (int i = 0; i < visible.size(); i++) {
                StorageItem item = visible.get(i);
                list.addView(itemRow(item), lp(-1, -2, 0, 0, 0, i == visible.size() - 1 ? 0 : 1));
            }
        }
        if (results.size() > visible.size()) {
            TextView next = text(getParentActivity(), "Show More  ·  " + visible.size() + " of " + results.size(), 14, accent, true);
            next.setGravity(Gravity.CENTER);
            next.setOnClickListener(v -> { limit += 60; render(); });
            list.addView(next, lp(-1, 52, 0, 0, 0, 0));
        }
    }

    private View itemRow(StorageItem item) {
        LinearLayout row = new LinearLayout(getParentActivity());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(9), AndroidUtilities.dp(6), AndroidUtilities.dp(9));
        row.setBackgroundColor(isSelected(item) ? selectedColor() : card);
        if (isSelected(item)) row.setElevation(AndroidUtilities.dp(1));
        FrameLayout tile = new FrameLayout(getParentActivity());
        tile.setBackgroundColor(categoryTint(item.folder ? "folder" : categoryKey(item)));
        int iconRes = item.folder ? R.drawable.msg_folders : fileIcon(item);
        tile.addView(icon(getParentActivity(), iconRes, item.folder ? accent : titleColor, 24),
                new FrameLayout.LayoutParams(AndroidUtilities.dp(24), AndroidUtilities.dp(24), Gravity.CENTER));
        row.addView(tile, lp(38, 38, 0, 0, 10, 0));
        LinearLayout names = new LinearLayout(getParentActivity());
        names.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(getParentActivity(), (item.starred ? "★  " : "") + item.name, 15, titleColor, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(title);
        int children = item.folder ? folderCount(item) : 0;
        String sub = item.folder ? children + (children == 1 ? " Item" : " Items")
                : fileType(item) + "  ·  " + formatSize(item.size);
        if (item.created > 0) sub += "  ·  " + android.text.format.DateFormat.format("MMM d, yyyy", item.created);
        if (!item.path.isEmpty() && (section != 0 || !query.isEmpty())) sub += "  ·  " + item.path;

        names.addView(text(getParentActivity(), sub, 12, subtitleColor, false), lp(-1, -2, 0, 3, 0, 0));
        if (!item.folder) {
            TextView status = text(getParentActivity(), statusLabel(item), 12, statusColor(item), true);
            status.setSingleLine(true);
            status.setEllipsize(TextUtils.TruncateAt.END);
            names.addView(status, lp(-1, -2, 0, 3, 0, 0));
        }
        row.addView(names, lp(0, -2, 0, 0, 6, 0, 1));
        if (selectionMode) {
            TextView mark = text(getParentActivity(), isSelected(item) ? "✓" : "○", 22,
                    isSelected(item) ? accent : subtitleColor, true);
            mark.setGravity(Gravity.CENTER);
            row.addView(mark, lp(48, 48, 0, 0, 0, 0));
        } else {
            TextView more = text(getParentActivity(), "⋮", 22, subtitleColor, true);
            more.setGravity(Gravity.CENTER);
            more.setContentDescription("Actions for " + item.name);
            more.setOnClickListener(v -> showItemMenu(item));
            row.addView(more, lp(48, 48, 0, 0, 0, 0));
        }
        row.setOnClickListener(v -> {
            if (selectionMode) {
                toggleSelection(item);
                return;
            }
            if (item.folder) {
                navigate(0, item.fullPath());
            } else {
                openFile(item);
            }
        });
        row.setOnLongClickListener(v -> {
            enterSelection(item);
            return true;
        });
        return row;
    }

    private View gridItem(StorageItem item) {
        LinearLayout box = new LinearLayout(getParentActivity());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10), AndroidUtilities.dp(10));
        box.setBackgroundColor(isSelected(item) ? selectedColor() : card);

        FrameLayout tile = new FrameLayout(getParentActivity());
        tile.setBackgroundColor(categoryTint(item.folder ? "folder" : categoryKey(item)));
        int iconRes = item.folder ? R.drawable.msg_folders : fileIcon(item);
        tile.addView(icon(getParentActivity(), iconRes, item.folder ? accent : titleColor, 30),
                new FrameLayout.LayoutParams(AndroidUtilities.dp(30), AndroidUtilities.dp(30), Gravity.CENTER));
        if (selectionMode) {
            TextView mark = text(getParentActivity(), isSelected(item) ? "✓" : "○", 18,
                    isSelected(item) ? accent : subtitleColor, true);
            mark.setGravity(Gravity.CENTER);
            tile.addView(mark, new FrameLayout.LayoutParams(AndroidUtilities.dp(44), AndroidUtilities.dp(44), Gravity.TOP | Gravity.END));
        } else {
            TextView more = text(getParentActivity(), "⋮", 20, subtitleColor, true);
            more.setGravity(Gravity.CENTER);
            more.setContentDescription("Actions for " + item.name);
            more.setOnClickListener(v -> showItemMenu(item));
            tile.addView(more, new FrameLayout.LayoutParams(AndroidUtilities.dp(44), AndroidUtilities.dp(44), Gravity.TOP | Gravity.END));
        }
        box.addView(tile, lp(-1, 70, 0, 0, 0, 8));

        TextView title = text(getParentActivity(), (item.starred ? "★  " : "") + item.name, 14, titleColor, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(title, lp(-1, -2, 0, 0, 0, 3));
        int children = item.folder ? folderCount(item) : 0;
        String sub = item.folder ? children + (children == 1 ? " Item" : " Items")
                : fileType(item) + "  ·  " + formatSize(item.size);
        if (item.created > 0) sub += "  ·  " + android.text.format.DateFormat.format("MMM d, yyyy", item.created);
        if (!item.path.isEmpty() && (section != 0 || !query.isEmpty())) sub += "  ·  " + item.path;
        TextView detail = text(getParentActivity(), sub, 11, subtitleColor, false);
        detail.setSingleLine(true);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(detail, lp(-1, -2, 0, 0, 0, item.folder ? 0 : 3));
        if (!item.folder) {
            TextView status = text(getParentActivity(), statusLabel(item), 11, statusColor(item), true);
            status.setSingleLine(true);
            status.setEllipsize(TextUtils.TruncateAt.END);
            box.addView(status, lp(-1, -2, 0, 0, 0, 0));
        }
        box.setOnClickListener(v -> {
            if (selectionMode) {
                toggleSelection(item);
                return;
            }
            if (item.folder) {
                navigate(0, item.fullPath());
            } else {
                openFile(item);
            }
        });
        box.setOnLongClickListener(v -> {
            enterSelection(item);
            return true;
        });
        return box;
    }

    private boolean isSelected(StorageItem item) {
        return selectedItems.contains(item);
    }

    private int selectedColor() {
        return dark ? 0xff233b4a : 0xffe8f4ff;
    }

    private int statusColor(StorageItem item) {
        if (item.status == STATUS_FAILED) return dark ? 0xffff8b8b : 0xffc62828;
        if (item.status == STATUS_UPLOADING) return dark ? 0xffffcc66 : 0xff9a6400;
        return dark ? 0xff65d79b : 0xff16794f;
    }

    private String statusLabel(StorageItem item) {
        if (item.status == STATUS_UPLOADING) return "Uploading…";
        if (item.status == STATUS_FAILED) {
            return TextUtils.isEmpty(item.error) ? "Failed · Retry from menu" : "Failed · " + item.error;
        }
        return "Submitted to Telegram";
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
            selectionMode = false;
        }
        updateSelectionBar();
        render();
    }

    private void updateSelectionBar() {
        if (selectionBar == null) return;
        actions.setVisibility(selectionMode ? View.GONE : View.VISIBLE);
        selectionBar.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        if (selectionInfo != null) selectionInfo.setText("Cancel (" + selectedItems.size() + ")");
    }

    private void exitSelection() {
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

    private void deleteSelected() {
        if (selectedItems.isEmpty()) return;
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Remove Selected Items?")
                .setMessage("Selected entries and folder contents will be removed from this index. Copies in Saved Messages are kept.")
                .setPositiveButton("Delete", (dialog, which) -> {
                    ArrayList<StorageItem> deleting = new ArrayList<>(selectedItems);
                    for (StorageItem item : deleting) removeFromIndex(item);
                    selectedItems.clear();
                    selectionMode = false;
                    saveItems();
                    render();
                }).setNegativeButton("Cancel", null).create());
    }

    private void removeFromIndex(StorageItem item) {
        String prefix = item.fullPath() + "/";
        for (int i = items.size() - 1; i >= 0; i--) {
            StorageItem candidate = items.get(i);
            if (candidate == item || (item.folder && candidate.fullPath().startsWith(prefix))) items.remove(i);
        }
    }

    private int fileIcon(StorageItem item) {
        String mime = item.mime == null ? "" : item.mime.toLowerCase();
        return mime.startsWith("video/") ? R.drawable.msg_video : R.drawable.msg_filehq;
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

    private void showItemMenu(StorageItem item) {
        ArrayList<String> actions = new ArrayList<>();
        if (!item.folder && !TextUtils.isEmpty(item.uri)) {
            actions.add("Share File");
        }
        if (!item.folder && item.status == STATUS_FAILED) actions.add("Retry Upload");
        if (!item.folder) actions.add("Open Saved Messages");
        actions.add(item.starred ? "Unstar" : "Star");
        actions.add("Rename");
        actions.add("Remove from Index");
        CharSequence[] values = actions.toArray(new CharSequence[0]);
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(item.name).setItems(values, (dialog, which) -> {
            String action = actions.get(which);
            if (action.startsWith("Share")) shareFile(item);
            else if (action.startsWith("Retry")) retryUpload(item);
            else if (action.startsWith("Open Saved")) openCloudVault();
            else if ("Star".equals(action) || "Unstar".equals(action)) {
                item.starred = !item.starred;
                saveItems();
                render();
            } else if (action.startsWith("Rename")) rename(item);
            else delete(item);
        }).setNegativeButton("Cancel", null).create());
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
        item.status = STATUS_UPLOADING;
        item.error = "";
        saveItems();
        render();
        ArrayList<Uri> uris = new ArrayList<>();
        uris.add(uri);
        ArrayList<StorageItem> retry = new ArrayList<>();
        retry.add(item);
        list.postDelayed(() -> uploadToCloud(uris, retry), 180);
    }

    private void rename(StorageItem item) {
        EditText input = new EditText(getParentActivity());
        input.setSingleLine(true);
        input.setText(item.name);
        input.setTextColor(titleColor);
        LinearLayout box = new LinearLayout(getParentActivity());
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(4), AndroidUtilities.dp(20), 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Rename").setView(box)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = input.getText().toString().trim().replace("/", "_");
                    if (TextUtils.isEmpty(name) || name.equals(item.name)) return;
                    String oldFull = item.fullPath();
                    item.name = name;
                    if (item.folder) {
                        String newFull = item.fullPath();
                        for (StorageItem child : items) {
                            if (child.path.equals(oldFull)) child.path = newFull;
                            else if (child.path.startsWith(oldFull + "/")) {
                                child.path = newFull + child.path.substring(oldFull.length());
                            }
                        }
                    }
                    saveItems();
                    render();
                }).setNegativeButton("Cancel", null).create());
    }

    private void delete(StorageItem item) {
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Remove From Cold Storage?")
                .setMessage(item.folder ? "The folder and its local index will be removed. Cloud uploads remain in Saved Messages." :
                        "The local index will be removed. The uploaded Telegram cloud copy remains in Saved Messages.")
                .setPositiveButton("Remove", (dialog, which) -> {
                    removeFromIndex(item);
                    saveItems();
                    render();
                }).setNegativeButton("Cancel", null).create());
    }

    private void shareFile(StorageItem item) {
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(TextUtils.isEmpty(item.mime) ? "application/octet-stream" : item.mime);
            intent.putExtra(Intent.EXTRA_STREAM, Uri.parse(item.uri));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivity(Intent.createChooser(intent, "Share " + item.name));
        } catch (Exception e) {
            showNotice("No App Can Share This File");
        }
    }

    private void openFile(StorageItem item) {
        try {
            if (!hasLocalSource(item)) {
                openCloudVault();
                return;
            }
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(item.uri));
            intent.setDataAndType(Uri.parse(item.uri), TextUtils.isEmpty(item.mime) ? "*/*" : item.mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getParentActivity().startActivity(intent);
        } catch (Exception e) {
            showNotice("No App Can Open This File");
        }
    }

    private boolean hasLocalSource(StorageItem item) {
        try (ParcelFileDescriptor descriptor = getParentActivity().getContentResolver()
                .openFileDescriptor(Uri.parse(item.uri), "r")) {
            return descriptor != null;
        } catch (Exception ignored) {
            return false;
        }
    }

    private StorageItem find(String path, String name, boolean folder) {
        for (StorageItem item : items) if (item.path.equals(path) && item.name.equalsIgnoreCase(name) && item.folder == folder) return item;
        return null;
    }

    private String uniqueName(String original, String path) {
        String base = original;
        String ext = "";
        int dot = original.lastIndexOf('.');
        if (dot > 0) {
            base = original.substring(0, dot);
            ext = original.substring(dot);
        }
        int n = 2;
        String result = original;
        while (find(path, result, false) != null) result = base + " (" + n++ + ")" + ext;
        return result;
    }

    private int folderCount(StorageItem folder) {
        int count = 0;
        String prefix = folder.fullPath() + "/";
        for (StorageItem item : items) if (item.path.equals(folder.fullPath()) || item.path.startsWith(prefix)) count++;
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

    private void saveItems() {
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
                object.put("starred", item.starred);
                object.put("folder", item.folder);
                object.put("status", item.status);
                object.put("error", item.error == null ? "" : item.error);
                array.put(object);
            }
        } catch (Exception ignored) {
        }
        preferences.edit().putString(ITEMS_KEY, array.toString()).apply();
    }

    private void showNotice(String message) {
        if (getParentActivity() == null) return;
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
