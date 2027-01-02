// MIT. Real client and integrated-server voice regression; never part of the production JAR.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundEventAccessorComposite;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.audio.SoundPoolEntry;
import net.minecraft.client.resources.FolderResourcePack;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.client.event.sound.PlaySoundEvent17;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidSoundResourcePack;
import com.github.tartaricacid.touhoulittlemaid.client.sound.MaidOpusCodec;
import com.github.tartaricacid.touhoulittlemaid.client.sound.data.MaidOpusSoundEvent;
import com.github.tartaricacid.touhoulittlemaid.client.sound.data.MaidSoundInstance;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSound;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSoundPacks;
import com.github.tartaricacid.touhoulittlemaid.network.PlayMaidSoundMessage;
import com.github.tartaricacid.touhoulittlemaid.network.ServerTasks;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFeedAnimal;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import paulscode.sound.SoundBuffer;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_sound_alignment_smoke",
    name = "Maid sound alignment smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSoundAlignmentSmoke {

    private static final String NETWORK_SOUND = MaidSoundPacks.soundName(MaidSoundPacks.TOUHOU, "ai", "tamed");

    private int ticks;
    private int checks;
    private int networkWait;
    private boolean localDone;
    private boolean networkRequested;
    private volatile boolean done;
    private volatile Throwable failure;
    private volatile int entityId = -1;
    private volatile int serverChecks;
    private EntityMaid serverMaid;
    private SoundHandler originalHandler;
    private CaptureSoundHandler capture;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        if (done || failure != null || event.phase != TickEvent.Phase.END || entityId >= 0) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            EntityPlayer player = (EntityPlayer) world.playerEntities.get(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.getGameRules()
                .setOrCreateGameRule("doDaylightCycle", "false");
            world.setWorldTime(6000);
            world.getWorldInfo()
                .setRaining(false);
            world.setRainStrength(0);
            EntityMaid maid = new EntityMaid(world);
            maid.setMaidOwner(player);
            maid.setSoundPackId(MaidSoundPacks.TOUHOU);
            maid.setSoundFreq(0);
            maid.setPosition(player.posX + 2, player.posY, player.posZ);
            Field source = field(EntityMaid.class, "lastDamageSource");
            source.set(maid, DamageSource.causePlayerDamage(player));
            Method hurt = EntityMaid.class.getDeclaredMethod("getHurtSound");
            hurt.setAccessible(true);
            Field cooldown = field(EntityMaid.class, "playerHurtSoundCooldown");
            if (cooldown.getInt(maid) != 120 || hurt.invoke(maid) != null) {
                throw new AssertionError("new maid starts with a silent player hurt cooldown");
            }
            cooldown.setInt(maid, 0);
            if (!MaidSoundPacks.soundName(MaidSoundPacks.TOUHOU, "ai", "hurt_player")
                .equals(hurt.invoke(maid))) throw new AssertionError("first player hurt voice");
            if (cooldown.getInt(maid) != 120) {
                throw new AssertionError("player hurt cooldown is 120 ticks");
            }
            if (hurt.invoke(maid) != null) throw new AssertionError("player hurt cooldown remains silent");
            source.set(maid, null);
            if (!"mode.feed_animal".equals(new TaskFeedAnimal().getAmbientSound(maid))) {
                throw new AssertionError("feed-animal task selects its own voice pool");
            }
            verifyClimate(world, maid);
            if (!world.spawnEntityInWorld(maid)) throw new AssertionError("spawn network maid");
            serverMaid = maid;
            serverChecks = 11;
            entityId = maid.getEntityId();
        } catch (Throwable problem) {
            failure = problem;
        }
    }

    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            if (ticks == 40) mc.launchIntegratedServer(
                "SoundAlignment-" + System.currentTimeMillis(),
                "Sound alignment",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(ticks < 12000, "native client bootstrap timeout");
            if (failure != null) throw new AssertionError("server voice assertions", failure);
            if (mc.theWorld == null || mc.thePlayer == null
                || entityId < 0
                || !(mc.theWorld.getEntityByID(entityId) instanceof EntityMaid clientMaid)) return;
            if (!localDone) {
                verifyResources(mc);
                verifyMixedPool(mc);
                verifyResourcePackOverrides(mc);
                verifyMessage();
                verifyMovingSound(mc);
                verifyFrequency(mc);
                originalHandler = mc.getSoundHandler();
                capture = new CaptureSoundHandler(mc, originalHandler);
                field(Minecraft.class, "mcSoundHandler").set(mc, capture);
                verifyGuiPreview(mc);
                localDone = true;
            }
            if (!networkRequested) {
                networkRequested = true;
                // A real server entity sends the production packet at 0% frequency. Filtering belongs to the client.
                ServerTasks.submit(() -> serverMaid.playSound(NETWORK_SOUND, 0.2F, 1.8F));
            }
            if (capture.networkSound == null) {
                require(++networkWait < 400, "server voice packet reaches client playback");
                return;
            }
            MaidSoundInstance received = capture.networkSound;
            require(received.getMaid() == clientMaid, "received voice resolves actual client entity");
            require(received.getVolume() == 1 && received.getPitch() == 1, "upstream voice volume and pitch");
            require(!received.isTestSound(), "network playback is not a preview");
            System.out.println(
                "MAID_SOUND_ALIGNMENT_PASS checks=" + (checks + serverChecks)
                    + " moving=true removed=true frequency=true preview=true sleep=true hurtCooldown=true"
                    + " feedAnimal=true climate=true staleManifest=true mixedPool=true opusAlias=true opusDecode=true"
                    + " streaming=true resourcePackOverride=true message=true serverToClient=true listeningTest=NOT_PERFORMED");
            finish(mc, "PASS");
        } catch (Throwable problem) {
            problem.printStackTrace();
            System.err.println("MAID_SOUND_ALIGNMENT_FAIL " + problem);
            finish(mc, "FAIL");
        }
    }

    private void verifyResources(Minecraft mc) throws Exception {
        mc.refreshResources();
        Map<String, Integer> counts = new LinkedHashMap<>();
        require(
            MaidSoundResourcePack.soundCount(MaidSoundPacks.PECO, "ai.hurt_player") == 13,
            "PECO uses ordinary hurt voices for player hits");
        require(
            MaidSoundResourcePack.soundCount(MaidSoundPacks.TOUHOU, "ai.hurt_player") == 7,
            "dedicated player hurt voices remain exclusive");
        require(
            MaidSoundResourcePack.soundCount("sound_alignment", "ai.hurt_player") == 0,
            "packs without either hurt voice stay silent");
        for (String pack : new String[] { MaidSoundPacks.PECO, MaidSoundPacks.TOUHOU }) {
            require(
                MaidSoundResourcePack.soundCount(pack, "mode.idle") > 0,
                "built-in idle voice remains available " + pack);
            for (String event : MaidSoundResourcePack.events()) {
                counts.put(pack + "/" + event, MaidSoundResourcePack.soundCount(pack, event));
            }
        }
        // Recreate an already installed pre-fix model pack: sound metadata without its OGG files.
        Path stale = MaidModelPacks.packDirectory()
            .resolve("touhou_little_maid-1.0.0/assets/touhou_little_maid/maid_sound.json");
        Files.createDirectories(stale.getParent());
        try (var input = MaidSoundAlignmentSmoke.class.getResourceAsStream(
            "/assets/touhou_little_maid/tlm_custom_pack/touhou_little_maid-1.0.0/assets/touhou_little_maid/maid_sound.json")) {
            require(input != null, "bundled upstream voice manifest exists");
            Files.write(stale, input.readAllBytes());
        }
        mc.refreshResources();
        for (String pack : new String[] { MaidSoundPacks.PECO, MaidSoundPacks.TOUHOU }) {
            for (String event : MaidSoundResourcePack.events()) {
                int expected = counts.get(pack + "/" + event);
                require(
                    MaidSoundResourcePack.soundCount(pack, event) == expected,
                    "stale manifest retains " + pack + "/" + event);
                SoundEventAccessorComposite registered = mc.getSoundHandler()
                    .getSound(
                        new ResourceLocation(
                            MaidSoundPacks.soundName(
                                pack,
                                event.substring(0, event.indexOf('.')),
                                event.substring(event.indexOf('.') + 1))));
                require(registered != null, "native voice registry entry " + pack + "/" + event);
                require(
                    registered.func_148721_a() == Math.max(1, expected),
                    "native voice pool weight " + pack + "/" + event);
            }
        }
    }

    private void verifyMessage() {
        ByteBuf bytes = Unpooled.buffer();
        try {
            new PlayMaidSoundMessage(123, NETWORK_SOUND).toBytes(bytes);
            PlayMaidSoundMessage decoded = new PlayMaidSoundMessage();
            decoded.fromBytes(bytes);
            require(decoded.getEntityId() == 123, "voice message entity round-trip");
            require(NETWORK_SOUND.equals(decoded.getSoundName()), "voice message selected pack round-trip");
            require(bytes.readableBytes() == 0, "voice message has no unread payload");
        } finally {
            bytes.release();
        }
    }

    private void verifyMixedPool(Minecraft mc) throws Exception {
        String name = MaidSoundPacks.soundName("sound_alignment", "mode", "idle");
        ResourceLocation event = new ResourceLocation(name);
        SoundEventAccessorComposite original = mc.getSoundHandler()
            .getSound(event);
        require(
            original != null && original.func_148721_a() == 3,
            "reloaded mixed native pool contains all three samples once");
        require(
            MaidSoundResourcePack.soundCount("sound_alignment", "mode.idle") == 3,
            "mixed voice catalog retains Vorbis and Opus");
        ((Random) field(SoundEventAccessorComposite.class, "rnd").get(original)).setSeed(0);
        require(
            dispatch(mc, new MaidSoundInstance(name, new EntityMaid(mc.theWorld), true)) != null,
            "mixed voice passes production playback event");
        SoundEventAccessorComposite wrapped = mc.getSoundHandler()
            .getSound(event);
        require(
            wrapped instanceof MaidOpusSoundEvent && wrapped.func_148721_a() == 3,
            "native playback installs codec wrapper without changing weights");
        Map<ResourceLocation, SoundPoolEntry> selected = new LinkedHashMap<>();
        for (int index = 0; index < 64; index++) {
            SoundPoolEntry sample = wrapped.func_148720_g();
            selected.put(sample.getSoundPoolEntryLocation(), sample);
        }
        ResourceLocation opus = new ResourceLocation("sound_alignment", "sounds/maid/mode/idle1.ogg.tlmopus");
        ResourceLocation vorbis = new ResourceLocation("sound_alignment", "sounds/maid/mode/idle2.ogg");
        ResourceLocation longVorbis = new ResourceLocation("sound_alignment", "sounds/maid/mode/idle3.ogg");
        require(
            selected.size() == 3 && selected.containsKey(opus)
                && selected.containsKey(vorbis)
                && selected.containsKey(longVorbis),
            "native random pool preserves Vorbis paths and selects Opus alias");
        require(
            !selected.get(opus)
                .func_148648_d()
                && !selected.get(vorbis)
                    .func_148648_d(),
            "short external samples remain cached");
        require(
            selected.get(longVorbis)
                .func_148648_d(),
            "long external Vorbis sample retains streaming flag");
        require(
            selected.values()
                .stream()
                .allMatch(sample -> sample.getVolume() == 1 && sample.getPitch() == 1),
            "codec wrapper preserves sample volume and pitch");
        Path source = MaidModelPacks.packDirectory()
            .resolve("sound-alignment/assets/sound_alignment/sounds/maid/mode/idle1.ogg");
        verifyOpusResource(mc, opus, Files.readAllBytes(source));
    }

    @SuppressWarnings("unchecked")
    private void verifyResourcePackOverrides(Minecraft mc) throws Exception {
        Path sources = MaidModelPacks.packDirectory()
            .resolve("sound-alignment/assets/sound_alignment/sounds/maid/mode");
        Path packDirectory = mc.mcDataDir.toPath()
            .resolve("sound-resource-override");
        Path replacement = packDirectory.resolve("assets/sound_alignment/sounds/maid/mode/idle1.ogg");
        Files.createDirectories(replacement.getParent());
        Files.writeString(
            packDirectory.resolve("pack.mcmeta"),
            "{\"pack\":{\"pack_format\":1,\"description\":\"Generated sound override fixture\"}}",
            StandardCharsets.UTF_8);
        byte[] vorbis = Files.readAllBytes(sources.resolve("idle2.ogg"));
        byte[] opus = Files.readAllBytes(
            mc.mcDataDir.toPath()
                .resolve("sound-fixtures/override-opus.ogg"));
        require(
            !Arrays.equals(opus, Files.readAllBytes(sources.resolve("idle1.ogg"))),
            "replacement Opus uses a distinct generated signal");
        List<IResourcePack> defaults = (List<IResourcePack>) field(Minecraft.class, "defaultResourcePacks").get(mc);
        IResourcePack pack = new FolderResourcePack(packDirectory.toFile());
        defaults.add(pack);
        ResourceLocation ordinary = new ResourceLocation("sound_alignment", "sounds/maid/mode/idle1.ogg");
        ResourceLocation alias = new ResourceLocation("sound_alignment", "sounds/maid/mode/idle1.ogg.tlmopus");
        try {
            Files.write(replacement, vorbis);
            mc.refreshResources();
            Map<ResourceLocation, SoundPoolEntry> vorbisPool = selectMixedPool(mc);
            require(
                vorbisPool.containsKey(ordinary) && !vorbisPool.containsKey(alias),
                "higher-priority Vorbis override bypasses former Opus alias");
            try (var input = mc.getResourceManager()
                .getResource(ordinary)
                .getInputStream()) {
                require(
                    Arrays.equals(vorbis, input.readAllBytes()),
                    "ordinary resource-pack bytes win over external Opus");
            }
            Files.write(replacement, opus);
            mc.refreshResources();
            Map<ResourceLocation, SoundPoolEntry> opusPool = selectMixedPool(mc);
            require(
                opusPool.containsKey(alias) && !opusPool.containsKey(ordinary),
                "resource reload clears resolved encoding cache for replacement Opus");
            verifyOpusResource(mc, alias, opus);
        } finally {
            defaults.remove(pack);
            mc.refreshResources();
        }
    }

    private Map<ResourceLocation, SoundPoolEntry> selectMixedPool(Minecraft mc) throws Exception {
        String name = MaidSoundPacks.soundName("sound_alignment", "mode", "idle");
        ResourceLocation event = new ResourceLocation(name);
        SoundEventAccessorComposite original = mc.getSoundHandler()
            .getSound(event);
        require(
            original != null && original.func_148721_a() == 3,
            "resource override retains native mixed-pool weights");
        ((Random) field(SoundEventAccessorComposite.class, "rnd").get(original)).setSeed(0);
        require(
            dispatch(mc, new MaidSoundInstance(name, new EntityMaid(mc.theWorld), true)) != null,
            "resource override passes production voice event");
        SoundEventAccessorComposite wrapped = mc.getSoundHandler()
            .getSound(event);
        require(wrapped instanceof MaidOpusSoundEvent, "resource override receives fresh encoding-aware wrapper");
        Map<ResourceLocation, SoundPoolEntry> selected = new LinkedHashMap<>();
        for (int index = 0; index < 64; index++) {
            SoundPoolEntry sample = wrapped.func_148720_g();
            selected.put(sample.getSoundPoolEntryLocation(), sample);
        }
        require(selected.size() == 3, "resource override retains all three native choices");
        return selected;
    }

    private void verifyOpusResource(Minecraft mc, ResourceLocation opus, byte[] expected) throws Exception {
        try (var input = mc.getResourceManager()
            .getResource(opus)
            .getInputStream()) {
            require(
                Arrays.equals(expected, input.readAllBytes()),
                "Opus alias serves final OGG bytes through actual resource manager");
        }
        Method nativeUrl = SoundManager.class.getDeclaredMethod("getURLForSoundResource", ResourceLocation.class);
        nativeUrl.setAccessible(true);
        MaidOpusCodec codec = new MaidOpusCodec();
        try {
            require(codec.initialize((URL) nativeUrl.invoke(null, opus)), "Opus codec opens native sound resource URL");
            require(
                codec.getAudioFormat()
                    .getSampleRate() == 48000
                    && codec.getAudioFormat()
                        .getChannels() == 1,
                "resource-backed Opus decodes to mono 48 kHz PCM");
            SoundBuffer pcm = codec.readAll();
            require(
                pcm != null && Math.abs(pcm.audioData.length / 2 - 48000) <= 48,
                "resource-backed Opus yields one second of decoded PCM");
            boolean nonzero = false;
            for (byte value : pcm.audioData) nonzero |= value != 0;
            require(nonzero && codec.endOfStream(), "resource-backed decoded signal is non-silent and reaches EOS");
        } finally {
            codec.cleanup();
        }
    }

    private void verifyMovingSound(Minecraft mc) {
        EntityMaid maid = new EntityMaid(mc.theWorld);
        maid.setPosition(1, 2, 3);
        MaidSoundInstance sound = new MaidSoundInstance(NETWORK_SOUND, maid, false);
        require(sound.getMaid() == maid && !sound.isTestSound(), "voice retains source entity");
        require(sound.getXPosF() == 1 && sound.getYPosF() == 2 && sound.getZPosF() == 3, "initial voice position");
        maid.setPosition(5, 6, 7);
        sound.update();
        require(sound.getXPosF() == 5 && sound.getYPosF() == 6 && sound.getZPosF() == 7, "voice follows moving maid");
        maid.setHealth(0);
        sound.update();
        require(!sound.isDonePlaying(), "death voice continues until entity removal");
        maid.setDead();
        sound.update();
        require(sound.isDonePlaying(), "voice stops on entity removal");
    }

    private void verifyFrequency(Minecraft mc) throws Exception {
        EntityMaid maid = new EntityMaid(mc.theWorld);
        int original = GeneralConfig.globalMaidSoundFrequency;
        try {
            GeneralConfig.globalMaidSoundFrequency = 100;
            maid.setSoundFreq(0);
            require(
                dispatch(mc, new MaidSoundInstance(NETWORK_SOUND, maid, false)) == null,
                "zero maid frequency cancels voice");
            require(
                dispatch(mc, new MaidSoundInstance(NETWORK_SOUND, maid, true)) != null,
                "preview bypasses maid frequency");
            maid.setSoundFreq(1);
            GeneralConfig.globalMaidSoundFrequency = 0;
            require(
                dispatch(mc, new MaidSoundInstance(NETWORK_SOUND, maid, false)) == null,
                "zero local global frequency cancels voice");
            require(
                dispatch(mc, new MaidSoundInstance(NETWORK_SOUND, maid, true)) != null,
                "preview bypasses global frequency");
            GeneralConfig.globalMaidSoundFrequency = 100;
            require(
                dispatch(mc, new MaidSoundInstance(NETWORK_SOUND, maid, false)) != null,
                "full frequency retains voice");
            EntitySit bed = new EntitySit(mc.theWorld);
            bed.setJoyType(EntitySit.MAID_BED);
            maid.mountEntity(bed);
            require(maid.isSleeping(), "test maid actually occupies bed seat");
            require(
                dispatch(mc, new MaidSoundInstance(NETWORK_SOUND, maid, true)) == null,
                "preview respects sleeping silence");
        } finally {
            GeneralConfig.globalMaidSoundFrequency = original;
        }
    }

    private ISound dispatch(Minecraft mc, MaidSoundInstance sound) throws Exception {
        SoundManager manager = (SoundManager) field(SoundHandler.class, "sndManager").get(mc.getSoundHandler());
        PlaySoundEvent17 event = new PlaySoundEvent17(manager, sound, null);
        MinecraftForge.EVENT_BUS.post(event);
        return event.result;
    }

    private void verifyGuiPreview(Minecraft mc) throws Exception {
        EntityMaid maid = new EntityMaid(mc.theWorld);
        maid.setPosition(mc.thePlayer.posX + 5, mc.thePlayer.posY + 1, mc.thePlayer.posZ + 2);
        maid.setSoundPackId(MaidSoundPacks.PECO);
        maid.setSoundFreq(0);
        GuiMaidSound gui = new GuiMaidSound(maid);
        field(GuiMaidSound.class, "selectedPack").set(gui, MaidSoundPacks.TOUHOU);
        Method preview = GuiMaidSound.class.getDeclaredMethod("preview", String.class);
        preview.setAccessible(true);
        int before = capture.received;
        preview.invoke(gui, "ai.tamed");
        require(capture.received == before + 1, "GUI preview enters native playback at zero frequency");
        require(capture.lastSound instanceof MaidSoundInstance, "GUI preview uses maid voice instance");
        MaidSoundInstance voice = (MaidSoundInstance) capture.lastSound;
        require(voice.getMaid() == maid && voice.isTestSound(), "GUI preview retains maid source and test flag");
        require(
            NETWORK_SOUND.equals(
                voice.getPositionedSoundLocation()
                    .toString()),
            "GUI preview uses browsed pack");
        require(
            voice.getXPosF() == (float) maid.posX && voice.getYPosF() == (float) maid.posY
                && voice.getZPosF() == (float) maid.posZ,
            "GUI preview originates at maid position");
        EntitySit bed = new EntitySit(mc.theWorld);
        bed.setJoyType(EntitySit.MAID_BED);
        maid.mountEntity(bed);
        before = capture.received;
        preview.invoke(gui, "ai.tamed");
        require(capture.received == before, "sleeping GUI preview does not enter native playback");
    }

    private static void verifyClimate(WorldServer world, EntityMaid maid) {
        double x = maid.posX;
        double y = maid.posY;
        double z = maid.posZ;
        int blockX = (int) Math.floor(x);
        int blockZ = (int) Math.floor(z);
        BiomeGenBase biome = world.getBiomeGenForCoords(blockX, blockZ);
        float temperature = biome.temperature;
        boolean raining = world.getWorldInfo()
            .isRaining();
        float rainStrength = world.getRainStrength(1);
        try {
            if (!biome.canSpawnLightningBolt() || biome.getEnableSnow()) {
                throw new AssertionError("climate fixture uses rainy plains biome");
            }
            world.getWorldInfo()
                .setRaining(true);
            world.setRainStrength(1);
            maid.setPosition(x, 64, z);
            biome.temperature = 1.2F;
            if (!"environment.hot".equals(SoundUtil.environmentSound(maid, "mode.idle", 1))) {
                throw new AssertionError("hot biome excludes rain voice");
            }
            biome.temperature = 0.2F;
            if (!"environment.rain".equals(SoundUtil.environmentSound(maid, "mode.idle", 1))) {
                throw new AssertionError("low-altitude mild biome uses rain voice");
            }
            maid.setPosition(x, 255, z);
            if (biome.getFloatTemperature(blockX, 255, blockZ) >= 0.15F) {
                throw new AssertionError("high-altitude fixture crosses snow temperature threshold");
            }
            if (!"environment.snow".equals(SoundUtil.environmentSound(maid, "mode.idle", 1))) {
                throw new AssertionError("high-altitude precipitation uses snow voice");
            }
            world.getWorldInfo()
                .setRaining(false);
            world.setRainStrength(0);
            if (!"environment.cold".equals(SoundUtil.environmentSound(maid, "mode.idle", 1))) {
                throw new AssertionError("high-altitude dry biome uses cold voice");
            }
        } finally {
            biome.temperature = temperature;
            world.getWorldInfo()
                .setRaining(raining);
            world.setRainStrength(rainStrength);
            maid.setPosition(x, y, z);
        }
    }

    private static Field field(Class<?> owner, String name) throws Exception {
        Field result = owner.getDeclaredField(name);
        result.setAccessible(true);
        return result;
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++checks;
    }

    private void finish(Minecraft mc, String result) {
        done = true;
        try {
            if (originalHandler != null) field(Minecraft.class, "mcSoundHandler").set(mc, originalHandler);
            // Let Minecraft shut the world down after the current client tick finishes.
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                result + "\n",
                StandardCharsets.UTF_8);
        } catch (Exception problem) {
            throw new RuntimeException(problem);
        } finally {
            mc.shutdown();
        }
    }

    // Observe the production receiving path even when the host has no OpenAL output device.
    // Calls still reach the original handler; capturing an instance does not claim audible output.
    private final class CaptureSoundHandler extends SoundHandler {

        private final SoundHandler delegate;
        private int received;
        private ISound lastSound;
        private MaidSoundInstance networkSound;

        private CaptureSoundHandler(Minecraft mc, SoundHandler delegate) {
            super(mc.getResourceManager(), mc.gameSettings);
            this.delegate = delegate;
        }

        @Override
        public void playSound(ISound sound) {
            ++received;
            lastSound = sound;
            if (sound instanceof MaidSoundInstance voice && voice.getMaid()
                .getEntityId() == entityId
                && NETWORK_SOUND.equals(
                    voice.getPositionedSoundLocation()
                        .toString()))
                networkSound = voice;
            delegate.playSound(sound);
        }

        @Override
        public SoundEventAccessorComposite getSound(ResourceLocation location) {
            return delegate.getSound(location);
        }
    }
}
