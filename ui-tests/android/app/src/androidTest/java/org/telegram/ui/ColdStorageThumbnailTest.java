package org.telegram.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;
import java.io.ByteArrayOutputStream;
import java.io.File;
import static org.junit.Assert.*;

public class ColdStorageThumbnailTest {
    @Test public void previewRemainsDecodableAfterCacheIsReopened() {
        File root = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir(),
                "thumbnail-test-" + System.nanoTime());
        Bitmap original = Bitmap.createBitmap(120, 90, Bitmap.Config.ARGB_8888);
        original.eraseColor(0xff217780);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        assertTrue(original.compress(Bitmap.CompressFormat.JPEG, 85, bytes));
        try {
            new ColdStorageThumbnailCache(root, 101).put("media:version1", bytes.toByteArray());
            byte[] cached = new ColdStorageThumbnailCache(root, 101).get("media:version1");
            assertNotNull(cached);
            Bitmap restored = BitmapFactory.decodeByteArray(cached, 0, cached.length);
            assertNotNull(restored);
            assertEquals(120, restored.getWidth());
            assertEquals(90, restored.getHeight());
            restored.recycle();
            assertNull(new ColdStorageThumbnailCache(root, 202).get("media:version1"));
            assertNull(new ColdStorageThumbnailCache(root, 101).get("media:version2"));
        } finally { original.recycle(); remove(root); }
    }

    @Test public void missingVideoThumbnailCanBeDecodedWithoutSavingOriginal() throws Exception {
        ConnectionsManager rpc = new ConnectionsManager(ColdStorageEngineTest.video());
        rpc.partial = true;
        ConnectionsManager.instance = rpc;
        TLRPC.Document document = new TLRPC.Document();
        document.size = rpc.bytes.length;
        MediaMetadataRetriever decoder = new MediaMetadataRetriever();
        try (ColdStorageThumbnailSource source = new ColdStorageThumbnailSource(3, document)) {
            decoder.setDataSource(source);
            Bitmap frame = decoder.getScaledFrameAtTime(1000000,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 384, 288);
            assertNotNull(frame);
            assertTrue(frame.getWidth() > 0 && frame.getWidth() <= 384);
            assertTrue(frame.getHeight() > 0 && frame.getHeight() <= 288);
            assertTrue(rpc.calls > 0);
            frame.recycle();
        } finally { decoder.release(); }
    }

    private void remove(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        file.delete();
    }
}
