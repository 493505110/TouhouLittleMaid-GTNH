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
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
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

/** MIT. Real-world regression for edible-block reachability before direct interaction. */
@Mod(
    modid = "tlm_edible_reachability_smoke",
    name = "Maid edible reachability smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidEdibleReachabilitySmoke {

    private static final int START_TICK = 40;
    private static final int SETTLE_TICKS = 25;
    private static final int TIMEOUT_TICKS = 50;
    private static final int CHECK_INTERVAL = 45 * 20;
    private static final int X = 60;
    private static final int Y = 80;
    private static final int Z = 24;
    private static final int NEAR_TARGET_X = X + 2;
    private static final int FAR_TARGET_X = X + 4;

    private final List<String> observations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> chunkTickets = new ArrayList<ForgeChunkManager.Ticket>();
    private final ReachableEdible edible = new ReachableEdible();
    private WorldServer world;
    private EntityMaid maid;
    private EntityAIMaidEdible goal;
    private int serverTicks;
    private int scenarioTicks;
    private boolean started;
    private boolean actionStarted;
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
        GeneralConfig.maidWorkRange = 18;
        forceSearchChunks();
        buildEnclosure();

        maid = new EntityMaid(world);
        maid.setPosition(X + 0.65D, Y, Z + 0.5D);
        maid.setTamed(true);
        maid.setFavorability(64);
        maid.setSchedule(MaidSchedule.DAY);
        maid.setPickupEnabled(false);
        maid.setSitting(true);
        maid.setSchedulePoint("work", X, Y, Z);
        maid.setSchedulePoint("idle", X, Y, Z);
        maid.setSchedulePoint("rest", X, Y, Z);
        maid.setScheduleDimension(world.provider.dimensionId);
        maid.setScheduleConfigured(true);
        maid.setHomeMode(true);
        maid.getRNG()
            .setSeed(Long.getLong("tlm.edible.reachability.seed", 0L));
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            if (entry.action instanceof EntityAIMaidAmbient) maid.tasks.removeTask(entry.action);
        }
        require(maid.setTask(TaskIdle.ID), "maid selects quiet idle task");
        maid.forceSpawn = true;
        require(world.spawnEntityInWorld(maid), "spawn real home-mode maid inside stone enclosure");
        goal = findRegisteredGoal();
        maid.tasks.removeTask(goal);
        require(
            world.setBlock(NEAR_TARGET_X, Y, Z, Blocks.melon_block),
            "place nearby edible outside sealed enclosure");
        started = true;
        record("START seed=" + Long.getLong("tlm.edible.reachability.seed", 0L) + " nativeWorld=true");
    }

    private void forceSearchChunks() {
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        // Cover the upstream 64-block path range plus Hodgepodge's 16-block cache margin.
        for (int chunkX = -2; chunkX <= 9; chunkX++) {
            for (int chunkZ = -4; chunkZ <= 6; chunkZ++) {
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

    private void buildEnclosure() {
        for (int blockX = X - 12; blockX <= X + 14; blockX++) {
            for (int blockZ = Z - 6; blockZ <= Z + 6; blockZ++) {
                world.setBlock(blockX, Y - 1, blockZ, Blocks.stone);
                for (int blockY = Y; blockY <= Y + 6; blockY++) world.setBlock(blockX, blockY, blockZ, Blocks.air);
            }
        }
        for (int blockX = X - 1; blockX <= X + 1; blockX++) {
            for (int blockZ = Z - 1; blockZ <= Z + 1; blockZ++) {
                for (int blockY = Y; blockY <= Y + 2; blockY++) {
                    if (blockX != X || blockZ != Z || blockY == Y + 2) {
                        world.setBlock(blockX, blockY, blockZ, Blocks.stone);
                    }
                }
            }
        }
    }

    private EntityAIMaidEdible findRegisteredGoal() {
        EntityAIMaidEdible found = null;
        for (EntityAITasks.EntityAITaskEntry entry : maid.tasks.taskEntries) {
            if (entry.action instanceof EntityAIMaidEdible) {
                require(found == null, "exactly one registered edible goal");
                found = (EntityAIMaidEdible) entry.action;
            }
        }
        require(found != null, "find registered production edible goal");
        return found;
    }

    private void startAction() {
        require(maid.isHomeMode() && maid.hasHome(), "maid retains native home restriction");
        require(maid.onGround, "maid settles on the stone floor");
        require(
            maid.getBrain()
                .getActivity() == MaidActivity.RIDE_WORK,
            "maid prepares in seated WORK");
        require(
            world.getCollidingBoundingBoxes(maid, maid.boundingBox)
                .isEmpty(),
            "maid fits in the one-block enclosure");
        require(
            Math.abs(distanceSquared(NEAR_TARGET_X, Y) - 3.6725D) < 0.000001D,
            "sealed food lies inside two-block interaction range");
        maid.getBrain()
            .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
        maid.setSitting(false);
        actionStarted = true;
        record("ACTION_START actualEntity=true homeMode=true nearDistanceSquared=" + distanceSquared(NEAR_TARGET_X, Y));
    }

    private void exerciseReachability() {
        require(
            maid.getBrain()
                .getActivity() == MaidActivity.WORK,
            "unseated maid enters production WORK");
        edible.expect(NEAR_TARGET_X, Y);
        require(!goal.shouldExecute(), "sealed nearby food is rejected despite interaction distance");
        require(edible.matched, "sealed food reaches the edible predicate before reachability rejection");
        require(
            edible.consumeCalls == 0 && world.getBlock(NEAR_TARGET_X, Y, Z) == Blocks.melon_block,
            "sealed rejection neither consumes nor removes food");
        require(
            !goal.continueExecuting() && maid.getNavigator()
                .noPath(),
            "sealed rejection leaves no selected goal or navigation route");
        record(
            "SEALED_NEAR_TARGET PASS selected=false consumed=0 distanceSquared=" + distanceSquared(NEAR_TARGET_X, Y));

        require(world.setBlock(NEAR_TARGET_X, Y - 1, Z, Blocks.melon_block), "place earlier unreachable candidate");
        require(world.setBlock(X, Y + 1, Z, Blocks.melon_block), "place later candidate around the starting cell");
        clearSearchCooldown();
        edible.expect(X, Y + 1);
        edible.competing = true;
        require(goal.shouldExecute(), "later candidate reuses visited cells after the first candidate exhausts BFS");
        require(
            edible.earlierMatched && edible.matched,
            "search inspects the earlier unreachable candidate before selecting the later one");
        goal.startExecuting();
        goal.updateTask();
        require(edible.consumeCalls == 1 && world.isAirBlock(X, Y + 1, Z), "later reachable candidate is consumed");
        require(
            world.getBlock(NEAR_TARGET_X, Y - 1, Z) == Blocks.melon_block,
            "earlier unreachable candidate is retained");
        require(world.setBlock(NEAR_TARGET_X, Y - 1, Z, Blocks.stone), "restore the outside floor");
        record("EXHAUSTED_MAP_LATER_CANDIDATE PASS earlierRejected=true laterConsumed=true");

        require(world.setBlockToAir(X + 1, Y, Z), "open lower eastern wall");
        require(world.setBlockToAir(X + 1, Y + 1, Z), "open upper eastern wall");
        clearSearchCooldown();
        edible.expect(NEAR_TARGET_X, Y);
        require(goal.shouldExecute(), "opening the enclosure makes the same food selectable");
        require(edible.matched, "opened target reaches the production edible predicate");
        goal.startExecuting();
        require(
            maid.getNavigator()
                .noPath(),
            "reachable nearby target uses immediate interaction");
        goal.updateTask();
        require(edible.consumeCalls == 2, "opened nearby target consumes exactly once");
        require(world.isAirBlock(NEAR_TARGET_X, Y, Z), "successful callback removes the opened nearby target");
        require(!goal.continueExecuting(), "successful nearby use clears the selected goal");
        record("OPENED_NEAR_TARGET PASS selected=true consumed=1 distanceSquared=" + distanceSquared(NEAR_TARGET_X, Y));

        require(world.setBlock(FAR_TARGET_X, Y + 1, Z, Blocks.melon_block), "place farther food above walkable ground");
        require(distanceSquared(FAR_TARGET_X, Y + 1) > 4.0D, "far elevated food requires walking");
        clearSearchCooldown();
        edible.expect(FAR_TARGET_X, Y + 1);
        require(goal.shouldExecute(), "far elevated food is reachable through an adjacent ground-level position");
        require(edible.matched, "far elevated food reaches the production predicate");
        goal.startExecuting();
        require(
            !maid.getNavigator()
                .noPath(),
            "far elevated target starts native navigation");
        PathEntity route = maid.getNavigator()
            .getPath();
        require(route != null && route.getFinalPathPoint() != null, "far target has a native route endpoint");
        PathPoint end = route.getFinalPathPoint();
        require(
            Math.abs(end.xCoord - FAR_TARGET_X) <= 1 && Math.abs(end.yCoord - (Y + 1)) <= 1
                && Math.abs(end.zCoord - Z) <= 1,
            "far route reaches the edible target's surrounding blocks");
        goal.updateTask();
        require(
            edible.consumeCalls == 2 && world.getBlock(FAR_TARGET_X, Y + 1, Z) == Blocks.melon_block,
            "far target waits for arrival before consumption");
        require(goal.continueExecuting(), "far reachable target retains its navigation goal");
        record(
            "FAR_ELEVATED_TARGET PASS selected=true consumed=0 routeEnd=" + end.xCoord
                + ","
                + end.yCoord
                + ","
                + end.zCoord);
        record("WORLD_PASS nativeWorld=true productionGoal=true reachabilityCases=4");
        finish(null);
    }

    private double distanceSquared(int targetX, int targetY) {
        return maid.getDistanceSq(targetX + 0.5D, targetY + 0.5D, Z + 0.5D);
    }

    private void clearSearchCooldown() {
        for (int tick = 0; tick <= CHECK_INTERVAL * 2; tick++) goal.tickSearchCooldown();
    }

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_EDIBLE_REACHABILITY " + line);
    }

    private void finish(Throwable failure) {
        if (done) return;
        done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL tick=" + scenarioTicks + " " + failure);
        }
        try {
            if (maid != null) maid.setDead();
            for (ForgeChunkManager.Ticket ticket : chunkTickets) ForgeChunkManager.releaseTicket(ticket);
            if (failure == null) record("PASS actualWorld=true productionGoal=true reachabilityCases=4");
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
                if (scenarioTicks >= SETTLE_TICKS) startAction();
                return;
            }
            if (maid.getBrain()
                .getActivity() == MaidActivity.WORK) {
                exerciseReachability();
                return;
            }
            require(scenarioTicks < TIMEOUT_TICKS, "maid enters WORK before reachability probe timeout");
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private final class ReachableEdible implements IMaidEdibleBlock {

        private int targetX;
        private int targetY;
        private int consumeCalls;
        private boolean matched;
        private boolean competing;
        private boolean earlierMatched;

        private void expect(int targetX, int targetY) {
            this.targetX = targetX;
            this.targetY = targetY;
            this.matched = false;
            this.competing = false;
            this.earlierMatched = false;
        }

        @Override
        public boolean shouldMoveTo(EntityMaid candidate, int x, int y, int z, Block block, int metadata) {
            if (this.competing && candidate == maid
                && x == NEAR_TARGET_X
                && y == Y - 1
                && z == Z
                && block == Blocks.melon_block) {
                require(!this.matched, "earlier unreachable candidate is checked first");
                this.earlierMatched = true;
                return true;
            }
            if (candidate == maid && x == this.targetX && y == this.targetY && z == Z && block == Blocks.melon_block) {
                this.matched = true;
                return true;
            }
            return false;
        }

        @Override
        public int getFavorabilityPoints(EntityMaid candidate, int x, int y, int z, Block block, int metadata) {
            return 1;
        }

        @Override
        public boolean consume(EntityMaid candidate, int x, int y, int z, Block block, int metadata) {
            require(
                candidate == maid && x == this.targetX && y == this.targetY && z == Z,
                "consume selected fixture target");
            require(block == Blocks.melon_block, "consume real edible block");
            this.consumeCalls++;
            return world.setBlockToAir(x, y, z);
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
