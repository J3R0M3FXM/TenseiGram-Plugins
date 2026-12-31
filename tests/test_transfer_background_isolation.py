from pathlib import Path
import re
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class BackgroundTransferTests(unittest.TestCase):
    def run_java(self, source):
        with tempfile.TemporaryDirectory() as tmp:
            path=Path(tmp)/'BackgroundTest.java';path.write_text(source)
            built=subprocess.run(['javac','-d',tmp,str(path)],capture_output=True,text=True)
            self.assertEqual(0,built.returncode,built.stderr)
            result=subprocess.run(['java','-ea','-cp',tmp,'BackgroundTest'],capture_output=True,text=True,timeout=10)
            self.assertEqual(0,result.returncode,result.stderr)

    def test_real_upload_checkpoint_uses_byte_offsets_including_large_files(self):
        source=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/FileUploadOperation.java').read_text()
        expression=re.search(r'final long currentRequestBytesOffset = ([^;]+);',source).group(1)
        self.run_java('''public class BackgroundTest {
static long offset(int currentRequestPartNum,int uploadChunkSize,int currentRequestBytes){return '''+expression+''';}
public static void main(String[] args){
 if(offset(0,131072,131072)!=131072)throw new AssertionError();
 if(offset(3,131072,131072)!=524288)throw new AssertionError("Part number persisted as byte position");
 if(offset(7,524288,123)!=3670139)throw new AssertionError("Short last part wrong");
 if(offset(10000,524288,524288)!=5243404288L)throw new AssertionError("Large upload overflow");
}}''')

    def test_old_invalid_resume_checkpoints_are_rejected(self):
        source=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/FileUploadOperation.java').read_text()
        code=source[source.index('    private static boolean validResumeOffset('):source.index('    public FileUploadOperation(')]
        self.run_java('public class BackgroundTest {'+code+'''
public static void main(String[] args){
 if(!validResumeOffset(131072,1000000,131072))throw new AssertionError();
 for(long wrong:new long[]{0,-1,131076,1000000,1048576})if(validResumeOffset(wrong,1000000,131072))throw new AssertionError("Unsafe old checkpoint accepted");
 if(validResumeOffset(1,10,0))throw new AssertionError();
 if(!validResumeOffset(3L*1024*1024*1024,4L*1024*1024*1024,1048576))throw new AssertionError("Large valid checkpoint rejected");
}}''')

    def test_keepalive_refreshes_only_active_accounts_and_stops_when_opted_out(self):
        source=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/TenseiKeepAliveService.java').read_text()
        body=source[source.index('    private final Runnable listen ='):source.index('    public static void start(')]
        body=body.replace('org.telegram.tgnet.ConnectionsManager','ConnectionsManager')
        self.run_java('''public class BackgroundTest {
static class TenseiConfig{static boolean foregroundKeepAlive;}
static class UserConfig{static final int MAX_ACCOUNT_COUNT=3;static UserConfig getInstance(int id){return new UserConfig(id);}int id;UserConfig(int i){id=i;}boolean isClientActivated(){return id!=1;}}
static class ConnectionsManager {static ConnectionsManager[] all={new ConnectionsManager(),new ConnectionsManager(),new ConnectionsManager()};int resumes;boolean push;static ConnectionsManager getInstance(int i){return all[i];}void setPushConnectionEnabled(boolean enabled){push=enabled;}void resumeNetworkMaybe(){resumes++;}}
static class Monitor{int scheduled;void postDelayed(Runnable r,long delay){if(delay!=30000)throw new AssertionError();scheduled++;}}
final Monitor monitor=new Monitor();int stopped;void stopSelf(){stopped++;}
'''+body+'''
public static void main(String[] args){BackgroundTest host=new BackgroundTest();
 host.listen.run();if(host.stopped!=1||host.monitor.scheduled!=0)throw new AssertionError("Opt-out ignored");
 TenseiConfig.foregroundKeepAlive=true;host.listen.run();
 if(!ConnectionsManager.all[0].push||!ConnectionsManager.all[2].push||ConnectionsManager.all[1].resumes!=0||host.monitor.scheduled!=1)throw new AssertionError("Account isolation or native refresh wrong");
 TenseiConfig.foregroundKeepAlive=false;host.listen.run();if(ConnectionsManager.all[0].resumes!=1||host.stopped!=2)throw new AssertionError();
}}''')

    def test_upload_work_queue_is_separate_for_each_account(self):
        source=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/FileUploadOperation.java').read_text()
        code=source[source.index('    private static final java.util.HashMap<Integer, DispatchQueue> uploadQueues'):source.index('    private volatile boolean userPaused;')]
        self.run_java('''public class BackgroundTest {
static class DispatchQueue{final String name;DispatchQueue(String n){name=n;}}
int currentAccount;
'''+code+'''
public static void main(String[] args){BackgroundTest a=new BackgroundTest(),b=new BackgroundTest();
 b.currentAccount=1;DispatchQueue first=a.uploadQueue();
 if(first!=a.uploadQueue()||first==b.uploadQueue()||!first.name.equals("fileUpload0"))throw new AssertionError("Upload execution queue isolation failed");
}}''')

    def test_background_setting_uses_own_account_and_respects_global_override(self):
        source=(ROOT/'TMessagesProj/src/main/java/org/telegram/tgnet/ConnectionsManager.java').read_text()
        code=source[source.index('    public boolean isPushConnectionEnabled()'):source.index('    public long getCurrentTimeMillis()')]
        self.run_java('''public class BackgroundTest {
int currentAccount;
static class SharedPreferences{boolean explicit,value;boolean contains(String k){return explicit;}boolean getBoolean(String k,boolean fallback){return value;}}
static class MessagesController{static SharedPreferences global=new SharedPreferences();static SharedPreferences[] local={new SharedPreferences(),new SharedPreferences()};static SharedPreferences getGlobalNotificationsSettings(){return global;}static SharedPreferences getMainSettings(int account){return local[account];}}
'''+code+'''
public static void main(String[] args){BackgroundTest host=new BackgroundTest();host.currentAccount=1;
 MessagesController.local[1].value=true;if(!host.isPushConnectionEnabled())throw new AssertionError("Wrong account setting");
 host.currentAccount=0;if(host.isPushConnectionEnabled())throw new AssertionError("Settings leaked across accounts");
 MessagesController.global.explicit=true;MessagesController.global.value=false;
 host.currentAccount=1;if(host.isPushConnectionEnabled())throw new AssertionError("Global opt-out ignored");
}}''')
