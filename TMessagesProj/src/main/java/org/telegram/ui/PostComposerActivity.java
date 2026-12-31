package org.telegram.ui;

import android.app.Activity;
import android.content.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.telegram.messenger.*;
import org.telegram.messenger.MediaController;
import org.telegram.tgnet.*;
import org.telegram.ui.ActionBar.*;
import org.telegram.ui.Components.ComposerDraftStore;
import org.telegram.ui.Components.EditTextCaption;
import org.telegram.ui.Components.URLSpanReplacement;
import org.telegram.ui.Components.composer.ComposerScheduleView;
import org.telegram.ui.Components.composer.ComposerSurface;
import org.telegram.ui.Components.composer.RecipientGroup;
import org.telegram.ui.Components.composer.ComposerVideo;
import org.telegram.ui.Components.composer.ComposerTextTools;
import org.telegram.ui.Components.composer.MessagingUi;
import org.telegram.ui.Stories.recorder.StoryEntry;

/** One explicit submission, optional story, and independent normal-message destinations. */
public class PostComposerActivity extends BaseFragment {
  private static final int MEDIA_REQUEST = 5490;
  private ComposerDraftStore store;
  private String draftId;
  private Runnable afterBotDelivery;
  private long owner;
  private boolean busy, submitted, discarded;
  private EditTextCaption caption;
  private android.widget.Switch myStory, xPost;
  private ComposerSurface.AudienceChoice audience;
  private TextView mediaButton, scheduleButton;
  private ComposerSurface surface;
  private ComposerTextTools textTools;
  private String previewKey;
  private TextView status;
  private Properties record = new Properties();
  private SendMessagesHelper.SendingMediaInfo media;
  private int scheduledAt;
  private final LinkedHashSet<Long> storyExcluded = new LinkedHashSet<>();
  private String scheduleZone = TimeZone.getDefault().getID();
  private final ArrayList<LinkedHashSet<Long>> targets = new ArrayList<>();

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

  private MessagingUi.Colors palette() {
    return new MessagingUi.Colors(
        getThemedColor(Theme.key_windowBackgroundGray),
        getThemedColor(Theme.key_windowBackgroundWhite),
        getThemedColor(Theme.key_windowBackgroundWhiteBlackText),
        getThemedColor(Theme.key_windowBackgroundWhiteGrayText),
        getThemedColor(Theme.key_divider),
        getThemedColor(Theme.key_windowBackgroundGray),
        getThemedColor(Theme.key_windowBackgroundWhiteBlueText));
  }

  @Override
  public View createView(Context c) {
    actionBar.setTitle("Composer");
    actionBar.setBackButtonImage(R.drawable.ic_ab_back);
    actionBar.createMenu().addItem(1, R.drawable.msg_folders).setContentDescription("Saved Drafts");
    actionBar.setActionBarMenuOnItemClick(
        new ActionBar.ActionBarMenuOnItemClick() {
          @Override
          public void onItemClick(int id) {
            if (id == -1) onBackPressed(true);
            else if (id == 1 && !busy && owns())
              showDialog(
                  new ComposerDialog(getContext())
                      .setTitle("Posts and Drafts")
                      .setItems(
                          new String[] {"Saved Drafts", "Scheduled Stories", "Publication History"},
                          (dialog, which) -> {
                            if (which == 0) drafts();
                            else if (which == 1)
                              TenseiStoryScheduler.showQueue(getParentActivity());
                            else TenseiStoryScheduler.showHistory(getParentActivity());
                          })
                      .create());
          }
        });
    caption = new EditTextCaption(c, getResourceProvider());
    caption.setTextSize(17);
    caption.setTextColor(palette().text);
    caption.setHintTextColor(palette().muted);
    caption.setHint("Write a caption…");
    caption.setGravity(Gravity.TOP);
    caption.setMinLines(3);
    caption.setMaxLines(8);
    caption.setInputType(
        android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    textTools = new ComposerTextTools(caption);
    previewKey = null;
    surface =
        new ComposerSurface(
            c,
            caption,
            palette(),
            new ComposerSurface.Actions() {
              private boolean allowed() {
                return owns() && !busy && !submitted;
              }

              public void media() {
                if (allowed()) pickMedia();
              }

              public void format(int action) {
                if (!allowed()) return;
                switch (action) {
                  case 0:
                    caption.makeSelectedBold();
                    break;
                  case 1:
                    caption.makeSelectedItalic();
                    break;
                  case 2:
                    caption.makeSelectedMono();
                    break;
                  case 3:
                    list(false);
                    break;
                  case 4:
                    list(true);
                    break;
                  case 5:
                    link();
                    break;
                  default:
                    PostComposerActivity.this.format();
                }
              }

              public void destination(int kind) {
                if (!allowed()) return;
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

              public void post() {
                if (allowed()) confirm(0);
              }

              public void schedule() {
                if (allowed()) chooseSchedule();
              }

              public void save() {
                if (allowed()) PostComposerActivity.this.save(false);
              }

              public void audience() {
                if (!allowed()) return;
                showDialog(
                    new ComposerDialog(getContext())
                        .setTitle("Story Audience")
                        .setItems(
                            new String[] {
                              "My Contacts", "Everyone", "Close Friends", "Everyone Except"
                            },
                            (dialog, which) -> {
                              if (which != 3) {
                                audience.setSelection(which);
                                return;
                              }
                              ComposerTargetsActivity picker =
                                  new ComposerTargetsActivity(
                                          0,
                                          storyExcluded,
                                          ids -> {
                                            storyExcluded.clear();
                                            for (long id : ids)
                                              if (id != owner) storyExcluded.add(id);
                                            audience.setExcludedCount(storyExcluded.size());
                                            audience.setSelection(3);
                                          })
                                      .setSelectionTitle("Everyone Except");
                              picker.setCurrentAccount(currentAccount);
                              presentFragment(picker);
                            })
                        .create());
              }
            });
    surface.links.bindOwner(owner);
    surface.recipientGroups.setOnClickListener(v -> recipientGroups());
    myStory = surface.myStory;
    xPost = surface.xPost;
    audience = surface.audience;
    mediaButton = surface.mediaTitle;
    scheduleButton = surface.schedule;
    status = surface.status;
    myStory.setOnCheckedChangeListener(
        (button, checked) -> {
          audience.setAlpha(checked ? 1f : .65f);
        });
    audience.setAlpha(myStory.isChecked() ? 1f : .65f);
    fragmentView = surface;
    updateLabels();
    if (draftId != null) load(draftId);
    return surface;
  }

  private boolean canManageRecipients() {
    return owns() && !busy && !submitted && getContext() != null;
  }

  private SharedPreferences recipientStore() {
    return getContext().getSharedPreferences("composer_recipients_v1_" + owner, Context.MODE_PRIVATE);
  }

  private void recipientNotice(String text) {
    Toast.makeText(getContext(), text, Toast.LENGTH_SHORT).show();
  }

  private void recipientGroups() {
    if (!canManageRecipients()) return;
    ArrayList<String> names = new ArrayList<>(recipientStore().getAll().keySet());
    Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
    ArrayList<String> items = new ArrayList<>();
    items.add("Save Current Selection");
    for (String name : names) {
      RecipientGroup saved = new RecipientGroup(recipientStore().getString(name, ";;"));
      items.add(name + "\n" + saved.counts());
    }
    showDialog(new ComposerDialog(getContext())
        .setTitle("Recipient Groups")
        .setItems(items.toArray(new String[0]), (dialog, which) -> {
          if (!canManageRecipients()) return;
          if (which == 0) nameRecipients(null);
          else manageRecipients(names.get(which - 1));
        }).setNegativeButton("Close", null).create());
  }

  private void nameRecipients(String previous) {
    if (!canManageRecipients()) return;
    String data = previous == null ? RecipientGroup.encode(targets) : recipientStore().getString(previous, "");
    if (data.equals(";;") || data.isEmpty()) {
      recipientNotice("Select chats, groups or channels first");
      return;
    }
    EditText field = new EditText(getContext());
    field.setSingleLine(true);
    field.setTypeface(MessagingUi.reportFont(getContext(), false, false));
    field.setHint("Group name");
    field.setHintTextColor(palette().muted);
    field.setTextColor(palette().text);
    field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(48)});
    if (previous != null) {
      field.setText(previous);
      field.selectAll();
    }
    LinearLayout box = new LinearLayout(getContext());
    int pad = AndroidUtilities.dp(20);
    box.setPadding(pad, 0, pad, 0);
    box.addView(field, new LinearLayout.LayoutParams(-1, -2));
    showDialog(new ComposerDialog(getContext())
        .setTitle(previous == null ? "Save Recipient Group" : "Rename Recipient Group")
        .setView(box).setNegativeButton("Cancel", null)
        .setPositiveButton("Save", (dialog, which) -> {
          if (!canManageRecipients()) return;
          String name = field.getText().toString().trim();
          if (name.isEmpty()) {
            recipientNotice("Enter a group name");
            return;
          }
          SharedPreferences prefs = recipientStore();
          for (String existing : prefs.getAll().keySet()) {
            if (!existing.equals(previous) && name.equalsIgnoreCase(existing)) {
              recipientNotice("That group name is already in use");
              return;
            }
          }
          SharedPreferences.Editor edit = prefs.edit();
          if (previous != null) edit.remove(previous);
          edit.putString(name, data).apply();
          recipientNotice("Saved " + name);
        }).create());
  }

  private void manageRecipients(String name) {
    RecipientGroup group = new RecipientGroup(recipientStore().getString(name, ";;"));
    showDialog(new ComposerDialog(getContext()).setTitle(name)
        .setMessage(group.counts())
        .setItems(new String[]{"Add to Selection", "Replace Selection", "Update from Selection", "Rename", "Delete"},
            (dialog, which) -> {
              if (!canManageRecipients()) return;
              if (which <= 1) {
                try {
                  int skipped = group.apply(targets, which == 1, (kind, id) -> {
                    if (kind == 0) {
                      TLRPC.User user = getMessagesController().getUser(id);
                      return user != null && !user.deleted;
                    }
                    return ComposerTargetsActivity.accepts(kind, id, getMessagesController().getChat(-id));
                  });
                  updateLabels();
                  recipientNotice(skipped == 0 ? "Applied " + name : "Skipped " + skipped + " unavailable recipients");
                } catch (IllegalArgumentException unavailable) {
                  recipientNotice(unavailable.getMessage());
                }
                return;
              }
              if (which == 3) {
                nameRecipients(name);
                return;
              }
              boolean delete = which == 4;
              String data = RecipientGroup.encode(targets);
              if (!delete && data.equals(";;")) {
                recipientNotice("Select recipients before updating this group");
                return;
              }
              showDialog(new ComposerDialog(getContext()).setTitle(name)
                  .setMessage(delete ? "Delete this saved group? Your current selection will stay unchanged."
                      : "Replace saved recipients with " + new RecipientGroup(data).counts() + "?")
                  .setNegativeButton("Cancel", null)
                  .setPositiveButton(delete ? "Delete" : "Update", (confirm, index) -> {
                    if (!canManageRecipients()) return;
                    if (delete) recipientStore().edit().remove(name).apply();
                    else recipientStore().edit().putString(name, data).apply();
                    recipientNotice(delete ? "Group deleted" : "Group updated");
                  }).create());
            }).setNegativeButton("Cancel", null).create());
  }

  private void updateLabels() {
    if (surface == null) return;
    for (int i = 0; i < 3; i++) surface.setDestinationCount(i, targets.get(i).size());
    mediaButton.setText(
        media == null ? "Add Photo or Video" : media.isVideo ? "Video Attached" : "Photo Attached");
    surface.mediaSubtitle.setText(media == null ? "One attachment" : "Tap to replace or remove");
    if (media == null) {
      previewKey = null;
      surface.setAttachmentPreview(null);
      return;
    }
    String key = media.path + ":" + new File(media.path).lastModified();
    if (key.equals(previewKey)) return;
    previewKey = key;
    final String path = media.path;
    final boolean video = media.isVideo;
    final ComposerSurface current = surface;
    Utilities.globalQueue.postRunnable(
        () -> {
          android.graphics.Bitmap bitmap = null;
          try {
            if (video)
              bitmap =
                  android.media.ThumbnailUtils.createVideoThumbnail(
                      path, android.provider.MediaStore.Images.Thumbnails.MINI_KIND);
            else {
              android.graphics.BitmapFactory.Options options =
                  new android.graphics.BitmapFactory.Options();
              options.inJustDecodeBounds = true;
              android.graphics.BitmapFactory.decodeFile(path, options);
              options.inSampleSize = 1;
              while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 768)
                options.inSampleSize *= 2;
              options.inJustDecodeBounds = false;
              bitmap = android.graphics.BitmapFactory.decodeFile(path, options);
              if (bitmap != null) {
                android.util.Pair<Integer, Integer> rotation =
                    AndroidUtilities.getImageOrientation(path);
                if (rotation.first != 0 || rotation.second != 0) {
                  android.graphics.Matrix matrix = new android.graphics.Matrix();
                  matrix.postScale(rotation.second == 1 ? -1 : 1, rotation.second == 2 ? -1 : 1);
                  matrix.postRotate(rotation.first);
                  android.graphics.Bitmap corrected =
                      android.graphics.Bitmap.createBitmap(
                          bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
                  if (corrected != bitmap) bitmap.recycle();
                  bitmap = corrected;
                }
              }
            }
          } catch (Exception error) {
            FileLog.e(error);
          }
          final android.graphics.Bitmap image = bitmap;
          AndroidUtilities.runOnUIThread(
              () -> {
                if (owns() && surface == current && key.equals(previewKey))
                  current.setAttachmentPreview(image);
                else if (image != null) image.recycle();
              });
        });
  }

  @Override
  public void onResume() {
    super.onResume();
    if (surface != null) {
      surface.setColors(palette());
      caption.setTextColor(palette().text);
      caption.setHintTextColor(palette().muted);
    }
    if (afterBotDelivery != null && owns()) {
      Runnable complete = afterBotDelivery;
      afterBotDelivery = null;
      AndroidUtilities.runOnUIThread(complete, 350);
    }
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
      "Hyperlink",
      "Remove Link"
    };
    showDialog(
        new ComposerDialog(getContext())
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
                      link();
                      break;
                    case 9:
                      ComposerTextTools.removeLinks(caption);
                  }
                })
            .create());
  }

  private void list(boolean numbered) {
    textTools.toggleList(numbered);
  }

  private void link() {
    android.text.style.URLSpan[] links = ComposerTextTools.linksAtSelection(caption);
    if (links.length == 0) {
      caption.makeSelectedUrl();
      return;
    }
    showDialog(
        new ComposerDialog(getContext())
            .setTitle("Hyperlink")
            .setItems(
                new String[] {"Edit Link", "Remove Link"},
                (dialog, which) -> {
                  if (which == 1) {
                    ComposerTextTools.removeLinks(caption);
                    return;
                  }
                  Editable text = caption.getText();
                  int start = text.getSpanStart(links[0]), end = text.getSpanEnd(links[0]);
                  if (start < 0 || end <= start) return;
                  caption.showInputDialog(
                      "Edit Link",
                      "URL",
                      links[0].getURL(),
                      true,
                      url -> {
                        if (!owns() || busy || submitted || start < 0 || end > caption.length())
                          return;
                        caption.setSelection(start, end);
                        ComposerTextTools.removeLinks(caption);
                        if (!url.trim().isEmpty())
                          caption
                              .getText()
                              .setSpan(
                                  new URLSpanReplacement(url.trim()),
                                  start,
                                  end,
                                  Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        caption.invalidate();
                      });
                })
            .create());
  }

  private void pickMedia() {
    if (submitted) return;
    if (media != null) {
      showDialog(
          new ComposerDialog(getContext())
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
                    status.setText("");
                    save(true);
                  });
            } catch (Exception e) {
              AndroidUtilities.runOnUIThread(
                  () -> {
                    busy = false;
                    status.setText("");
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
    record.setProperty("links", surface.links.collect(false).toString());
    record.setProperty("story", "" + myStory.isChecked());
    record.setProperty("audience", "" + audience.getSelectedItemPosition());
    record.setProperty("x", "" + xPost.isChecked());
    record.setProperty("schedule", "" + scheduledAt);
    record.setProperty("scheduleZone", scheduleZone);
    record.setProperty("storyExcluded", join(storyExcluded));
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
    ArrayList<Boolean> editable = new ArrayList<>();
    int drafts = 0;
    for (String id : ids)
      try {
        Properties p = store.read(id, owner);
        String title = p.getProperty("caption", "").replaceAll("\\s+", " ").trim();
        String type = p.getProperty("media", "").isEmpty() ? "Text"
            : Boolean.parseBoolean(p.getProperty("video")) ? "Video" : "Photo";
        if (title.isEmpty()) {
          String path = p.getProperty("media", "");
          long size = path.isEmpty() ? 0 : new File(path).length();
          title = type + " post" + (size > 0 ? " · " + android.text.format.Formatter.formatShortFileSize(getContext(), size) : "");
        }
        if (title.codePointCount(0, title.length()) > 96)
          title = title.substring(0, title.offsetByCodePoints(0, 96)) + "…";
        int count = 0;
        for (int kind = 0; kind < 3; kind++) {
          String bucket = p.getProperty("targets" + kind, "");
          if (!bucket.isEmpty()) count += bucket.split(",").length;
        }
        boolean draft = "draft".equals(p.getProperty("state"));
        editable.add(draft);
        if (draft) drafts++;
        String state = draft ? "Draft" : "Submitted";
        String date = android.text.format.DateFormat.format("MMM d, yyyy · h:mm a", store.modifiedAt(id)).toString();
        String info = state + " · " + count + (count == 1 ? " recipient" : " recipients");
        if (Boolean.parseBoolean(p.getProperty("story"))) info += " · Story";
        if (Boolean.parseBoolean(p.getProperty("x"))) info += " · X";
        names.add(title + "\n" + date + "\n" + info);
      } catch (Exception e) {
        error(e);
        return;
      }
    showDialog(
        new ComposerDialog(getContext())
            .overview(drafts, ids.size() - drafts)
            .setTitle("Saved Composer Drafts")
            .setNegativeButton("Close", null)
            .setItems(
                names.toArray(new CharSequence[0]),
                (d, n) -> {
                  String id = ids.get(n);
                  showDialog(
                      new ComposerDialog(getContext())
                          .setTitle("Post Details")
                          .setMessage(names.get(n) + (editable.get(n) ? "" :
                              "\n\nCheck the native queues for delivery. Clearing this record won’t cancel a post."))
                          .setItems(
                              editable.get(n) ? new String[] {"Open Draft", "Delete Draft"} : new String[] {"Clear Record"},
                              (a, b) -> {
                                if (editable.get(n) && b == 0) load(id);
                                else
                                  try {
                                    if (!"draft"
                                        .equals(store.read(id, owner).getProperty("state"))) {
                                      showDialog(
                                          new ComposerDialog(getContext())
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
      surface.links.restore(p.getProperty("links", "[]"));
      myStory.setChecked(Boolean.parseBoolean(p.getProperty("story")));
      xPost.setChecked(Boolean.parseBoolean(p.getProperty("x")));
      storyExcluded.clear();
      String excluded = p.getProperty("storyExcluded", "");
      if (!excluded.isEmpty())
        for (String value : excluded.split(",")) storyExcluded.add(Long.parseLong(value));
      audience.setExcludedCount(storyExcluded.size());
      audience.setSelection(Integer.parseInt(p.getProperty("audience", "0")));
      scheduledAt = Integer.parseInt(p.getProperty("schedule", "0"));
      scheduleZone = p.getProperty("scheduleZone", TimeZone.getDefault().getID());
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

  private String scheduleTime(long millis) {
    java.text.SimpleDateFormat f =
        new java.text.SimpleDateFormat("EEE, MMM d yyyy · HH:mm z", Locale.getDefault());
    f.setTimeZone(TimeZone.getTimeZone(scheduleZone));
    return f.format(new Date(millis)) + " (" + scheduleZone + ")";
  }

  private void chooseSchedule() {
    if (submitted) return;
    try {
      if (surface.links.collect(false).length() > 0) {
        error(new IOException("Inline buttons use Post Now. Remove the buttons to schedule a normal post."));
        return;
      }
    } catch (IOException e) {
      error(e);
      return;
    }
    ComposerScheduleView fields =
        new ComposerScheduleView(
            getContext(),
            palette(),
            scheduledAt * 1000L > System.currentTimeMillis() + 60000
                ? scheduledAt * 1000L
                : System.currentTimeMillis() + 5 * 60000,
            TimeZone.getTimeZone(scheduleZone));
    showDialog(
        new ComposerDialog(getContext())
            .setTitle("Schedule Post")
            .setView(fields)
            .setPositiveButton(
                "Review Schedule",
                (dialog, which) -> {
                  long when = fields.selectedTime();
                  if (when < System.currentTimeMillis() + 60000) {
                    error(new IOException("Choose at least one minute in the future"));
                    return;
                  }
                  scheduledAt = (int) (when / 1000);
                  status.setText("Selected: " + scheduleTime(when));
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
      int buttons = surface.links.collect(true).length();
      if (buttons > 0) {
        if (destinations.isEmpty()) throw new IOException("Select Chats, Groups or Channels for inline buttons.");
        if (date > 0) throw new IOException("Use Post Now for inline buttons.");
        if (media == null && caption.getText().toString().trim().isEmpty())
          throw new IOException("Enter a message for the buttons.");
        if (caption.length() > (media == null ? 4096 : 1024))
          throw new IOException("Bot posts allow 4096 characters or 1024 with media.");
        if (media != null && !media.isVideo && new File(media.path).length() > 10L * 1024 * 1024)
          throw new IOException("Bot photos must be 10 MiB or smaller.");
        if (media != null && hasVideoEdits(media.videoEditedInfo))
          throw new IOException("Choose an original video for a bot post.");
      }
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
      String when = date == 0 ? "now" : scheduleTime(date * 1000L);
      String message =
          "Queue "
              + destinations.size()
              + (buttons == 0 ? " Telegram chat/group/channel messages "
                  : " Telegram posts via the PRIME bot with " + buttons + " inline button(s) ")
              + when
              + (myStory.isChecked() ? ", plus My Story (" + audience.getSelectedItem() + ")" : "")
              + "?"
              + (buttons > 0 && needsBotCopy() ? " A smaller video copy will be prepared for Telegram. Your original stays unchanged." : "")
              + (buttons > 0 ? " Review delivery in PRIME Admin. Story and X run only after all bot posts are confirmed." : "")
              + (date > 0 && myStory.isChecked()
                  ? " Android may delay scheduled story publication."
                  : "")
              + (xPost.isChecked()
                  ? " X will prepare a draft now; review and tap Post yourself."
                  : "");
      showDialog(
          new ComposerDialog(getContext())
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
    if (audience.getSelectedItemPosition() == 3) {
      if (!storyExcluded.isEmpty()) {
        TLRPC.TL_inputPrivacyValueDisallowUsers exclude =
            new TLRPC.TL_inputPrivacyValueDisallowUsers();
        for (long id : storyExcluded) {
          TLRPC.User user = getMessagesController().getUser(id);
          if (user == null || user.deleted)
            throw new IOException(
                "Review the Everyone Except list before posting; an excluded user is unavailable");
          TLRPC.InputUser input = getMessagesController().getInputUser(id);
          if (input == null || input instanceof TLRPC.TL_inputUserEmpty)
            throw new IOException("Cannot resolve an excluded user. Review story audience first.");
          exclude.users.add(input);
        }
        entry.privacyRules.add(exclude);
      }
      entry.privacyRules.add(new TLRPC.TL_inputPrivacyValueAllowAll());
    } else if (audience.getSelectedItemPosition() == 1)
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
            story.file = store.prepareStoryCopy(draftId, owner, story.isVideo);
            AndroidUtilities.runOnUIThread(
                () -> {
                  busy = false;
                  if (!owns()) return;
                  caption.setEnabled(true);
                  myStory.setEnabled(true);
                  xPost.setEnabled(true);
                  audience.setEnabled(true);
                  status.setText("");
                  submitReady(date, destinations, story);
                });
          } catch (Exception e) {
            AndroidUtilities.runOnUIThread(
                () -> {
                  busy = false;
                  caption.setEnabled(true);
                  myStory.setEnabled(true);
                  xPost.setEnabled(true);
                  audience.setEnabled(true);
                  status.setText("Story preparation failed. Nothing was queued. You can retry this draft.");
                  error(e);
                });
          }
        });
  }

  // needConvert() also returns true for unedited, non-round gallery videos.
  private static boolean hasVideoEdits(VideoEditedInfo info) {
    return info != null && (info.muted || info.volume != 1f || info.roundVideo
        || !info.mixedSoundInfos.isEmpty() || info.mediaEntities != null || info.paintPath != null
        || info.blurPath != null || info.filterState != null || info.cropState != null
        || info.startTime > 0 || (info.endTime > 0 && info.endTime != info.estimatedDuration
        && info.endTime != info.originalDuration));
  }

  private boolean needsBotCopy() {
    return media != null && media.isVideo && new File(media.path).length() > ComposerVideo.MAX_UPLOAD;
  }

  private volatile boolean cancelBotCopy;

  @Override
  public void onFragmentDestroy() {
    cancelBotCopy = true;
    super.onFragmentDestroy();
  }

  private void prepareBotPost(LinkedHashSet<Long> destinations, StoryEntry story) throws Exception {
    File source = media == null ? null : new File(media.path);
    if (!needsBotCopy()) {
      reviewBotPost(destinations, story, source, false);
      return;
    }
    String expected = draftId;
    File cache = getContext().getCacheDir();
    busy = true;
    surface.links.setVisibility(View.GONE);
    caption.setEnabled(false);
    myStory.setEnabled(false);
    xPost.setEnabled(false);
    audience.setEnabled(false);
    status.setText("Compressing video for Telegram…");
    new Thread(() -> {
      File result = null;
      Exception failure = null;
      try {
        result = ComposerVideo.prepare(source, cache, new MediaController.VideoConvertorListener() {
          public boolean checkConversionCanceled() { return cancelBotCopy; }
          public void didWriteData(long size, float progress) {}
        });
      } catch (Exception e) {
        failure = e;
      }
      File copy = result;
      Exception problem = failure;
      AndroidUtilities.runOnUIThread(() -> {
        busy = false;
        if (cancelBotCopy || !owns() || !expected.equals(draftId) || submitted || getParentActivity() == null) {
          if (copy != null) copy.delete();
          return;
        }
        surface.links.setVisibility(View.VISIBLE);
        caption.setEnabled(true);
        myStory.setEnabled(true);
        xPost.setEnabled(true);
        audience.setEnabled(true);
        status.setText("");
        try {
          if (problem != null) throw problem;
          reviewBotPost(destinations, story, copy, true);
        } catch (Exception e) {
          if (copy != null) copy.delete();
          error(e);
        }
      });
    }, "ComposerVideo").start();
  }

  private void reviewBotPost(LinkedHashSet<Long> destinations, StoryEntry story,
      File attachment, boolean temporary) throws Exception {
    org.json.JSONArray peers = new org.json.JSONArray();
    for (long id : destinations) {
      TLRPC.Chat chat = id < 0 ? getMessagesController().getChat(-id) : null;
      TLRPC.User user = id > 0 ? getMessagesController().getUser(id) : null;
      if (chat == null && (user == null || user.bot || user.deleted))
        throw new IOException("Choose reachable people, groups or channels for bot posts.");
      long target = chat != null && ChatObject.isChannel(chat) ? id - 1000000000000L : id;
      peers.put(new org.json.JSONObject().put("id", Long.toString(target))
          .put("name", chat == null ? UserObject.getUserName(user) : chat.title));
    }
    org.json.JSONObject post = new org.json.JSONObject()
        .put("id", draftId).put("owner", Long.toString(owner))
        .put("message", record.getProperty("caption", ""))
        .put("targets", peers).put("buttons", surface.links.collect(true))
        .put("mediaType", media == null ? "none" : media.isVideo ? "video" : "photo");
    android.os.Bundle args = new android.os.Bundle();
    args.putString(PrimeServiceActivity.ARG_MODE, PrimeServiceActivity.MODE_ADMIN);
    PrimeServiceActivity review = new PrimeServiceActivity(args);
    review.setCurrentAccount(currentAccount);
    String expected = draftId;
    review.setComposerPost(post, attachment, temporary, () -> {
      if (!owns() || !expected.equals(draftId) || submitted) return;
      busy = true;
      afterBotDelivery = () -> {
        busy = false;
        if (owns() && expected.equals(draftId) && !submitted)
          submitReady(0, new LinkedHashSet<>(), story);
      };
    });
    if (!presentFragment(review)) throw new IOException("Unable to open PRIME Admin for review.");
  }

  private void submitReady(int date, LinkedHashSet<Long> destinations, StoryEntry story) {
    if (busy || submitted || !owns()) return;
    try {
      if (date > 0 && date * 1000L < System.currentTimeMillis() + 60000)
        throw new IOException(
            "The selected time is too close or has passed. Choose a new schedule before posting.");
      freeze();
      if (!destinations.isEmpty() && surface.links.collect(true).length() > 0) {
        prepareBotPost(destinations, story);
        return;
      }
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
          new ComposerDialog(getContext())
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
        && (draftId != null || caption.length() > 0 || media != null || surface.links.hasButtons())) save(true);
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
        new ComposerDialog(getContext())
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
