from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]

class QueuePolicyTests(unittest.TestCase):
    def test_storage_deadlines_owner_and_ambiguous_retries(self):
        source = ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/TenseiStoryQueuePolicy.java'
        harness = '''import org.telegram.messenger.TenseiStoryQueuePolicy;public class PolicyTest {
static void check(boolean b){if(!b)throw new AssertionError();}
public static void main(String[]args){
long m=1024*1024, now=1000000000L;
check(TenseiStoryQueuePolicy.hasRoom(14,480*m,30*m,600*m));
check(!TenseiStoryQueuePolicy.hasRoom(15,1,1,600*m));
check(!TenseiStoryQueuePolicy.hasRoom(1,500*m,30*m,600*m));
check(!TenseiStoryQueuePolicy.hasRoom(1,1,30*m,540*m));
check(!TenseiStoryQueuePolicy.hasRoom(1,1,Long.MAX_VALUE,Long.MAX_VALUE));
check(TenseiStoryQueuePolicy.validTime(now+60000,now));
check(!TenseiStoryQueuePolicy.validTime(now-1,now));
check(!TenseiStoryQueuePolicy.validTime(now+8*86400000L,now));
check(TenseiStoryQueuePolicy.mayPublish("Pending",10,10,now,now));
check(!TenseiStoryQueuePolicy.mayPublish("Pending",10,20,now,now));
check(!TenseiStoryQueuePolicy.mayPublish("Pending",0,0,now,now));
check(!TenseiStoryQueuePolicy.mayPublish("Pending",10,10,now+1,now));
check(!TenseiStoryQueuePolicy.mayPublish("Pending",10,10,now-86400001,now));
for(String state:new String[]{"Uploading","Needs Review","Removed"})check(!TenseiStoryQueuePolicy.mayPublish(state,10,10,now,now));
}}
'''
        with tempfile.TemporaryDirectory(prefix='pluginlab-queue-') as folder:
            java=Path(folder)/'PolicyTest.java';java.write_text(harness)
            subprocess.run(['javac','-d',folder,str(source),str(java)],check=True,capture_output=True)
            subprocess.run(['java','-cp',folder,'PolicyTest'],check=True,capture_output=True)

    def test_plugin_metadata(self):
        import importlib.util
        spec=importlib.util.spec_from_file_location('runtime',ROOT/'TMessagesProj/src/main/python/pluginlab_runtime.py')
        module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
        plugin=ROOT/'examples/pluginlab_story_scheduler.plugin'
        self.assertEqual(module.inspect_source(plugin.read_text())['id'],'pluginlab_story_scheduler')
