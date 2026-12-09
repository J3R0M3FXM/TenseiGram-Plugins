from pathlib import Path
import subprocess
import tempfile
import unittest
ROOT=Path(__file__).resolve().parents[1]

class HistoryTests(unittest.TestCase):
    def test_durable_terminal_records_bounds_account_clear_and_unknown_time(self):
        source=ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/TenseiStoryHistory.java'
        harness=r'''import java.io.*;import java.util.*;import org.telegram.messenger.TenseiStoryHistory;
public class HistoryTest {
static void check(boolean value){if(!value)throw new AssertionError();}
static TenseiStoryHistory.Record record(long key,long owner){
TenseiStoryHistory.Record r=new TenseiStoryHistory.Record();r.key=key;r.owner=owner;r.updated=key;r.scheduled=100000;r.status="Pending";return r;}
public static void main(String[]args)throws Exception {
File f=new File(args[0],"history");
check(TenseiStoryHistory.read(f).isEmpty());
TenseiStoryHistory.Record r=record(1,10);TenseiStoryHistory.upsert(f,r);
r.status="Published";r.started=101000;r.posted=105000;r.confirmed=108000;r.storyId=32;TenseiStoryHistory.upsert(f,r);
ArrayList<TenseiStoryHistory.Record> rows=TenseiStoryHistory.read(f);
check(rows.size()==1&&rows.get(0).storyId==32&&rows.get(0).confirmed==108000);
check(TenseiStoryHistory.differenceSeconds(rows.get(0))==5);
r.posted=0;boolean unknown=false;try{TenseiStoryHistory.differenceSeconds(r);}catch(IllegalStateException e){unknown=true;}check(unknown);
TenseiStoryHistory.upsert(f,record(1,20));check(TenseiStoryHistory.read(f).size()==2);
TenseiStoryHistory.clear(f,10);check(TenseiStoryHistory.read(f).size()==1&&TenseiStoryHistory.read(f).get(0).owner==20);
String large="\u4e2d".repeat(1000);
for(int i=2;i<310;i++){r=record(i,20);r.status=large;r.detail=large;TenseiStoryHistory.upsert(f,r);}
rows=TenseiStoryHistory.read(f);check(rows.size()==300&&rows.get(0).key==309&&f.length()<=TenseiStoryHistory.MAX_BYTES);
check(rows.get(0).status.length()==100&&rows.get(0).detail.length()==100);
check(!new File(args[0],"history.new").exists());
try(FileOutputStream out=new FileOutputStream(f,true)){out.write(1);}
boolean corrupt=false;try{TenseiStoryHistory.read(f);}catch(IOException e){corrupt=true;}check(corrupt);
}}
'''
        with tempfile.TemporaryDirectory(prefix='pluginlab-history-') as folder:
            java=Path(folder)/'HistoryTest.java';java.write_text(harness)
            subprocess.run(['javac','-d',folder,str(source),str(java)],check=True,capture_output=True)
            subprocess.run(['java','-cp',folder,'HistoryTest',folder],check=True,capture_output=True)
