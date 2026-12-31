from pathlib import Path
import subprocess
import tempfile
import unittest


class ComposerVideoTest(unittest.TestCase):
    def test_video_budget_and_cleanup(self):
        root = Path('TMessagesProj/src/main/java/org/telegram')
        source = root / 'ui/Components/composer/ComposerVideo.java'
        controller = (root / 'messenger/MediaController.java').read_text()
        listener = controller.split('public interface VideoConvertorListener {', 1)[1].split('}', 1)[0]
        codec = (root / 'messenger/video/MediaCodecVideoConvertor.java').read_text()
        signature = codec.split('public static ConvertVideoParams of(', 1)[1].split(') {', 1)[0]
        with tempfile.TemporaryDirectory() as tmp:
            out = Path(tmp)
            def write(name, text):
                (out / (name + '.java')).write_text(text)
            write('MediaController', 'package org.telegram.messenger; public class MediaController {'
                  'public interface VideoConvertorListener {' + listener + '}}')
            write('VideoEditedInfo', 'package org.telegram.messenger; public class VideoEditedInfo {}')
            write('MediaMetadataRetriever', '''package android.media;
public class MediaMetadataRetriever {
  public static final int METADATA_KEY_DURATION=1,METADATA_KEY_VIDEO_WIDTH=2,
    METADATA_KEY_VIDEO_HEIGHT=3,METADATA_KEY_VIDEO_ROTATION=4,METADATA_KEY_HAS_AUDIO=5;
  public void release() {}
  public void setDataSource(String s) {}
  public String extractMetadata(int k) { return k==1?"36000":k==4?"0":k==5?"yes":"1080"; }
}''')
            write('MediaCodecVideoConvertor', '''package org.telegram.messenger.video;
import java.io.*;
import org.telegram.messenger.*;
public class MediaCodecVideoConvertor {
  public static int calls;
  public static boolean fail;
  public static class ConvertVideoParams {
    File file;
    public static ConvertVideoParams of(''' + signature + ''') {
      ConvertVideoParams p = new ConvertVideoParams(); p.file=cacheFile;
      assert needCompress && duration==36000000L && resultWidth==1080 && resultHeight==1080;
      return p;
    }
  }
  public boolean convertVideo(ConvertVideoParams p) {
    if (fail) return true;
    try (RandomAccessFile file = new RandomAccessFile(p.file, "rw")) {
      file.setLength(++calls == 1 ? 53000000 : 25000000);
    } catch (Exception e) {throw new RuntimeException(e);}
    return false;
  }
}''')
            write('Check', '''package org.telegram.ui.Components.composer;
import java.io.*;
import org.telegram.messenger.*;
import org.telegram.messenger.video.MediaCodecVideoConvertor;
class Check {
  public static void main(String[] args) throws Exception {
    assert ComposerVideo.bitrate(36000,1)<ComposerVideo.bitrate(36000,0);
    try { ComposerVideo.bitrate(0,0); throw new AssertionError(); } catch(IOException expected) {}
    File dir=new File(args[0],"cache"); assert dir.mkdir();
    File original=new File(dir,"source.mp4"); assert original.createNewFile();
    MediaController.VideoConvertorListener listener=new MediaController.VideoConvertorListener() {
      public boolean checkConversionCanceled(){return false;}
      public void didWriteData(long size,float progress){}
    };
    File result=ComposerVideo.prepare(original,dir,listener);
    assert result.length()==25000000 && dir.list().length==2 && original.exists();
    assert result.delete();
    MediaCodecVideoConvertor.fail=true;
    try { ComposerVideo.prepare(original,dir,listener); throw new AssertionError(); }
    catch (IOException expected) {}
    assert original.exists() && dir.list().length==1;
  }
}''')
            subprocess.run(['javac','-d',tmp,source,*out.glob('*.java')],check=True)
            subprocess.run(['java','-ea','-cp',tmp,'org.telegram.ui.Components.composer.Check',tmp],check=True)
