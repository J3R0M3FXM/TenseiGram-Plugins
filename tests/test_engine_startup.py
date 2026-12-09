from pathlib import Path
import subprocess
import tempfile
import unittest
ROOT=Path(__file__).resolve().parents[1]

class EngineStartupTests(unittest.TestCase):
    def test_startup_preferences_recovery_and_cancelled_start(self):
        source=(ROOT/'TMessagesProj/src/main/java/com/exteragram/messenger/plugins/PluginsController.java').read_text()
        constructor=source.split('    private PluginsController() {',1)[1].split('    public boolean isAutoStartEnabled()',1)[0].rsplit('}',1)[0]
        methods=source.split('    public boolean isAutoStartEnabled()',1)[1].split('    public File getPluginsDir()',1)[0]
        harness='''import java.io.*;import java.util.*;
public class EngineTest {
static class Prefs {
Map<String,Object> data=new HashMap<>();boolean getBoolean(String k,boolean d){return (boolean)data.getOrDefault(k,d);}
String getString(String k,String d){return (String)data.getOrDefault(k,d);}Prefs edit(){return this;}
Prefs putBoolean(String k,boolean v){data.put(k,v);return this;}Prefs remove(String k){data.remove(k);return this;}
boolean commit(){return true;}void apply(){} }
interface Result{void complete(String error);}
static class Host {
Prefs preferences;File pluginsDir=new File(System.getProperty("java.io.tmpdir"));String lastError="";Result pending;int starts;
Host(Prefs p){preferences=p;'''+constructor+'''}
void refresh(Result r){pending=r;}
void setEngineEnabled(boolean b,Result r){if(b)starts++;}
public boolean isAutoStartEnabled()'''+methods+'''}
static void check(boolean v){if(!v)throw new AssertionError();}
public static void main(String[]args){
Prefs p=new Prefs();Host h=new Host(p);h.startAutomatically();check(h.pending==null&&h.starts==0);
h.setAutoStartEnabled(true);h.startAutomatically();check(p.getBoolean("engine_starting",false));h.pending.complete(null);check(h.starts==1);
// Simulate the process ending before the startup window finished.
Host recovered=new Host(p);check(!recovered.isAutoStartEnabled()&&!p.getBoolean("engine_starting",false)&&!recovered.lastError.isEmpty());
recovered.startAutomatically();check(recovered.pending==null);
recovered.setAutoStartEnabled(true);recovered.startAutomatically();recovered.pending.complete("bad metadata");check(!recovered.isAutoStartEnabled()&&!p.getBoolean("engine_starting",false));
recovered.setAutoStartEnabled(true);recovered.startAutomatically();recovered.setAutoStartEnabled(false);recovered.pending.complete(null);check(recovered.starts==0&&!p.getBoolean("engine_starting",false));
p.data.put("loading_plugin","faulty");p.putBoolean("enabled_faulty",true);new Host(p);check(!p.getBoolean("enabled_faulty",true)&&!p.data.containsKey("loading_plugin"));
}}
'''
        with tempfile.TemporaryDirectory(prefix='pluginlab-startup-') as folder:
            java=Path(folder)/'EngineTest.java';java.write_text(harness)
            result=subprocess.run(['javac','-d',folder,str(java)],capture_output=True,text=True)
            self.assertEqual(result.returncode,0,result.stderr)
            subprocess.run(['java','-cp',folder,'EngineTest'],check=True,capture_output=True)
