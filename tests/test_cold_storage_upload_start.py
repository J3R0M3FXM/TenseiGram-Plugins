from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class ColdStorageUploadStartTests(unittest.TestCase):
    def test_upload_preflight_never_reads_old_cloud_files(self):
        activity = (ROOT/'TMessagesProj/src/main/java/org/telegram/ui/ColdStorageActivity.java').read_text()
        start = activity.index('    private void checkUpload(')
        end = activity.index('    private void queueUpload(', start)
        method = activity[start:end]
        harness = '''package org.telegram.ui;
import android.net.Uri;
import org.telegram.ui.ColdStorageIndex.StorageItem;
public class UploadStartTest {
 final ColdStorageIndex index=new ColdStorageIndex();
 int hashes, queued, conflicts; StorageItem selected;
 void enqueueCheck(Runnable r) { r.run(); }
 void showNotice(String s) {}
 void hashFile(StorageItem item, Uri uri, Runnable done) {
   if(item!=selected)throw new AssertionError("Read a previous file");
   hashes++;item.sha256="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";done.run();
 }
 void fillHashes(StorageItem item,ColdStorageBatch choices) { throw new AssertionError("Cloud backfill on upload"); }
 void queueUpload(StorageItem item,String name,StorageItem replace) { queued++; }
 interface Decision { void save(String name,StorageItem replace); }
 void resolveConflict(StorageItem item,StorageItem existing,ColdStorageIndex target,String path,ColdStorageBatch choices,Decision decision) { conflicts++; }
 ''' + method + '''
 public static void main(String[] args) {
   UploadStartTest test=new UploadStartTest();
   for(int i=0;i<100;i++) {
     StorageItem old=new StorageItem();old.name="old-"+i;old.size=1024;old.remoteId=i+1;test.index.items.add(old);
   }
   test.selected=new StorageItem();test.selected.name="new.mp4";test.selected.size=1024;
   test.checkUpload(test.selected,new ColdStorageBatch());
   if(test.hashes!=1 || test.queued!=1 || test.conflicts!=0)throw new AssertionError();
   // Known content duplicates and unverified name collisions still prompt.
   test.index.items.get(0).sha256="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
   test.checkUpload(test.selected,new ColdStorageBatch());
   if(test.conflicts!=1 || test.queued!=1)throw new AssertionError();
   test.index.items.get(0).sha256="";test.index.items.get(1).name="new.mp4";
   test.checkUpload(test.selected,new ColdStorageBatch());
   if(test.conflicts!=2 || test.queued!=1 || test.hashes!=3)throw new AssertionError();
 }
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            main = folder/'UploadStartTest.java'
            main.write_text(harness)
            uri = folder/'Uri.java'
            uri.write_text('package android.net; public class Uri { public static Uri parse(String s) { return new Uri(); } }')
            sources = [main, uri, *(ROOT/f'TMessagesProj/src/main/java/org/telegram/ui/{name}.java'
                                   for name in ('ColdStorageIndex', 'ColdStorageHashes', 'ColdStorageBatch'))]
            built = subprocess.run(['javac','-d',tmp,*map(str,sources)],capture_output=True,text=True)
            self.assertEqual(built.returncode,0,built.stderr)
            run = subprocess.run(['java','-ea','-cp',tmp,'org.telegram.ui.UploadStartTest'],capture_output=True,text=True,timeout=10)
            self.assertEqual(run.returncode,0,run.stderr)
