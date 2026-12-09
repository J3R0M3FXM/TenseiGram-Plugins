package org.telegram.messenger;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.os.PersistableBundle;
import android.text.TextUtils;
import android.widget.Toast;
import org.telegram.tgnet.SerializedData;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Stories.recorder.DraftsController;
import org.telegram.ui.Stories.recorder.StoryEntry;
import java.io.*;
import java.text.DateFormat;
import java.util.*;

/** Explicit, device-local story queue. No Python timers or remote scheduling service. */
public final class TenseiStoryScheduler {
    public static volatile boolean enabled;
    public static final int MAX_JOBS = TenseiStoryQueuePolicy.MAX_JOBS;
    public static final long MAX_BYTES = TenseiStoryQueuePolicy.MAX_BYTES;
    public static final long MAX_FILE = TenseiStoryQueuePolicy.MAX_FILE;
    public static final long MAX_DELAY = TenseiStoryQueuePolicy.MAX_DELAY;
    private static final HashMap<Integer, org.telegram.ui.Stories.StoriesController.UploadingStory> active = new HashMap<>();
    private static final HashSet<Integer> running = new HashSet<>();
    private static final HashMap<Integer, Runnable> completions = new HashMap<>();
    private static File root() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "pluginlab_story_queue");
    }
    static File folder(int id) { return new File(root(), Integer.toString(id)); }
    static Properties read(int id) throws IOException {
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(new File(folder(id), "job"))) { p.load(in); }
        return p;
    }
    private static void write(int id, Properties p) throws IOException {
        File temp = new File(folder(id), "job.tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) { p.store(out, "Local Story Queue"); out.getFD().sync(); }
        if (!temp.renameTo(new File(folder(id), "job"))) throw new IOException("Cannot save queue");
    }
    private static long bytes(File f) {
        if (!f.isDirectory()) return f.length();
        long n = 0; File[] children = f.listFiles();
        if (children != null) for (File child : children) n += bytes(child);
        return n;
    }
    private static void remove(File f) {
        // This method is called only with our own queue directory or its children.
        File[] children = f.listFiles();
        if (children != null) for (File child : children) remove(child);
        f.delete();
    }
    private static File copy(File from, File to) throws IOException {
        if (from == null) return null;
        if (!from.isFile() || from.length() > MAX_FILE) throw new IOException("Each file must be under 30 MiB");
        long copied = 0;
        try (InputStream in = new FileInputStream(from); FileOutputStream out = new FileOutputStream(to)) {
            byte[] b = new byte[65536]; int n;
            while ((n = in.read(b)) != -1) {
                copied += n;
                if (copied > MAX_FILE) throw new IOException("File exceeds 30 MiB");
                out.write(b, 0, n);
            }
            out.getFD().sync();
        }
        return to;
    }
    private static void recoverQueue() {
        File[] dirs = root().listFiles(File::isDirectory);
        if (dirs == null) return;
        HashSet<Integer> pending = new HashSet<>();
        for (JobInfo job : scheduler().getAllPendingJobs()) pending.add(job.getId());
        for (File dir : dirs) {
            if (!new File(dir, "job").isFile()) { remove(dir); continue; }
            try {
                int id = Integer.parseInt(dir.getName()); Properties p = read(id);
                if ("Pending".equals(p.getProperty("state")) && !pending.contains(id))
                    schedule(id, Long.parseLong(p.getProperty("when")));
                else if ("Uploading".equals(p.getProperty("state")) && !pending.contains(id))
                    state(id, "Needs Review: Previous Upload Interrupted");
            } catch (Exception ignore) { /* Keep committed copies for review. */ }
        }
    }
    public static void setEnabled(boolean value) {
        enabled = value;
        if (value) Utilities.globalQueue.postRunnable(TenseiStoryScheduler::recoverQueue);
    }
    public static boolean supports(StoryEntry e) {
        return e != null && e.file != null && !e.isEdit && !e.isRepost && !e.isRepostMessage
            && !e.isShare && !e.isCollage() && e.botId == 0 && e.shareUserIds == null
            && TextUtils.isEmpty(e.audioPath) && e.audioDocument == null && e.round == null
            && e.paintFile == null && e.paintBlurFile == null && e.paintEntitiesFile == null
            && e.filterFile == null && e.filterState == null && e.backgroundFile == null
            && e.messageFile == null && e.messageVideoMaskFile == null
            && (e.mediaEntities == null || e.mediaEntities.isEmpty())
            && (e.stickers == null || e.stickers.isEmpty());
    }
    public static void offer(Activity activity, int account, StoryEntry entry, CharSequence caption,
                             boolean single, Runnable postNow, Runnable saved, Runnable closed) {
        TenseiStoryPromptFlow flow = new TenseiStoryPromptFlow(closed);
        AlertDialog prompt = new AlertDialog.Builder(activity).setTitle("Story Publication")
            .setMessage("Post now or choose a publication date and time on this phone. Android may delay background jobs.")
            .setPositiveButton("Schedule Publication", (d, w) -> {
                if (!single || !supports(entry)) {
                    flow.show(new AlertDialog.Builder(activity).setTitle("Story Cannot Be Scheduled")
                        .setMessage("Choose one plain photo or video, up to 60 seconds. Remove drawings, stickers, filters, music, collages, and reposts before scheduling. Your story remains in the editor.")
                        .setPositiveButton("Back to Story", null).create());
                    return;
                }
                chooseDate(activity, account, entry, caption, saved, flow);
            }).setNeutralButton("Post Now", (d, w) -> { flow.finish(); postNow.run(); })
            .setNegativeButton("Cancel", null).create();
        flow.show(prompt);
    }
    private static void chooseDate(Activity activity, int account, StoryEntry entry, CharSequence caption,
                                   Runnable saved, TenseiStoryPromptFlow flow) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.MINUTE, 5);
        DatePickerDialog date = new DatePickerDialog(activity, (picker, y, m, day) -> {
            c.set(y, m, day);
            TimePickerDialog time = new TimePickerDialog(activity, (pickerTime, h, min) -> {
                c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, min);
                c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
                long when = c.getTimeInMillis();
                if (!TenseiStoryQueuePolicy.validTime(when, System.currentTimeMillis())) {
                    flow.show(new AlertDialog.Builder(activity).setTitle("Choose a Future Time")
                        .setMessage("Choose a time between one minute and seven days from now.")
                        .setPositiveButton("Choose Another Time", (invalid, which) -> chooseDate(activity, account, entry, caption, saved, flow))
                        .setNegativeButton("Cancel", null).create());
                    return;
                }
                String peer = entry.peer == null ? "Your Profile" : "the selected story profile or channel";
                flow.show(new AlertDialog.Builder(activity).setTitle("Confirm Scheduled Story")
                    .setMessage("Publish to " + peer + " at " + DateFormat.getDateTimeInstance().format(new Date(when)) + " using the privacy settings selected in the editor? A private copy will be kept until you remove it or publication succeeds. Network and battery restrictions can delay publication.")
                    .setPositiveButton("Schedule", (confirm, which) -> enqueue(activity, account, entry, caption, when, saved))
                    .setNegativeButton("Cancel", null).create());
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(activity));
            time.setTitle("Choose Publication Time");
            flow.show(time);
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        date.setTitle("Choose Publication Date");
        date.getDatePicker().setMinDate(System.currentTimeMillis());
        date.getDatePicker().setMaxDate(System.currentTimeMillis() + MAX_DELAY);
        flow.show(date);
    }
    private static void alert(Activity a, String text) {
        if (!a.isFinishing()) {
            AlertDialog dialog = new AlertDialog.Builder(a).setTitle("Story Scheduler").setMessage(text).setPositiveButton("OK", null).create();
            dialog.getWindow().setType(android.view.WindowManager.LayoutParams.LAST_APPLICATION_WINDOW);
            dialog.show();
        }
    }
    private static void enqueue(Activity a, int account, StoryEntry original, CharSequence caption, long when, Runnable saved) {
        // Freeze serializable fields on UI thread without StoryEntry.copy(), which can copy a large file synchronously.
        CharSequence old = original.caption;
        original.caption = caption;
        DraftsController.StoryDraft draft = new DraftsController.StoryDraft(original);
        original.caption = old;
        long owner = UserConfig.getInstance(account).getClientUserId();
        if (owner == 0) { alert(a, "Sign in before scheduling."); return; }
        boolean screenshots = original.allowScreenshots, pinned = original.pinned;
        String albums = original.albums == null ? "" : TextUtils.join(",", original.albums);
        AlertDialog progress = new AlertDialog(a, AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCanCancel(false);
        progress.getWindow().setType(android.view.WindowManager.LayoutParams.LAST_APPLICATION_WINDOW);
        progress.show();
        Utilities.globalQueue.postRunnable(() -> {
            int id = 0;
            try {
                root().mkdirs();
                recoverQueue();
                File[] jobs = root().listFiles(File::isDirectory);
                if (jobs != null && jobs.length >= MAX_JOBS) throw new IOException("Queue limit: three stories. Remove a queued story first.");
                long size = bytes(root());
                long needed = original.file.length() + (original.uploadThumbFile == null ? 0 : original.uploadThumbFile.length())
                    + (original.draftThumbFile == null ? 0 : original.draftThumbFile.length()) + 1024 * 1024;
                if (!TenseiStoryQueuePolicy.hasRoom(jobs == null ? 0 : jobs.length, size, needed, root().getUsableSpace()))
                    throw new IOException("Queue limit: 96 MiB, with at least 256 MiB free storage reserved.");
                do { id = 0x510000 + Utilities.random.nextInt(0x100000); } while (folder(id).exists());
                File dir = folder(id); if (!dir.mkdirs()) throw new IOException("Cannot create queue directory");
                File main = copy(original.file, new File(dir, original.isVideo ? "source.mp4" : "source.jpg"));
                draft.file = main.getAbsolutePath(); draft.fileDeletable = false;
                File thumb = copy(original.uploadThumbFile, new File(dir, "thumb.jpg"));
                File small = copy(original.draftThumbFile, new File(dir, "small.jpg"));
                draft.fullThumb = thumb == null ? "" : thumb.getAbsolutePath();
                draft.thumb = small == null ? "" : small.getAbsolutePath();
                SerializedData stream = new SerializedData(); draft.toStream(stream);
                try (FileOutputStream out = new FileOutputStream(new File(dir, "draft"))) { out.write(stream.toByteArray()); out.getFD().sync(); }
                stream.cleanup();
                if (bytes(root()) > MAX_BYTES) throw new IOException("Queue exceeds 96 MiB");
                Properties p = new Properties();
                p.setProperty("owner", Long.toString(owner)); p.setProperty("when", Long.toString(when));
                long random; do { random = Utilities.random.nextLong(); } while (random == 0);
                p.setProperty("random", Long.toString(random)); p.setProperty("state", "Pending");
                p.setProperty("albums", albums);
                p.setProperty("screenshots", Boolean.toString(screenshots)); p.setProperty("pinned", Boolean.toString(pinned));
                write(id, p); schedule(id, when);
                AndroidUtilities.runOnUIThread(() -> { progress.dismiss(); saved.run(); Toast.makeText(a, "Story Scheduled", Toast.LENGTH_LONG).show(); });
            } catch (Exception ex) {
                if (id != 0) { scheduler().cancel(id); remove(folder(id)); }
                final String message = ex instanceof IOException ? ex.getMessage() : "Could not save this story. The editor has been kept open.";
                AndroidUtilities.runOnUIThread(() -> { progress.dismiss(); alert(a, message); });
            }
        });
    }
    private static JobScheduler scheduler() {
        return (JobScheduler) ApplicationLoader.applicationContext.getSystemService(Context.JOB_SCHEDULER_SERVICE);
    }
    private static void schedule(int id, long when) throws IOException {
        PersistableBundle extra = new PersistableBundle(); extra.putInt("queue_id", id);
        JobInfo job = new JobInfo.Builder(id, new ComponentName(ApplicationLoader.applicationContext, TenseiStoryJobService.class))
            .setExtras(extra).setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(Math.max(0, when - System.currentTimeMillis())).build();
        if (scheduler().schedule(job) != JobScheduler.RESULT_SUCCESS) throw new IOException("Android rejected the background job");
    }
    static void start(int id, Runnable done) {
        running.add(id);
        Utilities.globalQueue.postRunnable(() -> {
            try {
                Properties p = read(id);
                if (!"Pending".equals(p.getProperty("state"))) {
                    if ("Uploading".equals(p.getProperty("state"))) state(id, "Needs Review: Previous Upload Interrupted");
                    AndroidUtilities.runOnUIThread(done); return;
                }
                long when = Long.parseLong(p.getProperty("when"));
                if (when > System.currentTimeMillis()) { schedule(id, when); AndroidUtilities.runOnUIThread(done); return; }
                if (System.currentTimeMillis() - when > 86400000) throw new IOException("Expired: More Than 24 Hours Late");
                long owner = Long.parseLong(p.getProperty("owner")); int account = -1;
                for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++)
                    if (owner != 0 && UserConfig.getInstance(i).getClientUserId() == owner && UserConfig.getInstance(i).isClientActivated()) { account = i; break; }
                if (account < 0 || !TenseiStoryQueuePolicy.mayPublish(p.getProperty("state"), owner,
                        UserConfig.getInstance(account).getClientUserId(), when, System.currentTimeMillis()))
                    throw new IOException("Paused: Account Signed Out or Schedule Invalid");
                File payload = new File(folder(id), "draft");
                if (payload.length() > 2 * 1024 * 1024) throw new IOException("Invalid Queue Entry");
                byte[] data = readBytes(payload);
                SerializedData stream = new SerializedData(data);
                StoryEntry entry = new DraftsController.StoryDraft(stream, true).toEntry(account); stream.cleanup();
                entry.isDraft = false; entry.isError = false;
                entry.allowScreenshots = Boolean.parseBoolean(p.getProperty("screenshots"));
                entry.pinned = Boolean.parseBoolean(p.getProperty("pinned"));
                String albums = p.getProperty("albums", "");
                if (!albums.isEmpty()) {
                    entry.albums = new HashSet<>();
                    for (String album : albums.split(",")) entry.albums.add(Integer.parseInt(album));
                }
                entry.privacy = new org.telegram.ui.Stories.recorder.StoryPrivacyBottomSheet.StoryPrivacy(entry.privacyRules);
                // Uploader may rename its input. Keep the durable queued source untouched.
                File temporary = StoryEntry.makeCacheFile(account, entry.isVideo);
                entry.file = copy(entry.file, temporary); entry.fileDeletable = true;
                entry.uploadThumbFile = copy(entry.uploadThumbFile, StoryEntry.makeCacheFile(account, false));
                entry.draftThumbFile = copy(entry.draftThumbFile, StoryEntry.makeCacheFile(account, false));
                entry.tenseiScheduleId = id; entry.tenseiScheduleOwner = owner; entry.tenseiScheduleRandomId = Long.parseLong(p.getProperty("random"));
                p.setProperty("state", "Uploading"); write(id, p);
                final int selected = account;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!running.contains(id)) {
                        entry.file.delete();
                        Utilities.globalQueue.postRunnable(() -> state(id, "Needs Review: Background Job Interrupted"));
                        return;
                    }
                    if (UserConfig.getInstance(selected).getClientUserId() != owner) {
                        entry.destroy(false);
                        Utilities.globalQueue.postRunnable(() -> state(id, "Paused: Account Changed"));
                        done.run();
                        return;
                    }
                    completions.put(id, done);
                    try {
                        org.telegram.ui.Stories.StoriesController.UploadingStory upload = MessagesController.getInstance(selected).getStoriesController().uploadScheduledStory(entry);
                        active.put(id, upload);
                    } catch (Throwable ex) { complete(entry, false); }
                });
            } catch (Exception ex) {
                state(id, ex instanceof IOException ? ex.getMessage() : "Needs Review");
                AndroidUtilities.runOnUIThread(done);
            }
        });
    }
    private static byte[] readBytes(File file) throws IOException {
        try (InputStream in = new FileInputStream(file); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) != -1) { if (out.size() + n > 2 * 1024 * 1024) throw new IOException("Invalid Queue Entry"); out.write(b, 0, n); }
            return out.toByteArray();
        }
    }
    private static void state(int id, String value) {
        try { Properties p = read(id); p.setProperty("state", value); write(id, p); } catch (Exception ignore) {}
    }
    public static void complete(StoryEntry entry, boolean success) {
        if (entry.tenseiScheduleId == 0) return;
        int id = entry.tenseiScheduleId; entry.tenseiScheduleId = 0;
        active.remove(id);
        running.remove(id);
        Runnable done = completions.remove(id);
        Utilities.globalQueue.postRunnable(() -> {
            if (success) remove(folder(id)); else state(id, "Needs Review: Check Your Stories Before Retrying");
            if (done != null) AndroidUtilities.runOnUIThread(done);
        });
    }
    static void stop(int id) {
        running.remove(id);
        org.telegram.ui.Stories.StoriesController.UploadingStory upload = active.remove(id);
        completions.remove(id);
        if (upload != null) upload.cancel();
        Utilities.globalQueue.postRunnable(() -> state(id, "Needs Review: Background Job Interrupted"));
    }
    public static void showQueue(Activity activity) {
        Utilities.globalQueue.postRunnable(() -> {
            recoverQueue();
            ArrayList<Integer> ids = new ArrayList<>(); ArrayList<CharSequence> labels = new ArrayList<>();
            File[] dirs = root().listFiles(File::isDirectory);
            if (dirs != null) for (File dir : dirs) {
                try {
                    int id = Integer.parseInt(dir.getName()); Properties p = read(id);
                    long owner = Long.parseLong(p.getProperty("owner"));
                    // Show only the selected account's private queue.
                    if (owner != UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId()) continue;
                    ids.add(id);
                    labels.add(DateFormat.getDateTimeInstance().format(new Date(Long.parseLong(p.getProperty("when")))) + "\n" + p.getProperty("state"));
                } catch (Exception ignore) {}
            }
            AndroidUtilities.runOnUIThread(() -> {
                if (ids.isEmpty()) { alert(activity, "No Scheduled Stories for This Account. Queue limit: three stories and 96 MiB across all accounts. Force-stopping the app blocks background work until it is opened again."); return; }
                new AlertDialog.Builder(activity).setTitle("Scheduled Stories")
                    .setItems(labels.toArray(new CharSequence[0]), (d, index) -> {
                        int id = ids.get(index);
                        new AlertDialog.Builder(activity).setTitle("Remove Scheduled Story?")
                            .setMessage("This removes the private queue copy. If uploading already started, check your published stories too.")
                            .setPositiveButton("Remove", (confirm, which) -> {
                                scheduler().cancel(id); stop(id);
                                Utilities.globalQueue.postRunnable(() -> remove(folder(id)));
                            }).setNegativeButton("Keep", null).show();
                    }).setNegativeButton("Close", null).show();
            });
        });
    }
}
