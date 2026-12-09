from pathlib import Path
import subprocess,tempfile,unittest
ROOT=Path(__file__).resolve().parents[1]
class ForwardCopyTests(unittest.TestCase):
 def test_protected_video_upload_uses_fresh_metadata_and_local_file(self):
  source=(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/TenseiForwardCopy.java').read_text()
  methods=source.split('    private static void applyOptions(',1)[1].rsplit('}',1)[0]
  harness='''import java.io.*;import java.util.*;public class Test{
static void check(boolean b){if(!b)throw new AssertionError();}
static class SerializedData{static TLRPC.Document source;SerializedData(int n){}SerializedData(byte[]b){}byte[]toByteArray(){return new byte[0];}int readInt32(boolean e){return 0;}void cleanup(){}}
static class TLRPC{
 static class MessageEntity{}static class WebPage{}
 static class Message{MessageMedia media;String message="caption";ArrayList<MessageEntity>entities=new ArrayList<>();}
 static class Document{long id=42,access_hash=123;int dc_id=2;byte[]file_reference={1,2};int getObjectSize(){return 10;}void serializeToStream(SerializedData d){SerializedData.source=this;}static Document TLdeserialize(SerializedData d,int c,boolean e){TL_document doc=new TL_document();doc.id=SerializedData.source.id;doc.access_hash=SerializedData.source.access_hash;return doc;}}
 static class TL_document extends Document{}static class TL_photo{}static class MessageMedia{Document document;Object photo;WebPage webpage;}
 static class TL_messageMediaDocument extends MessageMedia{}static class TL_messageMediaPhoto extends MessageMedia{}static class TL_messageMediaEmpty extends MessageMedia{}static class TL_messageMediaWebPage extends MessageMedia{}
}
static class MessageObject{static int TYPE_PAID_MEDIA=99;int type;boolean secret;CharSequence caption="caption";TLRPC.Message messageOwner=new TLRPC.Message();boolean isSecretMedia(){return secret;}boolean isVoiceOnce(){return false;}boolean isRoundOnce(){return false;}boolean needDrawBluredPreview(){return false;}boolean isSticker(){return false;}boolean isAnimatedSticker(){return false;}static TLRPC.MessageMedia getMedia(TLRPC.Message m){return m.media;}}
static class OneGramDownloads{static boolean complete=true;static boolean complete(int a,MessageObject m){return complete;}static File file(int a,MessageObject m){return new File("/private/cache/video.mp4");}}
static class SendMessagesHelper{
 static SendMessageParams sent;static SendMessagesHelper getInstance(int a){return new SendMessagesHelper();}void sendMessage(SendMessageParams p){sent=p;}
 static class SendMessageParams{long peer,payStars,monoForumPeer;boolean notify;int scheduleDate,scheduleRepeatPeriod;Object replyToTopMsg,suggestionParams;TLRPC.TL_document doc;String path,caption;Object parent;HashMap<String,String>params;
 static SendMessageParams of(Object...a){SendMessageParams p=new SendMessageParams();if(a[0] instanceof TLRPC.TL_document){p.doc=(TLRPC.TL_document)a[0];p.path=(String)a[2];p.caption=(String)a[6];p.parent=a[14];}return p;}}
}
private static void applyOptions('''+methods+'''
public static void main(String[]a)throws Exception{
 MessageObject m=new MessageObject();m.messageOwner.media=new TLRPC.TL_messageMediaDocument();TLRPC.TL_document original=new TLRPC.TL_document();m.messageOwner.media.document=original;
 SendMessagesHelper.SendMessageParams opts=new SendMessagesHelper.SendMessageParams();opts.peer=999;opts.notify=true;opts.replyToTopMsg=new Object();opts.scheduleRepeatPeriod=5;opts.payStars=10;opts.monoForumPeer=11;opts.suggestionParams=new Object();
 check(copyOne(1,m,opts,false));SendMessagesHelper.SendMessageParams sent=SendMessagesHelper.sent;check(sent.doc!=original&&sent.doc.access_hash==0&&sent.doc.id==0&&sent.doc.dc_id==0&&sent.doc.file_reference.length==0);check(original.id==42&&original.access_hash==123&&original.file_reference.length==2);check(sent.path.endsWith("video.mp4")&&sent.parent==m&&sent.caption.equals("caption"));check("1".equals(sent.params.get("onegram_keep_source")));check(sent.replyToTopMsg==opts.replyToTopMsg&&sent.payStars==10&&sent.monoForumPeer==11&&sent.scheduleRepeatPeriod==5&&sent.suggestionParams==opts.suggestionParams);
 check(copyOne(1,m,opts,true)&&SendMessagesHelper.sent.caption==null);OneGramDownloads.complete=false;SendMessagesHelper.sent=null;check(!copyOne(1,m,opts,false)&&SendMessagesHelper.sent==null);OneGramDownloads.complete=true;m.secret=true;check(!copyOne(1,m,opts,false));m.secret=false;m.type=99;check(!copyOne(1,m,opts,false));
}}
'''
  with tempfile.TemporaryDirectory(prefix='onegram-forward-')as folder:
   path=Path(folder)/'Test.java';path.write_text(harness)
   r=subprocess.run(['javac','-d',folder,str(path)],capture_output=True,text=True);self.assertEqual(r.returncode,0,r.stderr)
   r=subprocess.run(['java','-cp',folder,'Test'],capture_output=True,text=True);self.assertEqual(r.returncode,0,r.stderr)
