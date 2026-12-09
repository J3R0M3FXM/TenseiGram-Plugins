package org.telegram.ui.Components;

import android.app.Activity;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.DocumentsContract;
import android.widget.Toast;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Native, user-initiated export through Android's folder permission picker. */
public final class OneGramMediaExport {
    public static final int REQUEST_FOLDER = 7321;
    private static final AtomicBoolean ACTIVE = new AtomicBoolean();
    private final BaseFragment fragment;
    private ArrayList<MessageObject> pending;
    private static OneGramMediaExport pickerOwner, downloadOwner;
    private AlertDialog downloadProgress;
    private Runnable downloadPoll;
    private boolean downloading;
    public static boolean dispatchResult(int request, int result, Intent data) {
        if (request != REQUEST_FOLDER) return false;
        OneGramMediaExport owner = pickerOwner; pickerOwner = null;
        if (owner != null) owner.onResult(request, result, data);
        else Toast.makeText(ApplicationLoader.applicationContext, "Select The Media Again To Save It", Toast.LENGTH_LONG).show();
        return true;
    }
    private int account;
    private long user;
    private static final class Item {
        File file; String name, mime; long size;
    }
    public OneGramMediaExport(BaseFragment fragment) { this.fragment = fragment; }
    private Context context() { return ApplicationLoader.applicationContext; }
    private SharedPreferences prefs() { return context().getSharedPreferences("onegram_media_export", Context.MODE_PRIVATE); }
    private void notice(String text) { Toast.makeText(context(), text, Toast.LENGTH_LONG).show(); }
    public static boolean supports(MessageObject message) {
        return message != null && message.messageOwner != null && !message.isSecretMedia()
                && !message.isVoiceOnce() && !message.isRoundOnce() && !message.needDrawBluredPreview()
                && !(message.isHiddenSensitive() && !message.isMediaSpoilersRevealed)
                && message.type != MessageObject.TYPE_PAID_MEDIA
                && (message.isPhoto() || message.getDocument() != null);
    }
    private static boolean allowed(int account, MessageObject message) {
        return supports(message) && (TenseiConfig.allowForward || (!message.messageOwner.noforwards
                && !MessagesController.getInstance(account).isPeerNoForwards(message.getDialogId())));
    }
    public static boolean canOffer(int account, MessageObject message) { return allowed(account, message); }
    private static Item resolve(int account, MessageObject message) {
        if (!allowed(account, message)) return null;
        File file = OneGramDownloads.file(account, message);
        if (!OneGramDownloads.complete(account, message)) return null;
        TLRPC.Document document = message.getDocument();
        if (document != null && document.size > 0 && file.length() != document.size) return null;
        Item item = new Item(); item.file = file; item.size = file.length();
        item.mime = document != null && document.mime_type != null ? document.mime_type : "image/jpeg";
        if (item.mime.isEmpty()) item.mime = "application/octet-stream";
        String original = document == null ? file.getName() : FileLoader.getDocumentFileName(document);
        item.name = OneGramExportIO.safeName(original, "OneGram_" + message.getId() + (document == null ? ".jpg" : ".bin"));
        return item;
    }
    public void start(int account, List<MessageObject> messages) {
        if (pending != null || ACTIVE.get() || downloadOwner != null || pickerOwner != null) { notice("A Save Is Already In Progress"); return; }
        if (messages.isEmpty()) return;
        for (MessageObject message : messages) {
            if (!allowed(account, message)) { notice("This Media Cannot Be Saved"); return; }
        }
        for (MessageObject message : messages) OneGramDownloads.track(account, message);
        this.account = account; user = UserConfig.getInstance(account).getClientUserId(); pending = new ArrayList<>(messages);
        Activity activity = fragment.getParentActivity();
        if (activity == null) { pending = null; return; }
        String last = prefs().getString("folder", null);
        if (last == null) { pickFolder(); return; }
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Save To Folder")
                .setMessage("Use your previously selected folder, or choose another folder.")
                .setPositiveButton("Save Here", (d, w) -> save(Uri.parse(last)))
                .setNeutralButton("Choose Another Folder", (d, w) -> pickFolder())
                .setNegativeButton("Cancel", (d, w) -> pending = null).create();
        dialog.setOnCancelListener(d -> pending = null);
        fragment.showDialog(dialog);
    }
    private void pickFolder() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
            String last = prefs().getString("folder", null);
            if (Build.VERSION.SDK_INT >= 26 && last != null) intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(last));
            pickerOwner = this;
            fragment.startActivityForResult(intent, REQUEST_FOLDER);
        } catch (Exception error) { if (pickerOwner == this) pickerOwner = null; pending = null; notice("Unable To Open Folder Picker"); }
    }
    public boolean onResult(int request, int result, Intent data) {
        if (request != REQUEST_FOLDER) return false;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) { pending = null; return true; }
        Uri uri = data.getData();
        if (pending == null) { notice("Select The Message Again To Save It"); return true; }
        int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        if ((flags & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == 0) { pending = null; notice("Folder Write Access Is Required"); return true; }
        try {
            context().getContentResolver().takePersistableUriPermission(uri, flags);
            String previous = prefs().getString("folder", null);
            prefs().edit().putString("folder", uri.toString()).apply();
            if (previous != null && !previous.equals(uri.toString()) && !previous.equals(prefs().getString("incomplete_tree", null))) {
                try { context().getContentResolver().releasePersistableUriPermission(Uri.parse(previous), Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); } catch (Exception ignored) { }
            }
        } catch (SecurityException ignored) { /* Current selection can still be used without a durable grant. */ }
        save(uri);
        return true;
    }
    private void awaitDownload(Uri tree, MessageObject missing) {
        if (downloadOwner != null && downloadOwner != this) { notice("A Download And Save Is Already In Progress"); pending = null; return; }
        if (missing.getDocument() == null && OneGramDownloads.photoSize(missing) == null) { pending = null; notice("Unable To Download This Media"); return; }
        downloadOwner = this; downloading = true;
        if (!OneGramDownloads.paused(account, missing)) OneGramDownloads.resume(account, missing);
        downloadProgress = new AlertDialog.Builder(fragment.getParentActivity()).setTitle("Download And Save")
                .setMessage("Downloading media. Open Downloads to pause or resume it.")
                .setPositiveButton("Downloads", (d,w) -> fragment.presentFragment(new org.telegram.ui.OneGramDownloadsActivity(account)))
                .setNegativeButton("Cancel", (d,w) -> stopDownload(true)).create();
        downloadProgress.setOnCancelListener(d -> stopDownload(true));
        fragment.showDialog(downloadProgress);
        downloadPoll = new Runnable() { public void run() {
            if (!downloading) return;
            if (UserConfig.getInstance(account).getClientUserId() != user || !UserConfig.getInstance(account).isClientActivated()
                    || OneGramDownloads.cancelled(account, missing)) { stopDownload(false); return; }
            if (OneGramDownloads.complete(account, missing)) {
                OneGramDownloads.markComplete(account, missing);
                downloading = false; downloadOwner = null; downloadProgress.dismiss(); save(tree); return;
            }
            recoverStoppedDownload(account, missing);
            long[] progress = ImageLoader.getInstance().getFileProgressSizes(OneGramDownloads.fileName(missing));
            String status = OneGramDownloads.loading(account, missing) ? "Downloading" : "Paused Or Stopped — Open Downloads To Resume";
            if (progress != null && progress[1] > 0) status += " · " + Math.min(100, progress[0] * 100 / progress[1]) + "%";
            downloadProgress.setMessage(status);
            AndroidUtilities.runOnUIThread(this, 500);
        }};
        AndroidUtilities.runOnUIThread(downloadPoll, 500);
    }
    private static void recoverStoppedDownload(int account, MessageObject missing) {
        if (!OneGramDownloads.pending(account, missing) && !OneGramDownloads.loading(account, missing)) {
            // Restore the paused inventory record after a native failure; no automatic network retry.
            OneGramDownloads.track(account, missing);
            OneGramDownloads.pause(account, missing);
        }
    }
    private void stopDownload(boolean cancel) {
        downloading = false; if (downloadOwner == this) downloadOwner = null;
        if (downloadPoll != null) AndroidUtilities.cancelRunOnUIThread(downloadPoll);
        if (cancel && pending != null) for (MessageObject m : pending) OneGramDownloads.cancel(account, m);
        pending = null; if (downloadProgress != null) downloadProgress.dismiss();
    }
    private void save(Uri tree) {
        if (pending == null || pending.isEmpty()) return;
        if (UserConfig.getInstance(account).getClientUserId() != user || !UserConfig.getInstance(account).isClientActivated()) { pending = null; notice("This Account Is Signed Out"); return; }
        final ArrayList<Item> items = new ArrayList<>();
        for (MessageObject message : pending) {
            if (OneGramDownloads.cancelled(account, message)) { pending = null; notice("Download And Save Cancelled"); return; }
            if (!allowed(account, message)) { pending = null; notice("This Media Cannot Be Saved"); return; }
            Item item = resolve(account, message);
            if (item == null) { awaitDownload(tree, message); return; }
            items.add(item);
        }
        pending = null;
        if (!ACTIVE.compareAndSet(false, true)) { notice("A Save Is Already In Progress"); return; }
        final int sourceAccount = account; final long sourceUser = user;
        AtomicBoolean cancelled = new AtomicBoolean();
        Activity activity = fragment.getParentActivity();
        if (activity == null) { ACTIVE.set(false); return; }
        AlertDialog progress = new AlertDialog.Builder(activity).setTitle("Save To Folder")
                .setMessage("Saving files…")
                .setNegativeButton("Cancel", (d, w) -> cancelled.set(true)).create();
        progress.setOnCancelListener(d -> cancelled.set(true));
        fragment.showDialog(progress);
        new Thread(() -> {
            int completed = 0; boolean cleanupFailed = false;
            try {
                ContentResolver resolver = context().getContentResolver();
                // Recover only our exact unconfirmed output after a previous process interruption.
                String incomplete = prefs().getString("incomplete", null);
                String incompleteTree = prefs().getString("incomplete_tree", null);
                if (incomplete != null) {
                    boolean removed;
                    try { removed = DocumentsContract.deleteDocument(resolver, Uri.parse(incomplete)); }
                    catch (FileNotFoundException missing) { removed = true; }
                    catch (Exception failure) { throw new IOException("Partial file remains", failure); }
                    if (!removed) throw new IOException("Partial file remains");
                    if (!prefs().edit().remove("incomplete").remove("incomplete_tree").commit()) throw new IOException("Recovery state unavailable");
                    if (incompleteTree != null && !incompleteTree.equals(tree.toString())) {
                        try { resolver.releasePersistableUriPermission(Uri.parse(incompleteTree), Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); } catch (Exception ignored) { }
                    }
                }
                Uri directory = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
                HashSet<String> names = new HashSet<>();
                Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
                try (Cursor cursor = resolver.query(children, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                    if (cursor == null) throw new IOException("Folder unavailable");
                    while (cursor.moveToNext()) names.add(cursor.getString(0));
                }
                for (Item item : items) {
                    if (UserConfig.getInstance(sourceAccount).getClientUserId() != sourceUser || !UserConfig.getInstance(sourceAccount).isClientActivated()) throw new IOException("Account unavailable");
                    String name = item.name;
                    if (names.contains(name)) {
                        int dot = name.lastIndexOf('.');
                        String suffix = "_" + UUID.randomUUID().toString().substring(0, 8);
                        name = dot > 0 ? name.substring(0, dot) + suffix + name.substring(dot) : name + suffix;
                    }
                    names.add(name);
                    final Uri[] created = new Uri[1];
                    OneGramExportIO.copy(item.file, item.size, item.mime, name, new OneGramExportIO.Target() {
                        public OutputStream create(String mime, String filename) throws Exception {
                            created[0] = DocumentsContract.createDocument(resolver, directory, mime, filename);
                            if (created[0] == null) throw new IOException("Unable to create file");
                            if (!prefs().edit().putString("incomplete", created[0].toString()).putString("incomplete_tree", tree.toString()).commit()) throw new IOException("Recovery state unavailable");
                            return resolver.openOutputStream(created[0], "w");
                        }
                        public void removeIncomplete() throws Exception {
                            if (created[0] != null) {
                                try {
                                    if (!DocumentsContract.deleteDocument(resolver, created[0])) throw new IOException();
                                    if (!prefs().edit().remove("incomplete").remove("incomplete_tree").commit()) throw new IOException();
                                } catch (Exception failure) { throw new IOException("Partial file remains", failure); }
                            }
                        }
                    }, () -> cancelled.get() || UserConfig.getInstance(sourceAccount).getClientUserId() != sourceUser || !UserConfig.getInstance(sourceAccount).isClientActivated());
                    if (!prefs().edit().remove("incomplete").remove("incomplete_tree").commit()) throw new IOException("Recovery state unavailable");
                    completed++;
                }
            } catch (Exception error) {
                // Do not log file paths, folder URIs or message contents.
                cleanupFailed = "Partial file remains".equals(error.getMessage());
            } finally {
                final int count = completed; final boolean partial = cleanupFailed;
                ACTIVE.set(false);
                AndroidUtilities.runOnUIThread(() -> {
                    progress.dismiss();
                    notice(count == items.size() ? "Saved " + count + (count == 1 ? " File" : " Files")
                            : "Saved " + count + " Of " + items.size() + (cancelled.get() ? " Files — Cancelled" : " Files — Check Folder Access And Free Space, Then Try Again")
                            + (partial ? ". Remove The Incomplete File From The Folder." : ""));
                });
            }
        }, "OneGramMediaExport").start();
    }
}
