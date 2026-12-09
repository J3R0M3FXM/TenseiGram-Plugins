"""Execute the dialog flow and recorder upload method with tiny Android fakes."""
from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT=Path(__file__).resolve().parents[1]
JAVA=ROOT/'TMessagesProj/src/main/java'

class PromptTests(unittest.TestCase):
    def test_successor_dismissal_cancel_and_recorder_prepare_order(self):
        recorder=(JAVA/'org/telegram/ui/Stories/recorder/StoryRecorder.java').read_text()
        start=recorder.index('    private void upload(boolean asStory) {')
        pos=recorder.index('{',start);depth=1;end=pos+1
        while depth:
            if recorder[end]=='{':depth+=1
            if recorder[end]=='}':depth-=1
            end+=1
        upload=recorder[start:end]
        files={
          'android/view/WindowManager.java': 'package android.view; public class WindowManager {public static class LayoutParams {public static final int LAST_APPLICATION_WINDOW=99;}}',
          'android/app/Dialog.java': '''package android.app;public class Dialog {
public interface Listener{void dismissed(Dialog d);}public Listener listener;public boolean shown;public final Window window=new Window();
public static class Window{public int type;public void setType(int t){type=t;}}
public Window getWindow(){return window;}public void setOnDismissListener(Listener l){listener=l;}
public void show(){shown=true;}public void dismiss(){shown=false;if(listener!=null)listener.dismissed(this);}}
''',
          'org/telegram/messenger/TenseiStoryScheduler.java': '''package org.telegram.messenger; public class TenseiStoryScheduler {
public static boolean enabled=true,supported;public static int offers;public static Runnable post,closed;
public static void offer(Object a,int account,Object entry,Object caption,boolean single,Runnable now,Runnable saved,Runnable end){offers++;supported=single;post=now;closed=end;}}
''',
          'RecorderTest.java': '''import org.telegram.messenger.*;import android.app.Dialog;
public class RecorderTest {
boolean tenseiPostNow,tenseiSchedulePromptOpen,preparingUpload;Object activity,entries;int currentAccount,prepared,published;
static class PaintView {boolean changed,blur;boolean hasChanges(){return changed;}boolean hasBlur(){return blur;}}PaintView paintView;
static class Entry{long duration;}Entry outputEntry=new Entry();static class Caption{Object getText(){return null;}}Caption captionEdit=new Caption();
void applyPaintInBackground(Runnable next){prepared++;next.run();}void applyPaintMessage(){}void uploadInternal(boolean asStory){published++;}void close(boolean b){}
'''+upload+'''
static void check(boolean b){if(!b)throw new AssertionError();}
public static void main(String[] args){
int[] closed={0};TenseiStoryPromptFlow flow=new TenseiStoryPromptFlow(()->closed[0]++);
Dialog choice=new Dialog(),date=new Dialog(),time=new Dialog(),confirm=new Dialog();
flow.show(choice);flow.show(date);choice.dismiss();check(closed[0]==0 && date.shown);
flow.show(time);date.dismiss();check(closed[0]==0 && time.shown);
flow.show(confirm);time.dismiss();check(closed[0]==0 && confirm.shown);
check(choice.window.type==99 && date.window.type==99 && time.window.type==99 && confirm.window.type==99);
confirm.dismiss();check(closed[0]==1);flow.finish();check(closed[0]==1);
Dialog canceled=new Dialog();TenseiStoryPromptFlow cancel=new TenseiStoryPromptFlow(()->closed[0]++);cancel.show(canceled);canceled.dismiss();check(closed[0]==2);
RecorderTest recorder=new RecorderTest();recorder.upload(true);
check(TenseiStoryScheduler.offers==1 && recorder.prepared==0 && recorder.published==0);
recorder.upload(true);check(TenseiStoryScheduler.offers==1);
TenseiStoryScheduler.closed.run();TenseiStoryScheduler.post.run();
check(recorder.prepared==1 && recorder.published==1 && TenseiStoryScheduler.offers==1);
RecorderTest drawing=new RecorderTest();drawing.paintView=new PaintView();drawing.paintView.changed=true;drawing.upload(true);check(!TenseiStoryScheduler.supported && drawing.prepared==0);
TenseiStoryScheduler.closed.run();
RecorderTest plain=new RecorderTest();plain.paintView=new PaintView();plain.upload(true);check(TenseiStoryScheduler.supported && plain.prepared==0);
TenseiStoryScheduler.closed.run();
RecorderTest message=new RecorderTest();message.upload(false);check(message.prepared==1 && message.published==1);
}}
'''}
        with tempfile.TemporaryDirectory(prefix='pluginlab-prompt-') as folder:
            base=Path(folder)
            for name,source in files.items():
                p=base/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(source)
            actual=JAVA/'org/telegram/messenger/TenseiStoryPromptFlow.java'
            compile=subprocess.run(['javac','-d',folder,str(actual)]+[str(p) for p in base.rglob('*.java')],capture_output=True,text=True)
            self.assertEqual(compile.returncode,0,compile.stderr)
            run=subprocess.run(['java','-cp',folder,'RecorderTest'],capture_output=True,text=True)
            self.assertEqual(run.returncode,0,run.stderr)
