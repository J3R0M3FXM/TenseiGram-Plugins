import pathlib
import subprocess
import tempfile
import unittest


class ComposerRecipients(unittest.TestCase):
    def test_mixed_groups_and_chat_filters(self):
        source = pathlib.Path('TMessagesProj/src/main/java/org/telegram/ui/Components/composer/RecipientGroup.java')
        with tempfile.TemporaryDirectory() as tmp:
            test = pathlib.Path(tmp, 'Check.java')
            test.write_text("""
import java.util.*;
import org.telegram.ui.Components.composer.RecipientGroup;
public class Check {
  public static void main(String[] args) {
    List<Set<Long>> selected = Arrays.asList(new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>());
    RecipientGroup group = new RecipientGroup("5000000000,12;-34;-56");
    group.apply(selected, true, (kind,id) -> true);
    assert RecipientGroup.encode(selected).equals("5000000000,12;-34;-56");
    RecipientGroup extra = new RecipientGroup("12,99;-34;-78");
    assert extra.apply(selected, false, (kind,id) -> id != -78) == 1;
    assert RecipientGroup.encode(selected).equals("5000000000,12,99;-34;-56");
    RecipientGroup.selectChats(selected.get(0), Arrays.asList(12L,99L),true,false);
    assert RecipientGroup.encode(selected).equals("5000000000;-34;-56");
    RecipientGroup.selectChats(selected.get(0), Arrays.asList(12L,99L),true,true);
    RecipientGroup.selectChats(selected.get(0), Arrays.asList(99L),false,false);
    assert RecipientGroup.encode(selected).equals(";-34;-56");
    try {
      group.apply(selected,true,(kind,id) -> false);
      throw new AssertionError();
    } catch (IllegalArgumentException expected) {}
    assert RecipientGroup.encode(selected).equals(";-34;-56");
    extra.apply(selected,true,(kind,id) -> true);
    assert RecipientGroup.encode(selected).equals("12,99;-34;-78");
  }
}
""")
            subprocess.run(['javac', '-d', tmp, str(source), str(test)], check=True)
            subprocess.run(['java', '-ea', '-cp', tmp, 'Check'], check=True)
