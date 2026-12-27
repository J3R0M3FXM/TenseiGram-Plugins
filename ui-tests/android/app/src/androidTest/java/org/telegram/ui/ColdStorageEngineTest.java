package org.telegram.ui;

import android.net.Uri;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.telegram.tgnet.*;
import org.telegram.ui.Components.PlaybackSmokeFactory;
import java.nio.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.Assert.*;

public class ColdStorageEngineTest {
    // Five seconds of generated PCM silence, no user media, login, or disk caching.
    private static byte[] wav() {
        int size=44100*5*2;
        ByteBuffer b=ByteBuffer.allocate(44+size).order(ByteOrder.LITTLE_ENDIAN);
        b.put(new byte[]{'R','I','F','F'}).putInt(36+size).put(new byte[]{'W','A','V','E'});
        b.put(new byte[]{'f','m','t',' '}).putInt(16).putShort((short)1).putShort((short)1);
        b.putInt(44100).putInt(88200).putShort((short)2).putShort((short)16);
        b.put(new byte[]{'d','a','t','a'}).putInt(size);
        return b.array();
    }

    @Test public void realEnginePlaysAndSeeksThroughProductionMemorySource() throws Exception {
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        var context=instrumentation.getTargetContext();
        ConnectionsManager rpc=new ConnectionsManager(wav()); rpc.partial=true;
        ConnectionsManager.instance=rpc;
        TLRPC.Document document=new TLRPC.Document(); document.size=rpc.bytes.length;
        AtomicReference<ExoPlayer> player=new AtomicReference<>();
        AtomicReference<PlaybackException> failure=new AtomicReference<>();
        CountDownLatch ready=new CountDownLatch(1), ended=new CountDownLatch(1);
        try {
            instrumentation.runOnMainSync(()-> {
                ExoPlayer engine=PlaybackSmokeFactory.create(context); player.set(engine);
                engine.addListener(new Player.Listener() {
                    @Override public void onPlaybackStateChanged(int state) {
                        if(state==Player.STATE_READY) ready.countDown();
                        if(state==Player.STATE_ENDED) ended.countDown();
                    }
                    @Override public void onPlayerError(PlaybackException error) {
                        failure.set(error); ready.countDown(); ended.countDown();
                    }
                });
                engine.setMediaSource(new ProgressiveMediaSource.Factory(()->new ColdStorageStream(3,document))
                        .createMediaSource(MediaItem.fromUri(Uri.parse("memory://media/synthetic"))));
                engine.prepare(); engine.play();
            });
            assertTrue("Player never became ready",ready.await(20,TimeUnit.SECONDS));
            assertNull(failure.get()==null?"":ColdStorageFailure.describe(failure.get()),failure.get());
            instrumentation.runOnMainSync(()->player.get().seekTo(2000));
            assertTrue("Player never finished after seek",ended.await(15,TimeUnit.SECONDS));
            assertNull(failure.get()==null?"":ColdStorageFailure.describe(failure.get()),failure.get());
            assertTrue("Media source not read",rpc.calls>0);
        } finally {
            instrumentation.runOnMainSync(()-> { if(player.get()!=null)player.get().release(); });
        }
    }
}
