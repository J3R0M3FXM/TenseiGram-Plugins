package org.telegram.ui.Components;

import java.util.*;
import java.util.function.*;

/** Activity-session resources, isolated by real Telegram owner, account slot and service mode. */
public final class RetainedServiceSessions<T> {
  private final IdentityHashMap<Object, Map<String, Entry<T>>> activities = new IdentityHashMap<>();
  private final Consumer<T> release;

  private static final class Entry<T> {
    final int account;
    final long owner;
    final T value;

    Entry(int a, long o, T v) {
      account = a;
      owner = o;
      value = v;
    }
  }

  public RetainedServiceSessions(Consumer<T> release) {
    this.release = release;
  }

  public synchronized T acquire(
      Object activity, int account, long owner, String mode, Supplier<T> factory) {
    if (activity == null || owner == 0 || !("admin".equals(mode) || "shop".equals(mode)))
      throw new IllegalArgumentException("Invalid service session");
    Map<String, Entry<T>> map = activities.computeIfAbsent(activity, k -> new HashMap<>());
    Iterator<Entry<T>> it = map.values().iterator();
    while (it.hasNext()) {
      Entry<T> e = it.next();
      if (e.account == account && e.owner != owner) {
        it.remove();
        release.accept(e.value);
      }
    }
    String key = account + ":" + owner + ":" + mode;
    Entry<T> e = map.get(key);
    if (e == null) {
      e = new Entry<>(account, owner, factory.get());
      map.put(key, e);
    }
    return e.value;
  }

  public synchronized void clearActivity(Object activity) {
    Map<String, Entry<T>> map = activities.remove(activity);
    if (map != null) for (Entry<T> e : map.values()) release.accept(e.value);
  }

  public synchronized void clearAccount(int account) {
    for (Map<String, Entry<T>> map : activities.values()) {
      Iterator<Entry<T>> it = map.values().iterator();
      while (it.hasNext()) {
        Entry<T> e = it.next();
        if (e.account == account) {
          it.remove();
          release.accept(e.value);
        }
      }
    }
  }
}
