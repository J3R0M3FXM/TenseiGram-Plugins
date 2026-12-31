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
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.composer.ContactListSurface;
import org.telegram.ui.Components.composer.RecipientGroup;
import org.telegram.ui.Components.composer.MessagingUi;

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
  private ContactListSurface surface;
  private BaseAdapter adapter;
  private final ArrayList<Long> visibleIds = new ArrayList<>();
  private EditText search;
  private long owner;
  private String selectionTitle;

  public ComposerTargetsActivity setSelectionTitle(String title) {
    selectionTitle = title;
    return this;
  }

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
    actionBar.setTitle(
        selectionTitle != null
            ? selectionTitle
            : newChat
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
    surface =
        new ContactListSurface(
            c,
            newChat,
            newChat ? "Contacts" : kind == 0 ? "Chats" : kind == 1 ? "Groups" : "Channels",
            palette(),
            this::resolve,
            () -> {
              if (owns()) {
                callback.accept(new ArrayList<>(selected));
                finishFragment();
              }
            });
    search = surface.search;
    if (!newChat && kind == 0 && selectionTitle == null) {
      LinearLayout bulk = new LinearLayout(c);
      int gap = AndroidUtilities.dp(8);
      bulk.setPadding(2 * gap, 0, 2 * gap, gap);
      for (boolean all : new boolean[]{true, false}) {
        TextView button = MessagingUi.action(c, all ? "Select All" : "Deselect All", null, palette(), false);
        button.setTextSize(14);
        button.setOnClickListener(v -> {
          if (!owns()) return;
          RecipientGroup.selectChats(selected, visibleIds, search.getText().toString().trim().length() > 0, all);
          refresh();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        if (!all) params.leftMargin = gap;
        bulk.addView(button, params);
      }
      surface.addView(bulk, surface.indexOfChild(surface.list), new LinearLayout.LayoutParams(-1, -2));
    }
    adapter =
        new BaseAdapter() {
          public int getCount() {
            return visibleIds.isEmpty() ? 1 : visibleIds.size();
          }

          public Object getItem(int position) {
            return visibleIds.isEmpty() ? null : visibleIds.get(position);
          }

          public long getItemId(int position) {
            return visibleIds.isEmpty() ? 0 : visibleIds.get(position);
          }

          @Override
          public int getViewTypeCount() {
            return 2;
          }

          @Override
          public int getItemViewType(int position) {
            return visibleIds.isEmpty() ? 1 : 0;
          }

          @Override
          public boolean isEnabled(int position) {
            return !visibleIds.isEmpty();
          }

          public View getView(int position, View recycled, ViewGroup parent) {
            if (visibleIds.isEmpty()) {
              TextView empty =
                  MessagingUi.text(
                      c,
                      search.length() == 0 ? "No contacts to show" : "No matching contacts",
                      15,
                      false);
              empty.setPadding(
                  AndroidUtilities.dp(20),
                  AndroidUtilities.dp(32),
                  AndroidUtilities.dp(20),
                  AndroidUtilities.dp(32));
              empty.setGravity(Gravity.CENTER);
              empty.setTextColor(palette().muted);
              return empty;
            }
            long id = visibleIds.get(position);
            TLRPC.User user = id > 0 ? getMessagesController().getUser(id) : null;
            TLRPC.Chat chat = id < 0 ? getMessagesController().getChat(-id) : null;
            ContactListSurface.ContactRow row =
                recycled instanceof ContactListSurface.ContactRow
                    ? (ContactListSurface.ContactRow) recycled
                    : new ContactListSurface.ContactRow(c);
            String name =
                user != null
                    ? UserObject.getUserName(user)
                    : chat != null ? chat.title : "Telegram contact";
            if (name == null || name.trim().isEmpty()) name = "Telegram contact";
            String handle = user != null ? user.username : chat != null ? chat.username : null;
            String detail =
                handle != null && !handle.isEmpty()
                    ? "@" + handle
                    : user != null
                        ? LocaleController.formatUserStatus(currentAccount, user)
                        : kind == 2 ? "Channel" : "Group";
            if (search.getText().toString().trim().matches("[0-9]+")) detail = "ID " + Math.abs(id);
            row.bind(
                name,
                detail,
                !newChat,
                selected.contains(id),
                position < visibleIds.size() - 1,
                palette());
            BackupImageView avatar;
            if (row.avatar.getChildCount() > 0
                && row.avatar.getChildAt(0) instanceof BackupImageView)
              avatar = (BackupImageView) row.avatar.getChildAt(0);
            else {
              row.avatar.removeAllViews();
              avatar = new BackupImageView(c);
              avatar.setRoundRadius(AndroidUtilities.dp(22));
              row.avatar.addView(avatar, new FrameLayout.LayoutParams(-1, -1));
            }
            AvatarDrawable drawable = new AvatarDrawable();
            if (user != null) drawable.setInfo(currentAccount, user);
            else if (chat != null) drawable.setInfo(currentAccount, chat);
            avatar.getImageReceiver().setCurrentAccount(currentAccount);
            avatar.setForUserOrChat(user != null ? user : chat, drawable);
            return row;
          }
        };
    surface.list.setAdapter(adapter);
    surface.list.setOnItemClickListener(
        (parent, view, position, id) -> {
          if (visibleIds.isEmpty() || !owns()) return;
          long target = visibleIds.get(position);
          if (newChat) open(target);
          else {
            if (!selected.add(target)) selected.remove(target);
            adapter.notifyDataSetChanged();
            surface.setCount(visibleIds.size(), selected.size());
          }
        });
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int a, int count, int after) {}

          public void onTextChanged(CharSequence s, int start, int before, int count) {
            refresh();
          }

          public void afterTextChanged(Editable e) {}
        });
    fragmentView = surface;
    refresh();
    return surface;
  }

  @Override
  public void onResume() {
    super.onResume();
    if (surface != null) {
      surface.setColors(palette());
      refresh();
    }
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
    if (surface == null || !owns()) return;
    TreeMap<String, Long> items = new TreeMap<>();
    LinkedHashSet<Long> ids = new LinkedHashSet<>();
    String query = search.getText().toString().trim().replace("@", "").toLowerCase(Locale.ROOT);
    if (!newChat || !query.isEmpty())
      for (TLRPC.Dialog dialog : getMessagesController().dialogsServerOnly) ids.add(dialog.id);
    if (kind == 0)
      for (TLRPC.TL_contact contact : getContactsController().contacts) ids.add(contact.user_id);
    ids.addAll(selected);
    for (long id : ids) {
      TLRPC.User user = id > 0 ? getMessagesController().getUser(id) : null;
      TLRPC.Chat chat = id < 0 ? getMessagesController().getChat(-id) : null;
      if (!accepts(kind, id, chat) || id > 0 && (user == null || user.deleted)) continue;
      String name = user != null ? UserObject.getUserName(user) : chat.title;
      String handle = user != null ? user.username : chat.username;
      if (!(name + " " + handle + " " + Math.abs(id)).toLowerCase(Locale.ROOT).contains(query))
        continue;
      items.put(name.toLowerCase(Locale.ROOT) + "\u0000" + id, id);
    }
    visibleIds.clear();
    visibleIds.addAll(items.values());
    surface.setCount(visibleIds.size(), selected.size());
    if (adapter != null) adapter.notifyDataSetChanged();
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
    } else if (value.replace("@", "").matches("[A-Za-z0-9_]{1,32}")) {
      getMessagesController().openByUserName(value.replace("@", ""), this, 1);
    }
  }
}
