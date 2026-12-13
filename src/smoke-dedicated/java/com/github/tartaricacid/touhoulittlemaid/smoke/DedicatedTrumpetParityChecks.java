package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.ItemTrumpet;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.util.MaidWorldHelper;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;
import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;

/** MIT. Verifies trumpet recall counts against loaded entities and actual chunk unloading. */
public final class DedicatedTrumpetParityChecks {

    private static final String RECALL_KEY = "message.touhou_little_maid.trumpet.recalled";
    private static final String UNLOADED_KEY = "message.touhou_little_maid.trumpet.unloaded_maid";
    private static final int BASE_X = 3200;
    private static final int BASE_Z = 3200;
    private static final int Y = 120;
    private static final int UNLOADED_X = 4096;
    private static final int UNLOADED_Z = 4096;
    private static final long MAX_UNLOAD_WAIT = 1200L;

    private WorldServer world;
    private WorldServer foreignWorld;
    private EntityMaid unloadedMaid;
    private TrackingPlayer unloadedOwner;
    private long unloadStartedAt;
    private int unloadServerTick;
    private int checks;
    private int cases;
    private boolean started;
    private boolean complete;

    public static void verifySources() throws Exception {
        Path production = DedicatedAcceptanceSmoke.localJarSource(ItemTrumpet.class);
        Path controller = DedicatedAcceptanceSmoke.localJarSource(DedicatedAcceptanceSmoke.class);
        require(
            Files.isRegularFile(production) && !production.equals(controller),
            "trumpet production/controller separation");
        require(
            DedicatedAcceptanceSmoke.localJarSource(DedicatedTrumpetParityChecks.class)
                .equals(controller),
            "trumpet helper comes from the formal controller JAR");
        require(
            DedicatedAcceptanceSmoke.localJarSource(TrackingPlayer.class)
                .equals(controller),
            "trumpet chat-capture player comes from the formal controller JAR");
        for (Class<?> type : new Class<?>[] { EntityMaid.class, MaidAchievements.class, ModItems.class,
            MaidWorldData.class, MaidWorldHelper.class }) {
            require(
                DedicatedAcceptanceSmoke.localJarSource(type)
                    .equals(production),
                "trumpet production dependency source " + type.getName());
        }
        System.out.println(
            "DEDICATED_TRUMPET_SOURCE_PASS helper=" + controller
                + " production="
                + production
                + " helperSha256="
                + DedicatedAcceptanceSmoke.mealDispatchSha256(controller)
                + " productionSha256="
                + DedicatedAcceptanceSmoke.mealDispatchSha256(production));
    }

    /** Called from the actual dedicated server END tick; false waits for a real unloaded chunk. */
    public boolean step(WorldServer world) throws Exception {
        if (this.complete) return true;
        if (!this.started) {
            this.world = world;
            this.foreignWorld = MinecraftServer.getServer()
                .worldServerForDimension(-1);
            check(this.foreignWorld != null && this.foreignWorld != world, "a real second dimension is loaded");
            runZeroRecallCase();
            runLoadedCrossDimensionCase();
            beginUnloadedCrossDimensionCase();
            this.started = true;
            return false;
        }
        if (world != this.world) throw new AssertionError("trumpet checks keep the primary WorldServer");
        if (this.unloadedMaid == null) throw new AssertionError("pending real chunk-unload target exists");

        long elapsed = (long) MinecraftServer.getServer()
            .getTickCounter() - this.unloadServerTick;
        if (elapsed <= 0L) return false;
        int chunkX = this.unloadedMaid.chunkCoordX;
        int chunkZ = this.unloadedMaid.chunkCoordZ;
        boolean chunkPresent = this.foreignWorld.theChunkProviderServer.chunkExists(chunkX, chunkZ);
        boolean entityPresent = this.foreignWorld.loadedEntityList.contains(this.unloadedMaid);
        if (elapsed == 1L || elapsed % 100L == 0L || (!chunkPresent && !entityPresent)) {
            System.out.println(
                "TRUMPET_FIXTURE_UNLOAD serverTicks=" + elapsed
                    + " worldTicks="
                    + (this.foreignWorld.getTotalWorldTime() - this.unloadStartedAt)
                    + " chunkPresent="
                    + chunkPresent
                    + " entityPresent="
                    + entityPresent
                    + " alive="
                    + !this.unloadedMaid.isDead);
        }
        check(!this.unloadedMaid.isDead, "queued chunk unload preserves its live maid");
        if (chunkPresent || entityPresent) {
            check(elapsed < MAX_UNLOAD_WAIT, "the queued chunk unload completes on natural server ticks");
            // Hodgepodge protects new terrain for 600 server ticks. Keep the native queue and world ticking.
            if (chunkPresent) this.foreignWorld.theChunkProviderServer.unloadChunksIfNotNearSpawn(chunkX, chunkZ);
            return false;
        }
        check(!this.unloadedMaid.isDead, "unloaded maid remains a live persisted target");
        check(
            !this.foreignWorld.theChunkProviderServer
                .chunkExists(this.unloadedMaid.chunkCoordX, this.unloadedMaid.chunkCoordZ),
            "target chunk is actually unloaded from the server provider");
        MaidWorldData data = MaidWorldData.get(this.world);
        check(
            data != null && data.list(this.unloadedOwner, false)
                .stream()
                .anyMatch(
                    entry -> entry.id()
                        .equals(this.unloadedMaid.getUniqueID())),
            "actual chunk unload leaves the owner's indexed maid record");
        check(
            !MaidWorldHelper.findAll(this.unloadedOwner)
                .contains(this.unloadedMaid),
            "actual chunk unload removes the maid from all loaded-world candidates");

        ring(this.unloadedOwner);
        check(
            this.unloadedOwner.messages.size() == 1 && hasMessage(this.unloadedOwner, UNLOADED_KEY),
            "trumpet still reports a genuinely unloaded cross-dimension maid");
        check(
            formatArgument(this.unloadedOwner, UNLOADED_KEY, 0).equals("1"),
            "unloaded-maid prompt preserves the exact remaining count");
        check(!hasMessage(this.unloadedOwner, RECALL_KEY), "no extra recall-count message is sent");
        pass("unloaded-cross-dimension-warning");
        cleanupMaid(this.unloadedMaid);
        this.unloadedMaid = null;
        cleanupPlayer(this.unloadedOwner);
        this.unloadedOwner = null;

        runCurrentDimensionRecallCase();
        System.out.println(
            "DEDICATED_TRUMPET_PASS cases=" + this.cases
                + " checks="
                + this.checks
                + " actualWorldServer=true realChunkUnload=true loadedCrossDimension=true currentDimensionRecall=true actualSocket=false");
        this.complete = true;
        return true;
    }

    private void runZeroRecallCase() throws Exception {
        TrackingPlayer owner = makePlayer(this.world, "TrumpetZeroRecall");
        try {
            check(
                MaidWorldData.get(this.world)
                    .list(owner, false)
                    .isEmpty(),
                "zero-recall owner starts with no indexed maids");
            ring(owner);
            check(owner.messages.isEmpty(), "zero recall produces no extra success chat: " + owner.messages);
            check(!hasMessage(owner, UNLOADED_KEY), "zero recall has no unloaded prompt without an index record");
            pass("zero-recall-no-chat");
        } finally {
            cleanupPlayer(owner);
        }
    }

    private void runLoadedCrossDimensionCase() throws Exception {
        TrackingPlayer owner = makePlayer(this.world, "TrumpetLoadedCrossDimension");
        EntityMaid maid = makeMaid(this.foreignWorld, owner, UNLOADED_X + 64, BASE_Z);
        try {
            UUID id = maid.getUniqueID();
            check(
                MaidWorldData.get(this.world)
                    .list(owner, false)
                    .stream()
                    .anyMatch(
                        entry -> entry.id()
                            .equals(id)),
                "loaded cross-dimension maid is represented in the local index");
            check(
                MaidWorldHelper.findAll(owner)
                    .contains(maid),
                "loaded cross-dimension maid is discovered by owner UUID across WorldServers");
            check(!maid.isOwnedBy(owner), "fixture exercises the target World-local owner resolution boundary");
            double beforeX = maid.posX;
            double beforeY = maid.posY;
            double beforeZ = maid.posZ;
            ring(owner);
            check(owner.messages.isEmpty(), "loaded cross-dimension maid is excluded from unloaded prompt");
            check(
                maid.worldObj == this.foreignWorld && maid.posX == beforeX
                    && maid.posY == beforeY
                    && maid.posZ == beforeZ,
                "trumpet does not teleport a loaded maid from another dimension");
            check(!hasMessage(owner, RECALL_KEY), "loaded cross-dimension case sends no recalled-count chat");
            pass("loaded-cross-dimension-excluded");
        } finally {
            cleanupMaid(maid);
            cleanupPlayer(owner);
        }
    }

    private void beginUnloadedCrossDimensionCase() throws Exception {
        this.unloadedOwner = makePlayer(this.world, "TrumpetUnloadedCrossDimension");
        this.foreignWorld.theChunkProviderServer.loadChunk(UNLOADED_X >> 4, UNLOADED_Z >> 4);
        // The real Nether keeps ticking during the terrain protection period; provide a safe stationary cell.
        int targetX = UNLOADED_X + 8;
        int targetZ = UNLOADED_Z + 8;
        for (int x = targetX - 1; x <= targetX + 1; x++) {
            for (int z = targetZ - 1; z <= targetZ + 1; z++) {
                this.foreignWorld.setBlock(x, Y - 1, z, Blocks.stone, 0, 2);
                for (int y = Y; y <= Y + 2; y++) this.foreignWorld.setBlock(x, y, z, Blocks.air, 0, 2);
            }
        }
        this.unloadedMaid = makeMaid(this.foreignWorld, this.unloadedOwner, targetX + 0.5D, targetZ + 0.5D);
        check(
            this.foreignWorld.loadedEntityList.contains(this.unloadedMaid),
            "unloaded-control maid is initially in a live foreign WorldServer");
        check(
            MaidWorldData.get(this.world)
                .list(this.unloadedOwner, false)
                .stream()
                .anyMatch(
                    entry -> entry.id()
                        .equals(this.unloadedMaid.getUniqueID())),
            "unloaded-control maid is indexed before chunk unload");
        int chunkX = this.unloadedMaid.chunkCoordX;
        int chunkZ = this.unloadedMaid.chunkCoordZ;
        check(
            !this.foreignWorld.getPersistentChunks()
                .containsKey(new net.minecraft.world.ChunkCoordIntPair(chunkX, chunkZ)),
            "unloaded-control target chunk is not force-loaded");
        this.foreignWorld.theChunkProviderServer.unloadChunksIfNotNearSpawn(chunkX, chunkZ);
        this.unloadStartedAt = this.foreignWorld.getTotalWorldTime();
        this.unloadServerTick = MinecraftServer.getServer()
            .getTickCounter();
    }

    private void runCurrentDimensionRecallCase() throws Exception {
        TrackingPlayer owner = makePlayer(this.world, "TrumpetCurrentDimensionRecall");
        EntityMaid maid = makeMaid(this.world, owner, BASE_X + 24.5D, BASE_Z + 0.5D);
        try {
            maid.setHomeMode(true);
            maid.mountEntity(
                new net.minecraft.entity.item.EntityItem(
                    this.world,
                    maid.posX,
                    maid.posY,
                    maid.posZ,
                    new ItemStack(net.minecraft.init.Items.stick)));
            check(maid.ridingEntity != null, "current-dimension recall control starts mounted");
            ring(owner);
            check(
                maid.worldObj == this.world && Math.abs(maid.posX - owner.posX) <= 1.0D
                    && Math.abs(maid.posZ - owner.posZ) <= 1.0D,
                "trumpet recalls the loaded current-dimension maid beside its owner");
            check(!maid.isHomeMode() && maid.ridingEntity == null, "current-dimension recall exits home and dismounts");
            check(owner.messages.isEmpty(), "successful current-dimension recall sends no extra chat");
            pass("current-dimension-recalled");
        } finally {
            cleanupMaid(maid);
            cleanupPlayer(owner);
        }
    }

    private TrackingPlayer makePlayer(WorldServer world, String name) throws Exception {
        world.theChunkProviderServer.loadChunk(BASE_X >> 4, BASE_Z >> 4);
        TrackingPlayer player = new TrackingPlayer(
            MinecraftServer.getServer(),
            world,
            new GameProfile(UUID.randomUUID(), name + UUID.randomUUID()),
            new ItemInWorldManager(world));
        NetworkManager network = new NetworkManager(false);
        player.playerNetServerHandler = new NetHandlerPlayServer(MinecraftServer.getServer(), network, player) {

            @Override
            public void sendPacket(Packet packet) {}
        };
        player.channel = new EmbeddedChannel(network);
        player.setPosition(BASE_X + 0.5D, Y, BASE_Z + 0.5D);
        check(world.spawnEntityInWorld(player), "trumpet owner joins the actual WorldServer");
        return player;
    }

    private EntityMaid makeMaid(WorldServer world, TrackingPlayer owner, double x, double z) {
        world.theChunkProviderServer.loadChunk(((int) x) >> 4, ((int) z) >> 4);
        EntityMaid maid = new EntityMaid(world);
        maid.setNoAi(true);
        maid.setPosition(x, Y, z);
        check(world.spawnEntityInWorld(maid), "trumpet test maid joins the actual WorldServer");
        maid.setMaidOwner(owner);
        check(
            maid.isTamed() && maid.func_152113_b()
                .equals(
                    owner.getUniqueID()
                        .toString()),
            "trumpet test maid stores its owner's UUID");
        return maid;
    }

    private static void ring(TrackingPlayer owner) {
        require(!owner.captureStarted, "one trumpet operation per capture player");
        require(
            owner.setupMessages.stream()
                .noneMatch(
                    message -> message instanceof ChatComponentTranslation translation
                        && (RECALL_KEY.equals(translation.getKey()) || UNLOADED_KEY.equals(translation.getKey()))),
            "fixture setup has no trumpet operation messages");
        // Full GTNH join listeners send setup chat (for example AngerMod spawn protection).
        // Keep it as evidence while capturing every message produced by the actual trumpet operation separately.
        System.out.println("TRUMPET_FIXTURE_SETUP_MESSAGES " + owner.setupMessages);
        owner.captureStarted = true;
        ((ItemTrumpet) ModItems.TRUMPET)
            .onPlayerStoppedUsing(new ItemStack(ModItems.TRUMPET), owner.worldObj, owner, 80);
    }

    private static boolean hasMessage(TrackingPlayer player, String key) {
        return player.messages.stream()
            .anyMatch(
                message -> message instanceof ChatComponentTranslation translation && key.equals(translation.getKey()));
    }

    private static String formatArgument(TrackingPlayer player, String key, int index) {
        return player.messages.stream()
            .filter(
                message -> message instanceof ChatComponentTranslation translation && key.equals(translation.getKey()))
            .map(message -> ((ChatComponentTranslation) message).getFormatArgs()[index].toString())
            .findFirst()
            .orElse("");
    }

    private void pass(String name) {
        this.cases++;
        System.out.println("MAID_TRUMPET_CASE_PASS case=" + name);
    }

    private void check(boolean condition, String message) {
        this.checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private void cleanupMaid(EntityMaid maid) {
        if (maid == null) return;
        maid.worldObj.removeEntity(maid);
        maid.setDead();
    }

    private void cleanupPlayer(TrackingPlayer player) {
        player.worldObj.removeEntity(player);
        player.setDead();
        player.channel.finish();
    }

    private static final class TrackingPlayer extends EntityPlayerMP {

        private final List<IChatComponent> messages = new ArrayList<>();
        private final List<IChatComponent> setupMessages = new ArrayList<>();
        private boolean captureStarted;
        private EmbeddedChannel channel;

        private TrackingPlayer(MinecraftServer server, WorldServer world, GameProfile profile,
            ItemInWorldManager manager) {
            super(server, world, profile, manager);
        }

        @Override
        public void addChatMessage(IChatComponent message) {
            if (this.captureStarted) this.messages.add(message);
            else this.setupMessages.add(message);
        }
    }
}
