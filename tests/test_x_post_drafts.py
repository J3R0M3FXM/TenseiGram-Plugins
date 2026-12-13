from pathlib import Path
import tempfile,subprocess,unittest
ROOT=Path(__file__).resolve().parents[1]
class XPostDraftsTest(unittest.TestCase):
 def test_durable_identity_isolation_dedupe_media_failure_close_and_safe_composer_url(self):
  with tempfile.TemporaryDirectory() as tmp:
   java=Path(tmp)/'DraftTest.java'
   java.write_text('''import java.io.*;import java.util.*;import org.telegram.ui.Components.*;
public class DraftTest {
 static void check(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  File root=new File(args[0]);XPostDraftStore store=new XPostDraftStore(root);
  String caption="Hello & ? # \\nphoto <test> 🚀";
  XPostDraftStore.Draft d=store.create(0,123,123,7,caption,"image/jpeg");
  check(store.create(0,123,123,7,"different","image/jpeg").id.equals(d.id));
  check(store.get(d.id,1,123)==null&&store.get(d.id,0,999)==null);
  check(store.get("../outside",0,123)==null);
  byte[] photo={1,2,3,4};store.copy(d,new ByteArrayInputStream(photo));
  XPostDraftStore restored=new XPostDraftStore(root);check(restored.get(d.id,0,123).state.equals("ready"));check(Arrays.equals(photo,java.nio.file.Files.readAllBytes(store.media(d).toPath())));
  check(restored.list(0,123).size()==1&&restored.list(0,999).isEmpty());
  XPostDraftStore.Draft video=store.create(0,123,123,8,"","video/mp4");
  InputStream broken=new InputStream(){public int read()throws IOException{throw new IOException("disconnected");}};
  try{store.copy(video,broken);throw new AssertionError();}catch(IOException expected){}
  check(!store.media(video).exists());store.fail(video,"retry");check(store.get(video.id,0,123).state.equals("error"));
  store.copy(video,new ByteArrayInputStream(photo));check(store.get(video.id,0,123).state.equals("ready"));
  store.close(d.id,0,999);check(store.media(d).isFile());store.close(d.id,0,123);check(!store.media(d).exists());
  store.copy(d,new ByteArrayInputStream(photo));check(!store.media(d).exists());check(store.create(0,123,123,7,caption,"image/jpeg").state.equals("closed"));
  String url=XWebPolicy.composeUrl(caption);check(url.startsWith("https://x.com/intent/tweet?text="));check(java.net.URLDecoder.decode(url.substring(url.indexOf('=')+1),"UTF-8").equals(caption));
  check(XWebPolicy.composeUrl(String.join("",Collections.nCopies(3000,"🚀"))).equals("https://x.com/compose/post"));
  check(XWebPolicy.isComposePage(url)&&XWebPolicy.isComposePage("https://x.com/compose/post"));check(!XWebPolicy.isComposePage("https://attacker.test/compose/post"));check(!XWebPolicy.isComposePage("https://x.com/home"));
  try{store.create(0,0,123,9,"","image/jpeg");throw new AssertionError();}catch(IOException expected){}
  for(int i=20;i<35;i++)store.create(0,123,123,i,"","image/jpeg");
  try{store.create(0,123,123,99,"","image/jpeg");throw new AssertionError();}catch(IOException expected){}
  System.out.println("PASS: durable pending X drafts, file transactions, owner isolation, explicit closure, bounded queue and encoded compose intent");
 }
}''')
   sources=[ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Components'/n for n in ['XPostDraftStore.java','XWebPolicy.java']]
   p=subprocess.run(['javac','-d',tmp,*map(str,sources),str(java)],capture_output=True,text=True);self.assertEqual(p.returncode,0,p.stderr)
   p=subprocess.run(['java','-cp',tmp,'DraftTest',str(Path(tmp)/'drafts')],capture_output=True,text=True);self.assertEqual(p.returncode,0,p.stdout+p.stderr)
