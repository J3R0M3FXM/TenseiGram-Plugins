from pathlib import Path
import subprocess,tempfile,unittest
ROOT=Path(__file__).resolve().parents[1]
class RetainedSessionsTest(unittest.TestCase):
 def test_modes_accounts_lifecycle_and_slot_reuse(self):
  with tempfile.TemporaryDirectory() as tmp:
   test=Path(tmp)/'SessionsTest.java'
   test.write_text("""import java.util.*;import org.telegram.ui.Components.RetainedServiceSessions;
public class SessionsTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] a){
  List<Object> closed=new ArrayList<>();RetainedServiceSessions<Object> s=new RetainedServiceSessions<>(closed::add);
  Object activity=new Object(), other=new Object(), admin=s.acquire(activity,0,42,"admin",Object::new);
  check(admin==s.acquire(activity,0,42,"admin",()->{throw new AssertionError("recreated POS");}));
  Object shop=s.acquire(activity,0,42,"shop",Object::new);check(shop!=admin);
  Object account=s.acquire(activity,1,99,"admin",Object::new);check(account!=admin);
  Object otherActivity=s.acquire(other,0,42,"admin",Object::new);check(otherActivity!=admin);
  s.acquire(activity,0,43,"admin",Object::new);check(closed.contains(admin)&&closed.contains(shop)&&closed.size()==2);
  s.clearAccount(0);check(closed.size()==4&&!closed.contains(account));
  s.clearActivity(activity);check(closed.size()==5&&closed.contains(account));
  s.clearActivity(activity);s.clearActivity(other);check(closed.size()==5);
  try{s.acquire(activity,0,0,"admin",Object::new);throw new AssertionError();}catch(IllegalArgumentException expected){}
 }
}""")
   source=ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Components/RetainedServiceSessions.java'
   result=subprocess.run(['javac','-d',tmp,str(source),str(test)],capture_output=True,text=True);self.assertEqual(0,result.returncode,result.stderr)
   result=subprocess.run(['java','-cp',tmp,'SessionsTest'],capture_output=True,text=True);self.assertEqual(0,result.returncode,result.stderr)
