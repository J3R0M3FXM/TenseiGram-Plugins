"""Execute the real cross-post media selection/resolution methods; no Telegram sends."""
from pathlib import Path
import tempfile,subprocess,unittest
ROOT=Path(__file__).resolve().parents[1]
class StoryCrossPostTest(unittest.TestCase):
 def test_photo_video_resolution_caption_identity_and_failure_without_story_wrapper(self):
  source=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/TenseiStoryCrossPoster.java').read_text()
  start=source.index('    public static void sendToTargets(')
  methods=source[start:source.rfind('\n}')]
  java='''import java.util.*;
public class CrossPostTest {
 static class TLRPC {static class TL_photo{} static class TL_document{} static class MessageEntity{} }
 static class TL_stories {
  static class Media {Object photo,document;}
  static class StoryItem {int id;long dialogId;Media media;String caption;ArrayList<TLRPC.MessageEntity> entities;}
  static class TL_stories_getStoriesByID {Object peer;ArrayList<Integer> id=new ArrayList<>();}
  static class TL_stories_stories {ArrayList<StoryItem> stories=new ArrayList<>();ArrayList<Object> users=new ArrayList<>(),chats=new ArrayList<>();}
 }
 static class UserConfig {static UserConfig[] users={new UserConfig(),new UserConfig()};long id=42;static UserConfig getInstance(int account){return users[account];}long getClientUserId(){return id;}}
 static class AndroidUtilities {static void runOnUIThread(Runnable r){r.run();}}
 static class DialogObject {static boolean isChatDialog(long id){return id<0;}}
 static class ApplicationLoader {static Object applicationContext=new Object();}
 static class Toast {static int LENGTH_LONG=1,shown;static Toast makeText(Object c,String text,int length){return new Toast();}void show(){shown++;}}
 static class MessagesController {static MessagesController instance=new MessagesController();boolean noPeer;static MessagesController getInstance(int a){return instance;}Object getInputPeer(long id){return noPeer?null:id;}void putUsers(Object v,boolean b){} void putChats(Object v,boolean b){}}
 interface Callback {void done(Object response,Object error);}
 static class ConnectionsManager {static ConnectionsManager instance=new ConnectionsManager();static ConnectionsManager getInstance(int a){return instance;}Callback callback;TL_stories.TL_stories_getStoriesByID request;int requests;void sendRequest(TL_stories.TL_stories_getStoriesByID r,Callback c){request=r;callback=c;requests++;}}
 static class SendMessagesHelper {
  static SendMessagesHelper instance=new SendMessagesHelper();static ArrayList<SendMessageParams> sent=new ArrayList<>();static SendMessagesHelper getInstance(int a){return instance;}void sendMessage(SendMessageParams p){sent.add(p);}
  static class SendMessageParams {Object photo,document,parentObject,sendingStory;long peer;String caption;ArrayList<TLRPC.MessageEntity> entities;
   static SendMessageParams media(Object p,Object d,long peer,String caption,ArrayList<TLRPC.MessageEntity> entities,Object parent){SendMessageParams r=new SendMessageParams();r.photo=p;r.document=d;r.peer=peer;r.caption=caption;r.entities=entities;r.parentObject=parent;return r;}
   static SendMessageParams of(TLRPC.TL_photo p,String path,long peer,Object reply,Object top,String caption,ArrayList<TLRPC.MessageEntity> entities,Object markup,Object params,boolean notify,int date,int repeat,int ttl,Object parent,boolean order){return media(p,null,peer,caption,entities,parent);}
   static SendMessageParams of(TLRPC.TL_document d,Object video,String path,long peer,Object reply,Object top,String caption,ArrayList<TLRPC.MessageEntity> entities,Object markup,Object params,boolean notify,int date,int repeat,int ttl,Object parent,Object animation,boolean order){return media(null,d,peer,caption,entities,parent);}
  }
 }
'''+methods+'''
 static void check(boolean value){if(!value)throw new AssertionError();}
 static TL_stories.StoryItem photo(int id){TL_stories.StoryItem s=new TL_stories.StoryItem();s.id=id;s.media=new TL_stories.Media();s.media.photo=new TLRPC.TL_photo();s.caption="Photo caption";s.entities=new ArrayList<>();s.entities.add(new TLRPC.MessageEntity());return s;}
 static ArrayList<Long> targets(){return new ArrayList<>(Arrays.asList(-100L,-100L,123L,null,-200L));}
 public static void main(String[] args){
  TL_stories.StoryItem p=photo(7);sendToTargets(0,p,targets());check(SendMessagesHelper.sent.size()==2);
  for(SendMessagesHelper.SendMessageParams item:SendMessagesHelper.sent){check(item.photo==p.media.photo&&item.document==null&&item.sendingStory==null&&item.parentObject==p&&item.caption.equals(p.caption));check(item.entities!=p.entities&&item.entities.get(0)==p.entities.get(0));}
  check(SendMessagesHelper.sent.get(0).entities!=SendMessagesHelper.sent.get(1).entities);
  check(ConnectionsManager.instance.requests==0);
  SendMessagesHelper.sent.clear();TL_stories.StoryItem video=new TL_stories.StoryItem();video.media=new TL_stories.Media();video.media.document=new TLRPC.TL_document();video.caption="";sendToTargets(0,video,targets());
  check(SendMessagesHelper.sent.size()==2);for(SendMessagesHelper.SendMessageParams item:SendMessagesHelper.sent)check(item.document==video.media.document&&item.photo==null&&item.sendingStory==null&&item.caption.equals(""));
  SendMessagesHelper.sent.clear();TL_stories.StoryItem partial=photo(66);partial.caption=null;sendToTargets(0,partial,targets());check(SendMessagesHelper.sent.isEmpty());
  TL_stories.TL_stories_stories metadata=new TL_stories.TL_stories_stories();metadata.stories.add(photo(66));ConnectionsManager.instance.callback.done(metadata,null);check(SendMessagesHelper.sent.size()==2&&SendMessagesHelper.sent.get(0).caption.equals("Photo caption"));
  int requestsBefore=ConnectionsManager.instance.requests;
  SendMessagesHelper.sent.clear();TL_stories.StoryItem missing=new TL_stories.StoryItem();missing.id=88;sendToTargets(0,missing,targets());check(SendMessagesHelper.sent.isEmpty()&&ConnectionsManager.instance.requests==requestsBefore+1);check(ConnectionsManager.instance.request.id.equals(Arrays.asList(88))&&ConnectionsManager.instance.request.peer.equals(42L));
  TL_stories.TL_stories_stories response=new TL_stories.TL_stories_stories();response.stories.add(photo(99));TL_stories.StoryItem resolved=photo(88);response.stories.add(resolved);ConnectionsManager.instance.callback.done(response,null);
  check(SendMessagesHelper.sent.size()==2&&SendMessagesHelper.sent.get(0).parentObject==resolved&&resolved.dialogId==42);
  SendMessagesHelper.sent.clear();sendToTargets(0,missing,targets());int notices=Toast.shown;ConnectionsManager.instance.callback.done(null,new Object());check(Toast.shown==notices+1&&SendMessagesHelper.sent.isEmpty());
  sendToTargets(0,missing,targets());UserConfig.users[0].id=999;ConnectionsManager.instance.callback.done(response,null);check(SendMessagesHelper.sent.isEmpty());
  UserConfig.users[0].id=0;int count=ConnectionsManager.instance.requests;sendToTargets(0,p,targets());check(SendMessagesHelper.sent.isEmpty()&&count==ConnectionsManager.instance.requests);
  UserConfig.users[0].id=42;sendToTargets(0,p,new ArrayList<>(Arrays.asList(123L,null)));check(SendMessagesHelper.sent.isEmpty());
  System.out.println("PASS: ordinary photo/video, reference-only resolution, entity copies, target dedupe, no forwarded story, error and account guards");
 }
}
'''
  with tempfile.TemporaryDirectory() as tmp:
   f=Path(tmp)/'CrossPostTest.java';f.write_text(java)
   compiled=subprocess.run(['javac','-d',tmp,str(f)],capture_output=True,text=True)
   self.assertEqual(compiled.returncode,0,compiled.stderr)
   result=subprocess.run(['java','-cp',tmp,'CrossPostTest'],capture_output=True,text=True)
   self.assertEqual(result.returncode,0,result.stdout+result.stderr)
