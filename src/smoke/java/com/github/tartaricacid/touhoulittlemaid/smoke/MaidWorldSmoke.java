// MIT. Native WorldServer chunk lifecycle, location index and loot injection.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.UUID;

import net.minecraft.entity.item.EntityBoat;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.chunk.storage.RegionFileCache;
import net.minecraft.world.gen.feature.WorldGeneratorBonusChest;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureNetherBridgePieces;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.world.ChunkWatchEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.event.MaidFollowChunkEvent;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ItemServantBell;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.TrackingPosition;
import com.github.tartaricacid.touhoulittlemaid.network.ServerTasks;
import com.github.tartaricacid.touhoulittlemaid.util.MaidWorldHelper;
import com.github.tartaricacid.touhoulittlemaid.world.data.ChunkWriteStatus;
import com.github.tartaricacid.touhoulittlemaid.world.data.MaidWorldData;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(
    modid = "tlm_world_smoke",
    name = "World regression",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidWorldSmoke {

    private int ticks;
    private EntityPlayerMP owner;
    private WorldServer world, remote;
    private UUID id;
    private ItemStack bell;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (tickets, w) -> {
                for (ForgeChunkManager.Ticket ticket : tickets) ForgeChunkManager.releaseTicket(ticket);
            });
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        MinecraftServer server = MinecraftServer.getServer();
        try {
            if (ticks == 40) {
                loot();
                world = server.worldServerForDimension(0);
                owner = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "WorldOwner"));
                owner.setPosition(40.5, 80, 40.5);
                world.theChunkProviderServer.loadChunk(2, 2);
                check(world.spawnEntityInWorld(owner), "owner");
                structures();
                rescue();
                remote = server.worldServerForDimension(-1);
                remote.theChunkProviderServer.loadChunk(0, 0);
                remote.theChunkProviderServer.loadChunk(-65, 2);
                remote.setBlock(-1026, 79, 40, Blocks.stone);
                remote.setBlockToAir(-1026, 80, 40);
                remote.setBlockToAir(-1026, 81, 40);
                EntityMaid maid = new EntityMaid(remote);
                maid.setNoAi(true);
                maid.setPosition(-1025.25, 80, 40.75);
                maid.setMaidOwner(owner);
                maid.setHomeMode(true);
                check(remote.spawnEntityInWorld(maid), "remote spawn");
                id = maid.getUniqueID();
                bell = new ItemStack(ModItems.SERVANT_BELL);
                ItemServantBell.recordMaidInfo(bell, maid, "probe");
                ring();
                remote.theChunkProviderServer.unloadChunksIfNotNearSpawn(-65, 2);
                remote.theChunkProviderServer.unloadQueuedChunks();
                return;
            }
            // Hodgepodge protects newly generated terrain for up to 600 server ticks.
            if (ticks < 665 && (ticks < 65 || remote.theChunkProviderServer.chunkExists(-65, 2)
                || MaidWorldHelper.findAll(owner)
                    .stream()
                    .anyMatch(m -> id.equals(m.getUniqueID())))) {
                if (remote.theChunkProviderServer.chunkExists(-65, 2))
                    remote.theChunkProviderServer.unloadChunksIfNotNearSpawn(-65, 2);
                return;
            }
            check(!remote.theChunkProviderServer.chunkExists(-65, 2), "unload");
            check(
                MaidWorldHelper.findAll(owner)
                    .stream()
                    .noneMatch(m -> id.equals(m.getUniqueID())),
                "not loaded");
            bell.getTagCompound()
                .removeTag("ServantBellShow");
            ring();
            check(!remote.theChunkProviderServer.chunkExists(-65, 2), "bell does not load chunk");
            EntityPlayerMP stranger = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "Other"));
            check(MaidWorldHelper.findById(stranger, id) == null, "foreign owner");
            if (writes().tlmWriteState(new ChunkCoordIntPair(-65, 2)) != ChunkWriteStatus.State.IDLE) {
                check(ticks < 765, "unload write timeout");
                return;
            }
            boolean implicit = remote.theChunkProviderServer.loadChunkOnProvideRequest;
            EntityMaid restored;
            try {
                remote.theChunkProviderServer.loadChunkOnProvideRequest = false;
                restored = MaidWorldHelper.findById(owner, id);
            } finally {
                remote.theChunkProviderServer.loadChunkOnProvideRequest = implicit;
            }
            check(
                restored != null && restored.worldObj == remote && id.equals(restored.getUniqueID()),
                "indexed reload id=" + id
                    + " restored="
                    + restored
                    + " loaded="
                    + remote.theChunkProviderServer.chunkExists(-65, 2)
                    + " candidates="
                    + MaidWorldHelper.findAll(owner));
            check(
                MaidWorldHelper.findById(owner, id) == restored && MaidWorldHelper.findAll(owner)
                    .stream()
                    .filter(m -> id.equals(m.getUniqueID()))
                    .count() == 1,
                "unique reload");
            verifyConcurrentWrite();
            System.out.println("MAID_BELL_RELOAD_PASS");
            Files.writeString(Path.of("result.txt"), "PASS");
            done = true;
        } catch (Throwable e) {
            done = true;
            e.printStackTrace();
        } finally {
            if (done) server.initiateShutdown();
        }
    }

    private ChunkWriteStatus writes() {
        return (ChunkWriteStatus) remote.theChunkProviderServer.currentChunkLoader;
    }

    private void verifyConcurrentWrite() throws Exception {
        AnvilChunkLoader loader = (AnvilChunkLoader) remote.theChunkProviderServer.currentChunkLoader;
        Chunk chunk = new Chunk(remote, -200, 2);
        ChunkCoordIntPair pos = chunk.getChunkCoordIntPair();
        EntityMaid probe = new EntityMaid(remote);
        probe.setPosition(-3199.5, 80, 40.5);
        probe.setMaidOwner(owner);
        probe.setNoAi(true);
        chunk.addEntity(probe);
        MaidWorldData index = MaidWorldData.get(world);
        index.track(probe);
        UUID key = probe.getUniqueID();
        check(!remote.theChunkProviderServer.chunkExists(-200, 2), "probe unloaded");
        // Hold only the test region so Anvil dequeues the save but cannot commit it.
        synchronized (RegionFileCache.createOrLoadRegionFile(loader.chunkSaveLocation, -200, 2)) {
            loader.saveChunk(remote, chunk);
            long start = System.nanoTime();
            while (writes().tlmWriteState(pos) != ChunkWriteStatus.State.WRITING) {
                check(System.nanoTime() - start < 5_000_000_000L, "write did not start");
                Thread.sleep(1);
            }
            check(index.resolve(owner, key, false) == null, "defer lookup");
            check(index.hasLiveMaid(key), "block duplicate release");
            check(!remote.theChunkProviderServer.chunkExists(-200, 2), "no stale disk read");
            check(index.resolve(owner, id, false) != null, "unrelated maid still available");
        }
        long start = System.nanoTime();
        while (writes().tlmWriteState(pos) != ChunkWriteStatus.State.IDLE) {
            check(System.nanoTime() - start < 5_000_000_000L, "write did not finish");
            Thread.sleep(1);
        }
        EntityMaid result = MaidWorldHelper.findById(owner, key);
        check(result != null && result != probe && index.resolve(owner, key, false) == result, "retry after write");
        System.out.println("MAID_CONCURRENT_WRITE_PASS");
    }

    private void ring() {
        bell.getItem()
            .onPlayerStoppedUsing(bell, world, owner, 80);
        check(
            new TrackingPosition(-1, -1026, 80, 40).equals(ItemServantBell.getTrackingPosition(bell)),
            "cross dimension location " + ItemServantBell.getTrackingPosition(bell));
    }

    private void rescue() {
        owner.playerNetServerHandler = new net.minecraft.network.NetHandlerPlayServer(
            MinecraftServer.getServer(),
            new net.minecraft.network.NetworkManager(false),
            owner) {

            @Override
            public void sendPacket(net.minecraft.network.Packet packet) {}
        };
        world.getPlayerManager()
            .addPlayer(owner);
        for (int x = 36; x <= 44; x++) for (int z = 36; z <= 44; z++) world.setBlock(x, 79, z, Blocks.stone);
        ChunkCoordIntPair source = new ChunkCoordIntPair(64, 2);
        world.theChunkProviderServer.loadChunk(64, 2);
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(1032.5, 80, 40.5);
        maid.setMaidOwner(owner);
        maid.setSitting(false);
        maid.setHomeMode(false);
        check(world.spawnEntityInWorld(maid), "rescue spawn");
        EntityPlayerMP watcher = new FakePlayer(world, new GameProfile(UUID.randomUUID(), "Watcher"));
        watcher.setPosition(1032.5, 80, 40.5);
        Runnable queue = () -> {
            maid.getRNG()
                .setSeed(1);
            new MaidFollowChunkEvent().onUnwatch(new ChunkWatchEvent.UnWatch(source, owner));
        };
        Runnable drain = () -> new ServerTasks().tick(new TickEvent.ServerTickEvent(TickEvent.Phase.START));
        queue.run();
        world.getPlayerManager()
            .addPlayer(watcher);
        drain.run();
        check(maid.chunkCoordX == 64, "rewatch");
        world.getPlayerManager()
            .removePlayer(watcher);
        ForgeChunkManager.Ticket ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
        check(ticket != null, "ticket");
        try {
            queue.run();
            ForgeChunkManager.forceChunk(ticket, source);
            drain.run();
            check(maid.chunkCoordX == 64, "forced");
        } finally {
            ForgeChunkManager.releaseTicket(ticket);
        }
        queue.run();
        EntityBoat passenger = new EntityBoat(world);
        passenger.mountEntity(maid);
        drain.run();
        check(maid.chunkCoordX == 64, "passenger");
        passenger.mountEntity(null);
        check(maid.getOwner() == owner && owner.isEntityAlive(), "live owner");
        check(
            !world.getPlayerManager()
                .func_152621_a(64, 2) && world.getPlayerManager()
                    .func_152621_a(2, 2),
            "watch state");
        maid.getRNG()
            .setSeed(1);
        queue.run();
        drain.run();
        check(
            maid.chunkCoordX == 2 && maid.chunkCoordZ == 2 && maid.addedToChunk,
            "watched destination x=" + maid.posX);
        check(
            MaidWorldData.get(world)
                .list(owner, false)
                .stream()
                .anyMatch(
                    e -> e.id()
                        .equals(maid.getUniqueID()) && e.x() == maid.posX),
            "updated index");
        world.getPlayerManager()
            .removePlayer(owner);
        maid.setDead();
        System.out.println("MAID_RESCUE_PASS");
    }

    private static final class CorridorProbe extends StructureNetherBridgePieces.Corridor {

        boolean place(WorldServer world, Random random) {
            coordBaseMode = -1;
            return generateStructureChestContents(
                world,
                new StructureBoundingBox(32, 70, 32, 47, 90, 47),
                random,
                34,
                80,
                34,
                new WeightedRandomChestContent[0],
                0);
        }
    }

    private void structures() {
        Random zero = new Random(0) {

            @Override
            public int nextInt(int bound) {
                return 0;
            }
        };
        world.setBlock(34, 79, 34, Blocks.stone);
        check(
            new WorldGeneratorBonusChest(new WeightedRandomChestContent[0], 0).generate(world, zero, 34, 80, 34),
            "spawn generator");
        TileEntityChest chest = (TileEntityChest) world.getTileEntity(34, 80, 34);
        check(
            chest.getStackInSlot(0)
                .getItem() == ModItems.POWER_POINT && chest.getStackInSlot(0).stackSize == 1
                && chest.getStackInSlot(1)
                    .getItem() == ModItems.MAID_BACKPACK_SMALL
                && chest.getStackInSlot(2)
                    .getItem() == ModItems.POWER_POINT
                && chest.getStackInSlot(2).stackSize == 3,
            "spawn independent pools");
        world.setBlockToAir(34, 80, 34);
        for (int roll = 0; roll < 4; roll++) {
            final int value = roll;
            Random rng = new Random(0) {

                @Override
                public int nextInt(int bound) {
                    return bound == 15 ? value : 0;
                }
            };
            check(new CorridorProbe().place(world, rng), "fortress chest");
            chest = (TileEntityChest) world.getTileEntity(34, 80, 34);
            ItemStack tank = chest.getStackInSlot(1);
            if (roll == 3) check(tank == null, "empty fortress draw");
            else {
                check(tank != null && tank.getItem() == ModItems.TANK_BACKPACK, "fortress tank");
                FluidStack lava = BackpackTank.getStoredFluid(tank);
                check(
                    lava != null && lava.getFluid() == FluidRegistry.LAVA
                        && lava.amount == new int[] { 9000, 4000, 3000 }[roll],
                    "tank contents");
            }
            world.setBlockToAir(34, 80, 34);
        }
        System.out.println("MAID_STRUCTURE_PASS bonus=true fortress=4");
    }

    private static void loot() {
        Random rng = new Random(42);
        boolean village = Loader.isModLoaded("VillageNames");
        check(!Boolean.getBoolean("requireVillage") || village, "VillageNames loaded");
        for (String name : new String[] { ChestGenHooks.STRONGHOLD_LIBRARY, ChestGenHooks.MINESHAFT_CORRIDOR,
            ChestGenHooks.DUNGEON_CHEST, ChestGenHooks.STRONGHOLD_CORRIDOR, ChestGenHooks.PYRAMID_DESERT_CHEST,
            ChestGenHooks.PYRAMID_JUNGLE_CHEST, "vn_temple", "vn_cartographer" }) {
            if (!village && name.startsWith("vn_")) continue;
            WeightedRandomChestContent[] entries = ChestGenHooks.getInfo(name)
                .getItems(rng);
            int bonus = 0;
            TileEntityChest chest = new TileEntityChest();
            for (int slot = 0; slot < 27; slot++) chest.setInventorySlotContents(slot, new ItemStack(Items.brick));
            for (int i = 0; i < 256; i++) {
                if (i > 0) chest.setInventorySlotContents(13, null);
                WeightedRandomChestContent.generateChestContents(rng, entries, chest, 0);
                for (int slot = 0; slot < 27; slot++) if (slot != 13 || i == 0) check(
                    chest.getStackInSlot(slot)
                        .getItem() == Items.brick,
                    "overwrite " + name);
                ItemStack reward = chest.getStackInSlot(13);
                if (i > 0 && (name.equals("vn_cartographer") || name.equals(ChestGenHooks.STRONGHOLD_LIBRARY))) {
                    String[] state = ItemBoardState.getState(reward);
                    check(state != null && !state[0].isEmpty(), "board state " + name);
                }
                if (i > 0 && reward != null && reward.getItem() != ModItems.POWER_POINT) bonus++;
            }
            check(bonus > 0, "missing bonus " + name + " entries=" + entries.length);
            System.out.println("CHEST_PASS pool=" + name + " bonus=" + bonus);
        }
        int points = 0;
        for (int i = 0; i < 512; i++) {
            TileEntityDispenser d = new TileEntityDispenser();
            WeightedRandomChestContent.generateDispenserContents(rng, new WeightedRandomChestContent[0], d, 0);
            for (int j = 0; j < 9; j++) {
                ItemStack stack = d.getStackInSlot(j);
                if (stack != null) {
                    check(
                        stack.getItem() == ModItems.POWER_POINT && stack.stackSize >= 1 && stack.stackSize <= 2,
                        "dispenser stack");
                    points++;
                }
            }
        }
        check(points > 120 && points < 220, "dispenser odds " + points);
        System.out.println("DISPENSER_PASS points=" + points);
    }
}
