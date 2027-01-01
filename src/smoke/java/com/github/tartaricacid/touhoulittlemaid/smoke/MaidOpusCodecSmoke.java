// MIT. Headless tests for actual FFmpeg-generated Opus fixtures and the native 1.7.10 sound-pool adapter.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import net.minecraft.client.audio.ISoundEventAccessor;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.audio.SoundEventAccessorComposite;
import net.minecraft.client.audio.SoundPoolEntry;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidSoundResourcePack;
import com.github.tartaricacid.touhoulittlemaid.client.sound.MaidOpusCodec;
import com.github.tartaricacid.touhoulittlemaid.client.sound.data.MaidOpusSoundEvent;

import paulscode.sound.SoundBuffer;
import paulscode.sound.SoundSystemConfig;
import paulscode.sound.codecs.CodecJOrbis;

public final class MaidOpusCodecSmoke {

    private static int checks;

    public static void main(String[] args) throws Exception {
        Path directory = Path.of(args[0]);
        SoundSystemConfig.setCodec("ogg", CodecJOrbis.class);
        MaidOpusCodec.install();
        require(SoundSystemConfig.getCodec("voice.ogg") instanceof CodecJOrbis, "Vorbis codec remains unchanged");
        require(SoundSystemConfig.getCodec("voice.ogg.tlmopus") instanceof MaidOpusCodec, "isolated codec registered");
        verifyAudio(directory.resolve("mono.ogg"), 1);
        verifyAudio(directory.resolve("stereo.ogg"), 2);
        try (InputStream input = Files.newInputStream(directory.resolve("vorbis.ogg"))) {
            require(!MaidOpusCodec.isOpus(input), "Vorbis header is not treated as Opus");
        }
        verifyPools();
        verifyLegacyManifest(directory);
        System.out.println(
            "MAID_OPUS_CODEC_PASS checks=" + checks
                + " mono=true stereo=true streaming=true"
                + " vorbisUnchanged=true weights=true properties=true legacyManifest=true");
    }

    private static void verifyAudio(Path source, int channels) throws Exception {
        try (InputStream input = Files.newInputStream(source)) {
            require(MaidOpusCodec.isOpus(input), "Opus header recognized " + channels);
        }
        MaidOpusCodec codec = new MaidOpusCodec();
        require(
            codec.initialize(
                source.toUri()
                    .toURL()),
            "Opus initialized " + channels);
        require(codec.initialized(), "initialized flag " + channels);
        require(
            codec.getAudioFormat()
                .getSampleRate() == 48000,
            "fixed Opus granule rate " + channels);
        require(
            codec.getAudioFormat()
                .getChannels() == channels,
            "channel count " + channels);
        require(
            codec.getAudioFormat()
                .getSampleSizeInBits() == 16,
            "PCM sample depth " + channels);
        SoundBuffer buffer = codec.readAll();
        require(buffer != null && buffer.audioData.length > 0, "decoded PCM present " + channels);
        require(buffer.audioData.length % (channels * 2) == 0, "PCM frame alignment " + channels);
        int frames = buffer.audioData.length / (channels * 2);
        require(Math.abs(frames - 48000) <= 48, "one-second duration including pre-skip/end trim " + channels);
        boolean nonzero = false;
        for (byte value : buffer.audioData) nonzero |= value != 0;
        require(nonzero, "decoded signal is not silence " + channels);
        require(codec.endOfStream() && codec.readAll() == null, "readAll reaches EOS " + channels);
        codec.cleanup();
        require(!codec.initialized(), "cleanup clears initialization " + channels);
        require(
            codec.initialize(
                source.toUri()
                    .toURL()),
            "stream reinitialize " + channels);
        ByteArrayOutputStream chunks = new ByteArrayOutputStream();
        SoundBuffer chunk;
        int reads = 0;
        while ((chunk = codec.read()) != null) {
            require(chunk.audioData.length % (channels * 2) == 0, "stream chunk frame alignment " + channels);
            chunks.write(chunk.audioData);
            require(++reads < 1000, "bounded streaming reads " + channels);
        }
        require(Arrays.equals(buffer.audioData, chunks.toByteArray()), "stream and full decode agree " + channels);
        require(codec.endOfStream(), "stream reaches EOS " + channels);
        codec.cleanup();
    }

    private static void verifyPools() {
        ResourceLocation event = new ResourceLocation("touhou_little_maid", "maid.opus_smoke.mode.idle");
        ResourceLocation vorbis = new ResourceLocation("opus_smoke", "sounds/maid/mode/idle1.ogg");
        ResourceLocation opus = new ResourceLocation("opus_smoke", "sounds/maid/mode/idle2.ogg");
        ResourceLocation alias = new ResourceLocation("opus_smoke", "sounds/maid/mode/idle2.ogg.tlmopus");
        SoundEventAccessorComposite original = new SoundEventAccessorComposite(event, 1.2, 0.5, SoundCategory.ANIMALS);
        original.addSoundToEventPool(sample(vorbis, 3, false));
        original.addSoundToEventPool(sample(opus, 7, true));
        int[] probes = { 0 };
        MaidOpusSoundEvent wrapped = new MaidOpusSoundEvent(original, Map.of(opus, alias), resource -> {
            probes[0]++;
            return resource.equals(opus);
        });
        require(wrapped.func_148721_a() == 10, "mixed pool weights unchanged");
        require(wrapped.getSoundCategory() == SoundCategory.ANIMALS, "sound category unchanged");
        boolean foundVorbis = false;
        boolean foundOpus = false;
        for (int i = 0; i < 200; i++) {
            SoundPoolEntry selected = wrapped.func_148720_g();
            ResourceLocation location = selected.getSoundPoolEntryLocation();
            require(location.equals(vorbis) || location.equals(alias), "only Opus codec extension changes");
            foundVorbis |= location.equals(vorbis);
            foundOpus |= location.equals(alias);
            require(selected.func_148648_d() == location.equals(alias), "streaming property preserved");
            require(Math.abs(selected.getPitch() - 1.08) < 0.00001, "sample/event pitch preserved");
            require(Math.abs(selected.getVolume() - 0.4) < 0.00001, "sample/event volume preserved");
        }
        require(foundVorbis && foundOpus, "both mixed pool samples remain selectable");
        require(probes[0] == 1, "final resource type is checked only once per pool lifecycle");
        MaidOpusSoundEvent overridden = new MaidOpusSoundEvent(original, Map.of(opus, alias), resource -> false);
        for (int i = 0; i < 100; i++) {
            require(
                !overridden.func_148720_g()
                    .getSoundPoolEntryLocation()
                    .equals(alias),
                "higher-priority Vorbis replacement keeps its original extension");
        }
    }

    private static ISoundEventAccessor sample(ResourceLocation resource, int weight, boolean stream) {
        return new ISoundEventAccessor() {

            @Override
            public int func_148721_a() {
                return weight;
            }

            @Override
            public Object func_148720_g() {
                return new SoundPoolEntry(resource, 0.9, 0.8, stream);
            }
        };
    }

    private static void verifyLegacyManifest(Path directory) throws Exception {
        Class<?> bundled = Class
            .forName("com.github.tartaricacid.touhoulittlemaid.client.resource.BundledMaidModelPack");
        Method include = bundled.getDeclaredMethod("include", String.class);
        include.setAccessible(true);
        String manifest = "assets/touhou_little_maid/maid_sound.json";
        require(!(Boolean) include.invoke(null, manifest), "model installer omits voice manifest");
        require((Boolean) include.invoke(null, "assets/touhou_little_maid/maid_model.json"), "model manifest retained");
        String builtin = "/assets/touhou_little_maid/tlm_custom_pack/touhou_little_maid-1.0.0/" + manifest;
        byte[] bytes;
        try (InputStream input = MaidSoundResourcePack.class.getResourceAsStream(builtin)) {
            bytes = input.readAllBytes();
        }
        Path legacy = directory.resolve("touhou_little_maid-1.0.0");
        Files.createDirectories(legacy);
        Method skip = MaidSoundResourcePack.class.getDeclaredMethod(
            "isLegacyBundledManifest",
            Path.class,
            String.class,
            java.util.Collection.class,
            byte[].class);
        skip.setAccessible(true);
        require((Boolean) skip.invoke(null, legacy, manifest, List.of(manifest), bytes), "exact old residue ignored");
        require(
            !(Boolean) skip.invoke(
                null,
                legacy,
                manifest,
                List.of(manifest, "assets/touhou_little_maid/sounds/maid/mode/idle1.ogg"),
                bytes),
            "same namespace with user audio remains an override");
        require(
            !(Boolean) skip.invoke(null, legacy, manifest, List.of(manifest), new byte[] { 1 }),
            "modified metadata remains a user override");
        Path userPack = directory.resolve("user-override");
        Files.createDirectories(userPack);
        require(
            !(Boolean) skip.invoke(null, userPack, manifest, List.of(manifest), bytes),
            "other same-ID packs remain overrides");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
