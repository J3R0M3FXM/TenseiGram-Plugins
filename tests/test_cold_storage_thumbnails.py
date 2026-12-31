from pathlib import Path
import subprocess
import tempfile
import unittest
import runpy

ROOT = Path(__file__).resolve().parents[1]


class ColdStorageThumbnailTests(unittest.TestCase):
    def test_remote_preview_reads_seek_and_release_memory_with_limits(self):
        stubs = dict(runpy.run_path(str(ROOT/'tests/test_cold_storage_playback.py'))['STUBS'])
        stubs['android/media/MediaDataSource.java'] = '''package android.media;
import java.io.*;
public abstract class MediaDataSource implements Closeable {
 public abstract int readAt(long position,byte[] buffer,int offset,int size)throws IOException;
 public abstract long getSize();
}
'''
        stubs['android/os/SystemClock.java'] = '''package android.os;
public class SystemClock { public static long now;public static long elapsedRealtime(){return now;} }
'''
        stubs['androidx/media3/datasource/DataSpec.java'] = '''package androidx.media3.datasource;
import android.net.Uri;
public class DataSpec {
 public Uri uri; public long position,length;
 public static class Builder {
  DataSpec spec=new DataSpec();
  public Builder setUri(Uri uri){spec.uri=uri;return this;}
  public Builder setPosition(long position){spec.position=position;return this;}
  public Builder setLength(long length){spec.length=length;return this;}
  public DataSpec build(){return spec;}
 }
}
'''
        harness = r'''package org.telegram.ui;
import org.telegram.tgnet.*;import java.io.*;import java.util.*;
public class ColdStorageThumbnailSourceTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 static ColdStorageThumbnailSource source(){
  ConnectionsManager rpc=new ConnectionsManager(new byte[10*1024*1024]);rpc.partial=true;
  for(int i=0;i<rpc.bytes.length;i++)rpc.bytes[i]=(byte)i;
  ConnectionsManager.instance=rpc;TLRPC.Document doc=new TLRPC.Document();doc.size=rpc.bytes.length;
  return new ColdStorageThumbnailSource(3,doc);
 }
 public static void main(String[] args)throws Exception {
  var source=source();byte[] buffer=new byte[8192];
  check(source.getSize()==10*1024*1024);
  for(long position:new long[]{0,262141,7*1024*1024+15,12}) {
   int read=source.readAt(position,buffer,2,100);
   check(read>0);for(int i=0;i<read;i++)check(buffer[2+i]==(byte)(position+i));
  }
  check(source.readAt(source.getSize(),buffer,0,1)==-1);
  check(source.readAt(source.getSize(),buffer,0,0)==0);
  try{source.readAt(-1,buffer,0,1);throw new AssertionError();}catch(IOException expected){}
  try{source.readAt(0,buffer,buffer.length,1);throw new AssertionError();}catch(IOException expected){}
  try{source.readAt(0,buffer,0,-1);throw new AssertionError();}catch(IOException expected){}
  source.close();try{source.readAt(0,buffer,0,1);throw new AssertionError();}catch(IOException expected){}
  // Disposal must clear every speculative range and prevent future requests.
  int calls=ConnectionsManager.instance.calls;source.close();check(calls==ConnectionsManager.instance.calls);
  source=source();android.os.SystemClock.now=9000;
  try{source.readAt(0,buffer,0,1);throw new AssertionError();}catch(IOException expected){}source.close();
  android.os.SystemClock.now=0;source=source();long offset=0;
  try{while(true){int read=source.readAt(offset,buffer,0,buffer.length);check(read>0);offset+=read;}}
  catch(IOException expected){check(offset==8*1024*1024);}finally{source.close();}
 }
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            sources = []
            for name, content in stubs.items():
                target = folder/name
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(content)
                sources.append(target)
            target = folder/'ColdStorageThumbnailSourceTest.java'
            target.write_text(harness)
            sources.append(target)
            for name in ['ColdStorageThumbnailSource', 'ColdStorageStream', 'ColdStorageRanges']:
                sources.append(ROOT/f'TMessagesProj/src/main/java/org/telegram/ui/{name}.java')
            built = subprocess.run(['javac', '-d', tmp, *map(str, sources)], capture_output=True, text=True)
            self.assertEqual(0, built.returncode, built.stderr)
            result = subprocess.run(['java', '-ea', '-cp', tmp, 'org.telegram.ui.ColdStorageThumbnailSourceTest'], capture_output=True, text=True, timeout=15)
            self.assertEqual(0, result.returncode, result.stderr)

    def test_disk_cache_survives_reopening_and_bounds_storage(self):
        harness = r'''package org.telegram.ui;
import java.io.*;import java.nio.file.*;import java.util.*;
public class ColdStorageThumbnailCacheTest {
 static void check(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args)throws Exception {
  File root=new File(args[0]);byte[] first={1,2,3,4,5,6};
  var cache=new ColdStorageThumbnailCache(root,101,12);
  cache.put("video:version1",first);
  check(Arrays.equals(first,new ColdStorageThumbnailCache(root,101,12).get("video:version1")));
  check(new ColdStorageThumbnailCache(root,202,12).get("video:version1")==null);
  check(cache.get("video:version2")==null);
  File directory=new File(root,"cold-storage-thumbnails-v1/101");
  for(File file:directory.listFiles())file.setLastModified(1);
  cache.put("older",first);for(File file:directory.listFiles())if(file.lastModified()!=1)file.setLastModified(2);
  cache.get("video:version1");cache.put("newer",first);
  check(cache.get("older")==null && cache.get("video:version1")!=null && cache.get("newer")!=null);
  long size=0;for(File file:directory.listFiles()){check(file.getName().matches("[0-9a-f]{64}\\.jpg"));size+=file.length();}
  check(size<=12);
  cache.put("empty",new byte[0]);check(cache.get("empty")==null);
  cache.put("too-large",new byte[ColdStorageThumbnailCache.MAX_ENTRY+1]);check(cache.get("too-large")==null);
  cache.put("../../outside",first);check(cache.get("../../outside")!=null && !new File(root,"outside").exists());
  // An interrupted or corrupt write cannot be returned as an oversized bitmap.
  for(File file:directory.listFiles())try(RandomAccessFile out=new RandomAccessFile(file,"rw")){out.setLength(ColdStorageThumbnailCache.MAX_ENTRY+1);}
  check(cache.get("../../outside")==null);
  cache.put("restored",first);cache.remove("restored");check(cache.get("restored")==null);
  System.out.println("PASS persistent preview cache, account/version isolation, LRU, corrupt recovery and size limits");
 }
}
'''
        with tempfile.TemporaryDirectory() as tmp:
            source = Path(tmp) / 'ColdStorageThumbnailCacheTest.java'
            source.write_text(harness)
            cache = ROOT / 'TMessagesProj/src/main/java/org/telegram/ui/ColdStorageThumbnailCache.java'
            built = subprocess.run(['javac', '-d', tmp, str(source), str(cache)], capture_output=True, text=True)
            self.assertEqual(0, built.returncode, built.stderr)
            result = subprocess.run(['java', '-ea', '-cp', tmp, 'org.telegram.ui.ColdStorageThumbnailCacheTest', str(Path(tmp)/'cache')], capture_output=True, text=True, timeout=15)
            self.assertEqual(0, result.returncode, result.stderr)
