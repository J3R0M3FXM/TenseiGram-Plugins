package org.telegram.ui.Components;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class PlaybackGainTest {
    public static void main(String[] args) {
        for (float gain : new float[]{0f, .5f, 1f, 2f}) {
            ByteBuffer samples = ByteBuffer.allocateDirect(131072).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = -32768; i < 32768; i++) samples.putShort((short) i);
            samples.flip();
            ByteBuffer output = ByteBuffer.allocateDirect(samples.remaining()).order(ByteOrder.LITTLE_ENDIAN);
            PlaybackGain.process(samples, output, gain);
            for (int i = -32768; i < 32768; i++)
                assert output.getShort() == Math.min(32767, Math.max(-32768, Math.round(i * gain)));
            assert !output.hasRemaining();
        }
        System.out.println("PASS 262144 PCM output samples at mute, 50%, 100% and 200%, with saturation");
    }
}
