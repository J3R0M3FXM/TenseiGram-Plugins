"""Execute the real retention helper against persistent fake Android preferences."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'TMessagesProj/src/main/java/org/telegram/messenger/TenseiDeletedMessages.java'

class RetentionTests(unittest.TestCase):
    def test_account_dialog_isolation_self_delete_echo_and_restart(self):
        # UI-only icon/view-once helpers are excluded; state methods are compiled unchanged.
        source = SOURCE.read_text().split('    public static boolean keepViewOnce')[0] + '}\n'
        stubs = {
            'android/content/SharedPreferences.java': '''package android.content;
import java.util.*;
public class SharedPreferences {
 private final Map<String,Object> data=new HashMap<>();
 public boolean contains(String k){return data.containsKey(k);}
 public boolean getBoolean(String k,boolean d){return (Boolean)data.getOrDefault(k,d);}
 public long getLong(String k,long d){return (Long)data.getOrDefault(k,d);}
 public Map<String,?> getAll(){return new HashMap<>(data);}
 public Editor edit(){return new Editor();}
 public class Editor {
 public Editor putBoolean(String k,boolean v){data.put(k,v);return this;}
 public Editor putLong(String k,long v){data.put(k,v);return this;}
 public Editor remove(String k){data.remove(k);return this;}
 public void apply(){}
 }
}''',
            'org/telegram/tgnet/TLRPC.java': 'package org.telegram.tgnet; public class TLRPC {}',
            'org/telegram/messenger/ApplicationLoader.java': '''package org.telegram.messenger;
import java.util.*;import android.content.SharedPreferences;
public class ApplicationLoader { public static final ApplicationLoader applicationContext=new ApplicationLoader();
private final Map<String,SharedPreferences> prefs=new HashMap<>();
public SharedPreferences getSharedPreferences(String name,int mode){return prefs.computeIfAbsent(name,k->new SharedPreferences());}}
''',
            'org/telegram/messenger/UserConfig.java': '''package org.telegram.messenger;
public class UserConfig { public static final int MAX_ACCOUNT_COUNT=3; public static UserConfig[] users={new UserConfig(10),new UserConfig(20),new UserConfig(0)};
long id;UserConfig(long i){id=i;}public static UserConfig getInstance(int a){return users[a];}public long getClientUserId(){return id;}public boolean isClientActivated(){return id!=0;}}
''',
            'org/telegram/messenger/MessageObject.java': '''package org.telegram.messenger;public class MessageObject {
public int currentAccount;public boolean isDeletedByPeer;public long getDialogId(){return 50;}public int getId(){return 7;}}
''',
            'org/telegram/messenger/RetentionTest.java': '''package org.telegram.messenger;
import java.util.*;
public class RetentionTest {
static void check(boolean b){if(!b)throw new AssertionError();}
public static void main(String[] args)throws Exception {
ApplicationLoader.applicationContext.getSharedPreferences("tensei_deleted_msgs",0).edit().putBoolean("50_7",true).apply();
// Ambiguous legacy metadata must not assign another account's deleted flag.
check(!TenseiDeletedMessages.isDeleted(0,50,7));
TenseiDeletedMessages.markDeleted(0,50,7);
check(TenseiDeletedMessages.isDeleted(0,50,7));check(!TenseiDeletedMessages.isDeleted(1,50,7));check(!TenseiDeletedMessages.isDeleted(0,60,7));
TenseiDeletedMessages.markSelfDeleted(0,50,new ArrayList<>(Arrays.asList(7)));
for(int i=0;i<4;i++){check(TenseiDeletedMessages.isSelfDeleted(0,50,7));TenseiDeletedMessages.markDeleted(0,50,7);check(!TenseiDeletedMessages.isDeleted(0,50,7));}
// Account slot reuse cannot inherit another Telegram user's markers.
UserConfig.users[0]=new UserConfig(30);check(!TenseiDeletedMessages.isSelfDeleted(0,50,7));
UserConfig.users[0]=new UserConfig(10);
java.lang.reflect.Field f=TenseiDeletedMessages.class.getDeclaredField("migrated");f.setAccessible(true);((Set<?>)f.get(null)).clear();
check(TenseiDeletedMessages.isSelfDeleted(0,50,7));check(!TenseiDeletedMessages.isDeleted(0,50,7));
MessageObject obj=new MessageObject();obj.isDeletedByPeer=true;check(!TenseiDeletedMessages.isDeleted(obj));
TenseiDeletedMessages.markDeleted(1,50,7);check(TenseiDeletedMessages.isDeleted(1,50,7));
}}
'''}
        with tempfile.TemporaryDirectory(prefix='pluginlab-retention-') as folder:
            base = Path(folder)
            for name, text in stubs.items():
                path = base / name; path.parent.mkdir(parents=True, exist_ok=True); path.write_text(text)
            actual = base / 'org/telegram/messenger/TenseiDeletedMessages.java'; actual.write_text(source)
            result = subprocess.run(['javac', '-d', folder] + [str(p) for p in base.rglob('*.java')], capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stderr)
            result = subprocess.run(['java','-cp',folder,'org.telegram.messenger.RetentionTest'], capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stderr)
