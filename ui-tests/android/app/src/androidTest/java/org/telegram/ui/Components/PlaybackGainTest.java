package org.telegram.ui.Components;

import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackGainTest {
    private PlaybackGain configured() throws Exception {
        PlaybackGain gain=new PlaybackGain();
        gain.configure(new AudioProcessor.AudioFormat(44100,1,C.ENCODING_PCM_16BIT));
        gain.flush();
        return gain;
    }

    @Test public void sharedEmptyBufferIsSafeBeforeAllocationAndAfterReset() throws Exception {
        PlaybackGain gain=configured();
        for(int i=0;i<4;i++) {
            gain.queueInput(AudioProcessor.EMPTY_BUFFER);
            assertFalse(gain.getOutput().hasRemaining());
        }
        gain.reset();
        gain.queueInput(AudioProcessor.EMPTY_BUFFER);
        assertFalse(gain.getOutput().hasRemaining());
    }

    @Test public void emptyInputPreservesPendingPcmAndGainClipsCorrectly() throws Exception {
        PlaybackGain gain=configured();
        ByteBuffer pcm=ByteBuffer.allocateDirect(4).order(ByteOrder.LITTLE_ENDIAN);
        pcm.putShort((short)20000).putShort((short)-20000).flip();
        gain.gain=2;
        gain.queueInput(pcm);
        gain.queueInput(AudioProcessor.EMPTY_BUFFER);
        ByteBuffer result=gain.getOutput().order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(Short.MAX_VALUE,result.getShort());
        assertEquals(Short.MIN_VALUE,result.getShort());
        assertFalse(pcm.hasRemaining());
        gain.queueEndOfStream();
        assertTrue(gain.isEnded());
    }
}
