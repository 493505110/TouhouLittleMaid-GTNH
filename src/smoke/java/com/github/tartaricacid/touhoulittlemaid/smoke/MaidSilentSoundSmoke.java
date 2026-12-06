// MIT. The native 1.7.10 decoder must produce playable PCM even for a silent placeholder.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.ByteArrayOutputStream;
import java.net.URL;
import java.util.Arrays;

import paulscode.sound.SoundBuffer;
import paulscode.sound.codecs.CodecJOrbis;

public final class MaidSilentSoundSmoke {

    private MaidSilentSoundSmoke() {}

    public static void main(String[] args) throws Exception {
        URL source = MaidSilentSoundSmoke.class.getResource("/assets/touhou_little_maid/sounds/maid/empty.ogg");
        require(source != null, "silent placeholder is packaged");
        CodecJOrbis codec = new CodecJOrbis();
        try {
            require(codec.initialize(source), "native Vorbis decoder initializes");
            require(
                codec.getAudioFormat()
                    .getChannels() == 1
                    && codec.getAudioFormat()
                        .getSampleSizeInBits() == 16,
                "placeholder uses mono 16-bit PCM");
            SoundBuffer complete = codec.readAll();
            require(
                complete != null && complete.audioData != null && complete.audioData.length > 0,
                "buffered playback receives nonempty PCM rather than a null SoundBuffer");
            byte[] expected = complete.audioData;
            double seconds = expected.length / (2.0 * codec.getAudioFormat()
                .getSampleRate());
            require(seconds > 0 && seconds <= 0.25, "placeholder remains short");
            for (byte value : expected) require(value == 0, "placeholder remains digitally silent");
            require(codec.endOfStream(), "buffered decode reaches end of stream");
            codec.cleanup();

            codec = new CodecJOrbis();
            require(codec.initialize(source), "streaming decoder initializes");
            ByteArrayOutputStream streamed = new ByteArrayOutputStream();
            SoundBuffer chunk;
            int reads = 0;
            while ((chunk = codec.read()) != null) {
                require(++reads <= 16, "streaming decode terminates");
                streamed.write(chunk.audioData);
                chunk.cleanup();
            }
            require(codec.endOfStream(), "streaming decode reaches end of stream");
            require(Arrays.equals(expected, streamed.toByteArray()), "buffered and streaming PCM agree");
            System.out.println("MAID_SILENT_SOUND_PASS pcmBytes=" + expected.length + " seconds=" + seconds);
            complete.cleanup();
        } finally {
            codec.cleanup();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
