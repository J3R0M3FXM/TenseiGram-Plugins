from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class TransferRecoveryTests(unittest.TestCase):
    def run_java(self, text, sources):
        with tempfile.TemporaryDirectory() as tmp:
            main = Path(tmp)/'RecoveryTest.java'
            main.write_text(text)
            result = subprocess.run(['javac','-d',tmp,str(main),*[str(ROOT/p) for p in sources]],capture_output=True,text=True)
            self.assertEqual(0,result.returncode,result.stderr)
            result = subprocess.run(['java','-ea','-cp',tmp,'org.telegram.ui.RecoveryTest'],capture_output=True,text=True,timeout=15)
            self.assertEqual(0,result.returncode,result.stderr)

    def test_existing_cloud_entry_reconciles_pending_alias_and_size(self):
        source = (ROOT/'TMessagesProj/src/main/java/org/telegram/ui/ColdStorageActivity.java').read_text()
        method = source[source.index('    private boolean merge('):source.index('    private File offline(')]
        text = '''package org.telegram.ui;
import java.util.*;import org.telegram.ui.ColdStorageIndex.StorageItem;
public class RecoveryTest {
 static class TLRPC {
  static class Document {long size=700;String mime_type="video/mp4";}
  static class Message {int id=88,date;long dialog=5;Object fwd_from;String message;Document document=new Document();}
 }
 static class MessageObject {static long getDialogId(TLRPC.Message m){return m.dialog;}static TLRPC.Document getDocument(TLRPC.Message m){return m.document;}}
 static class ColdStorageHashes {static void confirmed(ColdStorageIndex i,StorageItem item){}}
 long owner=5;static final String MARKER="[Cold Storage] ";
 final ColdStorageIndex index=new ColdStorageIndex();final ArrayList<StorageItem> items=index.items;
 final Set<String> hidden=new HashSet<>(),pausedTransfers=new HashSet<>();
 final Map<Integer,TLRPC.Message> previewMessages=new HashMap<>();final Map<String,String> uploadPaths=new HashMap<>();
 static final int STATUS_UPLOADED=1;
''' + method + '''
 public static void main(String[] args){
  RecoveryTest host=new RecoveryTest();StorageItem known=new StorageItem();
  known.name="video.mp4";known.remoteId=88;known.remotePath="folder/video.mp4\\n#"+known.id;host.items.add(known);
  StorageItem pending=known.duplicate();pending.remoteId=0;pending.size=0;host.items.add(pending);
  TLRPC.Message message=new TLRPC.Message();message.message=MARKER+known.remotePath;
  host.merge(message);if(pending.remoteId!=88||pending.size!=700||host.items.size()!=2)throw new AssertionError("Pending alias not recovered");
  host=new RecoveryTest();pending=new StorageItem();pending.remotePath="video.mp4\\n#"+pending.id;pending.size=3;host.items.add(pending);
  message.message=MARKER+pending.remotePath;host.merge(message);
  if(pending.remoteId!=88||pending.size!=700||host.items.size()!=1)throw new AssertionError("Stale size blocked unique identity");
  message.dialog=9;message.document.size=999;host.merge(message);if(pending.size!=700)throw new AssertionError("Other account accepted");
 }
}'''
        self.run_java(text,['TMessagesProj/src/main/java/org/telegram/ui/ColdStorageIndex.java'])

    def test_speed_aggregation_deduplication_reset_and_idle(self):
        self.run_java('''package org.telegram.ui;
public class RecoveryTest { public static void main(String[] args){
 ColdStorageSpeed speed=new ColdStorageSpeed();speed.update(true,"a",0,1000);speed.update(true,"a",1000,2000);
 speed.update(true,"a",1000,2001);if(speed.rate(true,2001)!=1000)throw new AssertionError("Duplicate event reset speed");
 speed.update(true,"b",0,1000);speed.update(true,"b",2000,2000);
 speed.update(false,"c",0,1000);speed.update(false,"c",500,2000);
 if(speed.rate(true,2000)!=3000||speed.rate(false,2000)!=500)throw new AssertionError("Directions or totals wrong");
 speed.update(true,"a",0,2100);if(speed.rate(true,2100)!=2000)throw new AssertionError("Restart spike");
 if(speed.rate(true,6000)!=0||speed.rate(false,6000)!=0)throw new AssertionError("Idle speed retained");
 }}''',['TMessagesProj/src/main/java/org/telegram/ui/ColdStorageSpeed.java'])
