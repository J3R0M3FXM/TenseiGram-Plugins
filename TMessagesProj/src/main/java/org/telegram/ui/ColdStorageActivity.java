package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.GradientDrawable;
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
import org.telegram.ui.Components.LayoutHelper;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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
    private boolean showAllFiles;
    private final ArrayList<StorageItem> selectedItems = new ArrayList<>();

    private static final class StorageItem {
        String name;
        String path;
        String uri;
        String mime;
        long size;
        long created;
        boolean folder;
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
        loadItems();

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle("Cold Storage");
        actionBar.setBackgroundColor(background);
        actionBar.setItemsColor(titleColor, false);
        actionBar.setItemsBackgroundColor(Theme.getColor(Theme.key_actionBarDefaultSelector), false);

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(background);
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        FrameLayout.LayoutParams scrollParams = new FrameLayout.LayoutParams(-1, -1);
        scrollParams.bottomMargin = AndroidUtilities.dp(68);
        root.addView(scroll, scrollParams);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10),
                AndroidUtilities.dp(14), AndroidUtilities.dp(28));
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        searchView = new EditText(context);
        searchView.setSingleLine(true);
        searchView.setTextSize(14);
        searchView.setTextColor(titleColor);
        searchView.setHintTextColor(subtitleColor);
        searchView.setHint("Search Files And Folders");
        searchView.setCompoundDrawablesWithIntrinsicBounds(R.drawable.msg_search, 0, 0, 0);
        searchView.setCompoundDrawablePadding(AndroidUtilities.dp(10));
        searchView.setPadding(AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14), 0);
        searchView.setBackground(round(card, 16));
        searchView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                query = s == null ? "" : s.toString().trim().toLowerCase();
                categoryFilter = "";
                render();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        content.addView(searchView, lp(-1, 46, 0, 0, 0, 10));
        content.addView(summaryCard(context), lp(-1, -2, 0, 0, 0, 10));
        content.addView(toolbar(context), lp(-1, -2, 0, 0, 0, 10));
        content.addView(sectionTitle(context, "Categories", titleColor), lp(-1, -2, 0, 2, 0, 6));
        content.addView(categoryStats(context), lp(-1, -2, 0, 0, 0, 10));
        content.addView(viewControls(context), lp(-1, -2, 0, 0, 0, 8));

        LinearLayout pathCard = new LinearLayout(context);
        pathCard.setGravity(Gravity.CENTER_VERTICAL);
        pathCard.setPadding(AndroidUtilities.dp(4), AndroidUtilities.dp(3), AndroidUtilities.dp(4), AndroidUtilities.dp(3));
        pathCard.setBackground(round(TenseiTheme.getIconBgColor(context), 14));
        ImageView homeIcon = icon(context, R.drawable.msg_home, accent, 22);
        homeIcon.setContentDescription("Home");
        homeIcon.setOnClickListener(v -> {
            currentPath = "";
            render();
        });
        pathCard.addView(homeIcon, lp(40, 40, 0, 0, 2, 0));
        pathView = text(context, "", 14, titleColor, true);
        pathView.setSingleLine(true);
        pathView.setEllipsize(TextUtils.TruncateAt.START);
        pathView.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(currentPath)) {
                int slash = currentPath.lastIndexOf('/');
                currentPath = slash >= 0 ? currentPath.substring(0, slash) : "";
                render();
            }
        });
        pathCard.addView(pathView, lp(0, 40, 2, 0, 8, 0, 1));
        TextView back = text(context, "‹", 27, subtitleColor, false);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Back");
        back.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(currentPath)) {
                int slash = currentPath.lastIndexOf('/');
                currentPath = slash >= 0 ? currentPath.substring(0, slash) : "";
                render();
            }
        });
        pathCard.addView(back, lp(38, 40, 0, 0, 0, 0));
        content.addView(pathCard, lp(-1, -2, 0, 0, 0, 12));

        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout recentHeading = new LinearLayout(context);
        recentHeading.setGravity(Gravity.CENTER_VERTICAL);
        TextView recentTitle = text(context, "Recent Files", 18, titleColor, true);
        recentHeading.addView(recentTitle, new LinearLayout.LayoutParams(0, AndroidUtilities.dp(38), 1f));
        TextView seeAll = text(context, "See All", 13, accent, true);
        seeAll.setGravity(Gravity.CENTER);
        seeAll.setOnClickListener(v -> { showAllFiles = !showAllFiles; seeAll.setText(showAllFiles ? "Recent" : "See All"); render(); });
        recentHeading.addView(seeAll, lp(64, 38, 0, 0, 0, 0));
        content.addView(recentHeading, lp(-1, 38, 0, 2, 0, 5));
        content.addView(list, lp(-1, -2, 0, 0, 0, 0));
        root.addView(bottomNavigation(context), new FrameLayout.LayoutParams(-1, AndroidUtilities.dp(64), Gravity.BOTTOM));
        fragmentView = root;
        render();
        return root;
    }

    private View bottomNavigation(Context context) {
        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER);
        bar.setBackgroundColor(card);
        String[] labels = {"Home", "Files", "Shared", "Starred", "Settings"};
        String[] glyphs = {"⌂", "▱", "♧", "☆", "⚙"};
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            LinearLayout cell = new LinearLayout(context);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            TextView glyph = text(context, glyphs[i], 23, i == 0 ? accent : subtitleColor, false);
            glyph.setGravity(Gravity.CENTER);
            TextView label = text(context, labels[i], 10, i == 0 ? accent : subtitleColor, i == 0);
            label.setGravity(Gravity.CENTER);
            cell.addView(glyph, lp(-1, 30, 0, 0, 0, 0));
            cell.addView(label, lp(-1, 18, 0, 0, 0, 0));
            cell.setOnClickListener(v -> {
                if (tab == 0 || tab == 1) {
                    currentPath = ""; categoryFilter = ""; query = ""; showAllFiles = tab == 1;
                    if (searchView != null) searchView.setText("");
                    render();
                } else if (tab == 2) {
                    openCloudVault();
                } else if (tab == 3) {
                    showNotice("Starred files are not available in this local index yet.");
                } else {
                    showNotice("Cold Storage settings are managed by OneGram.");
                }
            });
            bar.addView(cell, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        return bar;
    }

    private View summaryCard(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(13), AndroidUtilities.dp(14), AndroidUtilities.dp(13));
        GradientDrawable bg = round(card, 24);
        bg.setStroke(AndroidUtilities.dp(1), dark ? 0xff2e3746 : 0x16000000);
        box.setBackground(bg);

        FrameLayout logo = new FrameLayout(context);
        logo.setBackground(round(TenseiTheme.getIconBgColor(context), 16));
        logo.addView(icon(context, R.drawable.msg_filehq, accent, 26),
                new FrameLayout.LayoutParams(AndroidUtilities.dp(26), AndroidUtilities.dp(26), Gravity.CENTER));
        LinearLayout heading = new LinearLayout(context);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(logo, lp(48, 48, 0, 0, 12, 0));

        LinearLayout copy = new LinearLayout(context);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.addView(text(context, "Private Cloud Files", 17, titleColor, true));
        summaryView = text(context, "", 12, subtitleColor, false);
        summaryView.setSingleLine(false);
        summaryView.setMaxLines(2);
        summaryView.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(summaryView, lp(-1, -2, 0, 3, 0, 0));
        heading.addView(copy, lp(0, -2, 0, 0, 6, 0, 1));

        ImageView cloud = icon(context, R.drawable.msg_arrowright, subtitleColor, 20);
        cloud.setContentDescription("Open cloud");
        cloud.setOnClickListener(v -> openCloudVault());
        heading.addView(cloud, lp(30, 36, 0, 0, 0, 0));
        box.addView(heading, lp(-1, -2, 0, 0, 0, 0));
        TextView usage = text(context, "LOCAL INDEX STORAGE  ·  actual uploaded file sizes", 10, subtitleColor, true);
        usage.setPadding(AndroidUtilities.dp(2), AndroidUtilities.dp(10), 0, 0);
        box.addView(usage, lp(-1, -2, 0, 0, 0, 0));
        return box;
    }

    private View categoryStats(Context context) {
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8), AndroidUtilities.dp(8));
        panel.setBackground(round(card, 18));
        String[][] groups = {
                {"Folders", "folder"}, {"Videos", "video"}, {"Audios", "audio"}, {"Images", "image"},
                {"Documents", "document"}, {"APKs", "apk"}, {"Archives", "archive"}, {"Other Files", "other"}
        };
        for (int start = 0; start < groups.length; start += 4) {
            LinearLayout row = new LinearLayout(context);
            row.setGravity(Gravity.CENTER_VERTICAL);
            for (int i = start; i < Math.min(start + 4, groups.length); i++) {
                final String key = groups[i][1];
                int count = countCategory(key);
                LinearLayout tile = new LinearLayout(context);
                tile.setGravity(Gravity.CENTER);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setPadding(AndroidUtilities.dp(2), AndroidUtilities.dp(8), AndroidUtilities.dp(2), AndroidUtilities.dp(8));
                tile.setBackground(round(categoryTint(key), 12));
                TextView name = text(context, groups[i][0], 10, subtitleColor, false);
                name.setGravity(Gravity.CENTER);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                TextView value = text(context, String.valueOf(count), 17, titleColor, true);
                value.setGravity(Gravity.CENTER);
                tile.addView(name, lp(-1, -2, 0, 0, 0, 2));
                tile.addView(value, lp(-1, -2, 0, 0, 0, 0));
                TextView size = text(context, formatSize(categoryBytes(key)), 9, subtitleColor, false);
                size.setGravity(Gravity.CENTER);
                tile.addView(size, lp(-1, -2, 0, 1, 0, 0));
                row.addView(tile, lp(0, -2, 0, 0, i == 3 ? 0 : 4, 0, 1));
                tile.setOnClickListener(v -> {
                    categoryFilter = key;
                    query = "";
                    if (searchView != null) searchView.setText("");
                    render();
                });
            }
            panel.addView(row, lp(-1, -2, 0, 0, 0, start == 0 ? 4 : 0));
        }
        return panel;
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

    private long categoryBytes(String category) {
        long bytes = 0;
        for (StorageItem item : items) {
            if (!item.folder && category.equals(categoryKey(item))) bytes += item.size;
        }
        return bytes;
    }

    private TextView sectionTitle(Context context, String value, int color) {
        TextView title = text(context, value, 17, color, true);
        return title;
    }

    private int countCategory(String category) {
        int count = 0;
        for (StorageItem item : items) {
            if ("folder".equals(category) ? item.folder : !item.folder && category.equals(categoryKey(item))) count++;
        }
        return count;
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

    private View toolbar(Context context) {
        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View upload = actionButton(context, R.drawable.msg_download, "Upload Files", true);
        upload.setOnClickListener(v -> pickFiles());
        row.addView(upload, lp(0, 46, 0, 0, 4, 0, 1));
        View folder = actionButton(context, R.drawable.msg_addfolder, "New Folder", false);
        folder.setOnClickListener(v -> createFolder());
        row.addView(folder, lp(0, 46, 4, 0, 4, 0, 1));
        TextView select = action(context, "Select", false);
        select.setOnClickListener(v -> {
            if (selectionMode) exitSelection();
            else { selectionMode = true; selectedItems.clear(); updateSelectionBar(); render(); }
        });
        row.addView(select, lp(0, 46, 4, 0, 0, 0, 1));
        select.setBackground(round(TenseiTheme.getIconBgColor(context), 14));
        outer.addView(row, lp(-1, 46, 0, 0, 0, 0));
        TextView cloud = text(context, "Open Saved Messages Cloud", 13, accent, true);
        cloud.setGravity(Gravity.CENTER);
        cloud.setPadding(0, AndroidUtilities.dp(9), 0, AndroidUtilities.dp(1));
        cloud.setOnClickListener(v -> openCloudVault());
        outer.addView(cloud, lp(-1, -2, 0, 1, 0, 0));
        return outer;
    }

    private View viewControls(Context context) {
        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);

        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView select = action(context, "Name ↑", false);
        select.setOnClickListener(v -> {
            Collections.sort(items, (a, b) -> a.name.compareToIgnoreCase(b.name));
            categoryFilter = "";
            render();
        });
        row.addView(select, lp(0, 42, 0, 0, 5, 0, 1));

        viewModeButton = action(context, gridMode ? "List View" : "Grid View", false);
        viewModeButton.setOnClickListener(v -> {
            gridMode = !gridMode;
            preferences.edit().putBoolean(VIEW_MODE_KEY, gridMode).apply();
            viewModeButton.setText(gridMode ? "List View" : "Grid View");
            render();
        });
        row.addView(viewModeButton, lp(0, 42, 5, 0, 0, 0, 1));
        outer.addView(row, lp(-1, 42, 0, 0, 0, 0));

        selectionBar = new LinearLayout(context);
        selectionBar.setGravity(Gravity.CENTER_VERTICAL);
        selectionBar.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(7), AndroidUtilities.dp(10), 0);
        selectionBar.setVisibility(View.GONE);
        selectionInfo = text(context, "0 Selected", 13, titleColor, true);
        selectionBar.addView(selectionInfo, lp(0, 36, 0, 0, 5, 0, 1));
        TextView all = action(context, "Select All", false);
        all.setOnClickListener(v -> selectAllVisible());
        selectionBar.addView(all, lp(-2, 36, 0, 0, 5, 0));
        TextView remove = action(context, "Delete", false);
        remove.setTextColor(dark ? 0xffff8b8b : 0xffc62828);
        remove.setOnClickListener(v -> deleteSelected());
        selectionBar.addView(remove, lp(-2, 36, 0, 0, 5, 0));
        TextView cancel = action(context, "Cancel", false);
        cancel.setOnClickListener(v -> exitSelection());
        selectionBar.addView(cancel, lp(-2, 36, 0, 0, 0, 0));
        outer.addView(selectionBar, lp(-1, -2, 0, 0, 0, 0));
        return outer;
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
        render();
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
            showNotice("Uploaded: " + queued + "  ·  Failed: " + failed);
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
                    render();
                }).setNegativeButton("Cancel", null).create());
    }

    private void render() {
        if (list == null) return;
        pathView.setText((TextUtils.isEmpty(currentPath) ? "All Files" : currentPath.replace("/", "  ›  ")) + (TextUtils.isEmpty(categoryFilter) ? "" : "  ·  " + categoryFilter));
        updateSelectionBar();
        int fileCount = 0;
        int folderCount = 0;
        long bytes = 0;
        int uploading = 0;
        int uploaded = 0;
        int failed = 0;
        for (StorageItem item : items) {
            if (item.folder) folderCount++;
            else {
                fileCount++;
                bytes += item.size;
                if (item.status == STATUS_UPLOADING) uploading++;
                else if (item.status == STATUS_FAILED) failed++;
                else uploaded++;
            }
        }
        summaryView.setText(formatSize(bytes) + " stored  ·  " + fileCount + " files  ·  " + folderCount + " folders\n"
                + "Uploaded: " + uploaded + "  ·  Uploading: " + uploading + "  ·  Failed: " + failed);
        list.removeAllViews();
        ArrayList<StorageItem> visible = new ArrayList<>();
        String needle = query == null ? "" : query;
        for (StorageItem item : items) {
            boolean inFolder = item.path.equals(currentPath);
            boolean categoryMatches = TextUtils.isEmpty(categoryFilter)
                    || ("folder".equals(categoryFilter) ? item.folder : !item.folder && categoryFilter.equals(categoryKey(item)));
            boolean matches = categoryMatches && (TextUtils.isEmpty(needle)
                    ? inFolder
                    : item.fullPath().toLowerCase().contains(needle));
            if (matches) visible.add(item);
        }
        Collections.sort(visible, (a, b) -> {
            if (!showAllFiles && a.created != b.created) return Long.compare(b.created, a.created);
            if (a.folder != b.folder) return a.folder ? -1 : 1;
            return a.name.toLowerCase().compareTo(b.name.toLowerCase());
        });
        if (!showAllFiles && TextUtils.isEmpty(currentPath) && TextUtils.isEmpty(categoryFilter) && TextUtils.isEmpty(query) && visible.size() > 5) {
            while (visible.size() > 5) visible.remove(visible.size() - 1);
        }
        if (visible.isEmpty()) {
            LinearLayout empty = new LinearLayout(getParentActivity());
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(AndroidUtilities.dp(26), AndroidUtilities.dp(44), AndroidUtilities.dp(26), AndroidUtilities.dp(44));
            FrameLayout emptyIcon = new FrameLayout(getParentActivity());
            emptyIcon.setBackground(round(TenseiTheme.getIconBgColor(getParentActivity()), 22));
            emptyIcon.addView(icon(getParentActivity(), TextUtils.isEmpty(needle) ? R.drawable.msg_folders : R.drawable.msg_search,
                    accent, 30), new FrameLayout.LayoutParams(AndroidUtilities.dp(30), AndroidUtilities.dp(30), Gravity.CENTER));
            empty.addView(emptyIcon, lp(64, 64, 0, 0, 0, 12));
            empty.addView(text(getParentActivity(), TextUtils.isEmpty(needle) ? "Nothing Here Yet" : "No Matches", 17, titleColor, true));
            empty.addView(text(getParentActivity(), TextUtils.isEmpty(needle)
                    ? "Upload Files Or Create A Folder To Build Your Private Cloud Vault"
                    : "Try Another File Or Folder Name", 13, subtitleColor, false), lp(-1, -2, 0, 6, 0, 14));
            if (TextUtils.isEmpty(needle)) {
                View upload = actionButton(getParentActivity(), R.drawable.msg_download, "Upload Files", true);
                upload.setOnClickListener(v -> pickFiles());
                empty.addView(upload, lp(156, 42, 0, 0, 0, 0));
            }
            list.addView(empty, lp(-1, -2, 0, 0, 0, 0));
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
    }

    private View itemRow(StorageItem item) {
        LinearLayout row = new LinearLayout(getParentActivity());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(10), AndroidUtilities.dp(9), AndroidUtilities.dp(6), AndroidUtilities.dp(9));
        row.setBackground(round(isSelected(item) ? selectedColor() : card, 14));
        if (isSelected(item)) row.setElevation(AndroidUtilities.dp(1));
        FrameLayout tile = new FrameLayout(getParentActivity());
        tile.setBackground(round(TenseiTheme.getIconBgColor(getParentActivity()), 14));
        int iconRes = item.folder ? R.drawable.msg_folders : fileIcon(item);
        tile.addView(icon(getParentActivity(), iconRes, item.folder ? accent : titleColor, 24),
                new FrameLayout.LayoutParams(AndroidUtilities.dp(24), AndroidUtilities.dp(24), Gravity.CENTER));
        row.addView(tile, lp(46, 46, 0, 0, 10, 0));
        LinearLayout names = new LinearLayout(getParentActivity());
        names.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(getParentActivity(), item.name, 15, titleColor, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(title);
        int children = item.folder ? folderCount(item) : 0;
        String sub = item.folder ? children + (children == 1 ? " Item" : " Items")
                : fileType(item) + "  ·  " + formatSize(item.size);
        if (!TextUtils.isEmpty(query) && !item.path.equals(currentPath)) sub += "  ·  " + item.path;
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
            row.addView(mark, lp(34, 38, 0, 0, 0, 0));
        } else {
            ImageView more = icon(getParentActivity(), R.drawable.msg_edit, subtitleColor, 20);
            more.setContentDescription("More Actions");
            more.setOnClickListener(v -> showItemMenu(item));
            row.addView(more, lp(34, 38, 0, 0, 0, 0));
        }
        row.setOnClickListener(v -> {
            if (selectionMode) {
                toggleSelection(item);
                return;
            }
            if (item.folder) {
                currentPath = item.fullPath();
                query = "";
                if (searchView != null) searchView.setText("");
                render();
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
        box.setBackground(round(isSelected(item) ? selectedColor() : card, 16));

        FrameLayout tile = new FrameLayout(getParentActivity());
        tile.setBackground(round(TenseiTheme.getIconBgColor(getParentActivity()), 14));
        int iconRes = item.folder ? R.drawable.msg_folders : fileIcon(item);
        tile.addView(icon(getParentActivity(), iconRes, item.folder ? accent : titleColor, 30),
                new FrameLayout.LayoutParams(AndroidUtilities.dp(30), AndroidUtilities.dp(30), Gravity.CENTER));
        if (selectionMode) {
            TextView mark = text(getParentActivity(), isSelected(item) ? "✓" : "○", 18,
                    isSelected(item) ? accent : subtitleColor, true);
            mark.setGravity(Gravity.CENTER);
            tile.addView(mark, new FrameLayout.LayoutParams(AndroidUtilities.dp(28), AndroidUtilities.dp(28), Gravity.TOP | Gravity.END));
        } else {
            TextView more = text(getParentActivity(), "⋮", 20, subtitleColor, true);
            more.setGravity(Gravity.CENTER);
            more.setContentDescription("More Actions");
            more.setOnClickListener(v -> showItemMenu(item));
            tile.addView(more, new FrameLayout.LayoutParams(AndroidUtilities.dp(28), AndroidUtilities.dp(28), Gravity.TOP | Gravity.END));
        }
        box.addView(tile, lp(-1, 70, 0, 0, 0, 8));

        TextView title = text(getParentActivity(), item.name, 14, titleColor, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(title, lp(-1, -2, 0, 0, 0, 3));
        int children = item.folder ? folderCount(item) : 0;
        String sub = item.folder ? children + (children == 1 ? " Item" : " Items")
                : fileType(item) + "  ·  " + formatSize(item.size);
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
                currentPath = item.fullPath();
                query = "";
                if (searchView != null) searchView.setText("");
                render();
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
            return TextUtils.isEmpty(item.error) ? "Failed · Tap Retry" : "Failed · " + item.error;
        }
        return "Uploaded";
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
        selectionBar.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
        if (selectionInfo != null) selectionInfo.setText(selectedItems.size() + " Selected");
    }

    private void exitSelection() {
        selectionMode = false;
        selectedItems.clear();
        updateSelectionBar();
        render();
    }

    private void selectAllVisible() {
        if (!selectionMode) return;
        String needle = query == null ? "" : query;
        for (StorageItem item : items) {
            boolean inFolder = item.path.equals(currentPath);
            boolean matches = TextUtils.isEmpty(needle)
                    ? inFolder
                    : item.fullPath().toLowerCase().contains(needle);
            if (matches && !selectedItems.contains(item)) selectedItems.add(item);
        }
        updateSelectionBar();
        render();
    }

    private void deleteSelected() {
        if (selectedItems.isEmpty()) return;
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Delete Selected Items?")
                .setMessage("The local index will be removed. Telegram cloud copies stay in Saved Messages.")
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
            if (candidate == item || candidate.fullPath().startsWith(prefix)) items.remove(i);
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
        if (!item.folder) actions.add("Open Cloud Copy");
        actions.add("Rename");
        actions.add("Delete From Index");
        CharSequence[] values = actions.toArray(new CharSequence[0]);
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(item.name).setItems(values, (dialog, which) -> {
            String action = actions.get(which);
            if (action.startsWith("Share")) shareFile(item);
            else if (action.startsWith("Retry")) retryUpload(item);
            else if (action.startsWith("Open Cloud")) openCloudVault();
            else if (action.startsWith("Rename")) rename(item);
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

    private View actionButton(Context context, int resource, String label, boolean primary) {
        LinearLayout button = new LinearLayout(context);
        button.setGravity(Gravity.CENTER);
        button.setPadding(AndroidUtilities.dp(10), 0, AndroidUtilities.dp(10), 0);
        button.setBackground(round(primary ? accent : TenseiTheme.getIconBgColor(context), 15));
        int tint = primary ? Color.WHITE : titleColor;
        button.addView(icon(context, resource, tint, 20), lp(22, 22, 0, 0, 7, 0));
        TextView labelView = text(context, label, 14, tint, true);
        labelView.setSingleLine(true);
        button.addView(labelView, lp(-2, -2, 0, 0, 0, 0));
        button.setClickable(true);
        return button;
    }

    private TextView action(Context context, String value, boolean primary) {
        TextView view = text(context, value, 14, primary ? Color.WHITE : titleColor, true);
        view.setGravity(Gravity.CENTER);
        view.setBackground(round(primary ? accent : (dark ? 0xff27303d : 0xffe9edf3), 16));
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

    private GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(AndroidUtilities.dp(radius));
        return drawable;
    }

    private LinearLayout.LayoutParams lp(int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size(width), size(height));
        params.setMargins(AndroidUtilities.dp(left), AndroidUtilities.dp(top), AndroidUtilities.dp(right), AndroidUtilities.dp(bottom));
        return params;
    }

    private LinearLayout.LayoutParams lp(int width, int height, int left, int top, int right, int bottom, float weight) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, size(height), weight);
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
