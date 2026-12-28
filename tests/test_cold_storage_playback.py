from pathlib import Path
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]

# Minimal API surfaces keep the real range reader and RPC adapter under test.
# No Telegram login, customer files, filesystem cache, or live requests are used.
STUBS = {
    'androidx/media3/datasource/TransferListener.java': 'package androidx.media3.datasource; public interface TransferListener {}',
    'androidx/media3/datasource/DataSource.java': '''package androidx.media3.datasource;
import android.net.Uri; import java.io.IOException; import java.util.*;
public interface DataSource {
 interface Factory { DataSource createDataSource(); }
 void addTransferListener(TransferListener listener);
 long open(DataSpec value) throws IOException; Uri getUri();
 int read(byte[] data,int offset,int count) throws IOException; void close() throws IOException;
 default Map<String,List<String>> getResponseHeaders(){return Collections.emptyMap();}
}
''',

    'androidx/media3/common/PlaybackException.java': '''package androidx.media3.common;
public class PlaybackException extends Exception {
 public PlaybackException(Throwable cause) { super(cause); }
 public String getErrorCodeName() { return "ERROR_CODE_FAILED_RUNTIME_CHECK"; }
}
''',
    'android/net/Uri.java': '''package android.net;
public class Uri { public static Uri parse(String value) { return new Uri(); } }
''',
    'androidx/media3/datasource/DataSpec.java': '''package androidx.media3.datasource;
import android.net.Uri;
public class DataSpec {
 public final Uri uri=Uri.parse("memory://test"); public final long position,length;
 public DataSpec(long position,long length) { this.position=position; this.length=length; }
}
''',
    'androidx/media3/datasource/BaseDataSource.java': '''package androidx.media3.datasource;
import android.net.Uri; import java.io.IOException;
public abstract class BaseDataSource implements DataSource {
 public int starts, ends, transferred;
 protected BaseDataSource(boolean network) {}
 public void addTransferListener(TransferListener listener) {}
 protected void transferInitializing(DataSpec value) {}
 protected void transferStarted(DataSpec value) { starts++; }
 protected void transferEnded() { ends++; }
 protected void bytesTransferred(int count) { transferred+=count; }
 public abstract long open(DataSpec value) throws IOException;
 public abstract Uri getUri();
 public abstract int read(byte[] target,int offset,int count) throws IOException;
 public abstract void close();
}
''',
    'org/telegram/tgnet/TLRPC.java': '''package org.telegram.tgnet;
public class TLRPC {
 public static class PhotoSize { public String type; public int size; }
 public static class Document { public long id=12,access_hash=34,size; public int dc_id=4; public byte[] file_reference={5,6}; }
 public static class TL_inputDocumentFileLocation { public long id,access_hash; public byte[] file_reference; public String thumb_size; }
 public static class TL_upload_getFile { public TL_inputDocumentFileLocation location; public long offset; public int limit; public boolean precise,cdn_supported; }
 public static class TL_error { public String text; public TL_error(String text) { this.text=text; } }
 public static class Buffer {
   public static int copies; private final byte[] value;
   public Buffer(byte[] value) { this.value=value; }
   public int remaining() { return value.length; }
   public void readBytes(byte[] target,boolean strict) { copies++; System.arraycopy(value,0,target,0,value.length); }
 }
 public static class TL_upload_file { public Buffer bytes; public TL_upload_file(byte[] value) { bytes=new Buffer(value); } }
}
''',
    'org/telegram/tgnet/ConnectionsManager.java': '''package org.telegram.tgnet;
import java.util.*; import java.util.concurrent.*;
public class ConnectionsManager {
 public interface Delegate { void run(Object response,TLRPC.TL_error error); }
 public static final int ConnectionTypeDownload=2;
 public static ConnectionsManager instance;
 public static int selectedAccount;
 public static ConnectionsManager getInstance(int account) { selectedAccount=account; return instance; }
 public String thumb;
 public byte[] bytes; public String error; public boolean partial,delayed,blockReturn;
 public Delegate callback; public int calls,cancels; public final List<Long> offsets=new ArrayList<>();
 public final CountDownLatch sent=new CountDownLatch(1), returnToken=new CountDownLatch(1);
 public ConnectionsManager(byte[] bytes) { this.bytes=bytes; }
 public int sendRequest(TLRPC.TL_upload_getFile request,Delegate callback,Object ack,Object write,int flags,int dc,int type,boolean now) {
   thumb=request.location.thumb_size;
   this.callback=callback; calls++; offsets.add(request.offset); sent.countDown();
   if(dc!=4 || type!=ConnectionTypeDownload || !request.precise || request.cdn_supported || request.offset%4096!=0 || request.limit>262144) throw new AssertionError("Invalid range request");
   if(request.location.id!=12 || request.location.access_hash!=34 || !Arrays.equals(request.location.file_reference,new byte[]{5,6})) throw new AssertionError("Document identity changed");
   if(blockReturn) try { if(!returnToken.await(2,TimeUnit.SECONDS)) throw new AssertionError("Token not released"); } catch(InterruptedException e) { throw new AssertionError(e); }
   if(!delayed) {
     if(error!=null) callback.run(null,new TLRPC.TL_error(error));
     else {
       int length=(int)Math.min(request.limit,bytes.length-request.offset);
       if(partial) length=Math.min(length,131072);
       callback.run(new TLRPC.TL_upload_file(Arrays.copyOfRange(bytes,(int)request.offset,(int)request.offset+length)),null);
     }
   }
   return 7;
 }
 public void cancelRequest(int token,boolean notify) { if(token!=7) throw new AssertionError(); cancels++; }
}
''',
}

HARNESS = '''package org.telegram.ui;
import org.telegram.tgnet.*; import androidx.media3.datasource.*;
import java.io.*; import java.util.concurrent.*; import java.util.concurrent.atomic.*;
public class ColdStorageStreamTest {
 static void check(boolean value) { if(!value) throw new AssertionError(); }
 static byte[] content() { byte[] b=new byte[3*262144+51]; for(int i=0;i<b.length;i++)b[i]=(byte)i; return b; }
 static ColdStorageStream stream(ConnectionsManager rpc) {
   ConnectionsManager.instance=rpc; TLRPC.Document doc=new TLRPC.Document(); doc.size=rpc.bytes.length;
   ColdStorageStream source=new ColdStorageStream(3,doc); check(ConnectionsManager.selectedAccount==3); return source;
 }
 static void cancellation(boolean beforeToken) throws Exception {
   ConnectionsManager rpc=new ConnectionsManager(content()); rpc.delayed=true; rpc.blockReturn=beforeToken;
   ColdStorageStream source=stream(rpc); source.open(new DataSpec(0,-1)); AtomicReference<Throwable> error=new AtomicReference<>();
   Thread reader=new Thread(()->{ try { source.read(new byte[512],0,512); error.set(new AssertionError("Closed read succeeded")); } catch(Throwable e) { error.set(e); } });
   reader.start(); check(rpc.sent.await(1,TimeUnit.SECONDS)); Thread closer=new Thread(source::close); closer.start();
   rpc.returnToken.countDown(); closer.join(2000); reader.join(2000);
   check(!closer.isAlive() && !reader.isAlive()); check(error.get() instanceof InterruptedIOException); check(rpc.cancels==1);
   int copies=TLRPC.Buffer.copies; rpc.callback.run(new TLRPC.TL_upload_file(new byte[8]),null);
   check(TLRPC.Buffer.copies==copies); check(source.ends==1 && source.getUri()==null && source.transferred==0);
 }
 static void thumbnails() throws Exception {
   ConnectionsManager rpc=new ConnectionsManager(new byte[6001]); ConnectionsManager.instance=rpc;
   TLRPC.Document document=new TLRPC.Document(); document.size=9000000000L;
   TLRPC.PhotoSize thumb=new TLRPC.PhotoSize(); thumb.type="m"; thumb.size=6001;
   ColdStorageStream source=ColdStorageStream.thumbnail(3,document,thumb);
   check(source.open(new DataSpec(0,-1))==6001); byte[] bytes=new byte[6001];
   check(source.read(bytes,0,bytes.length)==6001); check(source.read(bytes,0,1)==-1); check(rpc.thumb.equals("m")); source.close();
   thumb.size=262145; try{ColdStorageStream.thumbnail(3,document,thumb);throw new AssertionError();}catch(IllegalArgumentException expected){}
 }
 static void diagnostics() {
   IllegalStateException cause=new IllegalStateException("https://private/media?token=SECRET account=12345");
   cause.setStackTrace(new StackTraceElement[]{
     new StackTraceElement("untrusted.SECRET", "secret", "SECRET.java", 7),
     new StackTraceElement("androidx.media3.exoplayer.audio.DefaultAudioSink", "handleBuffer", "DefaultAudioSink.java", 1026)});
   String report=ColdStorageFailure.describe(new androidx.media3.common.PlaybackException(cause));
   check(report.contains("ERROR_CODE_FAILED_RUNTIME_CHECK"));
   check(report.contains("IllegalStateException"));
   check(report.contains("DefaultAudioSink.handleBuffer:1026"));
   check(!report.contains("SECRET") && !report.contains("12345") && !report.contains("https://"));
   check(ColdStorageFailure.describe(new ColdStorageStream.Failure("FILE_REFERENCE_EXPIRED")).equals("FILE_REFERENCE_EXPIRED"));
   Exception loop=new Exception(); Exception other=new Exception(loop); loop.initCause(other);
   check(ColdStorageFailure.describe(loop).length()<2000);
 }
 public static void main(String[] args) throws Exception {
   diagnostics(); thumbnails();
   ConnectionsManager rpc=new ConnectionsManager(content()); rpc.partial=true; ColdStorageStream source=stream(rpc);
   check(source.open(new DataSpec(0,-1))==rpc.bytes.length); check(rpc.calls==0);
   byte[] result=new byte[8192]; int total=0,n;
   while((n=source.read(result,0,result.length))!=-1) { for(int i=0;i<n;i++)check(result[i]==(byte)(total+i)); total+=n; }
   check(total==rpc.bytes.length && rpc.offsets.get(1)==131072); source.close(); check(source.ends==1);
   source.open(new DataSpec(262141,18)); total=0;
   while((n=source.read(result,0,result.length))!=-1) { for(int i=0;i<n;i++)check(result[i]==(byte)(262141+total+i)); total+=n; }
   check(total==18); source.close(); check(source.starts==2 && source.ends==2);
   for(String code:new String[]{"FILE_REFERENCE_EXPIRED","FILE_MIGRATE_4","FLOOD_WAIT_30","private url https://example.invalid/token"}) {
     ConnectionsManager failure=new ConnectionsManager(content()); failure.error=code; ColdStorageStream bad=stream(failure); bad.open(new DataSpec(0,-1));
     try { bad.read(result,0,8); throw new AssertionError(); }
     catch(ColdStorageStream.Failure e) { check(e.code.equals(ColdStorageStream.safeCode(code))); check(!e.getMessage().contains("https://")); }
     bad.close();
   }
   cancellation(false); cancellation(true);
 }
}
'''


class ColdStoragePlaybackTests(unittest.TestCase):
    def test_real_ranges_short_reads_seek_large_files_and_memory_clear(self):
        self.compile_and_run('org.telegram.ui.ColdStorageRangesTest',
                             [ROOT/'scripts/ColdStorageRangesTest.java'])

    def test_rpc_adapter_preserves_account_errors_and_cancels_pending_reads(self):
        self.compile_and_run('org.telegram.ui.ColdStorageStreamTest', [], True)

    def test_file_lease_cancels_inflight_reads_and_rejects_late_reopens(self):
        self.compile_and_run('org.telegram.ui.ColdStoragePlaybackLeaseTest',
                             [ROOT/'scripts/ColdStoragePlaybackLeaseTest.java',
                              ROOT/'TMessagesProj/src/main/java/org/telegram/ui/ColdStoragePlaybackLease.java'], True)

    def test_folder_queue_and_gesture_bounds(self):
        self.compile_and_run('org.telegram.ui.ColdStoragePlaylistTest',
                             [ROOT/'scripts/ColdStoragePlaylistTest.java',
                              ROOT/'TMessagesProj/src/main/java/org/telegram/ui/ColdStoragePlaylist.java',
                              ROOT/'TMessagesProj/src/main/java/org/telegram/ui/ColdStorageIndex.java'])
        self.compile_and_run('org.telegram.ui.ColdStorageControlsTest',
                             [ROOT/'scripts/ColdStorageControlsTest.java',
                              ROOT/'TMessagesProj/src/main/java/org/telegram/ui/ColdStorageControls.java'])

    def compile_and_run(self, main, extra, adapter=False):
        with tempfile.TemporaryDirectory(prefix='onegram-cold-playback-') as tmp:
            folder = Path(tmp)
            sources = [ROOT/'TMessagesProj/src/main/java/org/telegram/ui/ColdStorageRanges.java', *extra]
            if adapter:
                for name, text in STUBS.items():
                    path = folder/name
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_text(text)
                    sources.append(path)
                harness = folder/'ColdStorageStreamTest.java'
                harness.write_text(HARNESS)
                sources.extend([harness, ROOT/'TMessagesProj/src/main/java/org/telegram/ui/ColdStorageStream.java', ROOT/'TMessagesProj/src/main/java/org/telegram/ui/ColdStorageFailure.java'])
            built = subprocess.run(['javac','-d',tmp,*map(str,sources)], capture_output=True, text=True)
            self.assertEqual(built.returncode, 0, built.stderr)
            tested = subprocess.run(['java','-ea','-cp',tmp,main], capture_output=True, text=True, timeout=15)
            self.assertEqual(tested.returncode, 0, tested.stderr)
