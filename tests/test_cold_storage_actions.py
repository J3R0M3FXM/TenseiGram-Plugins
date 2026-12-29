from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]

class TransferActionsTests(unittest.TestCase):
    def test_state_matrix_and_cancellable_streams(self):
        harness = '''package org.telegram.ui;
import java.io.*;import java.util.*;import java.util.concurrent.*;
public class ActionsTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception {
  for(boolean confirmed:new boolean[]{false,true})
   for(boolean local:new boolean[]{false,true})
    for(boolean upload:new boolean[]{false,true})
     for(boolean download:new boolean[]{false,true})
      for(boolean paused:new boolean[]{false,true}) {
       var actions=ColdStorageActions.forFile(confirmed,local,upload,download,paused,true,false);
       check(!actions.contains("Download") || confirmed && !download);
       check(!actions.contains("Save Offline") || confirmed && !download);
       if(upload||download){check(actions.contains((paused?"Resume ":"Pause ")+(upload?"Upload":"Download")));check(actions.contains("Cancel "+(upload?"Upload":"Download")));}
      }
  var failed=ColdStorageActions.forFile(false,true,false,false,false,true,false);
  check(failed.contains("Retry Upload")&&!failed.contains("Download"));
  var pending=ColdStorageActions.forFile(false,false,false,false,false,false,false);
  check(pending.equals(new ArrayList<>(List.of("Check Confirmation"))));
  var mixed=new LinkedHashSet<String>();mixed.addAll(failed);mixed.addAll(ColdStorageActions.forFile(true,false,false,true,true,false,false));
  check(mixed.contains("Retry Upload")&&mixed.contains("Resume Download")&&mixed.contains("Cancel Download"));
  ColdStorageTransfer gate=new ColdStorageTransfer();gate.pause(true);
  InputStream stream=gate.wrap(new ByteArrayInputStream(new byte[]{7,8}));
  ExecutorService worker=Executors.newSingleThreadExecutor();
  try {
   Future<Integer> read=worker.submit(()->stream.read());
   try{read.get(100,TimeUnit.MILLISECONDS);throw new AssertionError("Paused read advanced");}catch(TimeoutException expected){}
   gate.pause(false);check(read.get(2,TimeUnit.SECONDS)==7);
   gate.pause(true);Future<Integer> cancelled=worker.submit(()->stream.read(new byte[2],0,2));
   gate.cancel();try{cancelled.get(2,TimeUnit.SECONDS);throw new AssertionError("Cancelled read advanced");}catch(ExecutionException expected){check(expected.getCause() instanceof InterruptedIOException);}
  } finally{worker.shutdownNow();}
 }
}'''
        with tempfile.TemporaryDirectory() as temp:
            main=Path(temp)/'ActionsTest.java';main.write_text(harness)
            sources=[main]+[ROOT/'TMessagesProj/src/main/java/org/telegram/ui'/f for f in ('ColdStorageActions.java','ColdStorageTransfer.java')]
            built=subprocess.run(['javac','-d',temp,*map(str,sources)],capture_output=True,text=True)
            self.assertEqual(0,built.returncode,built.stderr)
            tested=subprocess.run(['java','-ea','-cp',temp,'org.telegram.ui.ActionsTest'],capture_output=True,text=True,timeout=10)
            self.assertEqual(0,tested.returncode,tested.stderr)
