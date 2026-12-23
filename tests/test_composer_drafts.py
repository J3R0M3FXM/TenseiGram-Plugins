from pathlib import Path
import tempfile,subprocess,unittest
ROOT=Path(__file__).resolve().parents[1]
class ComposerDraftTest(unittest.TestCase):
 def test_atomic_owner_bound_drafts_media_recovery_and_terminal_submission(self):
  with tempfile.TemporaryDirectory() as tmp:
   java=Path(tmp)/'ComposerTest.java'
   java.write_text('''import java.io.*;import java.util.*;import java.nio.file.*;import org.telegram.ui.Components.ComposerDraftStore;
public class ComposerTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 interface Op {void run()throws Exception;}
 static void denied(Op op)throws Exception{try{op.run();throw new AssertionError("Expected rejection");}catch(IOException|IllegalArgumentException expected){}}
 public static void main(String[] args)throws Exception{
  File root=new File(args[0]);ComposerDraftStore store=new ComposerDraftStore(root);
  String id=store.create(123);Properties p=store.read(id,123);
  p.setProperty("caption","Hello 🚀\\n• One\\n1. Two");p.setProperty("entities","encoded-native-entities");p.setProperty("targets0","321,654");p.setProperty("targets1","-99");p.setProperty("story","true");p.setProperty("schedule","1800000000");store.save(id,123,p);
  ComposerDraftStore restored=new ComposerDraftStore(root);check(restored.read(id,123).getProperty("caption").equals(p.getProperty("caption")));check(restored.read(id,123).getProperty("targets0").equals("321,654"));
  check(restored.list(999).isEmpty());denied(()->restored.read(id,999));denied(()->restored.read("../../escape",123));
  byte[] original={1,2,3,4};File media=store.copyMedia(id,123,new ByteArrayInputStream(original),false);check(Arrays.equals(original,Files.readAllBytes(media.toPath())));
  InputStream broken=new InputStream(){public int read()throws IOException{throw new IOException("interrupted");}};denied(()->store.copyMedia(id,123,broken,false));check(Arrays.equals(original,Files.readAllBytes(media.toPath())));check(!new File(media.getParentFile(),"media.tmp").exists());
  p.setProperty("media",media.getAbsolutePath());store.save(id,123,p);
  File target=new File(media.getParentFile(),"story-source.jpg");
  check(!target.exists());denied(()->store.prepareStoryCopy(id,999,false));
  File story=store.prepareStoryCopy(id,123,false);
  check(story.equals(target)&&!Files.isSameFile(story.toPath(),media.toPath()));
  check(Arrays.equals(Files.readAllBytes(story.toPath()),original));
  check(story.delete()&&target.mkdir());
  denied(()->store.prepareStoryCopy(id,123,false));
  check(Arrays.equals(Files.readAllBytes(media.toPath()),original));
  check(media.getParentFile().listFiles((d,n)->n.endsWith(".tmp")).length==0);
  check(target.delete());check(store.prepareStoryCopy(id,123,false).isFile());
  String videoId=store.create(123);
  File video=store.copyMedia(videoId,123,new ByteArrayInputStream(original),true);
  Properties vp=store.read(videoId,123);vp.setProperty("media",video.getAbsolutePath());store.save(videoId,123,vp);
  check(store.prepareStoryCopy(videoId,123,true).getName().equals("story-source.mp4"));
  denied(()->store.prepareStoryCopy(videoId,123,false));store.delete(videoId,123);
  Properties impostor=new Properties();impostor.setProperty("owner","999");denied(()->store.save(id,123,impostor));
  p.setProperty("state","submitted — check native queues");store.save(id,123,p);
  denied(()->store.prepareStoryCopy(id,123,false));
  denied(()->store.save(id,123,p));denied(()->store.copyMedia(id,123,new ByteArrayInputStream(original),false));denied(()->store.delete(id,123));
  check(new ComposerDraftStore(root).read(id,123).getProperty("state").startsWith("submitted"));
  String empty=store.create(123);store.delete(empty,123);denied(()->store.read(empty,123));
  for(int i=0;i<24;i++)store.create(123);denied(()->store.create(123));
  denied(()->store.clearSubmitted(id,999));store.clearSubmitted(id,123);denied(()->store.read(id,123));
  System.out.println("PASS: private atomic drafts, media copy interruption, restart recovery, owner isolation and no submitted-record replay");
 }
}''')
   source=ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Components/ComposerDraftStore.java'
   p=subprocess.run(['javac','-d',tmp,str(source),str(java)],capture_output=True,text=True);self.assertEqual(p.returncode,0,p.stderr)
   p=subprocess.run(['java','-cp',tmp,'ComposerTest',str(Path(tmp)/'records')],capture_output=True,text=True);self.assertEqual(p.returncode,0,p.stdout+p.stderr)
