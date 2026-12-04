package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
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

/** MIT. Follow-range and cumulative-distance regression through the real underwater navigator. */
@Mod(
    modid = "tlm_swim_range_smoke",
    name = "Maid swim range smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSwimRangeSmoke {

    private static final int START_TICK = 40;
    private static final int TIMEOUT_TICKS = 600;
    private static final int X = 24;
    private static final int Y = 80;
    private static final int Z = 24;

    private final List<String> observations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private int serverTicks;
    private int scenarioTicks;
    private int probes;
    private int startEntityTick;
    private long startWorldTick;
    private int partialArrivalTick = -1;
    private boolean continuedAfterPartial;
    private boolean started;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (loadedTickets, loadedWorld) -> {
                for (ForgeChunkManager.Ticket ticket : loadedTickets) ForgeChunkManager.releaseTicket(ticket);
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
        buildStraightTunnel();
        maid = newProbe(X, Z);
        PathEntity path = route(maid, X + 40, Z);
        record(
            "BASELINE_DIAGNOSTIC range=" + maid.getNavigator()
                .getPathSearchRange() + " path=" + describe(path));
        // Test behavior before the attribute itself, preserving the old fixed-sixteen failure.
        requireFullSwim(path, X + 40, Z, "XYZ route reaches forty blocks through the submerged tunnel");
        pass("XYZ_FORTY_BLOCK_ROUTE", "steps=" + path.getCurrentPathLength());

        EntityCow target = new EntityCow(world);
        target.setPosition(X + 40.5D, Y, Z + 0.5D);
        maid.getNavigator()
            .clearPathEntity();
        path = maid.getNavigator()
            .getPathToEntityLiving(target);
        requireFullSwim(path, X + 40, Z, "entity route reaches forty blocks through the submerged tunnel");
        pass("ENTITY_FORTY_BLOCK_ROUTE", "steps=" + path.getCurrentPathLength());

        requireFullSwim(route(maid, X + 63, Z), X + 63, Z, "default sixty-three-block route fits cumulative range");
        pass("DEFAULT_INSIDE_BOUNDARY", "range=64 distance=63");
        requireNotFullSwim(route(maid, X + 64, Z), X + 64, Z, "default sixty-four-block boundary is strict");
        pass("DEFAULT_STRICT_BOUNDARY", "range=64 distance=64");

        maid.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(16.0D);
        requireFullSwim(route(maid, X + 15, Z), X + 15, Z, "custom base changes the next underwater request");
        pass("CUSTOM_BASE_INSIDE", "range=16 distance=15");
        requireNotFullSwim(route(maid, X + 16, Z), X + 16, Z, "custom base keeps the strict boundary");
        pass("CUSTOM_BASE_BOUNDARY", "range=16 distance=16");
        AttributeModifier modifier = new AttributeModifier(
            new UUID(0L, 2L),
            "swim range persistent modifier",
            16.0D,
            0);
        maid.getEntityAttribute(SharedMonsterAttributes.followRange)
            .applyModifier(modifier);
        require(
            maid.getNavigator()
                .getPathSearchRange() == 32.0F,
            "navigator sees the effective modified range");
        requireFullSwim(route(maid, X + 31, Z), X + 31, Z, "modifier expands ordinary underwater range");
        pass("MODIFIED_RANGE_INSIDE", "base=16 modifier=16 distance=31");
        requireNotFullSwim(route(maid, X + 32, Z), X + 32, Z, "modified range keeps the strict boundary");
        pass("MODIFIED_RANGE_BOUNDARY", "effective=32 distance=32");
        maid.getEntityAttribute(SharedMonsterAttributes.followRange)
            .removeModifier(modifier);
        maid.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(64.0D);

        testCumulativeDetour();
        testDiagonalDistance();
        testPartialRoutes();
        startMovement();
    }

    private void forceSearchChunks() {
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        // Include the complete 64+16 native fallback cache around every starting position.
        for (int chunkX = -4; chunkX <= 10; chunkX++) {
            for (int chunkZ = -4; chunkZ <= 10; chunkZ++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate navigation-cache chunk ticket");
                    tickets.add(ticket);
                    held = 0;
                }
                world.theChunkProviderServer.loadChunk(chunkX, chunkZ);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(chunkX, chunkZ));
                held++;
            }
        }
    }

    private void buildStraightTunnel() {
        fillBox(X - 1, X + 66, Z - 1, Z + 1);
        for (int x = X; x <= X + 65; x++) carveCell(x, Z);
    }

    private void testCumulativeDetour() {
        int z = 48;
        fillBox(X - 1, X + 21, z - 1, z + 5);
        for (int x = X; x <= X + 20; x++) {
            carveCell(x, z);
            carveCell(x, z + 4);
        }
        for (int cellZ = z; cellZ <= z + 4; cellZ++) carveCell(X + 20, cellZ);
        EntityMaid probe = newProbe(X, z);
        PathEntity complete = route(probe, X, z + 4);
        requireFullSwim(complete, X, z + 4, "detour is reachable with default range");
        double distance = routeDistance(complete, X, Y, z);
        require(distance > 32.0D && distance < 64.0D, "detour length straddles custom and default ranges");
        pass("LONG_DETOUR_DEFAULT", "endpointDistance=4 walkedDistance=" + distance);
        probe.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(32.0D);
        requireNotFullSwim(route(probe, X, z + 4), X, z + 4, "short displacement does not bypass cumulative range");
        pass("LONG_DETOUR_CUMULATIVE_LIMIT", "range=32 walkedDistance=" + distance);
    }

    private void testDiagonalDistance() {
        int z = 68;
        fillBox(X - 1, X + 5, z - 1, z + 5);
        for (int x = X; x <= X + 4; x++) {
            for (int cellZ = z; cellZ <= z + 4; cellZ++) carveCell(x, cellZ);
        }
        EntityMaid probe = newProbe(X, z);
        probe.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(4.0D);
        PathEntity shortPath = route(probe, X + 2, z + 2);
        requireFullSwim(shortPath, X + 2, z + 2, "two diagonals fit the custom range");
        require(shortPath.getCurrentPathLength() == 2, "short diagonal route keeps diagonal neighbors");
        pass("DIAGONAL_INSIDE", "range=4 walkedDistance=" + routeDistance(shortPath, X, Y, z));
        requireNotFullSwim(
            route(probe, X + 3, z + 3),
            X + 3,
            z + 3,
            "three diagonal steps exceed Euclidean range four");
        pass("DIAGONAL_EUCLIDEAN_LIMIT", "range=4 steps=3 walkedDistance=" + 3.0D * Math.sqrt(2.0D));
    }

    private void testPartialRoutes() {
        setTunnelBarrier(true);
        PathEntity partial = route(maid, X + 40, Z);
        record("PARTIAL_BASELINE_DIAGNOSTIC requested=" + (X + 40) + " path=" + describe(partial));
        requireFullSwim(partial, X + 9, Z, "blocked XYZ request returns the closest water route");
        require(partial.getCurrentPathLength() == 9, "partial route stops immediately before the sealed barrier");
        require(!canReach(partial), "blocked partial route records an unreached requested target");
        pass("PARTIAL_XYZ_ROUTE", "requested=" + (X + 40) + " end=" + (X + 9) + " steps=9");

        EntityCow target = new EntityCow(world);
        target.setPosition(X + 40.5D, Y, Z + 0.5D);
        maid.getNavigator()
            .clearPathEntity();
        PathEntity entityPartial = maid.getNavigator()
            .getPathToEntityLiving(target);
        requireFullSwim(entityPartial, X + 9, Z, "blocked entity request keeps its closest water route");
        pass("PARTIAL_ENTITY_ROUTE", "requested=" + (X + 40) + " end=" + (X + 9));

        require(
            maid.getNavigator()
                .setPath(partial, 1.0D),
            "install active partial route");
        require(
            maid.getNavigator()
                .getPathToXYZ(X + 40.5D, Y, Z + 0.5D) == partial,
            "same original request reuses the active partial route");
        pass("PARTIAL_ORIGINAL_TARGET_CACHE", "sameObject=true");
        PathEntity endpointRequest = maid.getNavigator()
            .getPathToXYZ(X + 9.5D, Y, Z + 0.5D);
        require(endpointRequest != partial, "requesting the partial endpoint is a different target");
        requireFullSwim(endpointRequest, X + 9, Z, "endpoint request gets its own complete route");
        require(canReach(endpointRequest), "requesting the endpoint independently records a reached target");
        require(!partial.isSamePath(endpointRequest), "equal nodes retain distinct requested targets and reach status");
        require(
            maid.getNavigator()
                .setPath(endpointRequest, 1.0D)
                && maid.getNavigator()
                    .getPath() == endpointRequest,
            "setPath installs the distinct endpoint request even when its nodes match");
        pass("PARTIAL_ENDPOINT_TARGET_IDENTITY", "sameNodes=true distinctRequest=true");

        require(
            maid.getNavigator()
                .setPath(partial, 1.0D),
            "restore original active partial route");
        partial.setCurrentPathIndex(partial.getCurrentPathLength());
        setTunnelBarrier(false);
        PathEntity reopened = maid.getNavigator()
            .getPathToXYZ(X + 40.5D, Y, Z + 0.5D);
        require(reopened != partial, "finished partial route is not cached after opening the barrier");
        requireFullSwim(reopened, X + 40, Z, "fresh search reaches the original target after opening the barrier");
        require(canReach(reopened), "opened target is reached by the fresh search");
        pass("FINISHED_PARTIAL_REOPENS", "freshObject=true complete=true");
        maid.getNavigator()
            .clearPathEntity();
        testStartOnlyPartial();
        testLandPathKeepsDestination();
        testPartialStrictTie();
        testGeneratedTargetAtVisitLimit();
        testEdibleRejectsPartial();
    }

    private void testStartOnlyPartial() {
        int z = 90;
        fillBox(X - 1, X + 1, z - 1, z + 1);
        carveCell(X, z);
        EntityMaid probe = newProbe(X, z);
        PathEntity first = route(probe, X + 5, z);
        requireFullSwim(first, X, z, "sealed single-cell room returns the starting node");
        require(first.getCurrentPathLength() == 1, "start-only partial route has one node");
        require(!canReach(first), "start-only route does not mark its unreachable request as reached");
        require(
            first.getVectorFromIndex(probe, 0)
                .squareDistanceTo(probe.posX, probe.boundingBox.minY, probe.posZ) == 0.0D,
            "start-only route retains the current entity position");
        require(
            probe.getNavigator()
                .setPath(first, 1.0D),
            "install start-only partial route");
        require(
            probe.getNavigator()
                .getPathToXYZ(X + 5.5D, Y, z + 0.5D) == first,
            "start-only active route is cached for its original request");
        pass("START_ONLY_PARTIAL", "nodes=1 currentPosition=true sameRequestCached=true");

        PathEntity second = probe.getNavigator()
            .getPathToXYZ(X + 6.5D, Y, z + 0.5D);
        requireFullSwim(second, X, z, "second unreachable target also returns the starting node");
        require(second != first && !first.isSamePath(second), "same start-only nodes do not merge distinct targets");
        require(
            probe.getNavigator()
                .setPath(second, 1.0D)
                && probe.getNavigator()
                    .getPath() == second,
            "setPath installs the second start-only request");
        pass("START_ONLY_TARGET_IDENTITY", "sameNode=true distinctRequests=true");
        double beforeX = probe.posX;
        double beforeY = probe.posY;
        double beforeZ = probe.posZ;
        probe.getNavigator()
            .onUpdateNavigation();
        require(
            second.isFinished() && probe.getNavigator()
                .noPath() && probe.posX == beforeX && probe.posY == beforeY && probe.posZ == beforeZ,
            "one navigation update finishes the start-only path without moving the entity");
        pass("START_ONLY_IMMEDIATE_FINISH", "finished=true displacement=0");
        PathEntity current = route(probe, X, z);
        requireFullSwim(current, X, z, "current-position request returns its own start node");
        require(current.getCurrentPathLength() == 1 && canReach(current), "current-position target is reached");
        pass("CURRENT_POSITION_REACHED", "nodes=1 reached=true");
    }

    private void testPartialStrictTie() {
        int z = 100;
        fillBox(X - 1, X + 3, z - 1, z + 3);
        carveCell(X, z);
        carveCell(X, z + 1);
        carveCell(X + 1, z);
        EntityMaid probe = newProbe(X, z);
        PathEntity tied = route(probe, X + 2, z + 2);
        requireFullSwim(tied, X, z + 1, "strict closest-node tie keeps the first generated south neighbor");
        require(!canReach(tied), "tied closest node does not reach the isolated target");
        pass("PARTIAL_STRICT_HEURISTIC_TIE", "equalDistance=sqrt5 firstGenerated=south");
    }

    private void testGeneratedTargetAtVisitLimit() {
        int[] rows = { 104, 106, 108, 110, 112, 114, 116, 119 };
        int farX = 150;
        fillBox(X - 1, farX + 1, rows[0] - 1, rows[rows.length - 1] + 1);
        for (int row = 0; row < rows.length; row++) {
            for (int x = X; x <= farX; x++) carveCell(x, rows[row]);
            if (row + 1 < rows.length) {
                int turnX = row % 2 == 0 ? farX : X;
                for (int z = rows[row]; z <= rows[row + 1]; z++) carveCell(turnX, z);
            }
        }
        EntityMaid probe = newProbe(X, rows[0]);
        probe.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(1024.0D);
        PathEntity generated = route(probe, X, rows[rows.length - 1]);
        requireFullSwim(generated, X, rows[rows.length - 1], "last generated node remains the best partial endpoint");
        require(generated.getCurrentPathLength() == 1023, "single-lane snake reaches its goal after 1023 edges");
        require(!canReach(generated), "generated but unpopped goal remains unreached when 1023-pop budget expires");
        pass("GENERATED_TARGET_AT_VISIT_LIMIT", "steps=1023 endpointEqualsGoal=true reached=false");
    }

    private void testEdibleRejectsPartial() {
        final int z = 80;
        final int foodX = X + 4;
        fillBox(X - 1, X + 5, z - 1, z + 1);
        for (int x = X; x <= foodX; x++) carveCell(x, z);
        for (int y = Y; y <= Y + 1; y++) world.setBlock(X + 2, y, z, Blocks.stone);
        world.setBlock(foodX, Y, z, Blocks.melon_block);
        final EntityMaid probe = newProbe(X, z);
        probe.setTamed(true);
        probe.setFavorability(64);
        probe.setSchedule(MaidSchedule.ALL);
        probe.setSchedulePoint("work", X, Y, z);
        probe.setSchedulePoint("idle", X, Y, z);
        probe.setSchedulePoint("rest", X, Y, z);
        probe.setScheduleDimension(world.provider.dimensionId);
        probe.setScheduleConfigured(true);
        probe.setHomeMode(true);
        require(probe.isHomeMode() && probe.hasHome(), "edible partial probe keeps a home containing the food");
        require(probe.setTask(TaskIdle.ID), "edible partial probe uses the production idle task");
        probe.getBrain()
            .tick();
        require(
            probe.getBrain()
                .getActivity() == MaidActivity.WORK,
            "edible partial probe enters the production WORK activity");
        probe.getBrain()
            .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
        final int[] calls = new int[2];
        MaidEdibleBlockManager.register(new IMaidEdibleBlock() {

            @Override
            public boolean shouldMoveTo(EntityMaid candidate, int x, int y, int blockZ, Block block, int metadata) {
                boolean matches = candidate == probe && x == foodX
                    && y == Y
                    && blockZ == z
                    && block == Blocks.melon_block;
                if (matches) calls[0]++;
                return matches;
            }

            @Override
            public int getFavorabilityPoints(EntityMaid candidate, int x, int y, int blockZ, Block block,
                int metadata) {
                return 1;
            }

            @Override
            public boolean consume(EntityMaid candidate, int x, int y, int blockZ, Block block, int metadata) {
                calls[1]++;
                return world.setBlockToAir(x, y, blockZ);
            }
        });
        PathEntity partial = route(probe, foodX, z);
        requireFullSwim(partial, X + 1, z, "food beyond the wall produces a partial water route three blocks short");
        require(!canReach(partial), "wall-hidden food route is not reached");
        EntityAIMaidEdible goal = null;
        for (EntityAITasks.EntityAITaskEntry entry : probe.tasks.taskEntries) {
            if (entry.action instanceof EntityAIMaidEdible) {
                require(goal == null, "exactly one registered production edible goal");
                goal = (EntityAIMaidEdible) entry.action;
            }
        }
        require(goal != null, "find the real registered edible goal for the underwater probe");
        int favorability = probe.getFavorability();
        probe.forceSpawn = true;
        require(world.spawnEntityInWorld(probe), "spawn the real submerged edible probe");
        try {
            require(
                !goal.shouldExecute(),
                "water edible filtering rejects a partial tail outside its target neighborhood");
            require(calls[0] > 0, "food four blocks away is scanned before partial-route rejection");
            require(
                calls[1] == 0 && world.getBlock(foodX, Y, z) == Blocks.melon_block
                    && probe.getFavorability() == favorability,
                "rejected partial route neither consumes the food nor grants a reward");
            require(
                !goal.continueExecuting() && probe.getNavigator()
                    .noPath(),
                "rejection leaves no selected goal or navigation");
            pass("EDIBLE_REJECTS_PARTIAL_TAIL", "foodDistance=4 partialTailDifference=3 consumed=0 reward=0");
        } finally {
            probe.setDead();
        }
    }

    private void testLandPathKeepsDestination() {
        setTunnelBarrier(true);
        EntityMaid probe = newProbe(X, Z);
        requireFullSwim(route(probe, X + 40, Z), X + 9, Z, "land-path probe can only produce a partial water route");
        PathPoint[] points = new PathPoint[7];
        for (int index = 0; index < 6; index++) points[index] = new PathPoint(X + index + 1, Y, Z);
        points[6] = new PathPoint(X + 40, Y, Z);
        PathEntity landPath = new PathEntity(points);
        require(
            probe.getNavigator()
                .setPath(landPath, 1.0D),
            "install pre-existing vanilla route with water lookahead");
        probe.getNavigator()
            .onUpdateNavigation();
        require(
            probe.getNavigator()
                .getPath() == landPath && landPath.getFinalPathPoint().xCoord == X + 40,
            "automatic swim conversion does not replace a land destination with a partial route");
        pass("LAND_ROUTE_DESTINATION_PRESERVED", "waterLookahead=6 partialEnd=" + (X + 9) + " originalEnd=" + (X + 40));
        setTunnelBarrier(false);
    }

    private void setTunnelBarrier(boolean closed) {
        for (int y = Y; y <= Y + 1; y++) world.setBlock(X + 10, y, Z, closed ? Blocks.stone : Blocks.water);
    }

    private void fillBox(int minX, int maxX, int minZ, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = Y - 1; y <= Y + 2; y++) world.setBlock(x, y, z, Blocks.stone);
            }
        }
    }

    private void carveCell(int x, int z) {
        world.setBlock(x, Y, z, Blocks.water);
        world.setBlock(x, Y + 1, z, Blocks.water);
    }

    private EntityMaid newProbe(int x, int z) {
        EntityMaid probe = new EntityMaid(world);
        probe.setPosition(x + 0.5D, Y, z + 0.5D);
        probe.setHomeMode(false);
        require(probe.handleWaterMovement() && probe.isInWater(), "probe starts in the loaded water tunnel");
        require(probe.isInsideOfMaterial(Material.water), "probe eyes start submerged beneath the solid roof");
        return probe;
    }

    private PathEntity route(EntityMaid probe, int x, int z) {
        // Upstream may reuse an active route; force every range assertion to request a fresh search.
        probe.getNavigator()
            .clearPathEntity();
        return probe.getNavigator()
            .getPathToXYZ(x + 0.5D, Y, z + 0.5D);
    }

    private void startMovement() {
        require(maid.setTask(TaskIdle.ID), "select a quiet task for the actual navigator run");
        // Isolate navigation from movement goals while retaining native EntityLiving navigation ticks.
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            maid.tasks.removeTask(entry.action);
        }
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.targetTasks.taskEntries)) {
            maid.targetTasks.removeTask(entry.action);
        }
        maid.addPotionEffect(new PotionEffect(Potion.waterBreathing.id, 2400));
        maid.setPickupEnabled(false);
        maid.forceSpawn = true;
        maid.getRNG()
            .setSeed(Long.getLong("tlm.swim.range.seed", 0L));
        require(world.spawnEntityInWorld(maid), "spawn actual underwater maid");
        setTunnelBarrier(true);
        require(
            maid.getNavigator()
                .tryMoveToXYZ(X + 40.5D, Y, Z + 0.5D, 1.0D),
            "install partial swimming route for the forty-block request");
        requireFullSwim(
            maid.getNavigator()
                .getPath(),
            X + 9,
            Z,
            "actual movement starts with a partial SwimPath before the barrier");
        startEntityTick = maid.ticksExisted;
        startWorldTick = world.getTotalWorldTime();
        started = true;
        record("MOVEMENT_START nativeWorld=true nativeNavigation=true requestedDistance=40 partialDistance=9");
    }

    private void checkMovement() {
        require(
            maid.isEntityAlive() && maid.getHealth() == maid.getMaxHealth(),
            "real swimmer remains alive and unharmed");
        require(maid.isInsideOfMaterial(Material.water), "real swimmer stays submerged in the covered tunnel");
        if (maid.getNavigator()
            .noPath()) {
            if (!continuedAfterPartial) {
                require(
                    maid.getDistanceSq(X + 9.5D, Y, Z + 0.5D) < 0.10D,
                    "native navigation stops at the actual partial destination");
                if (partialArrivalTick < 0) {
                    partialArrivalTick = scenarioTicks;
                    require(maid.posX - (X + 0.5D) > 8.7D, "real swimmer reaches the partial route endpoint");
                }
                if (scenarioTicks - partialArrivalTick < 5) return;
                require(
                    world.getTotalWorldTime() - startWorldTick == scenarioTicks
                        && maid.ticksExisted - startEntityTick == scenarioTicks,
                    "partial arrival and stopped waiting use actual world and entity ticks");
                pass("WORLD_PARTIAL_MOVEMENT", "arrivalTick=" + partialArrivalTick + " stoppedTicks=5 end=" + (X + 9));
                setTunnelBarrier(false);
                require(
                    maid.getNavigator()
                        .tryMoveToXYZ(X + 40.5D, Y, Z + 0.5D, 1.0D),
                    "opening the barrier installs a fresh route to the original target");
                requireFullSwim(
                    maid.getNavigator()
                        .getPath(),
                    X + 40,
                    Z,
                    "fresh real-world route reaches the original target");
                continuedAfterPartial = true;
                return;
            }
            require(
                maid.getDistanceSq(X + 40.5D, Y, Z + 0.5D) < 0.10D,
                "native navigation reaches the forty-block destination");
            require(maid.posX - (X + 0.5D) > 39.7D, "real entity moves the complete forty-block distance");
            require(
                world.getTotalWorldTime() - startWorldTick == scenarioTicks,
                "real world ticks advance during navigation");
            require(maid.ticksExisted - startEntityTick == scenarioTicks, "real entity ticks match the world ticks");
            pass("WORLD_FORTY_BLOCK_MOVEMENT", "ticks=" + scenarioTicks + " displacement=" + (maid.posX - X - 0.5D));
            record("WORLD_PASS nativeWorld=true nativeNavigation=true actualEntityTicks=true probes=" + probes);
            finish(null);
            return;
        }
        require(scenarioTicks < TIMEOUT_TICKS, "native forty-block swim finishes before timeout");
    }

    private static double routeDistance(PathEntity path, int startX, int startY, int startZ) {
        double distance = 0.0D;
        int x = startX;
        int y = startY;
        int z = startZ;
        for (int index = 0; index < path.getCurrentPathLength(); index++) {
            PathPoint point = path.getPathPointFromIndex(index);
            int dx = point.xCoord - x;
            int dy = point.yCoord - y;
            int dz = point.zCoord - z;
            distance += Math.sqrt(dx * dx + dy * dy + dz * dz);
            x = point.xCoord;
            y = point.yCoord;
            z = point.zCoord;
        }
        return distance;
    }

    private static boolean isFullSwim(PathEntity path, int x, int z) {
        if (path == null || !"SwimPath".equals(
            path.getClass()
                .getSimpleName()))
            return false;
        PathPoint end = path.getFinalPathPoint();
        return end != null && end.xCoord == x && end.yCoord == Y && end.zCoord == z;
    }

    private static boolean canReach(PathEntity path) {
        require(
            path != null && "SwimPath".equals(
                path.getClass()
                    .getSimpleName()),
            "reach-state probe uses SwimPath");
        try {
            Method method = path.getClass()
                .getDeclaredMethod("canReach");
            method.setAccessible(true);
            return Boolean.TRUE.equals(method.invoke(path));
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("read the real SwimPath reach state", failure);
        }
    }

    private static void requireFullSwim(PathEntity path, int x, int z, String label) {
        require(isFullSwim(path, x, z), label + "; got " + describe(path));
    }

    private static void requireNotFullSwim(PathEntity path, int x, int z, String label) {
        require(!isFullSwim(path, x, z), label + "; got " + describe(path));
    }

    private static String describe(PathEntity path) {
        if (path == null) return "null";
        PathPoint end = path.getFinalPathPoint();
        return path.getClass()
            .getSimpleName() + ":"
            + (end == null ? "empty" : end.xCoord + "," + end.yCoord + "," + end.zCoord);
    }

    private void pass(String name, String details) {
        probes++;
        record(name + " PASS " + details);
    }

    private void record(String line) {
        observations.add(line);
        System.out.println("MAID_SWIM_RANGE " + line);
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
            for (ForgeChunkManager.Ticket ticket : tickets) ForgeChunkManager.releaseTicket(ticket);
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
            checkMovement();
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
