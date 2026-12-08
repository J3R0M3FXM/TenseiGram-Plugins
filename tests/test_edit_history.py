"""Run the actual Java revision codec without downloading Android or Gradle."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'TMessagesProj/src/main/java/org/telegram/messenger/TenseiEditHistoryData.java'

class EditHistoryTests(unittest.TestCase):
    def test_revision_roundtrip_limits_empty_unicode_and_duplicate_edits(self):
        harness = r'''
import org.telegram.messenger.TenseiEditHistoryData;
import java.util.*;
public class HistoryTest {
    static void check(boolean value) { if(!value) throw new AssertionError(); }
    public static void main(String[] args) throws Exception {
        ArrayList<TenseiEditHistoryData.Revision> list=new ArrayList<>();
        TenseiEditHistoryData.append(list,TenseiEditHistoryData.revision("Original\u001e\n你好",100,true));
        TenseiEditHistoryData.append(list,TenseiEditHistoryData.revision("Edited",200,false));
        TenseiEditHistoryData.append(list,TenseiEditHistoryData.revision("Edited",201,false));
        check(list.size()==2);
        list=TenseiEditHistoryData.decode(TenseiEditHistoryData.encode(list));
        check(list.get(0).original && list.get(0).date==100 && list.get(0).text.equals("Original\u001e\n你好"));
        check(!list.get(1).original && list.get(1).date==200);
        for(int i=0;i<20;i++) TenseiEditHistoryData.append(list,TenseiEditHistoryData.revision("Edit "+i,300+i,false));
        check(list.size()==8 && list.get(0).original && list.get(7).text.equals("Edit 19"));
        TenseiEditHistoryData.append(list,TenseiEditHistoryData.revision("",400,false));
        list=TenseiEditHistoryData.decode(TenseiEditHistoryData.encode(list));
        check(list.get(7).text.isEmpty());
        String prefix="x".repeat(2047)+"\ud83d\ude00";
        TenseiEditHistoryData.Revision longText=TenseiEditHistoryData.revision(prefix+"a",500,false);
        check(longText.truncated && longText.text.length()==2047);
        check(!longText.digest.equals(TenseiEditHistoryData.revision(prefix+"b",501,false).digest));
        check(TenseiEditHistoryData.decode(null).isEmpty());
        try { TenseiEditHistoryData.decode("broken data");throw new AssertionError(); } catch(java.io.IOException expected) {}
        String valid=TenseiEditHistoryData.encode(list);
        try { TenseiEditHistoryData.decode(valid.substring(0,valid.length()/2));throw new AssertionError(); } catch(java.io.IOException expected) {}
    }
}
'''
        with tempfile.TemporaryDirectory(prefix='pluginlab-history-') as folder:
            java = Path(folder) / 'HistoryTest.java'
            java.write_text(harness)
            subprocess.run(['javac', '-d', folder, str(SOURCE), str(java)], check=True, capture_output=True)
            subprocess.run(['java', '-cp', folder, 'HistoryTest'], check=True, capture_output=True)

if __name__ == '__main__':
    unittest.main()

class EditHistoryDatabaseTests(unittest.TestCase):
    def test_account_databases_keys_persistence_and_history_eviction(self):
        import re
        import sqlite3
        source = (SOURCE.parent / 'TenseiEditHistory.java').read_text()
        schema = re.search(r'executeFast\("(CREATE TABLE[^"\n]+)"', source).group(1)
        insert = re.search(r'executeFast\("(REPLACE INTO[^"\n]+)"', source).group(1)
        lookup = re.search(r'queryFinalized\("(SELECT data[^"\n]+)"', source).group(1)
        count_limit = int(re.search(r'MAX_MESSAGES=(\d+)', source).group(1))
        prune = re.search(r'executeFast\("(DELETE FROM[^"\n]+)"\+MAX_MESSAGES\+"(\))"', source)
        prune_sql = prune.group(1) + str(count_limit) + prune.group(2)
        with tempfile.TemporaryDirectory(prefix='pluginlab-history-db-') as folder:
            first = str(Path(folder) / 'account0.db')
            one, two = sqlite3.connect(first), sqlite3.connect(':memory:')
            for db in (one, two):
                db.execute(schema)
            one.execute(insert, (10, 7, 'account0-dialog10', 1))
            one.execute(insert, (20, 7, 'account0-dialog20', 2))
            two.execute(insert, (10, 7, 'account1-dialog10', 3))
            self.assertEqual(one.execute(lookup, (10, 7)).fetchone()[0], 'account0-dialog10')
            self.assertEqual(one.execute(lookup, (20, 7)).fetchone()[0], 'account0-dialog20')
            self.assertEqual(two.execute(lookup, (10, 7)).fetchone()[0], 'account1-dialog10')
            one.commit(); one.close()
            one = sqlite3.connect(first)
            self.assertEqual(one.execute(lookup, (10, 7)).fetchone()[0], 'account0-dialog10')
            for mid in range(count_limit + 10):
                one.execute(insert, (30, mid, 'revision', 10 + mid))
            one.execute(prune_sql)
            self.assertEqual(one.execute('SELECT count(*) FROM tensei_edit_history').fetchone()[0], count_limit)
            self.assertIsNotNone(one.execute(lookup, (30, count_limit + 9)).fetchone())
            self.assertIsNone(one.execute(lookup, (10, 7)).fetchone())
            one.close(); two.close()
