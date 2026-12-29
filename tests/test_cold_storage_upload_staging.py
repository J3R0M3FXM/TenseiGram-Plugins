from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class UploadStagingTests(unittest.TestCase):
    def test_one_staging_copy_cleanup_failure_and_original_protection(self):
        stubs = {
            'android/net/Uri.java':'package android.net;public class Uri {}',
            'org/telegram/messenger/DispatchQueue.java':'package org.telegram.messenger;public class DispatchQueue {public DispatchQueue(String name){}}',
            'org/telegram/messenger/ApplicationLoader.java':'''package org.telegram.messenger;
import java.io.File;public class ApplicationLoader {static class Context {File root;File getFilesDir(){return root;}}static Context applicationContext=new Context();}''',
            'org/telegram/messenger/FileLoader.java':'package org.telegram.messenger;public class FileLoader {static final int MEDIA_DIR_CACHE=4;static java.io.File getDirectory(int type){return ApplicationLoader.applicationContext.root;}}',
            'org/telegram/messenger/MediaController.java':'''package org.telegram.messenger;
import java.io.*;import java.nio.file.*;import android.net.Uri;
public class MediaController {static volatile int copies;static boolean fail;
static String copyFileToCache(Uri uri,String extension){if(fail){fail=false;return null;}try{copies++;File f=File.createTempFile("upload-",".mp4",ApplicationLoader.applicationContext.root);Files.write(f.toPath(),new byte[]{1,2,3});return f.getAbsolutePath();}catch(Exception e){throw new RuntimeException(e);}}}''',
        }
        harness='''package org.telegram.messenger;
import java.io.*;import java.nio.file.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;import android.net.Uri;
public class StagingTest {
public static void main(String[] args)throws Exception {
 ApplicationLoader.applicationContext.root=new File(args[0]);ApplicationLoader.applicationContext.root.mkdirs();
 String first=ColdStorageUploadFiles.prepare(new Uri(),"mp4");if(first==null)throw new AssertionError();
 AtomicReference<String> second=new AtomicReference<>();CountDownLatch started=new CountDownLatch(1);
 Thread queued=new Thread(()->{started.countDown();second.set(ColdStorageUploadFiles.prepare(new Uri(),"mp4"));});
 queued.start();started.await();Thread.sleep(80);if(MediaController.copies!=1)throw new AssertionError("Entire batch copied while first upload active");
 File original=new File(args[0],"original.mp4");Files.write(original.toPath(),new byte[]{7});ColdStorageUploadFiles.release(original.getAbsolutePath());if(!original.isFile())throw new AssertionError("Original deleted");
 ColdStorageUploadFiles.release(first);queued.join(2000);if(queued.isAlive()||second.get()==null||new File(first).exists())throw new AssertionError("Slot or file leaked");
 ColdStorageUploadFiles.release(second.get());ColdStorageUploadFiles.release(second.get());
 MediaController.fail=true;if(ColdStorageUploadFiles.prepare(new Uri(),"mp4")!=null)throw new AssertionError();
 String failed=ColdStorageUploadFiles.prepare(new Uri(),"mp4");ColdStorageUploadFiles.finishPreparation(true);
 if(new File(failed).exists())throw new AssertionError("Failed preparation leaked a copy");
 String last=ColdStorageUploadFiles.prepare(new Uri(),"mp4");ColdStorageUploadFiles.finishPreparation(false);
 if(!new File(last).exists())throw new AssertionError("Active upload source removed");ColdStorageUploadFiles.release(last);
}
}'''
        with tempfile.TemporaryDirectory() as tmp:
            sources=[]
            for name,content in stubs.items():
                p=Path(tmp)/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content);sources.append(p)
            main=Path(tmp)/'StagingTest.java';main.write_text(harness);sources.append(main)
            sources.append(ROOT/'TMessagesProj/src/main/java/org/telegram/messenger/ColdStorageUploadFiles.java')
            compiled=subprocess.run(['javac','-d',tmp,*map(str,sources)],capture_output=True,text=True)
            self.assertEqual(0,compiled.returncode,compiled.stderr)
            tested=subprocess.run(['java','-ea','-cp',tmp,'org.telegram.messenger.StagingTest',str(Path(tmp)/'files')],capture_output=True,text=True,timeout=10)
            self.assertEqual(0,tested.returncode,tested.stderr)
