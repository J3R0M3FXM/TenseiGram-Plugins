from pathlib import Path
import subprocess
import tempfile
import unittest
ROOT = Path(__file__).resolve().parents[1]

class MediaExportTests(unittest.TestCase):
    def run_java(self, source, files=()):
        with tempfile.TemporaryDirectory(prefix='onegram-export-') as folder:
            java = Path(folder)/'ExportTest.java'
            java.write_text(source)
            compiled = subprocess.run(['javac','-d',folder,*map(str,files),str(java)],capture_output=True,text=True)
            self.assertEqual(compiled.returncode,0,compiled.stderr)
            run = subprocess.run(['java','-cp',folder,'ExportTest'],capture_output=True,text=True)
            self.assertEqual(run.returncode,0,run.stderr)

    def test_stream_cleanup_cancellation_disk_full_and_changed_source(self):
        self.run_java('''import java.io.*;import java.nio.file.*;import java.util.*;import java.util.concurrent.atomic.*;import org.telegram.messenger.OneGramExportIO;
public class ExportTest{
static void check(boolean b){if(!b)throw new AssertionError();}
static class Target implements OneGramExportIO.Target{
 ByteArrayOutputStream bytes=new ByteArrayOutputStream();boolean removed,created,failWrite,failClose,cancel;int maxWrite;AtomicBoolean stop=new AtomicBoolean();File grow;
 public OutputStream create(String mime,String name)throws Exception{created=true;if(grow!=null)try(FileOutputStream f=new FileOutputStream(grow,true)){f.write(1);}return new OutputStream(){public void write(int b)throws IOException{bytes.write(b);}public void write(byte[]b,int o,int n)throws IOException{maxWrite=Math.max(maxWrite,n);if(failWrite)throw new IOException("ENOSPC");bytes.write(b,o,n);if(cancel)stop.set(true);}public void close()throws IOException{if(failClose)throw new IOException("Close failed");}};}
 public void removeIncomplete(){removed=true;}
}
static void copy(File f,long size,Target t)throws Exception{OneGramExportIO.copy(f,size,"application/octet-stream","file.bin",t,()->t.stop.get());}
static void fails(File f,long size,Target t)throws Exception{try{copy(f,size,t);throw new AssertionError("Expected failure");}catch(IOException|java.util.concurrent.CancellationException expected){}check(t.removed);}
public static void main(String[]args)throws Exception{
 File f=File.createTempFile("export-test",".bin");try{
 byte[] data=new byte[200001];new Random(2).nextBytes(data);Files.write(f.toPath(),data);
 Target good=new Target();copy(f,data.length,good);check(Arrays.equals(data,good.bytes.toByteArray())&&!good.removed&&good.maxWrite<=65536);
 Target full=new Target();full.failWrite=true;fails(f,data.length,full);
 Target close=new Target();close.failClose=true;fails(f,data.length,close);
 Target cancel=new Target();cancel.cancel=true;fails(f,data.length,cancel);check(cancel.bytes.size()<=65536);
 Target before=new Target();before.stop.set(true);fails(f,data.length,before);check(!before.created);
 Target changed=new Target();fails(f,data.length+1,changed);check(!changed.created);
 Target growing=new Target();growing.grow=f;fails(f,data.length,growing);check(growing.bytes.size()<=data.length);
 check(OneGramExportIO.safeName("../a\\\\b\\n.mp4","fallback").equals(".._a_b_.mp4"));
 check(OneGramExportIO.safeName("..","fallback").equals("fallback"));
 String longName="x".repeat(200)+".mp4";String name=OneGramExportIO.safeName(longName,"fallback");check(name.length()==180&&name.endsWith(".mp4"));
}finally{f.delete();}}
}''',[ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/OneGramExportIO.java'])

    def test_private_chat_group_channel_policy_and_ephemeral_exclusions(self):
        source=(ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Components/OneGramMediaExport.java').read_text()
        methods=source.split('    public static boolean supports(',1)[1].split('    private static Item resolve',1)[0]
        self.run_java('''public class ExportTest{
static void check(boolean b){if(!b)throw new AssertionError();}
static class TenseiConfig{static boolean allowForward;}
static class Owner{boolean noforwards;}
static class MessageObject{static int TYPE_PAID_MEDIA=99;Owner messageOwner=new Owner();int type;boolean secret,once,blur,hidden,revealed,photo,doc;boolean isSecretMedia(){return secret;}boolean isVoiceOnce(){return once;}boolean isRoundOnce(){return once;}boolean needDrawBluredPreview(){return blur;}boolean isHiddenSensitive(){return hidden;}boolean isMediaSpoilersRevealed;boolean isPhoto(){return photo;}Object getDocument(){return doc?this:null;}long getDialogId(){return 42;}}
static class MessagesController{static boolean restricted;static MessagesController getInstance(int account){return new MessagesController();}boolean isPeerNoForwards(long dialog){return restricted;}}
public static boolean supports('''+methods+'''
public static void main(String[]args){
 MessageObject m=new MessageObject();m.doc=true;check(canOffer(0,m));MessagesController.restricted=true;check(!canOffer(0,m));TenseiConfig.allowForward=true;check(canOffer(0,m));
 m.messageOwner.noforwards=true;check(canOffer(0,m));TenseiConfig.allowForward=false;MessagesController.restricted=false;check(!canOffer(0,m));TenseiConfig.allowForward=true;
 m.secret=true;check(!canOffer(0,m));m.secret=false;m.once=true;check(!canOffer(0,m));m.once=false;m.blur=true;check(!canOffer(0,m));m.blur=false;m.type=99;check(!canOffer(0,m));m.type=0;m.hidden=true;check(!canOffer(0,m));m.isMediaSpoilersRevealed=true;check(canOffer(0,m));
 m.doc=false;m.photo=false;check(!canOffer(0,m));m.photo=true;check(canOffer(0,m));check(!canOffer(0,null));
}}
''')
