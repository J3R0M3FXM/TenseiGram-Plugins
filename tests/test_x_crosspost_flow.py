from pathlib import Path
import tempfile,subprocess,unittest
ROOT=Path(__file__).resolve().parents[1]
class XCrossPostFlowTest(unittest.TestCase):
 def test_destinations_scheduled_review_and_account_guard(self):
  source=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/TenseiStoryCrossPoster.java').read_text()
  on=source[source.index('    public static void onStoryPublished('):source.index('    public static void sendToTargets(')]
  clean=source[source.index('    private static ArrayList<Long> cleanTargets('):source.rfind('\n}')]
  java='''import java.util.*;
public class FlowTest {
 static class Activity {boolean isFinishing(){return false;}}
 static class TL_stories {static class StoryItem {long dialogId;}}
 static class StoryEntry {boolean tenseiCrossPost,tenseiCrossPostX;int tenseiScheduleId;ArrayList<Long> tenseiCrossPostTargets;}
 static class UserConfig {static UserConfig me=new UserConfig();long id=42;static UserConfig getInstance(int a){return me;}long getClientUserId(){return id;}}
 static class AndroidUtilities {static ArrayList<Runnable> queue=new ArrayList<>();static void runOnUIThread(Runnable r){queue.add(r);}static void flush(){for(Runnable r:new ArrayList<>(queue))r.run();queue.clear();}}
 static class DialogObject {static boolean isChatDialog(long id){return id<0;}}
 interface Selected{void run(ArrayList<Long> targets);}
 static Selected selected;static Runnable cancelled;static int groups;
 static Activity takeActivity(int account){return new Activity();}static void clear(){}
 static void showPicker(Activity a,int account,Selected callback,Runnable cancel){selected=callback;cancelled=cancel;}
 static void sendToTargets(int account,TL_stories.StoryItem s,ArrayList<Long> targets){groups+=targets.size();}
 static class TenseiXCrossPost {static int prepared,opened;static boolean auto;static String prepare(int account,TL_stories.StoryItem s,StoryEntry e,boolean open){prepared++;auto=open;return "draft";}static void openWhenReady(String id,int account){if(id!=null)opened++;}}
'''+on+clean+'''
 static void check(boolean v){if(!v)throw new AssertionError();}static void reset(){groups=0;selected=null;cancelled=null;TenseiXCrossPost.prepared=0;TenseiXCrossPost.opened=0;TenseiXCrossPost.auto=false;}
 public static void main(String[] args){
  StoryEntry x=new StoryEntry();x.tenseiCrossPostX=true;onStoryPublished(0,new TL_stories.StoryItem(),x);AndroidUtilities.flush();check(TenseiXCrossPost.prepared==1&&TenseiXCrossPost.auto&&groups==0&&selected==null);
  reset();StoryEntry both=new StoryEntry();both.tenseiCrossPost=true;both.tenseiCrossPostX=true;onStoryPublished(0,new TL_stories.StoryItem(),both);AndroidUtilities.flush();check(TenseiXCrossPost.prepared==1&&!TenseiXCrossPost.auto&&TenseiXCrossPost.opened==0&&selected!=null);selected.run(new ArrayList<>(Arrays.asList(-100L)));check(groups==1&&TenseiXCrossPost.opened==1);
  reset();onStoryPublished(0,new TL_stories.StoryItem(),both);AndroidUtilities.flush();cancelled.run();check(groups==0&&TenseiXCrossPost.opened==1);
  reset();both.tenseiScheduleId=7;both.tenseiCrossPostTargets=new ArrayList<>(Arrays.asList(-100L,-100L));onStoryPublished(0,new TL_stories.StoryItem(),both);AndroidUtilities.flush();check(groups==1&&TenseiXCrossPost.prepared==1&&!TenseiXCrossPost.auto&&TenseiXCrossPost.opened==0&&selected==null);
  reset();onStoryPublished(0,new TL_stories.StoryItem(),x);UserConfig.me.id=99;AndroidUtilities.flush();check(groups==0&&TenseiXCrossPost.prepared==0);
  UserConfig.me.id=42;reset();onStoryPublished(0,new TL_stories.StoryItem(),new StoryEntry());AndroidUtilities.flush();check(groups==0&&TenseiXCrossPost.prepared==0);
  System.out.println("PASS: opt-in destinations, groups before foreground X review, durable scheduled drafts without auto-open, and identity isolation");
 }
}'''
  with tempfile.TemporaryDirectory() as tmp:
   f=Path(tmp)/'FlowTest.java';f.write_text(java)
   p=subprocess.run(['javac','-d',tmp,str(f)],capture_output=True,text=True);self.assertEqual(p.returncode,0,p.stderr)
   p=subprocess.run(['java','-cp',tmp,'FlowTest'],capture_output=True,text=True);self.assertEqual(p.returncode,0,p.stdout+p.stderr)
