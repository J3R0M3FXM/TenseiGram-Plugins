package org.telegram.ui.Components;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import androidx.media3.common.C;
import androidx.media3.common.audio.BaseAudioProcessor;

// Per-player gain, never applied to other apps or to the system volume.
final class PlaybackGain extends BaseAudioProcessor {
    volatile float gain = 1f;

    @Override protected AudioFormat onConfigure(AudioFormat input) {
        return input.encoding == C.ENCODING_PCM_16BIT ? input : AudioFormat.NOT_SET;
    }

    @Override public void queueInput(ByteBuffer input) {
        // Media3 can drain the pipeline with its shared EMPTY_BUFFER. Before the
        // first allocation our output is that same buffer, so put(input) would
        // throw IllegalArgumentException (source buffer is the destination).
        if (!input.hasRemaining()) return;
        ByteBuffer output = replaceOutputBuffer(input.remaining()).order(ByteOrder.LITTLE_ENDIAN);
        process(input, output, gain);
    }

    static void process(ByteBuffer input, ByteBuffer output, float multiplier) {
        if (multiplier == 1f) output.put(input);
        else {
            input.order(ByteOrder.LITTLE_ENDIAN);
            while (input.remaining() >= 2) {
                int sample = Math.round(input.getShort() * multiplier);
                output.putShort((short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sample)));
            }
            if (input.hasRemaining()) output.put(input.get());
        }
        output.flip();
    }
}
