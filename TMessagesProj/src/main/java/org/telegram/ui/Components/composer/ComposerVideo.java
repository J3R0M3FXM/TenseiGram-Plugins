package org.telegram.ui.Components.composer;

import android.media.MediaMetadataRetriever;
import java.io.File;
import java.io.IOException;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.VideoEditedInfo;
import org.telegram.messenger.video.MediaCodecVideoConvertor;

/** Creates a temporary bot attachment without changing the draft, Story or X source. */
public final class ComposerVideo {
  public static final long MAX_UPLOAD = 50L * 1024 * 1024;

  // Leave room for the copied audio track, container and encoder overshoot.
  static int bitrate(long durationMs, int attempt) throws IOException {
    if (durationMs <= 0) throw new IOException("Cannot read video duration.");
    long budget = (attempt == 0 ? 43L : 32L) * 1024 * 1024 * 8000 / durationMs - 256000;
    if (budget < 200000) throw new IOException("Trim this video or choose an MP4 under 50 MiB.");
    return (int) Math.min(budget, attempt == 0 ? 10000000 : 6500000);
  }

  public static File prepare(File original, File cache, MediaController.VideoConvertorListener listener)
      throws Exception {
    MediaMetadataRetriever reader = new MediaMetadataRetriever();
    int width, height, rotation;
    long duration;
    boolean audio;
    try {
      reader.setDataSource(original.getPath());
      width = Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
      height = Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
      duration = Long.parseLong(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
      String angle = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
      rotation = angle == null ? 0 : Integer.parseInt(angle);
      audio = "yes".equals(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
    } finally {
      reader.release();
    }
    if (width <= 0 || height <= 0) throw new IOException("Cannot read video dimensions.");
    for (int pass = 0; pass < 2 && !listener.checkConversionCanceled(); pass++) {
      int rate = bitrate(duration, pass);
      float scale = Math.min(1f, (rate >= 4000000 ? 1080f : 720f) / Math.max(width, height));
      int w = Math.max(2, Math.round(width * scale / 2) * 2);
      int h = Math.max(2, Math.round(height * scale / 2) * 2);
      boolean sideways = rotation == 90 || rotation == 270;
      File output = File.createTempFile("composer-bot-", ".mp4", cache);
      boolean keep = false;
      try {
        VideoEditedInfo info = new VideoEditedInfo();
        MediaCodecVideoConvertor.ConvertVideoParams params = MediaCodecVideoConvertor.ConvertVideoParams.of(
            original.getPath(), output, 0, rotation, false, width, height,
            sideways ? h : w, sideways ? w : h, 30, rate, 0, -1, -1, -1,
            true, duration * 1000L, listener, info);
        if (new MediaCodecVideoConvertor().convertVideo(params) || listener.checkConversionCanceled())
          throw new IOException("Video conversion stopped. The draft is unchanged.");
        if (output.length() > MAX_UPLOAD) continue;
        MediaMetadataRetriever check = new MediaMetadataRetriever();
        try {
          check.setDataSource(output.getPath());
          long length = Long.parseLong(check.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
          if (Math.abs(length - duration) > 1000 ||
              (audio && !"yes".equals(check.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))))
            throw new IOException("Incomplete video conversion. The draft is unchanged.");
        } finally {
          check.release();
        }
        keep = true;
        return output;
      } finally {
        if (!keep) output.delete();
      }
    }
    throw new IOException("Could not fit this video into 50 MiB. Try a shorter MP4.");
  }
}
