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
import java.io.*;
import java.text.DateFormat;
import java.util.*;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stories;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Stories.recorder.DraftsController;
import org.telegram.ui.Stories.recorder.StoryEntry;

/** Explicit, device-local story queue. No Python timers or remote scheduling service. */
public final class TenseiStoryScheduler {
  public static volatile boolean enabled;
  public static final int MAX_JOBS = TenseiStoryQueuePolicy.MAX_JOBS;
  public static final long MAX_BYTES = TenseiStoryQueuePolicy.MAX_BYTES;
  public static final long MAX_FILE = TenseiStoryQueuePolicy.MAX_FILE;
  public static final long MAX_DELAY = TenseiStoryQueuePolicy.MAX_DELAY;
  private static final HashMap<Integer, org.telegram.ui.Stories.StoriesController.UploadingStory>
      active = new HashMap<>();
  private static final Set<Integer> running = Collections.synchronizedSet(new HashSet<>());
  private static final java.util.HashMap<Integer, Runnable> foregroundTimers =
      new java.util.HashMap<>();

  public static void onAppForeground() {
    Utilities.globalQueue.postRunnable(TenseiStoryScheduler::recoverQueue);
  }

  private static void armForeground(int id, long when) {
    AndroidUtilities.runOnUIThread(
        () -> {
          Runnable old = foregroundTimers.remove(id);
          if (old != null) AndroidUtilities.cancelRunOnUIThread(old);
          Runnable timer =
              new Runnable() {
                public void run() {
                  foregroundTimers.remove(id);
                  if (ApplicationLoader.mainInterfacePaused) return;
                  if (isBusy()) {
                    foregroundTimers.put(id, this);
                    AndroidUtilities.runOnUIThread(this, 1000);
                    return;
                  }
                  start(id, () -> {});
                }
              };
          foregroundTimers.put(id, timer);
          AndroidUtilities.runOnUIThread(timer, Math.max(0, when - System.currentTimeMillis()));
        });
  }

  private static final HashMap<Integer, Runnable> completions = new HashMap<>();

  private static File root() {
    return new File(ApplicationLoader.applicationContext.getFilesDir(), "pluginlab_story_queue");
  }

  private static File historyFile() {
    return new File(ApplicationLoader.applicationContext.getFilesDir(), "pluginlab_story_history");
  }

  private static long number(Properties p, String key) {
    return Long.parseLong(p.getProperty(key, "0"));
  }

  private static String targetList(ArrayList<Long> targets) {
    if (targets == null || targets.isEmpty()) return "";
    ArrayList<String> values = new ArrayList<>();
    HashSet<Long> seen = new HashSet<>();
    for (Long target : targets) {
      if (target != null && target < 0 && DialogObject.isChatDialog(target) && seen.add(target)) {
        values.add(Long.toString(target));
      }
    }
    return TextUtils.join(",", values);
  }

  private static ArrayList<Long> parseTargets(String raw) {
    ArrayList<Long> targets = new ArrayList<>();
    if (TextUtils.isEmpty(raw)) return targets;
    HashSet<Long> seen = new HashSet<>();
    for (String value : raw.split(",")) {
      try {
        long target = Long.parseLong(value.trim());
        if (target < 0 && DialogObject.isChatDialog(target) && seen.add(target))
          targets.add(target);
      } catch (Exception ignore) {
      }
    }
    return targets;
  }

  private static void log(Properties p) throws IOException {
    TenseiStoryHistory.Record r = new TenseiStoryHistory.Record();
    r.key = number(p, "random");
    r.owner = number(p, "owner");
    r.target = number(p, "target");
    r.scheduled = number(p, "when");
    r.started = number(p, "started");
    r.posted = number(p, "posted");
    r.confirmed = number(p, "confirmed");
    r.storyId = (int) number(p, "story_id");
    r.updated = System.currentTimeMillis();
    r.status = p.getProperty("state", "Unknown");
    r.detail = p.getProperty("detail", "");
    TenseiStoryHistory.upsert(historyFile(), r);
  }

  public static boolean isBusy() {
    return !running.isEmpty();
  }

  public static boolean isRunning(int id) {
    return running.contains(id);
  }

  static File folder(int id) {
    return new File(root(), Integer.toString(id));
  }

  static Properties read(int id) throws IOException {
    Properties p = new Properties();
    try (InputStream in = new FileInputStream(new File(folder(id), "job"))) {
      p.load(in);
    }
    return p;
  }

  private static void write(int id, Properties p) throws IOException {
    File temp = new File(folder(id), "job.tmp");
    try (FileOutputStream out = new FileOutputStream(temp)) {
      p.store(out, "Local Story Queue");
      out.getFD().sync();
    }
    if (!temp.renameTo(new File(folder(id), "job"))) throw new IOException("Cannot save queue");
  }

  private static long bytes(File f) {
    if (!f.isDirectory()) return f.length();
    long n = 0;
    File[] children = f.listFiles();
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
    if (!from.isFile() || from.length() > MAX_FILE)
      throw new IOException("Each file must be under 30 MiB");
    long copied = 0;
    try (InputStream in = new FileInputStream(from);
        FileOutputStream out = new FileOutputStream(to)) {
      byte[] b = new byte[65536];
      int n;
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
      if (!new File(dir, "job").isFile()) {
        remove(dir);
        continue;
      }
      try {
        int id = Integer.parseInt(dir.getName());
        Properties p = read(id);
        if ("Published".equals(p.getProperty("state"))
            || "Cancelled".equals(p.getProperty("state"))) {
          log(p);
          scheduler().cancel(id);
          remove(dir);
          continue;
        }
        if ("Pending".equals(p.getProperty("state"))) {
          long when = Long.parseLong(p.getProperty("when"));
          if (!pending.contains(id)) schedule(id, when);
          else armForeground(id, when);
        } else if ("Uploading".equals(p.getProperty("state"))
            && !pending.contains(id)
            && !running.contains(id)) state(id, "Needs Review: Previous Upload Interrupted");
      } catch (Exception ignore) {
        /* Keep committed copies for review. */
      }
    }
  }

  public static void setEnabled(boolean value) {
    enabled = value;
    if (value) Utilities.globalQueue.postRunnable(TenseiStoryScheduler::recoverQueue);
  }

  public static boolean supports(StoryEntry e) {
    return e != null
        && e.file != null
        && !e.isEdit
        && !e.isRepost
        && !e.isRepostMessage
        && !e.isShare
        && !e.isCollage()
        && e.botId == 0
        && e.shareUserIds == null
        && TextUtils.isEmpty(e.audioPath)
        && e.audioDocument == null
        && e.round == null
        && e.paintFile == null
        && e.paintBlurFile == null
        && e.paintEntitiesFile == null
        && e.filterFile == null
        && e.filterState == null
        && e.backgroundFile == null
        && e.messageFile == null
        && e.messageVideoMaskFile == null
        && (e.mediaEntities == null || e.mediaEntities.isEmpty())
        && (e.stickers == null || e.stickers.isEmpty());
  }

  public static void offer(
      Activity activity,
      int account,
      StoryEntry entry,
      CharSequence caption,
      boolean single,
      Runnable postNow,
      Runnable saved,
      Runnable closed) {
    TenseiStoryPromptFlow flow = new TenseiStoryPromptFlow(closed);
    AlertDialog prompt =
        new AlertDialog.Builder(activity)
            .setTitle("Story Publication")
            .setMessage(
                "Post now or choose a publication date and time on this phone. Android may delay"
                    + " background jobs.")
            .setPositiveButton(
                "Schedule Publication",
                (d, w) -> {
                  if (!single || !supports(entry)) {
                    flow.show(
                        new AlertDialog.Builder(activity)
                            .setTitle("Story Cannot Be Scheduled")
                            .setMessage(
                                "Choose one plain photo or video, up to 60 seconds. Remove"
                                    + " drawings, stickers, filters, music, collages, and reposts"
                                    + " before scheduling. Your story remains in the editor.")
                            .setPositiveButton("Back to Story", null)
                            .create());
                    return;
                  }
                  if (entry.tenseiCrossPost) {
                    flow.show(
                        TenseiStoryCrossPoster.createTargetPicker(
                            activity,
                            account,
                            targets ->
                                chooseDate(
                                    activity, account, entry, caption, targets, saved, flow)));
                  } else {
                    chooseDate(activity, account, entry, caption, new ArrayList<>(), saved, flow);
                  }
                })
            .setNeutralButton(
                "Post Now",
                (d, w) -> {
                  flow.finish();
                  postNow.run();
                })
            .setNegativeButton("Cancel", null)
            .create();
    flow.show(prompt);
  }

  private static void chooseDate(
      Activity activity,
      int account,
      StoryEntry entry,
      CharSequence caption,
      ArrayList<Long> crossPostTargets,
      Runnable saved,
      TenseiStoryPromptFlow flow) {
    Calendar c = Calendar.getInstance();
    c.add(Calendar.MINUTE, 5);
    DatePickerDialog date =
        new DatePickerDialog(
            activity,
            (picker, y, m, day) -> {
              c.set(y, m, day);
              TimePickerDialog time =
                  new TimePickerDialog(
                      activity,
                      (pickerTime, h, min) -> {
                        c.set(Calendar.HOUR_OF_DAY, h);
                        c.set(Calendar.MINUTE, min);
                        c.set(Calendar.SECOND, 0);
                        c.set(Calendar.MILLISECOND, 0);
                        long when = c.getTimeInMillis();
                        if (!TenseiStoryQueuePolicy.validTime(when, System.currentTimeMillis())) {
                          flow.show(
                              new AlertDialog.Builder(activity)
                                  .setTitle("Choose a Future Time")
                                  .setMessage(
                                      "Choose a time between one minute and seven days from now.")
                                  .setPositiveButton(
                                      "Choose Another Time",
                                      (invalid, which) ->
                                          chooseDate(
                                              activity,
                                              account,
                                              entry,
                                              caption,
                                              crossPostTargets,
                                              saved,
                                              flow))
                                  .setNegativeButton("Cancel", null)
                                  .create());
                          return;
                        }
                        String peer =
                            entry.tenseiCrossPost
                                ? "Your Profile"
                                : (entry.peer == null
                                    ? "Your Profile"
                                    : "the selected story profile or channel");
                        String targets =
                            crossPostTargets == null || crossPostTargets.isEmpty()
                                ? ""
                                : " Then send the photo or video to "
                                    + crossPostTargets.size()
                                    + " selected groups or channels.";
                        if (entry.tenseiCrossPostX)
                          targets +=
                              " An X draft will be prepared; open X to review and tap Post"
                                  + " yourself.";
                        flow.show(
                            new AlertDialog.Builder(activity)
                                .setTitle("Confirm Scheduled Story")
                                .setMessage(
                                    "Publish to "
                                        + peer
                                        + " at "
                                        + DateFormat.getDateTimeInstance().format(new Date(when))
                                        + " using the privacy settings selected in the editor?"
                                        + targets
                                        + " A private copy will be kept until you remove it or"
                                        + " publication succeeds. Network and battery restrictions"
                                        + " can delay publication.")
                                .setPositiveButton(
                                    "Schedule",
                                    (confirm, which) -> {
                                      // Release StoryRecorder's prompt guard before the
                                      // asynchronous queue write.
                                      // This prevents the dismissed confirmation from reopening the
                                      // audience step.
                                      flow.finish();
                                      enqueue(
                                          activity,
                                          account,
                                          entry,
                                          caption,
                                          when,
                                          crossPostTargets,
                                          saved);
                                    })
                                .setNegativeButton("Cancel", null)
                                .create());
                      },
                      c.get(Calendar.HOUR_OF_DAY),
                      c.get(Calendar.MINUTE),
                      android.text.format.DateFormat.is24HourFormat(activity));
              time.setTitle("Choose Publication Time");
              flow.show(time);
            },
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH),
            c.get(Calendar.DAY_OF_MONTH));
    date.setTitle("Choose Publication Date");
    date.getDatePicker().setMinDate(System.currentTimeMillis());
    date.getDatePicker().setMaxDate(System.currentTimeMillis() + MAX_DELAY);
    flow.show(date);
  }

  private static void alert(Activity a, String text) {
    if (!a.isFinishing()) {
      AlertDialog dialog =
          new AlertDialog.Builder(a)
              .setTitle("Story Scheduler")
              .setMessage(text)
              .setPositiveButton("OK", null)
              .create();
      dialog.getWindow().setType(android.view.WindowManager.LayoutParams.LAST_APPLICATION_WINDOW);
      dialog.show();
    }
  }

  public static void enqueueComposer(
      Activity activity,
      int account,
      StoryEntry entry,
      CharSequence caption,
      long when,
      Runnable saved,
      Runnable failed) {
    if (!supports(entry) || !TenseiStoryQueuePolicy.validTime(when, System.currentTimeMillis())) {
      alert(activity, "Choose supported media and a future story publication time.");
      failed.run();
      return;
    }
    enqueue(activity, account, entry, caption, when, new ArrayList<>(), saved, failed);
  }

  private static void enqueue(
      Activity a,
      int account,
      StoryEntry original,
      CharSequence caption,
      long when,
      ArrayList<Long> crossPostTargets,
      Runnable saved) {
    enqueue(a, account, original, caption, when, crossPostTargets, saved, () -> {});
  }

  private static void enqueue(
      Activity a,
      int account,
      StoryEntry original,
      CharSequence caption,
      long when,
      ArrayList<Long> crossPostTargets,
      Runnable saved,
      Runnable failed) {
    // Freeze serializable fields on UI thread without StoryEntry.copy(), which can copy a large
    // file synchronously.
    CharSequence old = original.caption;
    original.caption = caption;
    DraftsController.StoryDraft draft = new DraftsController.StoryDraft(original);
    original.caption = old;
    long owner = UserConfig.getInstance(account).getClientUserId();
    ArrayList<Long> targets =
        crossPostTargets == null ? new ArrayList<>() : new ArrayList<>(crossPostTargets);
    long target =
        original.tenseiCrossPost
                || original.peer == null
                || original.peer instanceof TLRPC.TL_inputPeerSelf
            ? owner
            : DialogObject.getPeerDialogId(original.peer);
    if (owner == 0) {
      alert(a, "Sign in before scheduling.");
      failed.run();
      return;
    }
    boolean screenshots = original.allowScreenshots, pinned = original.pinned;
    String albums = original.albums == null ? "" : TextUtils.join(",", original.albums);
    AlertDialog progress = new AlertDialog(a, AlertDialog.ALERT_TYPE_SPINNER);
    progress.setCanCancel(false);
    progress.getWindow().setType(android.view.WindowManager.LayoutParams.LAST_APPLICATION_WINDOW);
    progress.show();
    Utilities.globalQueue.postRunnable(
        () -> {
          int id = 0;
          try {
            root().mkdirs();
            recoverQueue();
            File[] jobs = root().listFiles(File::isDirectory);
            if (jobs != null && jobs.length >= MAX_JOBS)
              throw new IOException("Queue limit: 15 stories. Remove a queued story first.");
            long size = bytes(root());
            long needed =
                original.file.length()
                    + (original.uploadThumbFile == null ? 0 : original.uploadThumbFile.length())
                    + (original.draftThumbFile == null ? 0 : original.draftThumbFile.length())
                    + 1024 * 1024;
            if (!TenseiStoryQueuePolicy.hasRoom(
                jobs == null ? 0 : jobs.length, size, needed, root().getUsableSpace()))
              throw new IOException(
                  "Queue limit: 512 MiB, with at least 512 MiB free storage reserved.");
            do {
              id = 0x510000 + Utilities.random.nextInt(0x100000);
            } while (folder(id).exists());
            File dir = folder(id);
            if (!dir.mkdirs()) throw new IOException("Cannot create queue directory");
            File main =
                copy(original.file, new File(dir, original.isVideo ? "source.mp4" : "source.jpg"));
            draft.file = main.getAbsolutePath();
            draft.fileDeletable = false;
            File thumb = copy(original.uploadThumbFile, new File(dir, "thumb.jpg"));
            File small = copy(original.draftThumbFile, new File(dir, "small.jpg"));
            draft.fullThumb = thumb == null ? "" : thumb.getAbsolutePath();
            draft.thumb = small == null ? "" : small.getAbsolutePath();
            SerializedData stream = new SerializedData();
            draft.toStream(stream);
            try (FileOutputStream out = new FileOutputStream(new File(dir, "draft"))) {
              out.write(stream.toByteArray());
              out.getFD().sync();
            }
            stream.cleanup();
            if (bytes(root()) > MAX_BYTES) throw new IOException("Queue exceeds 512 MiB");
            Properties p = new Properties();
            p.setProperty("owner", Long.toString(owner));
            p.setProperty("when", Long.toString(when));
            long random;
            do {
              random = Utilities.random.nextLong();
            } while (random == 0);
            p.setProperty("target", Long.toString(target));
            p.setProperty("random", Long.toString(random));
            p.setProperty("state", "Pending");
            p.setProperty("albums", albums);
            p.setProperty(
                "cross_post", Boolean.toString(original.tenseiCrossPost && !targets.isEmpty()));
            p.setProperty("cross_post_x", Boolean.toString(original.tenseiCrossPostX));
            p.setProperty("cross_targets", targetList(targets));
            p.setProperty("screenshots", Boolean.toString(screenshots));
            p.setProperty("pinned", Boolean.toString(pinned));
            write(id, p);
            schedule(id, when);
            log(p);
            AndroidUtilities.runOnUIThread(
                () -> {
                  progress.dismiss();
                  saved.run();
                  Toast.makeText(a, "Story Scheduled", Toast.LENGTH_LONG).show();
                });
          } catch (Exception ex) {
            if (id != 0) {
              scheduler().cancel(id);
              remove(folder(id));
            }
            final String message =
                ex instanceof IOException
                    ? ex.getMessage()
                    : "Could not save this story. The editor has been kept open.";
            AndroidUtilities.runOnUIThread(
                () -> {
                  progress.dismiss();
                  alert(a, message);
                  failed.run();
                });
          }
        });
  }

  private static JobScheduler scheduler() {
    return (JobScheduler)
        ApplicationLoader.applicationContext.getSystemService(Context.JOB_SCHEDULER_SERVICE);
  }

  private static void schedule(int id, long when) throws IOException {
    PersistableBundle extra = new PersistableBundle();
    extra.putInt("queue_id", id);
    JobInfo job =
        new JobInfo.Builder(
                id,
                new ComponentName(
                    ApplicationLoader.applicationContext, TenseiStoryJobService.class))
            .setBackoffCriteria(30000, JobInfo.BACKOFF_POLICY_LINEAR)
            .setExtras(extra)
            .setPersisted(true)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setMinimumLatency(Math.max(0, when - System.currentTimeMillis()))
            .build();
    if (scheduler().schedule(job) != JobScheduler.RESULT_SUCCESS)
      throw new IOException("Android rejected the background job");
    armForeground(id, when);
  }

  static void start(int id, Runnable callback) {
    if (!running.add(id)) {
      callback.run();
      return;
    }
    Runnable done =
        () -> {
          running.remove(id);
          callback.run();
        };
    Utilities.globalQueue.postRunnable(
        () -> {
          try {
            Properties p = read(id);
            if (!"Pending".equals(p.getProperty("state"))) {
              if ("Uploading".equals(p.getProperty("state")))
                state(id, "Needs Review: Previous Upload Interrupted");
              AndroidUtilities.runOnUIThread(done);
              return;
            }
            long when = Long.parseLong(p.getProperty("when"));
            if (when > System.currentTimeMillis()) {
              schedule(id, when);
              AndroidUtilities.runOnUIThread(done);
              return;
            }
            if (System.currentTimeMillis() - when > 86400000)
              throw new IOException("Expired: More Than 24 Hours Late");
            long owner = Long.parseLong(p.getProperty("owner"));
            int account = -1;
            for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++)
              if (owner != 0
                  && UserConfig.getInstance(i).getClientUserId() == owner
                  && UserConfig.getInstance(i).isClientActivated()) {
                account = i;
                break;
              }
            if (account < 0
                || !TenseiStoryQueuePolicy.mayPublish(
                    p.getProperty("state"),
                    owner,
                    UserConfig.getInstance(account).getClientUserId(),
                    when,
                    System.currentTimeMillis()))
              throw new IOException("Paused: Account Signed Out or Schedule Invalid");
            File payload = new File(folder(id), "draft");
            if (payload.length() > 2 * 1024 * 1024) throw new IOException("Invalid Queue Entry");
            byte[] data = readBytes(payload);
            SerializedData stream = new SerializedData(data);
            StoryEntry entry = new DraftsController.StoryDraft(stream, true).toEntry(account);
            stream.cleanup();
            entry.isDraft = false;
            entry.isError = false;
            entry.allowScreenshots = Boolean.parseBoolean(p.getProperty("screenshots"));
            entry.pinned = Boolean.parseBoolean(p.getProperty("pinned"));
            String albums = p.getProperty("albums", "");
            if (!albums.isEmpty()) {
              entry.albums = new HashSet<>();
              for (String album : albums.split(",")) entry.albums.add(Integer.parseInt(album));
            }
            entry.privacy =
                new org.telegram.ui.Stories.recorder.StoryPrivacyBottomSheet.StoryPrivacy(
                    entry.privacyRules);
            // Uploader may rename its input. Keep the durable queued source untouched.
            File temporary = StoryEntry.makeCacheFile(account, entry.isVideo);
            entry.file = copy(entry.file, temporary);
            entry.fileDeletable = true;
            entry.uploadThumbFile =
                copy(entry.uploadThumbFile, StoryEntry.makeCacheFile(account, false));
            entry.draftThumbFile =
                copy(entry.draftThumbFile, StoryEntry.makeCacheFile(account, false));
            entry.tenseiScheduleId = id;
            entry.tenseiScheduleOwner = owner;
            entry.tenseiScheduleRandomId = Long.parseLong(p.getProperty("random"));
            entry.tenseiCrossPost = Boolean.parseBoolean(p.getProperty("cross_post", "false"));
            entry.tenseiCrossPostX = Boolean.parseBoolean(p.getProperty("cross_post_x", "false"));
            entry.tenseiCrossPostTargets = parseTargets(p.getProperty("cross_targets", ""));
            if (entry.tenseiCrossPost) {
              entry.peer = new TLRPC.TL_inputPeerSelf();
            }
            p.setProperty("state", "Uploading");
            p.setProperty("started", Long.toString(System.currentTimeMillis()));
            p.setProperty(
                "target",
                Long.toString(
                    entry.peer == null || entry.peer instanceof TLRPC.TL_inputPeerSelf
                        ? owner
                        : DialogObject.getPeerDialogId(entry.peer)));
            write(id, p);
            log(p);
            final int selected = account;
            AndroidUtilities.runOnUIThread(
                () -> {
                  if (!running.contains(id)) {
                    entry.file.delete();
                    Utilities.globalQueue.postRunnable(
                        () -> state(id, "Needs Review: Background Job Interrupted"));
                    done.run();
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
                    org.telegram.ui.Stories.StoriesController.UploadingStory upload =
                        MessagesController.getInstance(selected)
                            .getStoriesController()
                            .uploadScheduledStory(entry);
                    active.put(id, upload);
                  } catch (Throwable ex) {
                    complete(entry, false);
                  }
                });
          } catch (Exception ex) {
            state(id, ex instanceof IOException ? ex.getMessage() : "Needs Review");
            AndroidUtilities.runOnUIThread(done);
          }
        });
  }

  private static byte[] readBytes(File file) throws IOException {
    try (InputStream in = new FileInputStream(file);
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] b = new byte[8192];
      int n;
      while ((n = in.read(b)) != -1) {
        if (out.size() + n > 2 * 1024 * 1024) throw new IOException("Invalid Queue Entry");
        out.write(b, 0, n);
      }
      return out.toByteArray();
    }
  }

  private static void state(int id, String value) {
    try {
      Properties p = read(id);
      if ("Published".equals(p.getProperty("state")) || "Cancelled".equals(p.getProperty("state")))
        return;
      p.setProperty("state", value);
      write(id, p);
      log(p);
    } catch (Exception ignore) {
    }
  }

  public static void complete(StoryEntry entry, boolean success) {
    if (entry.tenseiScheduleId == 0) return;
    int id = entry.tenseiScheduleId;
    entry.tenseiScheduleId = 0;
    active.remove(id);
    // Keep the conversion slot occupied until the result is durably recorded.
    Runnable done = completions.remove(id);
    int account = entry.currentAccount;
    long confirmed = ConnectionsManager.getInstance(account).getCurrentTime() * 1000L;
    String failure = entry.error == null ? "" : entry.error.text;
    long posted = entry.tenseiSchedulePostedAt;
    int storyId = entry.tenseiScheduleStoryId;
    Utilities.globalQueue.postRunnable(
        () -> {
          try {
            if (success) {
              Properties p = read(id);
              p.setProperty("state", "Published");
              p.setProperty("posted", Long.toString(posted));
              p.setProperty("confirmed", Long.toString(confirmed));
              p.setProperty("story_id", Integer.toString(storyId));
              // Commit terminal state before deleting media. Recovery never reposts it.
              write(id, p);
              log(p);
              remove(folder(id));
              if (posted == 0 && storyId > 0)
                AndroidUtilities.runOnUIThread(() -> refreshPostedTime(account, p));
            } else {
              Properties p = read(id);
              if (!"Published".equals(p.getProperty("state"))
                  && !"Cancelled".equals(p.getProperty("state"))) {
                p.setProperty("state", "Needs Review: Check Your Stories Before Retrying");
                p.setProperty(
                    "detail",
                    failure == null ? "" : failure.substring(0, Math.min(100, failure.length())));
                write(id, p);
                log(p);
              }
            }
          } catch (Exception ex) {
            FileLog.e(ex);
          }
          AndroidUtilities.runOnUIThread(
              () -> {
                running.remove(id);
                if (done != null) done.run();
              });
        });
  }

  private static void refreshPostedTime(int account, Properties p) {
    long owner = number(p, "owner"), target = number(p, "target");
    if (owner == 0 || UserConfig.getInstance(account).getClientUserId() != owner || target == 0)
      return;
    TL_stories.TL_stories_getStoriesByID request = new TL_stories.TL_stories_getStoriesByID();
    request.peer = MessagesController.getInstance(account).getInputPeer(target);
    request.id.add((int) number(p, "story_id"));
    if (request.peer == null) return;
    ConnectionsManager.getInstance(account).resumeNetworkMaybe();
    ConnectionsManager.getInstance(account)
        .sendRequest(
            request,
            (response, error) -> {
              if (!(response instanceof TL_stories.TL_stories_stories)) return;
              for (TL_stories.StoryItem story :
                  ((TL_stories.TL_stories_stories) response).stories) {
                if (story.id == number(p, "story_id") && story.date > 0) {
                  long actual = story.date * 1000L;
                  Utilities.globalQueue.postRunnable(
                      () -> {
                        try {
                          // History may have been cleared while the read-only request ran.
                          for (TenseiStoryHistory.Record r : TenseiStoryHistory.read(historyFile()))
                            if (r.owner == owner
                                && r.key == number(p, "random")
                                && "Published".equals(r.status)) {
                              r.posted = actual;
                              r.updated = System.currentTimeMillis();
                              TenseiStoryHistory.upsert(historyFile(), r);
                              break;
                            }
                        } catch (Exception ex) {
                          FileLog.e(ex);
                        }
                      });
                  break;
                }
              }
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
    final long selectedOwner = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
    Utilities.globalQueue.postRunnable(
        () -> {
          recoverQueue();
          ArrayList<Integer> ids = new ArrayList<>();
          ArrayList<CharSequence> labels = new ArrayList<>();
          File[] dirs = root().listFiles(File::isDirectory);
          if (dirs != null)
            for (File dir : dirs) {
              try {
                int id = Integer.parseInt(dir.getName());
                Properties p = read(id);
                long owner = Long.parseLong(p.getProperty("owner"));
                // Show only the selected account's private queue.
                if (owner != selectedOwner) continue;
                ids.add(id);
                labels.add(
                    DateFormat.getDateTimeInstance()
                            .format(new Date(Long.parseLong(p.getProperty("when"))))
                        + "\n"
                        + p.getProperty("state"));
              } catch (Exception ignore) {
              }
            }
          AndroidUtilities.runOnUIThread(
              () -> {
                if (activity.isFinishing()
                    || selectedOwner == 0
                    || selectedOwner
                        != UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId())
                  return;
                new AlertDialog.Builder(activity)
                    .setTitle("Scheduled Stories")
                    .setMessage(
                        ids.isEmpty()
                            ? "No Scheduled Stories for This Account. Queue limit: 15 stories and"
                                  + " 512 MiB across all accounts. Force-stopping blocks background"
                                  + " work until the app is opened again."
                            : "Up to 15 queued stories, 512 MiB total. Telegram account limits"
                                  + " still apply.")
                    .setNeutralButton(
                        "Publication History", (dialog, which) -> showHistory(activity))
                    .setItems(
                        labels.toArray(new CharSequence[0]),
                        (d, index) -> {
                          int id = ids.get(index);
                          new AlertDialog.Builder(activity)
                              .setTitle("Remove Scheduled Story?")
                              .setMessage(
                                  "This removes the private queue copy. If uploading already"
                                      + " started, check your published stories too.")
                              .setPositiveButton(
                                  "Remove",
                                  (confirm, which) -> {
                                    scheduler().cancel(id);
                                    stop(id);
                                    Utilities.globalQueue.postRunnable(
                                        () -> {
                                          try {
                                            Properties p = read(id);
                                            if (!"Published".equals(p.getProperty("state"))) {
                                              p.setProperty("state", "Cancelled");
                                              p.setProperty(
                                                  "detail",
                                                  "If upload had started, check your published"
                                                      + " stories.");
                                              write(id, p);
                                              log(p);
                                            }
                                            remove(folder(id));
                                          } catch (Exception ex) {
                                            FileLog.e(ex);
                                          }
                                        });
                                  })
                              .setNegativeButton("Keep", null)
                              .show();
                        })
                    .setNegativeButton("Close", null)
                    .show();
              });
        });
  }

  private static String time(long value) {
    return value <= 0
        ? "Unavailable"
        : new java.text.SimpleDateFormat("MMM d, yyyy · HH:mm:ss z", Locale.getDefault())
            .format(new Date(value));
  }

  public static void showHistory(Activity activity) {
    final long owner = UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId();
    Utilities.globalQueue.postRunnable(
        () -> {
          ArrayList<TenseiStoryHistory.Record> records = new ArrayList<>();
          try {
            for (TenseiStoryHistory.Record r : TenseiStoryHistory.read(historyFile()))
              if (r.owner == owner) records.add(r);
          } catch (Exception ex) {
            AndroidUtilities.runOnUIThread(
                () -> alert(activity, "Could Not Read Publication History"));
            return;
          }
          AndroidUtilities.runOnUIThread(
              () -> {
                if (activity.isFinishing()
                    || owner == 0
                    || owner
                        != UserConfig.getInstance(UserConfig.selectedAccount).getClientUserId())
                  return;
                CharSequence[] labels = new CharSequence[records.size()];
                for (int i = 0; i < labels.length; i++)
                  labels[i] = records.get(i).status + "\n" + time(records.get(i).scheduled);
                new AlertDialog.Builder(activity)
                    .setTitle("Publication History")
                    .setMessage(
                        records.isEmpty()
                            ? "No History for This Account. Logging starts with this update."
                                  + " Completed older schedules cannot be reconstructed."
                            : "Latest 300 records across accounts. Posting time comes from"
                                  + " Telegram; confirmation time alone does not prove punctual"
                                  + " publication.")
                    .setItems(
                        labels,
                        (dialog, index) -> {
                          TenseiStoryHistory.Record r = records.get(index);
                          if (owner
                              != UserConfig.getInstance(UserConfig.selectedAccount)
                                  .getClientUserId()) return;
                          String difference =
                              r.posted > 0
                                  ? TenseiStoryHistory.differenceSeconds(r) + " Seconds"
                                  : "Unavailable";
                          new AlertDialog.Builder(activity)
                              .setTitle("Publication Details")
                              .setMessage(
                                  "Status: "
                                      + r.status
                                      + "\nScheduled For: "
                                      + time(r.scheduled)
                                      + "\nUpload Started: "
                                      + time(r.started)
                                      + "\nPosted At (Telegram): "
                                      + time(r.posted)
                                      + "\nConfirmed At: "
                                      + time(r.confirmed)
                                      + "\nTiming Difference: "
                                      + difference
                                      + "\nStory ID: "
                                      + (r.storyId > 0 ? r.storyId : "Unavailable")
                                      + (r.detail.isEmpty() ? "" : "\n" + r.detail))
                              .setPositiveButton("OK", null)
                              .show();
                        })
                    .setNegativeButton("Close", null)
                    .setNeutralButton(
                        "Clear History",
                        (dialog, which) ->
                            new AlertDialog.Builder(activity)
                                .setTitle("Clear Publication History?")
                                .setMessage(
                                    "Remove this account's history only. Queued stories remain"
                                        + " scheduled.")
                                .setPositiveButton(
                                    "Clear",
                                    (confirm, w) ->
                                        Utilities.globalQueue.postRunnable(
                                            () -> {
                                              try {
                                                TenseiStoryHistory.clear(historyFile(), owner);
                                              } catch (Exception ex) {
                                                FileLog.e(ex);
                                              }
                                            }))
                                .setNegativeButton("Cancel", null)
                                .show())
                    .show();
              });
        });
  }
}
