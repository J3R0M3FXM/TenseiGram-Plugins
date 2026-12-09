from pathlib import Path
import subprocess
import tempfile
import unittest
ROOT=Path(__file__).resolve().parents[1]

class EngineStartupTests(unittest.TestCase):
    def test_real_exit_reasons_preserve_choices_and_only_crashes_trigger_recovery(self):
        source=(ROOT/'TMessagesProj/src/main/java/com/exteragram/messenger/plugins/PluginsController.java').read_text()
        constructor=source.split('    private PluginsController() {',1)[1].split('    public boolean isAutoStartEnabled()',1)[0].rsplit('}',1)[0]
        methods=source.split('    public boolean isAutoStartEnabled()',1)[1].split('    public File getPluginsDir()',1)[0]
        files={
'android/content/SharedPreferences.java':'''package android.content;import java.util.*;public class SharedPreferences {
public Map<String,Object> data=new HashMap<>();public boolean getBoolean(String k,boolean d){return (boolean)data.getOrDefault(k,d);}public String getString(String k,String d){return (String)data.getOrDefault(k,d);}public int getInt(String k,int d){return (int)data.getOrDefault(k,d);}public long getLong(String k,long d){return (long)data.getOrDefault(k,d);}public SharedPreferences edit(){return this;}public SharedPreferences putBoolean(String k,boolean v){data.put(k,v);return this;}public SharedPreferences putInt(String k,int v){data.put(k,v);return this;}public SharedPreferences putLong(String k,long v){data.put(k,v);return this;}public SharedPreferences remove(String k){data.remove(k);return this;}public boolean commit(){return true;}public void apply(){}}''',
'android/content/Context.java':'''package android.content;public class Context { public static final String ACTIVITY_SERVICE="activity";public Object getSystemService(String k){return new android.app.ActivityManager();}}''',
'android/app/ApplicationExitInfo.java':'''package android.app;public class ApplicationExitInfo {public static final int REASON_CRASH=4,REASON_CRASH_NATIVE=5;public int pid,reason;public long time;public ApplicationExitInfo(int p,long t,int r){pid=p;time=t;reason=r;}public int getPid(){return pid;}public long getTimestamp(){return time;}public int getReason(){return reason;}}''',
'android/app/ActivityManager.java':'''package android.app;import java.util.*;public class ActivityManager {public static List<ApplicationExitInfo> exits=new ArrayList<>();public List<ApplicationExitInfo> getHistoricalProcessExitReasons(String p,int id,int n){return exits;}}''',
'android/os/Build.java':'''package android.os;public class Build {public static class VERSION {public static int SDK_INT=30;}}''',
'android/os/Process.java':'''package android.os;public class Process {public static int myPid(){return 42;}}''',
'org/telegram/messenger/ApplicationLoader.java':'''package org.telegram.messenger;public class ApplicationLoader {public static android.content.Context applicationContext=new android.content.Context();}''',
'EngineTest.java':'''import java.io.*;import java.util.*;import android.content.SharedPreferences;import android.app.*;import org.telegram.messenger.OneGramEngineRecovery;
public class EngineTest {
interface Result{void complete(String error);}
static class Host {
SharedPreferences preferences;File pluginsDir=new File(System.getProperty("java.io.tmpdir"));String lastError="";Result pending;int starts;
Host(SharedPreferences p){preferences=p;'''+constructor+'''}
void refresh(Result r){pending=r;}void changeEngine(boolean b,boolean automatic,Result r){if(b)starts++;}
public boolean isAutoStartEnabled()'''+methods+'''}
static void check(boolean v){if(!v)throw new AssertionError();}
static void exit(int reason){ActivityManager.exits=List.of(new ApplicationExitInfo(42,System.currentTimeMillis()+1000,reason));}
public static void main(String[]args){
SharedPreferences p=new SharedPreferences();Host h=new Host(p);h.startAutomatically();check(h.pending==null);
h.setAutoStartEnabled(true);p.putBoolean("enabled_sample",true);h.startAutomatically();check(p.getBoolean("engine_starting",false));h.pending.complete(null);check(h.starts==1);
// Reboots, swipes and low-memory kills are not crashes, even during startup.
for(int reason:new int[]{0,1,2,3,10,14}){OneGramEngineRecovery.begin(p);exit(reason);Host normal=new Host(p);check(normal.isAutoStartEnabled()&&p.getBoolean("enabled_sample",false)&&!p.getBoolean("engine_starting",false));normal.startAutomatically();normal.pending.complete(null);check(normal.starts==1);}
// A proven native startup crash isolates the initializing plugin, retaining the rest.
OneGramEngineRecovery.begin(p);p.data.put("loading_plugin","faulty");p.putBoolean("enabled_faulty",true);exit(5);Host recovered=new Host(p);check(recovered.isAutoStartEnabled()&&!p.getBoolean("enabled_faulty",true)&&p.getBoolean("enabled_sample",false));check(!recovered.lastError.isEmpty());
// A crash in core engine initialization pauses execution, without clearing intent.
OneGramEngineRecovery.begin(p);exit(4);Host paused=new Host(p);check(paused.isAutoStartEnabled()&&p.getBoolean("recovery_pause",false));paused.startAutomatically();check(paused.pending==null);
paused.setAutoStartEnabled(true);paused.startAutomatically();paused.pending.complete("temporary metadata error");check(paused.isAutoStartEnabled()&&!p.getBoolean("engine_starting",false));
paused.startAutomatically();paused.setAutoStartEnabled(false);paused.pending.complete(null);check(paused.starts==0);
// Old crash records cannot be blamed on this process, and pre-30 unknown exits retain settings.
p.putBoolean("auto_start",true);OneGramEngineRecovery.begin(p);ActivityManager.exits=List.of(new ApplicationExitInfo(99,System.currentTimeMillis()+1000,5));check(!OneGramEngineRecovery.previousStartupCrashed(p));
android.os.Build.VERSION.SDK_INT=29;exit(5);check(!OneGramEngineRecovery.previousStartupCrashed(p));
}}
'''}
        with tempfile.TemporaryDirectory(prefix='onegram-startup-') as folder:
            paths=[]
            for name,content in files.items():
                p=Path(folder)/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content);paths.append(str(p))
            paths.append(str(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/OneGramEngineRecovery.java'))
            result=subprocess.run(['javac','-d',folder,*paths],capture_output=True,text=True)
            self.assertEqual(result.returncode,0,result.stderr)
            result=subprocess.run(['java','-cp',folder,'EngineTest'],capture_output=True,text=True)
            self.assertEqual(result.returncode,0,result.stderr)
