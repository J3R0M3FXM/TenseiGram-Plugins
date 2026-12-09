from pathlib import Path
import subprocess,tempfile,unittest
ROOT=Path(__file__).resolve().parents[1]
class DownloadControlsTests(unittest.TestCase):
 def run_java(self,source):
  with tempfile.TemporaryDirectory(prefix='onegram-controls-') as folder:
   path=Path(folder)/'Test.java';path.write_text(source)
   r=subprocess.run(['javac','-d',folder,str(path)],capture_output=True,text=True);self.assertEqual(r.returncode,0,r.stderr)
   r=subprocess.run(['java','-cp',folder,'Test'],capture_output=True,text=True);self.assertEqual(r.returncode,0,r.stderr)
 def test_bulk_controls_skip_completed_and_preserve_resume_data(self):
  s=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/OneGramDownloads.java').read_text()
  methods=s.split('    public static void pause(',1)[1].rsplit('}',1)[0]
  self.run_java('''import java.util.*;public class Test{
static void check(boolean b){if(!b)throw new AssertionError();}
static class Doc{int id;Doc(int i){id=i;}}
static class MessageObject{int id;boolean done;Doc d;MessageObject(int i,boolean done,boolean photo){id=i;this.done=done;d=photo?null:new Doc(i);}Doc getDocument(){return d;}}
static ArrayList<MessageObject> inventory=new ArrayList<>(),photos=new ArrayList<>();static LinkedHashSet<String>CANCELLED=new LinkedHashSet<>(),PAUSED=new LinkedHashSet<>();
static String key(int a,MessageObject m){return a+"_"+m.id;}static boolean complete(int a,MessageObject m){return m.done;}static boolean pending(int a,MessageObject m){return !m.done;}static ArrayList<MessageObject>list(int a){return new ArrayList<>(inventory);}static ArrayList<MessageObject>photos(int a){return photos;}static void persistPhotos(int a){}static Doc photoSize(MessageObject m){return new Doc(m.id);}static void resume(int a,MessageObject m){events.add("resume:"+a+":"+m.id);}
static ArrayList<String>events=new ArrayList<>();static class FileLoader{int account;FileLoader(int a){account=a;}static FileLoader getInstance(int a){return new FileLoader(a);}void cancelLoadFile(Doc d,boolean delete){events.add("cancel:"+account+":"+d.id+":"+delete);}}
static class DownloadController{static DownloadController getInstance(int a){return new DownloadController();}void onDownloadFail(MessageObject m,int reason){inventory.remove(m);}}
static class NotificationCenter{static int onDownloadingFilesChanged;static NotificationCenter getInstance(int a){return new NotificationCenter();}void postNotificationName(int event){}}
public static void pause('''+methods+'''
public static void main(String[]a){MessageObject active=new MessageObject(1,false,false),photo=new MessageObject(2,false,true),done=new MessageObject(3,true,false);inventory.add(active);inventory.add(photo);inventory.add(done);photos.add(photo);
bulk(2,0);check(events.equals(Arrays.asList("cancel:2:1:false","cancel:2:2:false")));check(inventory.size()==3&&CANCELLED.isEmpty());events.clear();bulk(2,1);check(events.equals(Arrays.asList("resume:2:1","resume:2:2")));events.clear();bulk(2,2);check(events.equals(Arrays.asList("cancel:2:1:true","cancel:2:2:true")));check(inventory.contains(done)&&photos.isEmpty()&&CANCELLED.size()==2);}
}''')
 def test_failed_network_record_stays_resumable_without_automatic_retry(self):
  source=(ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Components/OneGramMediaExport.java').read_text()
  method=source.split('    private static void recoverStoppedDownload(',1)[1].split('    private void stopDownload',1)[0]
  self.run_java('''public class Test { static class MessageObject{}static class OneGramDownloads{static boolean pending,loading;static int records,pauses,account;static boolean pending(int a,MessageObject m){return pending;}static boolean loading(int a,MessageObject m){return loading;}static void track(int a,MessageObject m){records++;pending=true;account=a;}static void pause(int a,MessageObject m){pauses++;loading=false;}}private static void recoverStoppedDownload('''+method+'''public static void main(String[] a){MessageObject m=new MessageObject();recoverStoppedDownload(2,m);if(OneGramDownloads.records!=1||OneGramDownloads.pauses!=1||OneGramDownloads.account!=2||OneGramDownloads.loading)throw new AssertionError();recoverStoppedDownload(2,m);if(OneGramDownloads.records!=1)throw new AssertionError();OneGramDownloads.pending=false;OneGramDownloads.loading=true;recoverStoppedDownload(2,m);if(OneGramDownloads.records!=1||!OneGramDownloads.loading)throw new AssertionError();}}''')
 def test_folder_result_routes_to_original_owner_once(self):
  s=(ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Components/OneGramMediaExport.java').read_text()
  method=s.split('    public static boolean dispatchResult(',1)[1].split('    private int account;',1)[0]
  self.run_java('''public class Test{static final int REQUEST_FOLDER=7321;static Test pickerOwner;static class Intent{}static class ApplicationLoader{static Object applicationContext;}static class Toast{static int LENGTH_LONG;static Toast makeText(Object c,String s,int d){return new Toast();}void show(){}}static int calls;boolean onResult(int q,int r,Intent i){calls++;return true;}
static class OneGramMediaExport extends Test{}
public static boolean dispatchResult('''+method.replace('OneGramMediaExport owner','Test owner')+'''
public static void main(String[]a){pickerOwner=new OneGramMediaExport();if(dispatchResult(4,1,null)||calls!=0||pickerOwner==null)throw new AssertionError();if(!dispatchResult(7321,1,new Intent())||calls!=1||pickerOwner!=null)throw new AssertionError();dispatchResult(7321,1,null);if(calls!=1)throw new AssertionError();}}
''')
