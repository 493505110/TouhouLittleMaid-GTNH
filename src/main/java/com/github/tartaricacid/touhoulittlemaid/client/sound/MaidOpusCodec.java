package com.github.tartaricacid.touhoulittlemaid.client.sound;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Arrays;

import javax.sound.sampled.AudioFormat;

import org.gagravarr.ogg.OggFile;
import org.gagravarr.ogg.OggStreamIdentifier;
import org.gagravarr.opus.OpusAudioData;
import org.gagravarr.opus.OpusFile;
import org.gagravarr.opus.OpusInfo;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.github.jaredmdobson.concentus.OpusDecoder;
import io.github.jaredmdobson.concentus.OpusException;
import paulscode.sound.ICodec;
import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.SoundSystemException;

/** PORT: upstream client/sound/OggReader and util/OpusDecoderUtil — Paulscode codec for maid-only Opus aliases. */
@SideOnly(Side.CLIENT)
public final class MaidOpusCodec implements ICodec {

    public static final String EXTENSION = "tlmopus";
    private static final int SAMPLE_RATE = 48000;
    private static final int MAX_FRAME_SAMPLES = SAMPLE_RATE * 120 / 1000;

    private byte[] pcm;
    private AudioFormat format;
    private int offset;
    private boolean initialized;
    private boolean endOfStream;

    public static void install() {
        try {
            SoundSystemConfig.setCodec(EXTENSION, MaidOpusCodec.class);
        } catch (SoundSystemException error) {
            throw new IllegalStateException("Failed to register maid Opus codec", error);
        }
    }

    public static boolean isOpus(InputStream input) throws IOException {
        try (OggFile ogg = new OggFile(input)) {
            var packet = ogg.getPacketReader()
                .getNextPacket();
            if (packet == null) {
                return false;
            }
            var type = OggStreamIdentifier.identifyType(packet);
            return type == OggStreamIdentifier.OPUS_AUDIO || type == OggStreamIdentifier.OPUS_AUDIO_ALT;
        }
    }

    @Override
    public void reverseByteOrder(boolean reverse) {
        // Like 1.7.10's CodecJOrbis, expose signed little-endian PCM through its AudioFormat.
    }

    @Override
    public boolean initialize(URL url) {
        cleanup();
        try (InputStream input = url.openStream();
            OpusFile opus = new OpusFile(new OggFile(input));
            ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            OpusInfo info = opus.getInfo();
            int channels = info.getNumChannels();
            if ((channels != 1 && channels != 2) || info.getChannelMappingFamily() != 0) {
                throw new IOException("Maid Opus voices require mono or stereo channel mapping family 0");
            }
            // Opus granules and pre-skip use 48 kHz; its input-rate header may be 0 or an unsupported decoder rate.
            OpusDecoder decoder = new OpusDecoder(SAMPLE_RATE, channels);
            decoder.setGain(info.getOutputGain());
            int frameBytes = channels * 2;
            byte[] frame = new byte[MAX_FRAME_SAMPLES * frameBytes];
            long lastGranule = -1;
            OpusAudioData packet;
            while ((packet = opus.getNextAudioPacket()) != null) {
                byte[] data = packet.getData();
                int samples = decoder.decode(data, 0, data.length, frame, 0, MAX_FRAME_SAMPLES, false);
                output.write(frame, 0, samples * frameBytes);
                if (packet.getGranulePosition() >= 0) {
                    lastGranule = packet.getGranulePosition();
                }
            }
            byte[] decoded = output.toByteArray();
            int decodedSamples = decoded.length / frameBytes;
            int start = Math.min(info.getPreSkip(), decodedSamples);
            int end = lastGranule < 0 ? decodedSamples : (int) Math.min(lastGranule, decodedSamples);
            pcm = Arrays.copyOfRange(decoded, start * frameBytes, Math.max(start, end) * frameBytes);
            format = new AudioFormat(SAMPLE_RATE, 16, channels, true, false);
            initialized = true;
            endOfStream = pcm.length == 0;
            return true;
        } catch (IOException | OpusException | RuntimeException error) {
            TouhouLittleMaid.LOGGER.warn("Failed to decode maid Opus resource {}", url, error);
            cleanup();
            return false;
        }
    }

    @Override
    public boolean initialized() {
        return initialized;
    }

    @Override
    public SoundBuffer read() {
        if (!initialized || endOfStream) {
            return null;
        }
        int frameSize = format.getFrameSize();
        int chunk = Math.max(frameSize, SoundSystemConfig.getStreamingBufferSize() / frameSize * frameSize);
        return readBytes(Math.min(chunk, pcm.length - offset));
    }

    @Override
    public SoundBuffer readAll() {
        return !initialized || endOfStream ? null : readBytes(pcm.length - offset);
    }

    private SoundBuffer readBytes(int length) {
        byte[] bytes = Arrays.copyOfRange(pcm, offset, offset + length);
        offset += length;
        endOfStream = offset >= pcm.length;
        return new SoundBuffer(bytes, format);
    }

    @Override
    public boolean endOfStream() {
        return endOfStream;
    }

    @Override
    public void cleanup() {
        pcm = null;
        format = null;
        offset = 0;
        initialized = false;
        endOfStream = false;
    }

    @Override
    public AudioFormat getAudioFormat() {
        return format;
    }
}
