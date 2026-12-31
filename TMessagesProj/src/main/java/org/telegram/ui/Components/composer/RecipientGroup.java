package org.telegram.ui.Components.composer;

import java.util.*;

/** Account-local snapshot of the three Telegram destination buckets. */
public final class RecipientGroup {
  private final ArrayList<LinkedHashSet<Long>> members = new ArrayList<>();

  public RecipientGroup(String encoded) {
    String[] buckets = encoded.split(";", -1);
    if (buckets.length != 3) throw new IllegalArgumentException("Invalid recipient group");
    HashSet<Long> seen = new HashSet<>();
    for (int kind = 0; kind < 3; kind++) {
      LinkedHashSet<Long> bucket = new LinkedHashSet<>();
      members.add(bucket);
      if (buckets[kind].isEmpty()) continue;
      for (String value : buckets[kind].split(",")) {
        long id = Long.parseLong(value);
        if (id == 0 || id == Long.MIN_VALUE || (id > 0) != (kind == 0))
          throw new IllegalArgumentException("Invalid destination");
        if (seen.add(id)) bucket.add(id);
      }
    }
  }

  public static String encode(List<? extends Set<Long>> targets) {
    StringBuilder result = new StringBuilder();
    for (int kind = 0; kind < 3; kind++) {
      if (kind > 0) result.append(';');
      boolean first = true;
      for (long id : targets.get(kind)) {
        if (!first) result.append(',');
        result.append(id);
        first = false;
      }
    }
    return result.toString();
  }

  public String counts() {
    return members.get(0).size() + " chats · " + members.get(1).size() + " groups · "
        + members.get(2).size() + " channels";
  }

  public interface Available {
    boolean check(int kind, long id);
  }

  public int apply(List<? extends Set<Long>> targets, boolean replace, Available available) {
    int skipped = 0;
    ArrayList<LinkedHashSet<Long>> next = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      next.add(new LinkedHashSet<>());
      for (long id : members.get(i)) {
        if (available.check(i, id)) next.get(i).add(id);
        else skipped++;
      }
    }
    if (next.get(0).isEmpty() && next.get(1).isEmpty() && next.get(2).isEmpty())
      throw new IllegalArgumentException("No saved recipients are currently available");
    for (int i = 0; i < 3; i++) {
      Set<Long> bucket = targets.get(i);
      if (replace) bucket.clear();
      else for (int j = 0; j < 3; j++) if (j != i) bucket.removeAll(next.get(j));
      bucket.addAll(next.get(i));
    }
    return skipped;
  }

  public static void selectChats(Set<Long> selected, Collection<Long> visible, boolean filtered, boolean all) {
    if (all) selected.addAll(visible);
    else if (filtered) selected.removeAll(visible);
    else selected.clear();
  }
}
