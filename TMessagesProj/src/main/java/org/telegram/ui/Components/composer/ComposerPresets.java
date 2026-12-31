package org.telegram.ui.Components.composer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

final class ComposerPresets {
  static final int LIMIT = 12;
  private static final String BOT = "https://t.me/primenetworkphbot?startapp=";
  static final java.util.List<String> DEFAULTS = Arrays.asList(
      "Open PRIME Core\n" + BOT + "shop",
      "Rewards & Points\n" + BOT + "rewards",
      "View Media\n" + BOT + "media");

  static String validate(String label, String url) throws IOException {
    if (label.isEmpty() || label.length() > 64 || label.contains("\n") || label.contains("\r")) throw new IOException("Enter a label or remove the empty button.");
    if (url.matches("(?i)tg://resolve[?]domain=[a-z0-9_]{3,64}(&(start|startapp|startgroup)=[a-z0-9_-]{1,512})?"))
      url = "https://t.me/" + url.substring("tg://resolve?domain=".length()).replace('&', '?');
    if (url.length() > 2048 || !url.matches("(?i)https://t[.]me/[a-z0-9_+][^\\s<>\"'\\\\]*"))
      throw new IOException("Enter a Telegram deep link such as https://t.me/primenetworkphbot?startapp=shop");
    return url;
  }

  static String key(String label, String url) throws IOException {
    return label + "\n" + validate(label, url);
  }

  static ArrayList<String> available(Set<String> saved, Set<String> used) {
    ArrayList<String> result = new ArrayList<>(DEFAULTS);
    result.addAll(new TreeSet<>(saved));
    result.removeAll(used);
    return result;
  }

  static int row(int index) {
    return index / 2 + 1;
  }
}
