package org.telegram.ui;

import android.content.Context;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.telegram.messenger.*;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.*;

/** Account-bound contact/group/channel multi-selection, also used by New Chat. */
public class ComposerTargetsActivity extends BaseFragment
    implements NotificationCenter.NotificationCenterDelegate {
  public interface Selection {
    void accept(ArrayList<Long> ids);
  }

  private final int kind;
  private final boolean newChat;
  private final Selection callback;
  private final LinkedHashSet<Long> selected = new LinkedHashSet<>();
  private LinearLayout rows;
  private EditText search;
  private long owner;

  public ComposerTargetsActivity(int kind, Collection<Long> ids, Selection callback) {
    this.kind = kind;
    this.newChat = callback == null;
    this.callback = callback;
    if (ids != null) selected.addAll(ids);
  }

  @Override
  public boolean onFragmentCreate() {
    owner = getUserConfig().getClientUserId();
    getNotificationCenter().addObserver(this, NotificationCenter.contactsDidLoad);
    getNotificationCenter().addObserver(this, NotificationCenter.dialogsNeedReload);
    getContactsController().loadContacts(false, 0);
    return super.onFragmentCreate();
  }

  @Override
  public void onFragmentDestroy() {
    getNotificationCenter().removeObserver(this, NotificationCenter.contactsDidLoad);
    getNotificationCenter().removeObserver(this, NotificationCenter.dialogsNeedReload);
    super.onFragmentDestroy();
  }

  @Override
  public void didReceivedNotification(int id, int account, Object... args) {
    refresh();
  }

  @Override
  public View createView(Context c) {
    actionBar.setTitle(
        newChat
            ? "New Chat"
            : kind == 0 ? "Select Chats" : kind == 1 ? "Select Groups" : "Select Channels");
    actionBar.setBackButtonImage(R.drawable.ic_ab_back);
    actionBar.setActionBarMenuOnItemClick(
        new ActionBar.ActionBarMenuOnItemClick() {
          @Override
          public void onItemClick(int id) {
            if (id == -1) finishFragment();
          }
        });
    LinearLayout body = new LinearLayout(c);
    body.setOrientation(1);
    body.setPadding(AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12), 0);
    body.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
    search = new EditText(c);
    search.setSingleLine();
    search.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
    search.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
    search.setHint("Search name, @handle or user ID");
    body.addView(search, new LinearLayout.LayoutParams(-1, AndroidUtilities.dp(56)));
    if (newChat) {
      Button find = new Button(c);
      find.setText("Open Handle / ID");
      find.setOnClickListener(v -> resolve());
      body.addView(find);
    }
    ScrollView scroll = new ScrollView(c);
    rows = new LinearLayout(c);
    rows.setOrientation(1);
    scroll.addView(rows);
    body.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    if (!newChat) {
      Button done = new Button(c);
      done.setText("Use Selected Destinations");
      done.setOnClickListener(
          v -> {
            if (owns()) {
              callback.accept(new ArrayList<>(selected));
              finishFragment();
            }
          });
      body.addView(done);
    }
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int count, int after) {}

          public void onTextChanged(CharSequence s, int start, int before, int count) {
            refresh();
          }

          public void afterTextChanged(Editable e) {}
        });
    fragmentView = body;
    refresh();
    return body;
  }

  private boolean owns() {
    return owner != 0 && owner == getUserConfig().getClientUserId();
  }

  public static boolean accepts(int kind, long id, TLRPC.Chat chat) {
    if (kind == 0) return id > 0;
    return id < 0
        && chat != null
        && (kind == 2
            ? ChatObject.isChannel(chat) && !chat.megagroup
            : !ChatObject.isChannel(chat) || chat.megagroup)
        && !ChatObject.isNotInChat(chat)
        && ChatObject.canWriteToChat(chat)
        && ChatObject.canSendMessages(chat);
  }

  private void refresh() {
    if (rows == null || !owns()) return;
    rows.removeAllViews();
    TreeMap<String, Long> items = new TreeMap<>();
    LinkedHashSet<Long> ids = new LinkedHashSet<>();
    for (TLRPC.Dialog d : getMessagesController().dialogsServerOnly) ids.add(d.id);
    if (kind == 0)
      for (TLRPC.TL_contact contact : getContactsController().contacts) ids.add(contact.user_id);
    ids.addAll(selected);
    String query = search.getText().toString().trim().replace("@", "").toLowerCase(Locale.ROOT);
    for (long id : ids) {
      TLRPC.User u = id > 0 ? getMessagesController().getUser(id) : null;
      TLRPC.Chat chat = id < 0 ? getMessagesController().getChat(-id) : null;
      if (!accepts(kind, id, chat) || u != null && u.deleted) continue;
      String name =
          id > 0
              ? (u == null ? "User " + id : UserObject.getUserName(u))
              : (chat == null ? "" : chat.title);
      String handle = u != null ? u.username : chat != null ? chat.username : null;
      if (!(name + " " + handle + " " + Math.abs(id)).toLowerCase(Locale.ROOT).contains(query))
        continue;
      items.put(name.toLowerCase(Locale.ROOT) + "\u0000" + id, id);
    }
    for (long id : items.values()) {
      TLRPC.User u = id > 0 ? getMessagesController().getUser(id) : null;
      TLRPC.Chat chat = id < 0 ? getMessagesController().getChat(-id) : null;
      String name = id > 0 ? (u == null ? "User " + id : UserObject.getUserName(u)) : chat.title;
      TextView row = newChat ? new TextView(getContext()) : new CheckBox(getContext());
      row.setText(name + "\n" + Math.abs(id));
      row.setTextSize(16);
      row.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
      row.setPadding(AndroidUtilities.dp(8), AndroidUtilities.dp(12), 0, AndroidUtilities.dp(12));
      rows.addView(row, new LinearLayout.LayoutParams(-1, -2));
      if (newChat) row.setOnClickListener(v -> open(id));
      else {
        CheckBox check = (CheckBox) row;
        check.setChecked(selected.contains(id));
        check.setOnCheckedChangeListener(
            (b, checked) -> {
              if (checked) selected.add(id);
              else selected.remove(id);
            });
      }
    }
    if (items.isEmpty()) {
      TextView empty = new TextView(getContext());
      empty.setText("No matching destinations");
      empty.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
      rows.addView(empty);
    }
  }

  private void open(long id) {
    if (!owns()) return;
    Bundle args = new Bundle();
    args.putLong(id > 0 ? "user_id" : "chat_id", Math.abs(id));
    presentFragment(new ChatActivity(args), true);
  }

  private void resolve() {
    if (!owns()) return;
    String value = search.getText().toString().trim();
    if (value.matches("[0-9]+")) {
      try {
        long id = Long.parseLong(value);
        TLRPC.User u = getMessagesController().getUser(id);
        if (u != null && !u.deleted) {
          open(id);
          return;
        }
      } catch (Exception ignored) {
      }
      showDialog(
          new AlertDialog.Builder(getContext())
              .setTitle("User ID Not Found")
              .setMessage(
                  "Telegram cannot resolve an unknown user by ID alone. Enter their @handle or"
                      + " choose a contact.")
              .setPositiveButton("OK", null)
              .create());
    } else if (value.replace("@", "").matches("[A-Za-z0-9_]{4,32}")) {
      getMessagesController().openByUserName(value.replace("@", ""), this, 1);
    }
  }
}
