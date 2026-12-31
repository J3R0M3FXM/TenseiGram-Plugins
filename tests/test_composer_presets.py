from pathlib import Path
import subprocess
import tempfile
import unittest


class ComposerPresetsTest(unittest.TestCase):
    def test_deep_links_selection_and_layout(self):
        folder = Path('TMessagesProj/src/main/java/org/telegram/ui/Components/composer')
        with tempfile.TemporaryDirectory() as tmp:
            test = Path(tmp, 'PresetTest.java')
            test.write_text(r'''
package org.telegram.ui.Components.composer;
import java.io.IOException;
import java.util.*;
import static org.telegram.ui.Components.composer.ComposerPresets.*;

public class PresetTest {
  public static void main(String[] args) throws Exception {
    String custom = key("Contact us", "tg://resolve?domain=prime_support&start=help");
    assert custom.equals("Contact us\nhttps://t.me/prime_support?start=help");
    Set<String> saved = new HashSet<>(Collections.singleton(custom));
    Set<String> used = new HashSet<>();
    assert DEFAULTS.equals(Arrays.asList(
      "ORDER NOW\nhttps://t.me/primenetworkphbot?startapp=shop",
      "CHAT SUPPORT\nhttps://t.me/PrimeCorePH?direct",
      "SYSTEM ADMIN\nhttps://t.me/PrimoYelo",
      "FOLLOW US\nhttps://x.com/PrimeCorePH",
      "GROUP CHAT\nhttps://t.me/PrimeraClase"));
    for (String preset : DEFAULTS) {
      String[] pair = preset.split("\n", 2);
      assert key(pair[0], pair[1]).equals(preset);
    }
    assert available(saved, used).size() == 6;
    used.add(DEFAULTS.get(0));
    used.add(custom);
    assert available(saved, used).equals(DEFAULTS.subList(1, 5));
    assert saved.contains(custom);
    assert available(saved, Collections.emptySet()).contains(custom);
    for (String bad : Arrays.asList("https://t.me.evil.com/x", "tg://settings",
            "https://x.com/other", "https://x.com/PrimeCorePH?redirect=bad", "https://example.com", "https://t.me/foo bar", "")) {
      try { key("Contact", bad); throw new AssertionError(bad); }
      catch (IOException expected) {}
    }
    assert LIMIT == 12;
    assert ORDER_NOW.equals(DEFAULTS.get(0));
    assert limit(true) == 11 && limit(false) == 12;
    int[] solo = new int[7];
    for (int i = 0; i < 5; i++) solo[row(i, true)]++;
    assert Arrays.equals(solo, new int[]{0,1,2,2,0,0,0});
    assert row(10, true) == 6;
    for (int count = 1; count <= LIMIT; count++) {
      int[] widths = new int[7];
      for (int i = 0; i < count; i++) widths[row(i, false)]++;
      for (int j = 1; j <= (count+1)/2; j++)
        assert widths[j] == (2*j > count ? 1 : 2);
    }
  }
}
''')
            subprocess.run(['javac', '-d', tmp, folder / 'ComposerPresets.java', test], check=True)
            subprocess.run(['java', '-ea', '-cp', tmp,
                            'org.telegram.ui.Components.composer.PresetTest'], check=True)
