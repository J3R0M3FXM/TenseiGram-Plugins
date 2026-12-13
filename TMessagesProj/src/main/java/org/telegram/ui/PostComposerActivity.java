package org.telegram.ui;

import android.app.Activity;
import android.content.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.telegram.messenger.*;
import org.telegram.tgnet.*;
import org.telegram.ui.ActionBar.*;
import org.telegram.ui.Components.ComposerDraftStore;
import org.telegram.ui.Components.EditTextCaption;
import org.telegram.ui.Stories.recorder.StoryEntry;

/** One explicit submission, optional story, and independent normal-message destinations. */
public class PostComposerActivity extends BaseFragment {
  private static final int MEDIA_REQUEST = 5490;
  private ComposerDraftStore store;
  private String draftId;
  private long owner;
  private boolean busy, submitted, discarded;
  private EditTextCaption caption;
  private CheckBox myStory, xPost;
  private Spinner audience;
  private Button mediaButton, scheduleButton;
  private TextView status;
  private Properties record = new Properties();
  private SendMessagesHelper.SendingMediaInfo media;
  private int scheduledAt;
  private final ArrayList<LinkedHashSet<Long>> targets = new ArrayList<>();
  private final ArrayList<Button> targetButtons = new ArrayList<>();

  public PostComposerActivity() {
    for (int i = 0; i < 3; i++) targets.add(new LinkedHashSet<>());
  }

  @Override
  public boolean onFragmentCreate() {
    owner = getUserConfig().getClientUserId();
    store =
        new ComposerDraftStore(
            new File(ApplicationLoader.getFilesDirFixed(), "composer/" + currentAccount));
    return owner != 0 && super.onFragmentCreate();
  }

  private boolean owns() {
    return owner == getUserConfig().getClientUserId() && owner != 0;
  }

  private int dp(float n) {
    return AndroidUtilities.dp(n);
  }

  private Button button(Context c, LinearLayout parent, String text, Runnable action) {
    Button b = new Button(c);
    b.setText(text);
    b.setAllCaps(false);
    b.setTextSize(15);
    parent.addView(b, new LinearLayout.LayoutParams(-1, dp(48)));
    b.setOnClickListener(
        v -> {
          if (owns() && !busy) action.run();
        });
    return b;
  }

  private TextView label(Context c, LinearLayout parent, String text) {
    TextView t = new TextView(c);
    t.setText(text);
    t.setTextSize(16);
    t.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
    t.setPadding(0, dp(8), 0, dp(4));
    parent.addView(t);
    return t;
  }

  @Override
  public View createView(Context c) {
    actionBar.setTitle("Composer");
    actionBar.setBackButtonImage(R.drawable.ic_ab_back);
    actionBar.setActionBarMenuOnItemClick(
        new ActionBar.ActionBarMenuOnItemClick() {
          @Override
          public void onItemClick(int id) {
            if (id == -1) onBackPressed(true);
          }
        });
    ScrollView scroll = new ScrollView(c);
    scroll.setFillViewport(true);
    scroll.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
    LinearLayout box = new LinearLayout(c);
    box.setOrientation(1);
    box.setGravity(Gravity.CENTER_VERTICAL);
    box.setPadding(dp(16), dp(12), dp(16), dp(20));
    scroll.addView(box, new ScrollView.LayoutParams(-1, -1));
    fragmentView = scroll;
    mediaButton = button(c, box, "Media · Choose photo or video", this::pickMedia);
    label(c, box, "Caption");
    caption = new EditTextCaption(c, getResourceProvider());
    caption.setTextSize(17);
    caption.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
    caption.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
    caption.setHint("Write a caption or message…");
    caption.setGravity(Gravity.TOP);
    caption.setMinLines(3);
    caption.setMaxLines(8);
    caption.setInputType(
        android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    box.addView(caption, new LinearLayout.LayoutParams(-1, -2));
    HorizontalScrollView formatScroll = new HorizontalScrollView(c);
    formatScroll.setHorizontalScrollBarEnabled(false);
    LinearLayout formats = new LinearLayout(c);
    formatScroll.addView(formats);
    box.addView(formatScroll, new LinearLayout.LayoutParams(-1, dp(44)));
    String[] names = {"Format ▾", "• Bullets", "1. Numbered", "Link"};
    for (int i = 0; i < names.length; i++) {
      final int n = i;
      Button b = new Button(c);
      b.setText(names[i]);
      b.setAllCaps(false);
      b.setTextSize(13);
      formats.addView(b, new LinearLayout.LayoutParams(-2, -1));
      b.setOnClickListener(
          v -> {
            if (!submitted) {
              if (n == 0) format();
              else if (n == 1 || n == 2) list(n == 2);
              else caption.makeSelectedUrl();
            }
          });
    }
    myStory = new CheckBox(c);
    myStory.setText("My Story");
    myStory.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
    box.addView(myStory);
    audience = new Spinner(c);
    audience.setAdapter(
        new ArrayAdapter<>(
            c,
            android.R.layout.simple_spinner_dropdown_item,
            new String[] {
              "Story audience: My Contacts",
              "Story audience: Everyone",
              "Story audience: Close Friends"
            }));
    box.addView(audience, new LinearLayout.LayoutParams(-1, dp(44)));
    audience.setVisibility(View.GONE);
    myStory.setOnCheckedChangeListener(
        (b, checked) -> audience.setVisibility(checked ? View.VISIBLE : View.GONE));
    label(c, box, "Cross Post");
    String[] types = {"Chat", "Groups", "Channel"};
    for (int i = 0; i < 3; i++) {
      final int kind = i;
      targetButtons.add(
          button(
              c,
              box,
              types[i] + " · Select destinations",
              () -> {
                if (!submitted) {
                  ComposerTargetsActivity picker =
                      new ComposerTargetsActivity(
                          kind,
                          targets.get(kind),
                          ids -> {
                            targets.get(kind).clear();
                            targets.get(kind).addAll(ids);
                            updateLabels();
                          });
                  picker.setCurrentAccount(currentAccount);
                  presentFragment(picker);
                }
              }));
    }
    xPost = new CheckBox(c);
    xPost.setText("X · Prepare draft for manual review and Post");
    xPost.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
    box.addView(xPost);
    status = label(c, box, "Choose destinations. My Story is optional.");
    status.setTextSize(13);
    button(c, box, "Post Now", () -> confirm(0));
    scheduleButton = button(c, box, "Schedule ▾", this::chooseSchedule);
    button(c, box, "Save Draft", () -> save(false));
    button(c, box, "Saved Drafts", this::drafts);
    updateLabels();
    if (draftId != null) load(draftId);
    return scroll;
  }

  private void updateLabels() {
    String[] names = {"Chat", "Groups", "Channel"};
    for (int i = 0; i < targetButtons.size(); i++)
      targetButtons.get(i).setText(names[i] + " · " + targets.get(i).size() + " selected");
    if (mediaButton != null)
      mediaButton.setText(
          media == null
              ? "Media · Choose photo or video"
              : (media.isVideo ? "Video" : "Photo") + " · Tap to replace or remove");
  }

  private void format() {
    String[] names = {
      "Regular",
      "Bold",
      "Italic",
      "Monospace",
      "Underline",
      "Strikethrough",
      "Spoiler",
      "Quote",
      "Hyperlink"
    };
    showDialog(
        new AlertDialog.Builder(getContext())
            .setTitle("Format Selected Text")
            .setItems(
                names,
                (d, n) -> {
                  switch (n) {
                    case 0:
                      caption.makeSelectedRegular();
                      break;
                    case 1:
                      caption.makeSelectedBold();
                      break;
                    case 2:
                      caption.makeSelectedItalic();
                      break;
                    case 3:
                      caption.makeSelectedMono();
                      break;
                    case 4:
                      caption.makeSelectedUnderline();
                      break;
                    case 5:
                      caption.makeSelectedStrike();
                      break;
                    case 6:
                      caption.makeSelectedSpoiler();
                      break;
                    case 7:
                      caption.makeSelectedQuote();
                      break;
                    case 8:
                      caption.makeSelectedUrl();
                  }
                })
            .create());
  }

  private void list(boolean numbered) {
    Editable text = caption.getText();
    int start = Math.max(0, Math.min(caption.getSelectionStart(), caption.getSelectionEnd())),
        end = Math.max(start, Math.max(caption.getSelectionStart(), caption.getSelectionEnd()));
    while (start > 0 && text.charAt(start - 1) != '\n') start--;
    while (end < text.length() && text.charAt(end) != '\n') end++;
    String[] lines = text.subSequence(start, end).toString().split("\n", -1);
    int[] offsets = new int[lines.length];
    int offset = start;
    for (int i = 0; i < lines.length; i++) {
      offsets[i] = offset;
      offset += lines[i].length() + 1;
    }
    for (int i = offsets.length - 1; i >= 0; i--)
      text.insert(offsets[i], numbered ? (i + 1) + ". " : "• ");
  }

  private void pickMedia() {
    if (submitted) return;
    if (media != null) {
      showDialog(
          new AlertDialog.Builder(getContext())
              .setTitle("Media")
              .setItems(
                  new String[] {"Replace", "Remove"},
                  (d, n) -> {
                    if (n == 0) openPicker();
                    else {
                      media = null;
                      updateLabels();
                    }
                  })
              .create());
    } else openPicker();
  }

  private void systemMedia() {
    Intent i =
        new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .setType("*/*")
            .addCategory(Intent.CATEGORY_OPENABLE);
    i.putExtra(
        Intent.EXTRA_MIME_TYPES,
        new String[] {"image/jpeg", "image/png", "image/webp", "video/mp4"});
    startActivityForResult(i, MEDIA_REQUEST);
  }

  private void openPicker() {
    String permission =
        android.os.Build.VERSION.SDK_INT >= 33
            ? android.Manifest.permission.READ_MEDIA_IMAGES
            : android.Manifest.permission.READ_EXTERNAL_STORAGE;
    if (android.os.Build.VERSION.SDK_INT >= 23
        && getContext().checkSelfPermission(permission)
            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
      systemMedia();
      return;
    }
    PhotoAlbumPickerActivity picker =
        new PhotoAlbumPickerActivity(PhotoAlbumPickerActivity.SELECT_TYPE_ALL, false, false, null);
    picker.setCurrentAccount(currentAccount);
    picker.setMaxSelectedPhotos(1, false);
    picker.setDelegate(
        new PhotoAlbumPickerActivity.PhotoAlbumPickerActivityDelegate() {
          public void startPhotoSelectActivity() {
            systemMedia();
          }

          public void didSelectPhotos(
              ArrayList<SendMessagesHelper.SendingMediaInfo> photos, boolean notify, int date) {
            if (owns() && !photos.isEmpty()) retainMedia(photos.get(0), null);
          }
        });
    presentFragment(picker);
  }

  @Override
  public void onActivityResultFragment(int request, int result, Intent data) {
    super.onActivityResultFragment(request, result, data);
    if (request != MEDIA_REQUEST
        || result != Activity.RESULT_OK
        || data == null
        || data.getData() == null
        || !owns()) return;
    try {
      String mime = getContext().getContentResolver().getType(data.getData());
      if (mime == null || !(mime.startsWith("image/") || mime.equals("video/mp4")))
        throw new IOException("Choose a photo or MP4 video");
      SendMessagesHelper.SendingMediaInfo info = new SendMessagesHelper.SendingMediaInfo();
      info.isVideo = mime.startsWith("video/");
      retainMedia(info, getContext().getContentResolver().openInputStream(data.getData()));
    } catch (Exception e) {
      error(e);
    }
  }

  private void retainMedia(SendMessagesHelper.SendingMediaInfo selected, InputStream supplied) {
    if (busy || submitted) {
      try {
        if (supplied != null) supplied.close();
      } catch (Exception ignored) {
      }
      return;
    }
    try {
      ensureDraft();
      final InputStream input = supplied != null ? supplied : new FileInputStream(selected.path);
      busy = true;
      status.setText("Saving a private media copy…");
      Utilities.globalQueue.postRunnable(
          () -> {
            try {
              File file = store.copyMedia(draftId, owner, input, selected.isVideo);
              String thumb = copySidecar(selected.thumbPath, "thumb.jpg"),
                  cover = copySidecar(selected.coverPath, "cover.jpg");
              AndroidUtilities.runOnUIThread(
                  () -> {
                    busy = false;
                    if (!owns()) return;
                    media = selected;
                    media.path = file.getAbsolutePath();
                    if (media.videoEditedInfo != null)
                      media.videoEditedInfo.originalPath = media.path;
                    media.thumbPath = thumb;
                    media.coverPath = cover;
                    media.canDeleteAfter = false;
                    updateLabels();
                    status.setText("Media ready. Save Draft to keep caption and destinations.");
                    save(true);
                  });
            } catch (Exception e) {
              AndroidUtilities.runOnUIThread(
                  () -> {
                    busy = false;
                    error(e);
                  });
            }
          });
    } catch (Exception e) {
      error(e);
    }
  }

  private String copySidecar(String path, String name) throws IOException {
    if (path == null || !new File(path).isFile()) return null;
    File file =
        new File(
            new File(
                ApplicationLoader.getFilesDirFixed(), "composer/" + currentAccount + "/" + draftId),
            name);
    if (file.getCanonicalPath().equals(new File(path).getCanonicalPath())) return path;
    try (InputStream in = new FileInputStream(path);
        FileOutputStream out = new FileOutputStream(file)) {
      byte[] b = new byte[65536];
      int n;
      long total = 0;
      while ((n = in.read(b)) != -1) {
        total += n;
        if (total > 16 * 1024 * 1024) throw new IOException("Media preview too large");
        out.write(b, 0, n);
      }
    }
    return file.getAbsolutePath();
  }

  private void ensureDraft() throws IOException {
    if (!owns()) throw new IOException("Account changed");
    if (submitted)
      throw new IOException("This post was already submitted. Check the Telegram queue.");
    if (draftId == null) {
      draftId = store.create(owner);
      record = store.read(draftId, owner);
    }
  }

  private void freeze() throws IOException {
    ensureDraft();
    CharSequence[] text = {new SpannableStringBuilder(caption.getText())};
    ArrayList<TLRPC.MessageEntity> entities =
        getMediaDataController().getEntities(text, true, false);
    SerializedData bytes = new SerializedData();
    bytes.writeInt32(entities == null ? 0 : entities.size());
    if (entities != null)
      for (TLRPC.MessageEntity entity : entities) entity.serializeToStream(bytes);
    record.setProperty("caption", text[0].toString());
    record.setProperty(
        "entities",
        android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP));
    bytes.cleanup();
    record.setProperty("story", "" + myStory.isChecked());
    record.setProperty("audience", "" + audience.getSelectedItemPosition());
    record.setProperty("x", "" + xPost.isChecked());
    record.setProperty("schedule", "" + scheduledAt);
    for (int i = 0; i < 3; i++) record.setProperty("targets" + i, join(targets.get(i)));
    record.setProperty("media", media == null ? "" : media.path);
    record.setProperty("video", "" + (media != null && media.isVideo));
    record.setProperty(
        "videoEdit",
        media == null || media.videoEditedInfo == null ? "" : media.videoEditedInfo.getString());
    record.setProperty("thumb", media == null || media.thumbPath == null ? "" : media.thumbPath);
    record.setProperty("cover", media == null || media.coverPath == null ? "" : media.coverPath);
    store.save(draftId, owner, record);
  }

  private static String join(Collection<Long> ids) {
    StringBuilder b = new StringBuilder();
    for (long id : ids) {
      if (b.length() > 0) b.append(',');
      b.append(id);
    }
    return b.toString();
  }

  private void save(boolean quiet) {
    if (busy) return;
    try {
      freeze();
      if (!quiet)
        Toast.makeText(getContext(), "Draft saved on this device", Toast.LENGTH_SHORT).show();
    } catch (Exception e) {
      error(e);
    }
  }

  private SpannableStringBuilder text() throws IOException {
    SpannableStringBuilder text = new SpannableStringBuilder(record.getProperty("caption", ""));
    try {
      SerializedData in =
          new SerializedData(
              android.util.Base64.decode(
                  record.getProperty("entities", ""), android.util.Base64.DEFAULT));
      int count = in.readInt32(true);
      if (count < 0 || count > 2048) throw new IOException("Invalid caption entities");
      ArrayList<TLRPC.MessageEntity> entities = new ArrayList<>();
      for (int i = 0; i < count; i++)
        entities.add(TLRPC.MessageEntity.TLdeserialize(in, in.readInt32(true), true));
      in.cleanup();
      MediaDataController.addTextStyleRuns(entities, text, text);
      return text;
    } catch (Exception e) {
      throw new IOException("Cannot restore formatted caption", e);
    }
  }

  private void drafts() {
    if (draftId != null && !submitted) {
      try {
        freeze();
      } catch (Exception e) {
        error(e);
        return;
      }
    }
    ArrayList<String> ids = store.list(owner);
    if (ids.isEmpty()) {
      status.setText("No saved drafts");
      return;
    }
    ArrayList<CharSequence> names = new ArrayList<>();
    for (String id : ids)
      try {
        Properties p = store.read(id, owner);
        String title = p.getProperty("caption", "").replace('\n', ' ');
        names.add(
            p.getProperty("state")
                + " · "
                + (title.isEmpty()
                    ? "Media draft"
                    : title.substring(0, Math.min(48, title.length()))));
      } catch (Exception e) {
        error(e);
        return;
      }
    showDialog(
        new AlertDialog.Builder(getContext())
            .setTitle("Saved Composer Drafts")
            .setItems(
                names.toArray(new CharSequence[0]),
                (d, n) -> {
                  String id = ids.get(n);
                  showDialog(
                      new AlertDialog.Builder(getContext())
                          .setTitle("Composer Draft")
                          .setItems(
                              new String[] {"Open", "Delete / Clear Record"},
                              (a, b) -> {
                                if (b == 0) load(id);
                                else
                                  try {
                                    if (!"draft"
                                        .equals(store.read(id, owner).getProperty("state"))) {
                                      showDialog(
                                          new AlertDialog.Builder(getContext())
                                              .setTitle("Clear Completed Record?")
                                              .setMessage(
                                                  "Only clear this after all Telegram uploads and"
                                                      + " scheduled posts have finished. Removing"
                                                      + " its source media earlier can break"
                                                      + " pending uploads. This does not delete"
                                                      + " messages on Telegram or posts on X.")
                                              .setPositiveButton(
                                                  "Uploads Finished — Clear",
                                                  (confirm, which) -> {
                                                    try {
                                                      store.clearSubmitted(id, owner);
                                                      Toast.makeText(
                                                              getContext(),
                                                              "Record cleared",
                                                              Toast.LENGTH_SHORT)
                                                          .show();
                                                    } catch (Exception e) {
                                                      error(e);
                                                    }
                                                  })
                                              .setNegativeButton("Keep Record", null)
                                              .create());
                                      return;
                                    }
                                    store.delete(id, owner);
                                    Toast.makeText(
                                            getContext(), "Draft removed", Toast.LENGTH_SHORT)
                                        .show();
                                  } catch (Exception e) {
                                    error(e);
                                  }
                              })
                          .create());
                })
            .create());
  }

  private void load(String id) {
    try {
      Properties p = store.read(id, owner);
      if (!"draft".equals(p.getProperty("state")))
        throw new IOException(
            "This record was submitted to the native queues. Check Telegram messages, scheduled"
                + " messages, Story Queue and X Drafts before posting again. It will not be"
                + " replayed automatically.");
      draftId = id;
      record = p;
      submitted = false;
      caption.setText(text());
      myStory.setChecked(Boolean.parseBoolean(p.getProperty("story")));
      xPost.setChecked(Boolean.parseBoolean(p.getProperty("x")));
      audience.setSelection(Integer.parseInt(p.getProperty("audience", "0")));
      scheduledAt = Integer.parseInt(p.getProperty("schedule", "0"));
      for (int i = 0; i < 3; i++) {
        targets.get(i).clear();
        String values = p.getProperty("targets" + i, "");
        if (!values.isEmpty())
          for (String value : values.split(",")) targets.get(i).add(Long.parseLong(value));
      }
      media = null;
      String path = p.getProperty("media", "");
      if (!path.isEmpty()) {
        if (!new File(path).isFile()) throw new IOException("Draft media is unavailable");
        media = new SendMessagesHelper.SendingMediaInfo();
        media.path = path;
        media.isVideo = Boolean.parseBoolean(p.getProperty("video"));
        media.thumbPath = p.getProperty("thumb", "");
        media.coverPath = p.getProperty("cover", "");
        String edit = p.getProperty("videoEdit", "");
        if (!edit.isEmpty()) {
          media.videoEditedInfo = new VideoEditedInfo();
          if (!media.videoEditedInfo.parseString(edit))
            throw new IOException("Cannot restore video edits");
        }
      }
      updateLabels();
      status.setText("Draft restored");
    } catch (Exception e) {
      error(e);
    }
  }

  private void chooseSchedule() {
    if (submitted) return;
    Calendar date = Calendar.getInstance();
    date.add(Calendar.MINUTE, 5);
    LinearLayout row = new LinearLayout(getContext());
    row.setPadding(dp(12), dp(12), dp(12), dp(12));
    Spinner day = new Spinner(getContext()),
        hour = new Spinner(getContext()),
        minute = new Spinner(getContext());
    String[] days = new String[7], hours = new String[24], minutes = new String[60];
    for (int i = 0; i < 7; i++) {
      Calendar c = Calendar.getInstance();
      c.add(Calendar.DAY_OF_YEAR, i);
      days[i] =
          new java.text.SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(c.getTime());
    }
    for (int i = 0; i < 24; i++) hours[i] = String.format(Locale.ROOT, "%02d h", i);
    for (int i = 0; i < 60; i++) minutes[i] = String.format(Locale.ROOT, "%02d m", i);
    day.setAdapter(
        new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_dropdown_item, days));
    hour.setAdapter(
        new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_dropdown_item, hours));
    minute.setAdapter(
        new ArrayAdapter<>(getContext(), android.R.layout.simple_spinner_dropdown_item, minutes));
    day.setSelection(
        date.get(Calendar.DAY_OF_YEAR) == Calendar.getInstance().get(Calendar.DAY_OF_YEAR) ? 0 : 1);
    hour.setSelection(date.get(Calendar.HOUR_OF_DAY));
    minute.setSelection(date.get(Calendar.MINUTE));
    row.addView(day, new LinearLayout.LayoutParams(0, dp(56), 2));
    row.addView(hour, new LinearLayout.LayoutParams(0, dp(56), 1));
    row.addView(minute, new LinearLayout.LayoutParams(0, dp(56), 1));
    showDialog(
        new AlertDialog.Builder(getContext())
            .setTitle("Schedule · Device Time Zone")
            .setView(row)
            .setPositiveButton(
                "Review Schedule",
                (d, n) -> {
                  Calendar c = Calendar.getInstance();
                  c.add(Calendar.DAY_OF_YEAR, day.getSelectedItemPosition());
                  c.set(Calendar.HOUR_OF_DAY, hour.getSelectedItemPosition());
                  c.set(Calendar.MINUTE, minute.getSelectedItemPosition());
                  c.set(Calendar.SECOND, 0);
                  c.set(Calendar.MILLISECOND, 0);
                  if (c.getTimeInMillis() < System.currentTimeMillis() + 60000) {
                    error(new IOException("Choose at least one minute in the future"));
                    return;
                  }
                  scheduledAt = (int) (c.getTimeInMillis() / 1000);
                  confirm(scheduledAt);
                })
            .setNegativeButton("Cancel", null)
            .create());
  }

  private void confirm(int date) {
    if (submitted) return;
    try {
      freeze();
      if (media == null && caption.length() == 0)
        throw new IOException("Add media or a message first");
      if ((myStory.isChecked() || xPost.isChecked()) && media == null)
        throw new IOException("My Story and X cross-post require a photo or video");
      LinkedHashSet<Long> destinations = new LinkedHashSet<>();
      for (Set<Long> set : targets) destinations.addAll(set);
      if (destinations.isEmpty() && !myStory.isChecked() && !xPost.isChecked())
        throw new IOException("Choose at least one destination");
      if (media != null && caption.length() > getMessagesController().maxCaptionLength)
        throw new IOException("Caption exceeds this account's Telegram media caption limit");
      for (long id : destinations) {
        if (getMessagesController().getSendPaidMessagesStars(id) > 0)
          throw new IOException(
              "Paid-message destinations require a separate native chat confirmation. Remove that"
                  + " destination from this post.");
      }
      for (long id : destinations)
        if (id < 0) {
          TLRPC.Chat chat = getMessagesController().getChat(-id);
          if (chat == null
              || ChatObject.isNotInChat(chat)
              || !ChatObject.canWriteToChat(chat)
              || !ChatObject.canSendMessages(chat)
              || (media != null
                  && (media.isVideo
                      ? !ChatObject.canSendVideo(chat)
                      : !ChatObject.canSendPhoto(chat))))
            throw new IOException("Posting permission changed for a selected group or channel");
        }
      if (xPost.isChecked()
          && media != null
          && media.isVideo
          && media.videoEditedInfo != null
          && media.videoEditedInfo.needConvert())
        throw new IOException(
            "For X, choose an original video without trims or filters. Review the prepared video in"
                + " X before posting.");
      StoryEntry entry = myStory.isChecked() ? story() : null;
      if (entry != null) {
        if (entry.isVideo && entry.duration > 60000)
          throw new IOException("My Story supports one video up to 60 seconds in this composer");
        org.telegram.ui.Stories.StoriesController.StoryLimit limit =
            getMessagesController().getStoriesController().checkStoryLimit();
        if (limit != null && limit.active(currentAccount, 1))
          throw new IOException("Your account has reached its Telegram story limit");
        if (date > 0 && !TenseiStoryScheduler.supports(entry))
          throw new IOException(
              "This story cannot be scheduled. Choose an unmodified photo or video.");
      }
      String when =
          date == 0
              ? "now"
              : java.text.DateFormat.getDateTimeInstance().format(new Date(date * 1000L));
      String message =
          "Queue "
              + destinations.size()
              + " Telegram chat/group/channel messages "
              + when
              + (myStory.isChecked() ? ", plus My Story (" + audience.getSelectedItem() + ")" : "")
              + "?"
              + (date > 0 && myStory.isChecked()
                  ? " Android may delay scheduled story publication."
                  : "")
              + (xPost.isChecked()
                  ? " X will prepare a draft now; review and tap Post yourself."
                  : "");
      showDialog(
          new AlertDialog.Builder(getContext())
              .setTitle(date == 0 ? "Post Now?" : "Schedule Post?")
              .setMessage(message)
              .setPositiveButton(
                  date == 0 ? "Post Now" : "Schedule", (d, n) -> submit(date, destinations, entry))
              .setNegativeButton("Cancel", null)
              .create());
    } catch (Exception e) {
      error(e);
    }
  }

  private StoryEntry story() throws IOException {
    StoryEntry entry = new StoryEntry(currentAccount);
    entry.file = new File(media.path);
    entry.isVideo = media.isVideo;
    entry.fileDeletable = false;
    entry.peer = new TLRPC.TL_inputPeerSelf();
    entry.caption = new SpannableStringBuilder(caption.getText());
    entry.left = 0;
    entry.right = 1;
    int limit =
        getUserConfig().isPremium()
            ? getMessagesController().storyCaptionLengthLimitPremium
            : getMessagesController().storyCaptionLengthLimitDefault;
    if (caption.length() > limit)
      throw new IOException("Caption exceeds this account's story caption limit");
    if (entry.isVideo) {
      if (media.videoEditedInfo != null && media.videoEditedInfo.needConvert())
        throw new IOException(
            "For My Story, choose an original video without trims or filters. Edited videos can"
                + " still be sent to chats.");
      android.media.MediaMetadataRetriever retriever = new android.media.MediaMetadataRetriever();
      try {
        retriever.setDataSource(media.path);
        entry.width =
            Integer.parseInt(
                retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
        entry.height =
            Integer.parseInt(
                retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
        entry.duration =
            Long.parseLong(
                retriever.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
        String rotation =
            retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
        entry.orientation = rotation == null ? 0 : Integer.parseInt(rotation);
        entry.thumbPath = media.thumbPath;
      } catch (Exception e) {
        throw new IOException("Cannot read story video metadata", e);
      } finally {
        try {
          retriever.release();
        } catch (Exception ignored) {
        }
      }
      if (entry.duration <= 0) throw new IOException("Cannot read video duration");
    } else {
      entry.decodeBounds(media.path);
      android.util.Pair<Integer, Integer> rotation =
          AndroidUtilities.getImageOrientation(media.path);
      entry.orientation = rotation.first;
      entry.invert = rotation.second;
    }
    if (entry.width <= 0 || entry.height <= 0)
      throw new IOException("Cannot read story dimensions");
    entry.setupMatrix();
    if (audience.getSelectedItemPosition() == 1)
      entry.privacyRules.add(new TLRPC.TL_inputPrivacyValueAllowAll());
    else if (audience.getSelectedItemPosition() == 2)
      entry.privacyRules.add(new TLRPC.TL_inputPrivacyValueAllowCloseFriends());
    else entry.privacyRules.add(new TLRPC.TL_inputPrivacyValueAllowContacts());
    return entry;
  }

  private void submit(int date, LinkedHashSet<Long> destinations, StoryEntry story) {
    if (busy || submitted || !owns()) return;
    if (story == null || date > 0) {
      submitReady(date, destinations, story);
      return;
    }
    busy = true;
    caption.setEnabled(false);
    myStory.setEnabled(false);
    xPost.setEnabled(false);
    audience.setEnabled(false);
    status.setText("Preparing a separate story upload copy…");
    Utilities.globalQueue.postRunnable(
        () -> {
          try {
            File copy =
                new File(
                    story.file.getParentFile(),
                    story.isVideo ? "story-source.mp4" : "story-source.jpg");
            if (copy.getUsableSpace() < story.file.length() + 32L * 1024 * 1024)
              throw new IOException("Not enough space to prepare the story copy");
            try (InputStream in = new FileInputStream(story.file);
                FileOutputStream out = new FileOutputStream(copy)) {
              byte[] buffer = new byte[65536];
              int n;
              while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
              out.getFD().sync();
            }
            story.file = copy;
            AndroidUtilities.runOnUIThread(
                () -> {
                  busy = false;
                  if (owns()) submitReady(date, destinations, story);
                });
          } catch (Exception e) {
            AndroidUtilities.runOnUIThread(
                () -> {
                  busy = false;
                  caption.setEnabled(true);
                  myStory.setEnabled(true);
                  xPost.setEnabled(true);
                  audience.setEnabled(true);
                  error(e);
                });
          }
        });
  }

  private void submitReady(int date, LinkedHashSet<Long> destinations, StoryEntry story) {
    if (busy || submitted || !owns()) return;
    try {
      if (date > 0 && date * 1000L < System.currentTimeMillis() + 60000)
        throw new IOException(
            "The selected time is too close or has passed. Choose a new schedule before posting.");
      freeze();
      record.setProperty("state", "submitted — check native queues");
      record.setProperty("submittedAt", "" + System.currentTimeMillis());
      record.setProperty("schedule", "" + date);
      store.save(draftId, owner, record);
      submitted = true;
      CharSequence body = text();
      for (long id : destinations) {
        if (media == null)
          SendMessagesHelper.prepareSendingText(getAccountInstance(), body, id, true, date, 0, 0);
        else {
          SendMessagesHelper.SendingMediaInfo copy = new SendMessagesHelper.SendingMediaInfo();
          copy.path = media.path;
          copy.thumbPath = media.thumbPath;
          copy.coverPath = media.coverPath;
          copy.videoEditedInfo = media.videoEditedInfo;
          copy.isVideo = media.isVideo;
          copy.canDeleteAfter = false;
          CharSequence[] value = {new SpannableStringBuilder(body)};
          copy.entities = getMediaDataController().getEntities(value, true, false);
          copy.caption = value[0].toString();
          ArrayList<SendMessagesHelper.SendingMediaInfo> files = new ArrayList<>();
          files.add(copy);
          SendMessagesHelper.prepareSendingMedia(
              getAccountInstance(),
              files,
              id,
              null,
              null,
              null,
              null,
              false,
              false,
              null,
              true,
              date,
              0,
              0,
              false,
              null,
              null,
              0,
              false,
              0,
              0,
              null);
        }
      }
      if (xPost.isChecked())
        TenseiXCrossPost.prepareLocal(
            currentAccount, new File(media.path), media.isVideo, body.toString(), date == 0);
      if (story != null) {
        if (date > 0) {
          busy = true;
          status.setText("Saving scheduled story. Chat messages are already queued.");
          TenseiStoryScheduler.enqueueComposer(
              getParentActivity(),
              currentAccount,
              story,
              body,
              date * 1000L,
              () -> {
                busy = false;
                finishFragment();
              },
              () -> {
                busy = false;
                status.setText(
                    "The story could not be scheduled. Chat messages may already be queued; review"
                        + " their native queues before composing again.");
              });
          return;
        }
        getMessagesController().getStoriesController().uploadStory(story, true);
      }
      Toast.makeText(
              getContext(),
              "Submitted to Telegram queues. Review X draft separately if selected.",
              Toast.LENGTH_LONG)
          .show();
      finishFragment();
    } catch (Exception e) {
      busy = false;
      error(e);
    }
  }

  private void error(Exception e) {
    FileLog.e(e);
    if (getParentActivity() != null)
      showDialog(
          new AlertDialog.Builder(getContext())
              .setTitle("Composer")
              .setMessage(
                  e.getMessage() == null
                      ? "Could not complete this action. Your draft remains on this device."
                      : e.getMessage())
              .setPositiveButton("OK", null)
              .create());
  }

  @Override
  public void onPause() {
    if (caption != null
        && !busy
        && !submitted
        && !discarded
        && owns()
        && (draftId != null || caption.length() > 0 || media != null)) save(true);
    super.onPause();
  }

  @Override
  public boolean onBackPressed(boolean invoked) {
    if (!invoked) return false;
    if (busy) {
      Toast.makeText(getContext(), "Please wait for the media save", Toast.LENGTH_SHORT).show();
      return false;
    }
    if (submitted) {
      finishFragment();
      return false;
    }
    showDialog(
        new AlertDialog.Builder(getContext())
            .setTitle("Keep This Draft?")
            .setPositiveButton(
                "Save Draft",
                (d, n) -> {
                  try {
                    freeze();
                    finishFragment();
                  } catch (Exception e) {
                    error(e);
                  }
                })
            .setNeutralButton(
                "Discard Draft",
                (d, n) -> {
                  try {
                    if (draftId != null) store.delete(draftId, owner);
                    discarded = true;
                    finishFragment();
                  } catch (Exception e) {
                    error(e);
                  }
                })
            .setNegativeButton("Keep Editing", null)
            .create());
    return false;
  }
}
