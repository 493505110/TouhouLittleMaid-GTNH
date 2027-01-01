package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAmbient;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidEdible;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockAction;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real-world regression for upstream edible-block interaction distance. */
@Mod(
    modid = "tlm_edible_range_smoke",
    name = "Maid edible range smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidEdibleRangeSmoke {

    private static final int START_TICK = 40;
    private static final int SETTLE_TICKS = 25;
    private static final int TIMEOUT_TICKS = 50;
    private static final int Y = 80;
    private static final int Z = 24;

    private final List<String> observations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> chunkTickets = new ArrayList<ForgeChunkManager.Ticket>();
    private final List<Probe> probes = new ArrayList<Probe>();
    private final RangeEdible edible = new RangeEdible();
    private WorldServer world;
    private Probe within;
    private Probe beyond;
    private int serverTicks;
    private int scenarioTicks;
    private boolean started;
    private boolean actionStarted;
    private boolean exercised;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MaidEdibleBlockManager.register(this.edible);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (tickets, loadedWorld) -> {
                for (ForgeChunkManager.Ticket ticket : tickets) ForgeChunkManager.releaseTicket(ticket);
            });
    }

    private void setup() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000L);
        forceSearchChunks();

        within = createProbe("WITHIN_TWO", 30, 32, 3.3125D);
        beyond = createProbe("BEYOND_TWO", 36, 39, 7.8125D);
        require(world.setBlock(within.targetX, Y, Z, Blocks.melon_block), "place within-range melon target");
        require(world.setBlock(beyond.targetX, Y, Z, Blocks.melon_block), "place beyond-range melon target");
        started = true;
        record(
            "START seed=" + Long.getLong("tlm.edible.range.seed", 0L)
                + " case="
                + System.getProperty("tlm.edible.range.case", "fixed")
                + " probes=2");
    }

    private void forceSearchChunks() {
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        for (int chunkX = -1; chunkX <= 4; chunkX++) {
            for (int chunkZ = -1; chunkZ <= 3; chunkZ++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate search-area chunk ticket");
                    chunkTickets.add(ticket);
                    held = 0;
                }
                world.theChunkProviderServer.loadChunk(chunkX, chunkZ);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(chunkX, chunkZ));
                held++;
            }
        }
    }

    private Probe createProbe(String name, int x, int targetX, double expectedDistanceSquared) {
        for (int blockX = x - 4; blockX <= x + 5; blockX++) {
            for (int blockZ = Z - 4; blockZ <= Z + 4; blockZ++) {
                world.setBlock(blockX, Y - 1, blockZ, Blocks.stone);
                for (int y = Y; y <= Y + 5; y++) world.setBlock(blockX, y, blockZ, Blocks.air);
            }
        }
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(x + 0.75D, Y, Z + 0.5D);
        maid.setTamed(true);
        maid.setFavorability(64);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setHomeMode(true);
        maid.setPickupEnabled(false);
        maid.setSitting(true);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.edible.range.seed", 0L) + probes.size());
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            if (entry.action instanceof EntityAIMaidAmbient) maid.tasks.removeTask(entry.action);
        }
        require(maid.setTask(TaskIdle.ID), name + " selects quiet idle task");
        maid.forceSpawn = true;
        require(world.spawnEntityInWorld(maid), name + " spawns real maid in server world");
        EntityAIMaidEdible goal = findRegisteredGoal(maid);
        require(goal != null, name + " finds registered production edible goal");
        // Drive the production goal API explicitly after brain setup to isolate distance behavior.
        maid.tasks.removeTask(goal);
        Probe probe = new Probe(name, maid, goal, targetX, expectedDistanceSquared);
        probes.add(probe);
        return probe;
    }

    private static EntityAIMaidEdible findRegisteredGoal(EntityMaid maid) {
        EntityAIMaidEdible found = null;
        for (EntityAITasks.EntityAITaskEntry entry : maid.tasks.taskEntries) {
            if (entry.action instanceof EntityAIMaidEdible) {
                require(found == null, "exactly one registered edible goal");
                found = (EntityAIMaidEdible) entry.action;
            }
        }
        return found;
    }

    private void startAction() {
        for (Probe probe : probes) {
            require(
                world.getBlock((int) Math.floor(probe.maid.posX), Y - 1, (int) Math.floor(probe.maid.posZ))
                    == Blocks.stone,
                probe.name + " has a real stone floor");
            require(probe.maid.isHomeMode(), probe.name + " stays in home mode");
            require(
                probe.maid.getBrain()
                    .getActivity() == MaidActivity.RIDE_WORK,
                probe.name + " prepares in seated WORK");
            double distanceSquared = distanceSquared(probe);
            require(
                distanceSquared == probe.expectedDistanceSquared,
                probe.name + " uses expected full 3D center distance squared " + distanceSquared);
            probe.maid.getBrain()
                .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
        }
        actionStarted = true;
        for (Probe probe : probes) {
            probe.maid.setSitting(false);
            require(!probe.maid.isSitting() && probe.maid.ridingEntity == null, probe.name + " stands without a mount");
        }
        record("ACTION_START actualEntities=true productionGoalMethods=true nativeRoutes=true");
    }

    private static double distanceSquared(Probe probe) {
        return probe.maid.getDistanceSq(probe.targetX + 0.5D, Y + 0.5D, Z + 0.5D);
    }

    private void exerciseGoals() {
        for (Probe probe : probes) {
            require(
                probe.maid.getBrain()
                    .getActivity() == MaidActivity.WORK,
                probe.name + " becomes eligible WORK after standing");
            require(
                distanceSquared(probe) == probe.expectedDistanceSquared,
                probe.name + " retains its measured range");
            require(probe.goal.shouldExecute(), probe.name + " production goal selects matching food");
            probe.goal.startExecuting();
            if (probe == within) {
                require(
                    probe.maid.getNavigator()
                        .noPath(),
                    "within two-block range skips walking and interacts immediately");
                probe.goal.updateTask();
                require(probe.consumeCalls == 1, "within-range callback consumes exactly once");
                require(world.isAirBlock(probe.targetX, Y, Z), "within-range melon is actually consumed");
                require(!probe.goal.continueExecuting(), "within-range interaction clears the goal");
                record("WITHIN_TWO PASS distanceSquared=3.3125 pathSkipped=true callbackCount=1");
            } else {
                require(
                    !probe.maid.getNavigator()
                        .noPath(),
                    "beyond two-block range follows its native navigation path");
                PathEntity route = probe.maid.getNavigator()
                    .getPath();
                require(route != null && route.getFinalPathPoint() != null, "beyond-range goal has a native route");
                PathPoint end = route.getFinalPathPoint();
                require(
                    Math.abs(end.xCoord - probe.targetX) <= 1 && Math.abs(end.yCoord - Y) <= 1
                        && Math.abs(end.zCoord - Z) <= 1,
                    "beyond-range route ends beside its target");
                probe.goal.updateTask();
                require(probe.consumeCalls == 0, "beyond-range target is not consumed before arrival");
                require(world.getBlock(probe.targetX, Y, Z) == Blocks.melon_block, "beyond-range melon remains intact");
                require(probe.goal.continueExecuting(), "beyond-range goal keeps its walking target");
                record("BEYOND_TWO PASS distanceSquared=7.8125 callbackCount=0 navigation=true");
            }
        }
        record("WORLD_PASS nativeWorld=true productionGoal=true withinSquared=3.3125 beyondSquared=7.8125");
        finish(null);
    }

    private long elapsed() {
        return world.getTotalWorldTime() - startWorldTick;
    }

    private long startWorldTick;

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_EDIBLE_RANGE " + line);
    }

    private void finish(Throwable failure) {
        if (done) return;
        done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL tick=" + scenarioTicks + " " + failure);
        }
        try {
            for (Probe probe : probes) probe.maid.setDead();
            for (ForgeChunkManager.Ticket ticket : chunkTickets) ForgeChunkManager.releaseTicket(ticket);
            if (failure == null) record("PASS actualWorld=true productionGoal=true probes=2");
            Files.write(Paths.get("observations.txt"), observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable cleanupFailure) {
            cleanupFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            serverTicks++;
            if (!started) {
                if (serverTicks == START_TICK) setup();
                return;
            }
            scenarioTicks++;
            if (!actionStarted) {
                if (scenarioTicks >= SETTLE_TICKS) {
                    startWorldTick = world.getTotalWorldTime();
                    startAction();
                }
                return;
            }
            if (!exercised && probes.stream()
                .allMatch(
                    probe -> probe.maid.getBrain()
                        .getActivity() == MaidActivity.WORK)) {
                exercised = true;
                exerciseGoals();
                return;
            }
            require(
                scenarioTicks < TIMEOUT_TICKS,
                "maids reach WORK activity before range probe timeout: " + describeProbes());
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private String describeProbes() {
        StringBuilder status = new StringBuilder();
        for (Probe probe : probes) {
            if (status.length() > 0) status.append(' ');
            status.append(probe.name)
                .append("{activity=")
                .append(
                    probe.maid.getBrain()
                        .getActivity())
                .append(",sitting=")
                .append(probe.maid.isSitting())
                .append(",riding=")
                .append(probe.maid.ridingEntity)
                .append(",schedule=")
                .append(
                    probe.maid.getSchedule()
                        .getActivityAt(world.getWorldTime()))
                .append(",worldTime=")
                .append(world.getWorldTime())
                .append(",ticks=")
                .append(probe.maid.ticksExisted)
                .append(",health=")
                .append(probe.maid.getHealth())
                .append(",dead=")
                .append(probe.maid.isDead)
                .append(",pos=")
                .append(probe.maid.posX)
                .append(',')
                .append(probe.maid.posY)
                .append(',')
                .append(probe.maid.posZ)
                .append(",alive=")
                .append(probe.maid.isEntityAlive())
                .append('}');
        }
        return status.toString();
    }

    private Probe findProbe(EntityMaid maid) {
        for (Probe probe : probes) if (probe.maid == maid) return probe;
        return null;
    }

    private final class RangeEdible implements IMaidEdibleBlock {

        @Override
        public boolean shouldMoveTo(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            Probe probe = findProbe(maid);
            return probe != null && x == probe.targetX && y == Y && z == Z && block == Blocks.melon_block;
        }

        @Override
        public int getFavorabilityPoints(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            return 2;
        }

        @Override
        public boolean consume(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
            Probe probe = findProbe(maid);
            require(probe != null, "range callback belongs to a real probe maid");
            probe.consumeCalls++;
            boolean consumed = world.setBlockToAir(x, y, z);
            record(probe.name + " CALLBACK consumed=" + consumed + " tick=" + elapsed());
            return consumed;
        }
    }

    private static final class Probe {

        private final String name;
        private final EntityMaid maid;
        private final EntityAIMaidEdible goal;
        private final int targetX;
        private final double expectedDistanceSquared;
        private int consumeCalls;

        private Probe(String name, EntityMaid maid, EntityAIMaidEdible goal, int targetX,
            double expectedDistanceSquared) {
            this.name = name;
            this.maid = maid;
            this.goal = goal;
            this.targetX = targetX;
            this.expectedDistanceSquared = expectedDistanceSquared;
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
