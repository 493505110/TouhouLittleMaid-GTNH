package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerDestroyItemEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.event.maid.GetExpBottleEvent;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Native player completion, including vanilla creative stack restoration after the maid callback. */
@Mod(
    modid = "tlm_xp_bottling_native_smoke",
    name = "Native maid experience bottling regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidXpBottlingNativeSmoke {

    private WorldServer world;
    private TrackingPlayer player;
    private EmbeddedChannel channel;
    private int ticks;
    private int checks;
    private int cases;
    private boolean done;
    private boolean observingDestroy;
    private int destroyEvents;
    private boolean destroyedGlassOnly;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) throws Exception {
        require(
            FMLCommonHandler.instance()
                .getSide()
                .isServer(),
            "actual dedicated server side");
        int javaMajor = Runtime.version()
            .feature();
        int expectedJava = Integer.getInteger("tlm.xpBottlingNative.expectedJava", 0);
        require(
            javaMajor >= 17 && javaMajor <= 25 && (expectedJava == 0 || javaMajor == expectedJava),
            "actual requested Java runtime");
        Path release = localSource(EntityMaid.class);
        Path eventSource = localSource(GetExpBottleEvent.class);
        Path controller = localSource(MaidXpBottlingNativeSmoke.class);
        boolean packaged = Files.isRegularFile(release) && Files.isRegularFile(controller);
        String releaseHash = packaged ? sha256(release) : "DIRECTORY";
        String controllerHash = packaged ? sha256(controller) : "DIRECTORY";
        String expectedRelease = System.getProperty("tlm.xpBottlingNative.expectedReleaseSha256", "");
        String expectedController = System.getProperty("tlm.xpBottlingNative.expectedControllerSha256", "");
        if (!expectedRelease.isEmpty() || !expectedController.isEmpty()) {
            require(packaged && !release.equals(controller), "production/controller loaded from separate JARs");
            require(eventSource.equals(release), "actual XP bottling handler loaded from the production JAR");
            require(
                releaseHash.equals(expectedRelease) && controllerHash.equals(expectedController),
                "loaded production/controller hashes match frozen inputs");
        }
        JsonObject runtime = new JsonObject();
        runtime.addProperty("javaMajor", javaMajor);
        runtime.addProperty("javaVersion", System.getProperty("java.version"));
        runtime.addProperty("javaHome", System.getProperty("java.home"));
        runtime.addProperty("packaged", packaged);
        runtime.addProperty("releaseSource", release.toString());
        runtime.addProperty("eventSource", eventSource.toString());
        runtime.addProperty("controllerSource", controller.toString());
        runtime.addProperty("releaseSha256", releaseHash);
        runtime.addProperty("controllerSha256", controllerHash);
        Files.write(
            Paths.get("xp-bottling-native-runtime.json"),
            runtime.toString()
                .getBytes(StandardCharsets.UTF_8));
        System.out.println(
            "MAID_XP_BOTTLING_NATIVE_RUNTIME_PASS javaMajor=" + javaMajor
                + " releaseSha256="
                + releaseHash
                + " controllerSha256="
                + controllerHash);
    }

    private static Path localSource(Class<?> type) throws Exception {
        require(
            type.getProtectionDomain()
                .getCodeSource() != null,
            "inspectable class CodeSource: " + type.getName());
        URL location = type.getProtectionDomain()
            .getCodeSource()
            .getLocation();
        if ("jar".equals(location.getProtocol())) {
            JarURLConnection connection = (JarURLConnection) location.openConnection();
            connection.setUseCaches(false);
            location = connection.getJarFileURL();
        }
        require("file".equals(location.getProtocol()), "local class source: " + location);
        return Paths.get(location.toURI())
            .toRealPath();
    }

    private static String sha256(Path path) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream stream = Files.newInputStream(path)) {
            byte[] buffer = new byte[65536];
            int length;
            while ((length = stream.read(buffer)) != -1) digest.update(buffer, 0, length);
        }
        return HexFormat.of()
            .withUpperCase()
            .formatHex(digest.digest());
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        done = true;
        try {
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.theChunkProviderServer.loadChunk(2, 2);
            for (int x = 40; x <= 46; x++) {
                for (int z = 40; z <= 46; z++) world.setBlock(x, 79, z, Blocks.stone, 0, 2);
            }
            player = createPlayer();
            for (boolean creative : new boolean[] { false, true }) {
                for (boolean sneaking : new boolean[] { false, true }) {
                    for (boolean exhaust : new boolean[] { true, false }) verify(creative, sneaking, exhaust);
                }
            }
            check(cases == 8, "all eight native interaction cases completed");
            System.out.println(
                "MAID_XP_BOTTLING_NATIVE_PASS cases=" + cases
                    + " checks="
                    + checks
                    + " nativePlayerInteraction=true creativeRestore=true itemDestroyEvents=true experienceCost=12 ownerStable=true actualSocket=false");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_XP_BOTTLING_NATIVE_FAIL completedCases=" + cases + " " + failure);
            complete("FAIL");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(this);
            if (player != null) world.removeEntity(player);
            if (channel != null) channel.finish();
        }
    }

    private void verify(boolean creative, boolean sneaking, boolean exhaust) {
        String label = "creative=" + creative + " sneaking=" + sneaking + " exhaust=" + exhaust;
        int originalBottles = exhaust ? (sneaking ? 3 : 1) : (sneaking ? 7 : 4);
        int originalExperience = 53;
        int produced = sneaking ? Math.min(originalExperience / 12, originalBottles) : 1;
        ItemStack bottles = new ItemStack(Items.glass_bottle, originalBottles);
        player.theItemInWorldManager
            .setGameType(creative ? WorldSettings.GameType.CREATIVE : WorldSettings.GameType.SURVIVAL);
        player.setSneaking(sneaking);
        player.inventory.currentItem = 0;
        player.inventory.setInventorySlotContents(0, bottles);
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(43.5D, 80, 43.5D);
        maid.setMaidOwner(player);
        maid.setNoAi(true);
        maid.setExperience(originalExperience);
        String ownerId = maid.func_152113_b();
        boolean sitting = maid.isSitting();
        int guiBefore = player.guiOpens;
        Set<UUID> before = new HashSet<>();
        for (Object entry : world.loadedEntityList) {
            if (entry instanceof EntityItem) before.add(((EntityItem) entry).getUniqueID());
        }
        List<EntityItem> drops = new ArrayList<>();
        try {
            check(world.spawnEntityInWorld(maid), label + " maid joins actual world");
            destroyEvents = 0;
            destroyedGlassOnly = true;
            observingDestroy = true;
            try {
                check(player.interactWith(maid), label + " native player interaction succeeds");
            } finally {
                observingDestroy = false;
            }
            int output = 0;
            for (Object entry : world.loadedEntityList) {
                if (!(entry instanceof EntityItem)) continue;
                EntityItem drop = (EntityItem) entry;
                if (before.contains(drop.getUniqueID()) || drop.isDead) continue;
                drops.add(drop);
                ItemStack stack = drop.getEntityItem();
                check(
                    stack != null && stack.getItem() == Items.experience_bottle,
                    label + " new output is an XP bottle");
                output += stack.stackSize;
            }
            check(output == produced, label + " actual spawned bottle count");
            check(maid.getExperience() == originalExperience - produced * 12, label + " exact maid experience cost");
            ItemStack held = player.getHeldItem();
            if (creative) {
                check(held == bottles, label + " native creative retains original held bottle stack");
                check(held.stackSize == originalBottles, label + " native creative restores all glass bottles");
            } else if (exhaust) {
                check(held == null, label + " survival clears the exhausted bottle slot");
            } else {
                check(
                    held == bottles && held.stackSize == originalBottles - produced,
                    label + " survival consumes exact glass bottles");
            }
            int expectedDestroyEvents = !creative && exhaust ? 1 : 0;
            check(
                destroyEvents == expectedDestroyEvents,
                label + " native item-destroy event count expected="
                    + expectedDestroyEvents
                    + " actual="
                    + destroyEvents);
            check(destroyedGlassOnly, label + " item-destroy event identifies glass bottles");
            check(
                maid.isTamed() && ownerId.equals(maid.func_152113_b()) && maid.isOwnedBy(player),
                label + " preserves owner");
            check(maid.isSitting() == sitting && player.guiOpens == guiBefore, label + " no sitting or GUI fallback");
            cases++;
            System.out.println("MAID_XP_BOTTLING_NATIVE_CASE_PASS " + label + " produced=" + produced);
        } finally {
            world.removeEntity(maid);
            for (EntityItem drop : drops) world.removeEntity(drop);
            player.inventory.setInventorySlotContents(0, null);
        }
    }

    @SubscribeEvent
    public void onItemDestroyed(PlayerDestroyItemEvent event) {
        if (observingDestroy && event.entityPlayer == player) {
            destroyEvents++;
            destroyedGlassOnly &= event.original != null && event.original.getItem() == Items.glass_bottle;
        }
    }

    private TrackingPlayer createPlayer() {
        MinecraftServer server = MinecraftServer.getServer();
        TrackingPlayer owner = new TrackingPlayer(
            server,
            world,
            new GameProfile(UUID.randomUUID(), "XpBottleOwner"),
            new ItemInWorldManager(world));
        owner.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
        owner.setPosition(42.5D, 80, 41.5D);
        owner.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), owner) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        channel = new EmbeddedChannel(owner.playerNetServerHandler.netManager);
        check(world.spawnEntityInWorld(owner), "real registered owner joins world");
        return owner;
    }

    private void check(boolean condition, String label) {
        checks++;
        if (!condition) throw new AssertionError(label);
    }

    private void complete(String result) {
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write native XP bottling result", failure);
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private int guiOpens;

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void openGui(Object mod, int guiId, World world, int x, int y, int z) {
            guiOpens++;
        }
    }
}
