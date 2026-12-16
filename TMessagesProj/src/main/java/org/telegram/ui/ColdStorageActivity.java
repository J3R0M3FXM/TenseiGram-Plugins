package org.telegram.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.text.TextUtils;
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
import java.util.Comparator;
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

    private final ArrayList<StorageItem> items = new ArrayList<>();
    private SharedPreferences preferences;
    private LinearLayout list;
    private TextView pathView;
    private TextView summaryView;
    private String currentPath = "";
    private int background;
    private int card;
    private int titleColor;
    private int subtitleColor;
    private int accent;
    private boolean dark;

    private static final class StorageItem {
        String name;
        String path;
        String uri;
        String mime;
        long size;
        long created;
        boolean folder;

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
        root.addView(scroll, LayoutHelper.createFrame(-1, -1));

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(10),
                AndroidUtilities.dp(14), AndroidUtilities.dp(28));
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        content.addView(hero(context), lp(-1, -2, 0, 0, 0, 12));
        content.addView(toolbar(context), lp(-1, -2, 0, 0, 0, 12));

        LinearLayout pathCard = new LinearLayout(context);
        pathCard.setGravity(Gravity.CENTER_VERTICAL);
        pathCard.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(12), AndroidUtilities.dp(14), AndroidUtilities.dp(12));
        pathCard.setBackground(round(card, 18));
        pathView = text(context, "", 14, titleColor, true);
        pathView.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(currentPath)) {
                int slash = currentPath.lastIndexOf('/');
                currentPath = slash >= 0 ? currentPath.substring(0, slash) : "";
                render();
            }
        });
        pathCard.addView(pathView, lp(0, -2, 0, 0, 0, 0, 1));
        TextView home = text(context, "⌂", 23, accent, true);
        home.setGravity(Gravity.CENTER);
        home.setOnClickListener(v -> {
            currentPath = "";
            render();
        });
        pathCard.addView(home, lp(36, 36, 8, 0, 0, 0));
        content.addView(pathCard, lp(-1, -2, 0, 0, 0, 12));

        list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        content.addView(list, lp(-1, -2, 0, 0, 0, 0));
        fragmentView = root;
        render();
        return root;
    }

    private View hero(Context context) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(17), AndroidUtilities.dp(18), AndroidUtilities.dp(17));
        GradientDrawable bg = round(card, 24);
        bg.setStroke(AndroidUtilities.dp(1), dark ? 0xff2e3746 : 0x16000000);
        box.setBackground(bg);

        TextView eyebrow = text(context, "OneGram Cloud", 11, accent, true);
        box.addView(eyebrow);
        box.addView(text(context, "Your private file vault", 23, titleColor, true), lp(-1, -2, 0, 4, 0, 2));
        box.addView(text(context, "Any file type is accepted. Uploads are kept in your Telegram cloud through Saved Messages.",
                13, subtitleColor, false), lp(-1, -2, 0, 0, 0, 10));
        summaryView = text(context, "", 12, subtitleColor, false);
        box.addView(summaryView);
        return box;
    }

    private View toolbar(Context context) {
        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView upload = action(context, "＋  Upload files", true);
        upload.setOnClickListener(v -> pickFiles());
        row.addView(upload, lp(0, 46, 0, 0, 6, 0, 1));
        TextView folder = action(context, "＋  Folder", false);
        folder.setOnClickListener(v -> createFolder());
        row.addView(folder, lp(0, 46, 6, 0, 0, 0, 1));
        outer.addView(row, lp(-1, 46, 0, 0, 0, 0));
        TextView cloud = text(context, "Open Telegram cloud vault  ›", 13, accent, true);
        cloud.setGravity(Gravity.CENTER);
        cloud.setPadding(0, AndroidUtilities.dp(10), 0, AndroidUtilities.dp(2));
        cloud.setOnClickListener(v -> openCloudVault());
        outer.addView(cloud, lp(-1, -2, 0, 2, 0, 0));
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
            uploadToCloud(uploadUris, uploadItems);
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
        return item;
    }

    private void uploadToCloud(ArrayList<Uri> uris, ArrayList<StorageItem> uploadItems) {
        try {
            AccountInstance account = AccountInstance.getInstance(currentAccount);
            long self = UserConfig.getInstance(currentAccount).getClientUserId();
            for (int i = 0; i < uris.size(); i++) {
                StorageItem item = uploadItems.get(i);
                String marker = "[Cold Storage] " + item.fullPath();
                ArrayList<Uri> one = new ArrayList<>();
                one.add(uris.get(i));
                SendMessagesHelper.prepareSendingDocuments(account, null, null, one, marker, null, self,
                        null, null, null, null, null, null, true, 0, null, null, 0, false, 0);
            }
            showNotice("Upload queued in Telegram cloud");
        } catch (Exception e) {
            showNotice("Upload could not be queued");
        }
    }

    private void createFolder() {
        EditText input = new EditText(getParentActivity());
        input.setSingleLine(true);
        input.setHint("Folder name");
        input.setTextColor(titleColor);
        input.setHintTextColor(subtitleColor);
        LinearLayout box = new LinearLayout(getParentActivity());
        box.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(4), AndroidUtilities.dp(20), 0);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("New folder").setView(box)
                .setPositiveButton("Create", (dialog, which) -> {
                    String name = input.getText().toString().trim().replace("/", "_");
                    if (TextUtils.isEmpty(name)) return;
                    if (find(currentPath, name, true) != null) {
                        showNotice("A folder with that name already exists");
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
        pathView.setText(TextUtils.isEmpty(currentPath) ? "All files" : currentPath.replace("/", "  ›  "));
        int count = 0;
        long bytes = 0;
        for (StorageItem item : items) {
            if (!item.folder && item.path.equals(currentPath)) {
                count++;
                bytes += item.size;
            }
        }
        summaryView.setText(count + (count == 1 ? " file" : " files") + "  ·  " + formatSize(bytes) + " indexed on this device");
        list.removeAllViews();
        ArrayList<StorageItem> visible = new ArrayList<>();
        for (StorageItem item : items) if (item.path.equals(currentPath)) visible.add(item);
        Collections.sort(visible, (a, b) -> {
            if (a.folder != b.folder) return a.folder ? -1 : 1;
            return a.name.toLowerCase().compareTo(b.name.toLowerCase());
        });
        if (visible.isEmpty()) {
            LinearLayout empty = new LinearLayout(getParentActivity());
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, AndroidUtilities.dp(42), 0, AndroidUtilities.dp(42));
            empty.addView(text(getParentActivity(), "This folder is empty", 16, titleColor, true));
            empty.addView(text(getParentActivity(), "Upload a file or create a folder to get started", 13, subtitleColor, false), lp(-1, -2, 0, 6, 0, 0));
            list.addView(empty, lp(-1, -2, 0, 0, 0, 0));
            return;
        }
        for (StorageItem item : visible) list.addView(itemRow(item), lp(-1, -2, 0, 0, 0, 8));
    }

    private View itemRow(StorageItem item) {
        LinearLayout row = new LinearLayout(getParentActivity());
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(13), AndroidUtilities.dp(11), AndroidUtilities.dp(8), AndroidUtilities.dp(11));
        row.setBackground(round(card, 18));
        TextView icon = text(getParentActivity(), item.folder ? "▰" : "•", 22, item.folder ? accent : titleColor, true);
        icon.setGravity(Gravity.CENTER);
        row.addView(icon, lp(38, 38, 0, 0, 10, 0));
        LinearLayout names = new LinearLayout(getParentActivity());
        names.setOrientation(LinearLayout.VERTICAL);
        names.addView(text(getParentActivity(), item.name, 15, titleColor, true));
        String sub = item.folder ? folderCount(item) + " items" : formatSize(item.size) + "  ·  stored in Telegram cloud";
        names.addView(text(getParentActivity(), sub, 12, subtitleColor, false), lp(-1, -2, 0, 3, 0, 0));
        row.addView(names, lp(0, -2, 0, 0, 8, 0, 1));
        TextView more = text(getParentActivity(), "⋮", 24, subtitleColor, true);
        more.setGravity(Gravity.CENTER);
        more.setOnClickListener(v -> showItemMenu(item));
        row.addView(more, lp(34, 38, 0, 0, 0, 0));
        row.setOnClickListener(v -> {
            if (item.folder) {
                currentPath = item.fullPath();
                render();
            } else {
                openFile(item);
            }
        });
        row.setOnLongClickListener(v -> {
            showItemMenu(item);
            return true;
        });
        return row;
    }

    private void showItemMenu(StorageItem item) {
        ArrayList<String> actions = new ArrayList<>();
        if (!item.folder && !TextUtils.isEmpty(item.uri)) {
            actions.add("Share file");
            actions.add("Open cloud copy");
        }
        actions.add("Rename");
        actions.add("Delete from index");
        CharSequence[] values = actions.toArray(new CharSequence[0]);
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle(item.name).setItems(values, (dialog, which) -> {
            String action = actions.get(which);
            if (action.startsWith("Share")) shareFile(item);
            else if (action.startsWith("Open cloud")) openCloudVault();
            else if (action.startsWith("Rename")) rename(item);
            else delete(item);
        }).setNegativeButton("Cancel", null).create());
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
        showDialog(new AlertDialog.Builder(getParentActivity()).setTitle("Remove from Cold Storage?")
                .setMessage(item.folder ? "The folder and its local index will be removed. Cloud uploads remain in Saved Messages." :
                        "The local index will be removed. The uploaded Telegram cloud copy remains in Saved Messages.")
                .setPositiveButton("Remove", (dialog, which) -> {
                    String prefix = item.fullPath() + "/";
                    for (int i = items.size() - 1; i >= 0; i--) {
                        StorageItem candidate = items.get(i);
                        if (candidate == item || candidate.fullPath().startsWith(prefix)) items.remove(i);
                    }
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
            showNotice("No app can share this file");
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
            showNotice("No app can open this file");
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
