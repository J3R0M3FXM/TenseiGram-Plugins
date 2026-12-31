package org.telegram.ui.Components.composer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

final class ComposerPresets {
  static final int LIMIT = 12;
  static final java.util.List<String> DEFAULTS = Arrays.asList(
      "ORDER NOW\nhttps://t.me/primenetworkphbot?startapp=shop",
      "CHAT SUPPORT\nhttps://t.me/PrimeCorePH?direct",
      "SYSTEM ADMIN\nhttps://t.me/PrimoYelo",
      "FOLLOW US\nhttps://x.com/PrimeCorePH",
      "GROUP CHAT\nhttps://t.me/PrimeraClase");

  static String validate(String label, String url) throws IOException {
    if (label.isEmpty() || label.length() > 64 || label.contains("\n") || label.contains("\r")) throw new IOException("Enter a label or remove the empty button.");
    if (url.matches("(?i)tg://resolve[?]domain=[a-z0-9_]{3,64}(&(start|startapp|startgroup)=[a-z0-9_-]{1,512})?"))
      url = "https://t.me/" + url.substring("tg://resolve?domain=".length()).replace('&', '?');
    if ("https://x.com/PrimeCorePH".equals(url)) return url;
    if (url.length() > 2048 || !url.matches("(?i)https://t[.]me/[a-z0-9_+][^\\s<>\"'\\\\]*"))
      throw new IOException("Use a Telegram deep link or https://x.com/PrimeCorePH.");
    return url;
  }

  static String key(String label, String url) throws IOException {
    return label + "\n" + validate(label, url);
  }

  static ArrayList<String> available(Set<String> saved, Set<String> used) {
    ArrayList<String> result = new ArrayList<>(DEFAULTS);
    for (String key : new TreeSet<>(saved)) if (!DEFAULTS.contains(key)) result.add(key);
    result.removeAll(used);
    return result;
  }

  static final String ORDER_NOW = DEFAULTS.get(0);

  static int limit(boolean solo) {
    return solo ? LIMIT - 1 : LIMIT;
  }

  static int row(int index, boolean solo) {
    return (index + (solo ? 1 : 0)) / 2 + 1;
  }
}
