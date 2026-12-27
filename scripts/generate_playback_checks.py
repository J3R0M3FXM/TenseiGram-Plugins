#!/usr/bin/env python3
"""Generate synthetic RPC fixtures and exercise the actual Cold Storage/Media3 adapter."""
from pathlib import Path
import runpy
ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT/'ui-tests/android/app/build/generated/prime'
fixtures = runpy.run_path(str(ROOT/'tests/test_cold_storage_playback.py'))['STUBS']
for name in ('org/telegram/tgnet/TLRPC.java', 'org/telegram/tgnet/ConnectionsManager.java'):
    target = OUT/name
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(fixtures[name])
# Use the production buffer configuration verbatim. This fails loudly if its shape changes.
video = (ROOT/'TMessagesProj/src/main/java/org/telegram/ui/Components/VideoPlayer.java').read_text()
start = video.index('DefaultLoadControl loadControl =')
end = video.index('.build();', start) + len('.build();')
load_control = video[start:end]
target = OUT/'org/telegram/ui/Components/PlaybackSmokeFactory.java'
target.parent.mkdir(parents=True, exist_ok=True)
target.write_text('''package org.telegram.ui.Components;
import android.content.Context;
import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.audio.*;
import androidx.media3.exoplayer.upstream.DefaultAllocator;
public final class PlaybackSmokeFactory {
 public static ExoPlayer create(Context context) {
  boolean bufferCloudStream=true, isStory=false;
  ''' + load_control + '''
  PlaybackGain playbackGain=new PlaybackGain();
  DefaultRenderersFactory factory=new DefaultRenderersFactory(context) {
   @Override protected AudioSink buildAudioSink(Context c,boolean floatOutput,boolean playbackParams) {
    return new DefaultAudioSink.Builder(c).setEnableFloatOutput(false)
      .setEnableAudioTrackPlaybackParams(playbackParams)
      .setAudioProcessors(new AudioProcessor[]{playbackGain}).build();
   }
  };
  return new ExoPlayer.Builder(context).setLoadControl(loadControl).setRenderersFactory(factory).build();
 }
}
''')
