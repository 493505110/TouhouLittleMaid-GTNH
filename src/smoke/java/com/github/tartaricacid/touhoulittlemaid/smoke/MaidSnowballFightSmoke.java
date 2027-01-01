package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.ForgeChunkManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidSnowballFight;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Isolated Forge 1.7.10 regression for randomized snowball-task release. */
@Mod(
    modid = "tlm_snowball_smoke",
    name = "Maid snowball smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSnowballFightSmoke {

    private static final float CHANCE_STOPPING = 1.0F / 32.0F;

    private int ticks;
    private boolean done;
    private ForgeChunkManager.Ticket chunkTicket;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(this, (tickets, world) -> {
            for (ForgeChunkManager.Ticket ticket : tickets) {
                ForgeChunkManager.releaseTicket(ticket);
            }
        });
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) {
            return;
        }
        try {
            testSchedulerRelease();
            complete("PASS");
            System.out.println("MAID_SNOWBALL_STOP_PASS chance=1/32 schedulerReset=1 reacquire=nextScheduledCheck");
        } catch (Throwable failure) {
            failure.printStackTrace();
            complete("FAIL");
            System.err.println("MAID_SNOWBALL_STOP_FAIL " + failure);
        }
    }

    private void testSchedulerRelease() {
        WorldServer world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000);
        this.chunkTicket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
        require(this.chunkTicket != null, "chunk loading ticket");
        for (int chunkX = 1; chunkX <= 3; chunkX++) {
            for (int chunkZ = 1; chunkZ <= 3; chunkZ++) {
                ForgeChunkManager.forceChunk(this.chunkTicket, new ChunkCoordIntPair(chunkX, chunkZ));
            }
        }
        for (int chunkX = -1; chunkX <= 5; chunkX++) {
            for (int chunkZ = -1; chunkZ <= 5; chunkZ++) {
                world.theChunkProviderServer.loadChunk(chunkX, chunkZ);
            }
        }

        int x = 32;
        int y = 80;
        int z = 32;
        for (int dx = -3; dx <= 4; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int blockX = x + dx;
                int blockZ = z + dz;
                byte[] biome = world.getChunkFromBlockCoords(blockX, blockZ)
                    .getBiomeArray();
                biome[(blockX & 15) | ((blockZ & 15) << 4)] = (byte) BiomeGenBase.icePlains.biomeID;
                world.setBlock(blockX, y - 1, blockZ, Blocks.grass);
                world.setBlock(blockX, y, blockZ, Blocks.snow_layer);
                world.setBlockToAir(blockX, y + 1, blockZ);
                world.setBlockToAir(blockX, y + 2, blockZ);
            }
        }

        EntityPlayer owner = FakePlayerFactory.getMinecraft(world);
        owner.setPosition(x + 5.5D, y + 0.125D, z + 0.5D);
        OwnedMaid maid = new OwnedMaid(world, owner);
        maid.setMaidOwner(owner);
        maid.setPosition(x + 0.5D, y + 0.125D, z + 0.5D);
        require(world.spawnEntityInWorld(maid), "spawn maid");

        OwnedMaid target = new OwnedMaid(world, owner);
        target.setMaidOwner(owner);
        target.setPosition(x + 3.5D, y + 0.125D, z + 0.5D);
        target.setSitting(true);
        require(world.spawnEntityInWorld(target), "spawn same-owner target");

        EntityAIMaidSnowballFight goal = new EntityAIMaidSnowballFight(maid);
        maid.tasks.taskEntries.clear();
        maid.tasks.addTask(0, goal);
        require(goal.shouldExecute(), "cold snowfield and visible owned target start the goal");
        updateTasks(maid);
        require(maid.isPickingUpSnowball(), "scheduler starts snowball pickup pose");

        long keepSeed = seedFor(false);
        float keepRoll = new Random(keepSeed).nextFloat();
        maid.getRNG()
            .setSeed(keepSeed);
        updateTasks(maid);
        require(keepRoll > CHANCE_STOPPING && maid.isPickingUpSnowball(), "roll above 1/32 keeps the goal running");

        maid.getRNG()
            .setSeed(keepSeed);
        updateTasks(maid);
        require(maid.isPickingUpSnowball(), "a second non-stopping roll keeps the goal running");

        long stopSeed = seedFor(true);
        float stopRoll = new Random(stopSeed).nextFloat();
        maid.getRNG()
            .setSeed(stopSeed);
        updateTasks(maid);
        require(stopRoll <= CHANCE_STOPPING, "fixture chooses a roll at or below 1/32");
        require(!maid.isPickingUpSnowball(), "scheduler reset clears the snowball pose after a stop roll");

        updateTasks(maid);
        updateTasks(maid);
        require(!maid.isPickingUpSnowball(), "released target waits for the next scheduled start check");

        updateTasks(maid);
        require(maid.isPickingUpSnowball(), "eligible target can be selected at the next main scheduler check");
        ForgeChunkManager.releaseTicket(this.chunkTicket);
    }

    private static void updateTasks(EntityMaid maid) {
        maid.ticksExisted++;
        maid.tasks.onUpdateTasks();
    }

    private static long seedFor(boolean stop) {
        for (long seed = 0; seed < 100000L; seed++) {
            boolean stops = new Random(seed).nextFloat() <= CHANCE_STOPPING;
            if (stops == stop) {
                return seed;
            }
        }
        throw new AssertionError("no deterministic random seed found for stop=" + stop);
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException("write snowball smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class OwnedMaid extends EntityMaid {

        private final EntityPlayer owner;

        private OwnedMaid(World world, EntityPlayer owner) {
            super(world);
            this.owner = owner;
        }

        @Override
        public EntityPlayer getOwner() {
            return this.owner;
        }
    }
}
