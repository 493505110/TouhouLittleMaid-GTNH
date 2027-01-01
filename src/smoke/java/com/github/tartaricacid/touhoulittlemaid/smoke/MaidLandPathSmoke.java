package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidLandNodeEvaluatorProbe;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidPathFindingBFS;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Black-box land navigation, edible arrival-map, and natural movement regressions. */
@Mod(
    modid = "tlm_land_path_smoke",
    name = "Maid land path smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidLandPathSmoke {

    private static final int X = 24;
    private static final int Y = 80;
    private static final int Z = 24;
    private static final int TARGET_X = X + 8;
    private static final int HAZARD_X = X + 4;

    private final List<String> observations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private int ticks;
    private int probes;
    private int failures;
    private int movementTicks;
    private int startEntityTick;
    private long startWorldTick;
    private boolean moving;
    private boolean detourSeen;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        ForgeChunkManager.setForcedChunkLoadingCallback(
            this,
            (loaded, level) -> {
                for (ForgeChunkManager.Ticket ticket : loaded) ForgeChunkManager.releaseTicket(ticket);
            });
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            ticks++;
            if (moving) {
                movementTicks++;
                checkMovement();
                return;
            }
            if (ticks != 40) return;
            setup();
            probe("FLAT_REACHABLE", () -> checkRoutes(TARGET_X, Y, Z, true));
            probe("OPEN_DIAGONAL", this::openDiagonal);
            probe("FLOOR_RISE_LIMIT", this::floorRiseLimit);
            probe("WATER_FLOAT_FLOOR", this::waterFloatFloor);
            probe("AIRBORNE_START", this::airborneStart);
            probe("START_CENTER_CELL", this::startCenterCell);
            probe("START_CORNER_FALLBACK", this::startCornerFallback);
            probe("OPEN_START_CORNER_FALLBACK", this::openStartCornerFallback);
            probe("FLOATING_WATER_START", this::floatingWaterStart);
            probe("TYPED_SAFE_FALL", this::typedSafeFall);
            probe("FALL_CACHE_REAPPROACH", this::fallCacheReapproach);
            probe("FALL_NEGATIVE_TYPE", this::fallNegativeType);
            probe("TRAPDOOR_NODE", this::trapdoorNode);
            probe("RAIL_ENTRY_CONTEXT", this::railEntryContext);
            probe("FRACTIONAL_SUPPORT", this::fractionalSupport);
            probe("WATER_SOURCE_STEP", this::waterSourceStep);
            probe("DIAGONAL_STEP_COLUMN", this::diagonalStepColumn);
            probe("SPECIAL_SOURCE_SWEEP", this::specialSourceSweep);
            probe("MULTI_LEVEL_STEP", this::multiLevelStep);
            probe("STEP_RECURSION_TYPE", this::stepRecursionType);
            probe("ONE_SIDE_BLOCKED", this::oneSideBlocked);
            probe("CORNER_CUT_BLOCKED", this::blockedCorner);
            probe("DIAGONAL_OPENABLE_DOOR", this::doorCorner);
            probe("RULE_AVOID_FLOOR", () -> ruleFloor(1, false));
            probe("RULE_SLOW_FLOOR", () -> ruleFloor(0, true));
            probe("RULE_HOT_FLOOR", () -> ruleFloor(3, true));
            probe("RULE_STICKY_STEP", this::stickyStep);
            probe("CLEAR_LAND_SHORTCUT", this::clearShortcut);
            probe("FIRE_ONLY_CORRIDOR_POSITIVE_COST", () -> hazardCorridor(Blocks.fire, true));
            probe("FIRE_SAFE_ROUTE", () -> safeRoute(Blocks.fire));
            probe("CACTUS_NEIGHBOR_SAFE_ROUTE", () -> safeRoute(Blocks.cactus));
            probe("LAVA_NEIGHBOR_SAFE_ROUTE", () -> safeRoute(Blocks.lava));
            probe("LAVA_NEGATIVE_TYPE", () -> hazardCorridor(Blocks.lava, false));
            probe("CACTUS_NEGATIVE_TYPE", () -> hazardCorridor(Blocks.cactus, false));
            probe("COCOA_NEGATIVE_TYPE", () -> hazardCorridor(Blocks.cocoa, false));
            probe("CLOSED_DOOR_DISABLED", () -> door(false, false, false));
            probe("CLOSED_DOOR_ENABLED", () -> door(false, true, true));
            probe("OPEN_DOOR_DISABLED", () -> door(true, false, true));
            probe("CLOSED_GATE_DISABLED", () -> gate(false, false, false));
            probe("CLOSED_GATE_ENABLED", () -> gate(false, true, true));
            probe("OPEN_GATE_DISABLED", () -> gate(true, false, true));
            probe("LADDER_DISABLED", () -> ladder(false));
            probe("LADDER_ENABLED", () -> ladder(true));
            probe("LADDER_ABOVE_ORIGIN_DISABLED", () -> ladderAboveOrigin(false));
            probe("LADDER_ABOVE_ORIGIN_ENABLED", () -> ladderAboveOrigin(true));
            probe("LOADED_CHUNK_EDGE", this::loadedEdge);
            if (failures > 0) {
                finish(new AssertionError(failures + " independent graph probes failed"));
            } else {
                startMovement();
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void setup() {
        world = MinecraftServer.getServer()
            .worldServerForDimension(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doFireTick", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(1000L);
        GeneralConfig.maidNonHomeRange = 16;
        ForgeChunkManager.Ticket ticket = null;
        int held = 24;
        // Also cover the legacy native navigator's range+16 cache while recording the failing baseline.
        for (int cx = -1; cx <= 3; cx++) {
            for (int cz = -1; cz <= 3; cz++) {
                if (held == 24) {
                    ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
                    require(ticket != null, "allocate graph fixture chunk ticket");
                    tickets.add(ticket);
                    held = 0;
                }
                world.theChunkProviderServer.loadChunk(cx, cz);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(cx, cz));
                held++;
            }
        }
    }

    private void probe(String name, Runnable action) {
        probes++;
        try {
            reset();
            action.run();
            record(name + " PASS");
        } catch (Throwable failure) {
            failures++;
            failure.printStackTrace();
            record(name + " FAIL " + failure);
        }
    }

    private void reset() {
        if (maid != null) maid.setDead();
        // Thick solid sides, floor, and roof forbid jumping or routing around the fixture.
        fill(X - 3, Y - 3, Z - 5, TARGET_X + 3, Y + 6, Z + 5, Blocks.stone);
        fill(X, Y, Z, TARGET_X, Y + 1, Z, Blocks.air);
        maid = createMaid(X, Y, Z);
    }

    private EntityMaid createMaid(int x, int y, int z) {
        EntityMaid result = new EntityMaid(world);
        result.setPosition(x + 0.5D, y, z + 0.5D);
        result.onGround = true;
        result.setOpenDoor(false);
        result.setOpenFenceGate(false);
        result.setActiveClimbing(false);
        result.setHomeMode(false);
        result.setPickupEnabled(false);
        require(result.setTask(TaskIdle.ID), "select real idle task for food search bounds");
        result.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(16.0D);
        result.getRNG()
            .setSeed(Long.getLong("tlm.land.path.seed", 0L));
        require(result.width == 0.6F && result.height == 1.8F, "retain standing collision dimensions");
        return result;
    }

    private void hazardCorridor(Block hazard, boolean expected) {
        world.setBlock(HAZARD_X, Y, Z, hazard, 0, 2);
        checkRoutes(TARGET_X, Y, Z, expected);
    }

    private PathEntity safeRoute(Block hazard) {
        fill(X, Y, Z - 3, TARGET_X, Y + 1, Z + 3, Blocks.air);
        world.setBlock(HAZARD_X, Y, Z, hazard, 0, 2);
        PathEntity xyz = checkRoutes(TARGET_X, Y, Z, true);
        requireSafeNodes(xyz);
        require(
            !directShortcut(maid, X + 0.5D, Y + 0.5D, Z + 0.5D, TARGET_X + 0.5D, Y + 0.5D, Z + 0.5D),
            "native path smoothing rejects the direct line through fire");
        EntityMaid target = createMaid(TARGET_X, Y, Z);
        requireSafeNodes(
            maid.getNavigator()
                .getPathToEntityLiving(target));
        // Positive cost affects ordinary path selection, never food BFS reachability.
        require(
            new MaidPathFindingBFS(maid).canPathReach(HAZARD_X, Y, Z - 1),
            "food BFS accepts positive-cost hazard neighbors");
        return xyz;
    }

    private void ruleFloor(int meta, boolean passable) {
        world.setBlock(HAZARD_X, Y - 1, Z, Blocks.wool, meta, 2);
        checkRoutes(TARGET_X, Y, Z, passable);
        fill(X - 1, Y, Z - 1, TARGET_X + 1, Y + 1, Z + 1, Blocks.air);
        require(
            !directShortcut(maid, X + 0.5D, Y + 0.5D, Z + 0.5D, TARGET_X + 0.5D, Y + 0.5D, Z + 0.5D),
            "configured risk prevents shortcut");
    }

    private void stickyStep() {
        fill(X, Y, Z, X + 1, Y + 3, Z, Blocks.air);
        world.setBlock(X + 1, Y, Z, Blocks.stone, 0, 2);
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint to = new PathPoint(X + 1, Y + 1, Z);
        require(MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to), "ordinary step");
        world.setBlock(X, Y - 1, Z, Blocks.wool, 2, 2);
        require(!MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to), "sticky floor prevents step");
    }

    private void clearShortcut() {
        // The native smoother checks a two-block-wide lead footprint around its center line.
        fill(X - 1, Y, Z - 1, TARGET_X + 1, Y + 1, Z + 1, Blocks.air);
        boolean nativeShortcut = directShortcut(
            maid,
            X + 0.5D,
            Y + 0.5D,
            Z + 0.5D,
            TARGET_X + 0.5D,
            Y + 0.5D,
            Z + 0.5D);
        require(nativeShortcut, "native path smoothing accepts a clear flat line");
    }

    private void openDiagonal() {
        fill(X, Y, Z, X + 1, Y + 1, Z + 1, Blocks.air);
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint to = new PathPoint(X + 1, Y, Z + 1);
        require(MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to), "open same-level diagonal is emitted");
        PathEntity path = checkRoutes(X + 1, Y, Z + 1, true);
        require(path.getCurrentPathLength() == 2, "weighted land path uses the direct diagonal edge");
    }

    private void floorRiseLimit() {
        fill(X, Y, Z, X + 1, Y + 2, Z, Blocks.air);
        world.setBlock(X + 1, Y, Z, Blocks.stone, 0, 2);
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint oneBlockUp = new PathPoint(X + 1, Y + 1, Z);
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, oneBlockUp),
            "a one-block floor rise stays within the modern 1.125 limit");
        world.setBlockToAir(X, Y - 1, Z);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, oneBlockUp),
            "a two-block actual floor rise is rejected even when the target cell is clear");
    }

    private void waterFloatFloor() {
        fill(X, Y, Z, X + 1, Y + 3, Z, Blocks.air);
        PathPoint from = new PathPoint(X, Y, Z);
        world.setBlock(X + 1, Y, Z, Blocks.water, 0, 2);
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, new PathPoint(X + 1, Y, Z)),
            "floating land navigation accepts same-level shallow water");
        world.setBlock(X + 1, Y, Z, Blocks.stone, 0, 2);
        world.setBlock(X + 1, Y + 1, Z, Blocks.water, 0, 2);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, new PathPoint(X + 1, Y + 1, Z)),
            "water surface height counts toward the modern floor-rise limit");
    }

    private void airborneStart() {
        fill(X, Y, Z, X + 2, Y + 3, Z, Blocks.air);
        maid.setPosition(X + 0.5D, Y + 2.0D, Z + 0.5D);
        maid.onGround = false;
        PathPoint start = MaidLandNodeEvaluatorProbe.start(maid);
        require(
            start.xCoord == X && start.yCoord == Y && start.zCoord == Z,
            "airborne evaluator start descends to the first supported standing cell");
        PathEntity path = checkRoutes(X + 1, Y, Z, true);
        PathPoint first = path.getPathPointFromIndex(0);
        require(
            first.xCoord == start.xCoord && first.yCoord == start.yCoord && first.zCoord == start.zCoord,
            "land A* begins at the evaluator's grounded airborne start");
    }

    private void startCenterCell() {
        maid.setPosition(X + 0.1D, Y, Z + 0.1D);
        maid.onGround = true;
        PathPoint start = MaidLandNodeEvaluatorProbe.start(maid);
        require(
            start.xCoord == X && start.yCoord == Y && start.zCoord == Z,
            "grounded start uses the maid center block instead of the bounding-box minimum");
        PathEntity path = checkRoutes(X + 1, Y, Z, true);
        PathPoint first = path.getPathPointFromIndex(0);
        require(first.xCoord == X && first.yCoord == Y && first.zCoord == Z, "A* preserves the centered start cell");
    }

    private void startCornerFallback() {
        fill(X - 1, Y, Z - 1, X + 2, Y + 1, Z + 2, Blocks.air);
        world.setBlock(X, Y, Z, Blocks.cactus, 0, 2);
        maid.setPosition(X + 0.1D, Y, Z + 0.1D);
        maid.onGround = true;
        PathPoint start = MaidLandNodeEvaluatorProbe.start(maid);
        require(
            start.xCoord == X - 1 && start.yCoord == Y && start.zCoord == Z - 1,
            "invalid center start falls back to the first valid bounding-box corner");
        PathEntity path = checkRoutes(X + 2, Y, Z, true);
        PathPoint first = path.getPathPointFromIndex(0);
        require(
            first.xCoord == start.xCoord && first.yCoord == start.yCoord && first.zCoord == start.zCoord,
            "A* uses the same valid corner start as the evaluator");
    }

    private void specialSourceSweep() {
        fill(X - 1, Y + 2, Z - 1, X + 2, Y + 2, Z + 1, Blocks.air);
        maid.setPosition(X + 0.4D, Y, Z + 0.5D);
        maid.setOpenDoor(false);
        world.setBlock(X, Y, Z, Blocks.wooden_door, 2, 2);
        world.setBlock(X, Y + 1, Z, Blocks.wooden_door, 8, 2);
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint to = new PathPoint(X + 1, Y, Z);
        require(
            "source=true clear=false".equals(MaidLandNodeEvaluatorProbe.sweepState(maid, from, to)),
            "closed source door activates the sweep and intersects its first samples");
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to),
            "a narrow maid cannot sweep through the closed source-door collision");
        world.setBlockToAir(X, Y + 1, Z);
        world.setBlockToAir(X, Y, Z);
        require(
            "source=false clear=true".equals(MaidLandNodeEvaluatorProbe.sweepState(maid, from, to)),
            "ordinary source cells skip this special sweep");
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to),
            "the same direct node is accepted after the source-door collision is removed");
    }

    private void openStartCornerFallback() {
        fill(X - 1, Y, Z - 1, X + 2, Y + 1, Z + 2, Blocks.air);
        world.setBlockToAir(X, Y - 1, Z);
        world.setBlockToAir(X, Y - 2, Z);
        maid.setPosition(X + 0.1D, Y, Z + 0.1D);
        maid.onGround = true;
        require(
            new PathPoint(X - 1, Y, Z - 1).equals(MaidLandNodeEvaluatorProbe.start(maid)),
            "an OPEN center is not a valid start when the first bounding-box corner has support");
    }

    private void floatingWaterStart() {
        fill(X, Y, Z, X, Y + 4, Z, Blocks.air);
        fill(X, Y, Z, X, Y + 2, Z, Blocks.water);
        require(maid.handleWaterMovement(), "native water movement marks the maid submerged");
        require(
            new PathPoint(X, Y + 2, Z).equals(MaidLandNodeEvaluatorProbe.start(maid)),
            "floating land start selects the top water cell instead of the submerged feet");
        fill(X, Y, Z, X, Y + 2, Z, Blocks.air);
        world.setBlock(X - 1, Y, Z, Blocks.water, 0, 2);
        maid.setPosition(X + 0.1D, Y, Z + 0.5D);
        require(maid.handleWaterMovement(), "native water contact may occur beside an air center cell");
        require(
            new PathPoint(X, Y - 1, Z).equals(MaidLandNodeEvaluatorProbe.start(maid)),
            "floating start retains the modern decrement when feet touch water beside an air center");
    }

    private void typedSafeFall() {
        fill(X + 1, Y - 3, Z, X + 1, Y + 1, Z, Blocks.air);
        world.setBlock(X + 1, Y - 4, Z, Blocks.stone, 0, 2);
        PathPoint from = new PathPoint(X, Y, Z);
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, new PathPoint(X + 1, Y - 3, Z)),
            "three OPEN cells descend to the supported safe-fall limit");
        world.setBlockToAir(X + 1, Y - 4, Z);
        world.setBlock(X + 1, Y - 5, Z, Blocks.stone, 0, 2);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, new PathPoint(X + 1, Y - 4, Z)),
            "a four-block fall is not emitted at the native safe-fall limit");
    }

    private void fallNegativeType() {
        fill(X + 1, Y - 3, Z, X + 1, Y + 1, Z, Blocks.air);
        world.setBlock(X + 1, Y - 2, Z, Blocks.lava, 0, 2);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, new PathPoint(X, Y, Z), new PathPoint(X + 1, Y - 2, Z)),
            "falling through OPEN cells stops before a negative lava node");
    }

    private void fallCacheReapproach() {
        fill(X + 1, Y - 4, Z, X + 1, Y + 1, Z, Blocks.air);
        world.setBlock(X + 1, Y - 5, Z, Blocks.stone, 0, 2);
        fill(X + 2, Y - 1, Z, X + 2, Y + 1, Z, Blocks.air);
        require(
            MaidLandNodeEvaluatorProbe.recoversAfterDeepFall(
                maid,
                new PathPoint(X, Y, Z),
                new PathPoint(X + 2, Y - 1, Z),
                new PathPoint(X + 1, Y - 4, Z)),
            "one evaluator rejects a four-block drop then accepts the same landing from a three-block approach");
    }

    private void trapdoorNode() {
        world.setBlock(X + 1, Y, Z, Blocks.trapdoor, 0, 2);
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(maid, new PathPoint(X, Y, Z), new PathPoint(X + 1, Y, Z)),
            "a bottom trapdoor is accepted by its nonnegative TRAPDOOR type, without legacy -4 rejection");
        checkRoutes(X + 1, Y, Z, true);
        world.setBlockMetadataWithNotify(X + 1, Y, Z, 8, 2);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, new PathPoint(X, Y, Z), new PathPoint(X + 1, Y, Z)),
            "a top trapdoor keeps the maid's greater-than-half-height collision rejection");
    }

    private void railEntryContext() {
        world.setBlock(X + 1, Y, Z, Blocks.rail, 0, 2);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, new PathPoint(X, Y, Z), new PathPoint(X + 1, Y, Z)),
            "a maid starting off rails does not enter an UNPASSABLE_RAIL node");
        world.setBlock(X, Y, Z, Blocks.rail, 0, 2);
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(maid, new PathPoint(X, Y, Z), new PathPoint(X + 1, Y, Z)),
            "the same rail is traversable when the maid starts on rails");
    }

    private void fractionalSupport() {
        world.setBlock(X + 1, Y - 1, Z, Blocks.stone_slab, 0, 2);
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(maid, new PathPoint(X, Y, Z), new PathPoint(X + 1, Y, Z)),
            "a lower slab uses its real half-height collision top as standing support");
        checkRoutes(X + 1, Y, Z, true);
    }

    private void waterSourceStep() {
        fill(X, Y, Z, X + 1, Y + 3, Z, Blocks.air);
        world.setBlock(X, Y, Z, Blocks.water, 0, 2);
        world.setBlock(X, Y + 1, Z, Blocks.water, 0, 2);
        world.setBlock(X + 1, Y, Z, Blocks.stone, 0, 2);
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(maid, new PathPoint(X, Y, Z), new PathPoint(X + 1, Y + 1, Z)),
            "WATER source nodes retain modern step recursion when the floor rise and source clearance allow it");
    }

    private void diagonalStepColumn() {
        fill(X, Y, Z, X + 1, Y + 3, Z + 1, Blocks.air);
        world.setBlock(X + 1, Y, Z + 1, Blocks.stone, 0, 2);
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint to = new PathPoint(X + 1, Y + 1, Z + 1);
        require(MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to), "clear diagonal step is available");
        world.setBlock(X + 1, Y + 2, Z, Blocks.stone, 0, 2);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to),
            "diagonal step recursion checks the modern direction-relative column, not only the origin column");
    }

    private void multiLevelStep() {
        fill(X, Y, Z, X + 1, Y + 3, Z, Blocks.air);
        world.setBlock(X + 1, Y, Z, Blocks.stone, 0, 2);
        world.setBlock(X + 1, Y + 1, Z, Blocks.stone, 0, 2);
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint twoBlocksUp = new PathPoint(X + 1, Y + 2, Z);
        maid.stepHeight = 1.99F;
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, twoBlocksUp),
            "a 1.99 step height does not generate a two-block rise");
        maid.stepHeight = 2.0F;
        require(
            MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, twoBlocksUp),
            "a 2.0 step height permits a clear two-block rise");
        world.setBlock(X, Y + 2, Z, Blocks.stone, 0, 2);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, twoBlocksUp),
            "a source-column overhang blocks the upward clearance check");
    }

    private void stepRecursionType() {
        fill(X, Y, Z, X + 1, Y + 3, Z, Blocks.air);
        world.setBlock(X + 1, Y, Z, Blocks.stone, 0, 2);
        world.setBlock(X + 1, Y + 1, Z, Blocks.trapdoor, 0, 2);
        maid.stepHeight = 2.0F;
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint twoBlocksUp = new PathPoint(X + 1, Y + 2, Z);
        require(
            !MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, twoBlocksUp),
            "a closed trapdoor type blocks recursive step-up");
    }

    private void blockedCorner() {
        fill(X, Y, Z, X + 1, Y + 1, Z + 1, Blocks.air);
        world.setBlock(X + 1, Y, Z, Blocks.stone, 0, 2);
        world.setBlock(X, Y, Z + 1, Blocks.stone, 0, 2);
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint to = new PathPoint(X + 1, Y, Z + 1);
        require(!MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to), "two blocked sides forbid corner cutting");
        checkRoutes(X + 1, Y, Z + 1, false);
    }

    private void oneSideBlocked() {
        fill(X, Y, Z, X + 1, Y + 1, Z + 1, Blocks.air);
        fill(X + 1, Y, Z, X + 1, Y + 1, Z, Blocks.stone);
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint to = new PathPoint(X + 1, Y, Z + 1);
        require(!MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to), "one blocked side forbids diagonal edge");
        PathEntity path = checkRoutes(X + 1, Y, Z + 1, true);
        require(path.getCurrentPathLength() > 2, "one-side obstacle is routed around orthogonally");
    }

    private void doorCorner() {
        fill(X, Y, Z, X + 1, Y + 1, Z + 1, Blocks.air);
        world.setBlock(X + 1, Y, Z, Blocks.wooden_door, 0, 2);
        world.setBlock(X + 1, Y + 1, Z, Blocks.wooden_door, 8, 2);
        maid.setOpenDoor(true);
        PathPoint from = new PathPoint(X, Y, Z);
        PathPoint to = new PathPoint(X + 1, Y, Z + 1);
        require(!MaidLandNodeEvaluatorProbe.hasNeighbor(maid, from, to), "openable door is not crossed diagonally");
        PathEntity path = checkRoutes(X + 1, Y, Z + 1, true);
        require(path.getCurrentPathLength() > 2, "door route approaches and leaves orthogonally");
    }

    private static boolean directShortcut(EntityMaid candidate, double startX, double startY, double startZ,
        double endX, double endY, double endZ) {
        try {
            Method directPath = null;
            for (Method method : PathNavigate.class.getDeclaredMethods()) {
                Class<?>[] parameters = method.getParameterTypes();
                if (method.getReturnType() == boolean.class && parameters.length == 5
                    && parameters[0] == Vec3.class
                    && parameters[1] == Vec3.class
                    && parameters[2] == int.class
                    && parameters[3] == int.class
                    && parameters[4] == int.class) {
                    directPath = method;
                    break;
                }
            }
            require(directPath != null, "find the native five-argument direct-path safety method");
            directPath.setAccessible(true);
            return (Boolean) directPath.invoke(
                candidate.getNavigator(),
                Vec3.createVectorHelper(startX, startY, startZ),
                Vec3.createVectorHelper(endX, endY, endZ),
                1,
                2,
                1);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("invoke the native direct-path safety check", failure);
        }
    }

    private void requireSafeNodes(PathEntity path) {
        boolean detoured = false;
        require(path != null, "safe ordinary route exists");
        StringBuilder nodes = new StringBuilder();
        for (int i = 0; i < path.getCurrentPathLength(); i++) {
            PathPoint point = path.getPathPointFromIndex(i);
            nodes.append(' ')
                .append(point.xCoord)
                .append(',')
                .append(point.yCoord)
                .append(',')
                .append(point.zCoord);
            if (Math.abs(point.zCoord - Z) >= 2) detoured = true;
        }
        record("SAFE_PATH" + nodes);
        for (int i = 0; i < path.getCurrentPathLength(); i++) {
            PathPoint point = path.getPathPointFromIndex(i);
            require(
                !isDangerCell(point.xCoord, point.zCoord),
                "ordinary route avoids both the hazard and its adjacent danger cells");
        }
        require(detoured, "ordinary route takes the available safe detour");
    }

    private void door(boolean open, boolean enabled, boolean expected) {
        world.setBlock(HAZARD_X, Y, Z, Blocks.wooden_door, open ? 4 : 0, 2);
        world.setBlock(HAZARD_X, Y + 1, Z, Blocks.wooden_door, 8, 2);
        maid.setOpenDoor(enabled);
        checkRoutes(TARGET_X, Y, Z, expected);
    }

    private void gate(boolean open, boolean enabled, boolean expected) {
        world.setBlock(HAZARD_X, Y, Z, Blocks.fence_gate, open ? 4 : 0, 2);
        maid.setOpenFenceGate(enabled);
        checkRoutes(TARGET_X, Y, Z, expected);
    }

    private void ladder(boolean enabled) {
        fill(X, Y, Z, TARGET_X, Y + 1, Z, Blocks.stone);
        for (int y = Y; y <= Y + 4; y++) world.setBlock(X, y, Z, Blocks.ladder, 4, 2);
        maid.setActiveClimbing(enabled);
        checkRoutes(X, Y + 3, Z, enabled);
    }

    private void ladderAboveOrigin(boolean enabled) {
        fill(X, Y, Z, TARGET_X, Y + 1, Z, Blocks.stone);
        world.setBlockToAir(X, Y, Z);
        world.setBlockToAir(X, Y + 1, Z);
        for (int y = Y + 1; y <= Y + 4; y++) world.setBlock(X, y, Z, Blocks.ladder, 4, 2);
        maid.setActiveClimbing(enabled);
        checkRoutes(X, Y + 3, Z, enabled);
    }

    private PathEntity checkRoutes(int x, int y, int z, boolean expected) {
        int loadedBefore = world.theChunkProviderServer.getLoadedChunkCount();
        PathEntity xyz = maid.getNavigator()
            .getPathToXYZ(x + 0.5D, y, z + 0.5D);
        EntityMaid target = createMaid(x, y, z);
        PathEntity entity = maid.getNavigator()
            .getPathToEntityLiving(target);
        boolean xyzReached = reached(xyz, x, y, z);
        boolean entityReached = reached(entity, x, y, z);
        boolean bfsReached = new MaidPathFindingBFS(maid).canPathReach(x, y, z);
        int added = world.theChunkProviderServer.getLoadedChunkCount() - loadedBefore;
        record(
            "ROUTES target=" + x
                + ","
                + y
                + ","
                + z
                + " expected="
                + expected
                + " xyz="
                + xyzReached
                + " entity="
                + entityReached
                + " foodBfs="
                + bfsReached
                + " chunksAdded="
                + added);
        require(
            xyzReached == expected && entityReached == expected && bfsReached == expected,
            "XYZ, entity, and food BFS agree with expected=" + expected);
        require(added == 0, "ordinary paths and food BFS load no additional chunks");
        return xyz;
    }

    private static boolean reached(PathEntity path, int x, int y, int z) {
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        return end != null && end.xCoord == x && end.yCoord == y && end.zCoord == z;
    }

    private void loadedEdge() {
        int edgeX = 2048;
        int edgeZ = 2052;
        int chunkX = edgeX >> 4;
        int chunkZ = edgeZ >> 4;
        world.theChunkProviderServer.loadChunk(chunkX, chunkZ);
        fill(edgeX, Y - 2, edgeZ - 2, edgeX + 8, Y + 3, edgeZ + 2, Blocks.stone);
        fill(edgeX, Y, edgeZ, edgeX + 6, Y + 1, edgeZ, Blocks.air);
        world.theChunkProviderServer.unloadChunksIfNotNearSpawn(chunkX - 1, chunkZ);
        world.theChunkProviderServer.unloadQueuedChunks();
        require(!world.theChunkProviderServer.chunkExists(chunkX - 1, chunkZ), "western edge chunk starts unloaded");
        maid.setDead();
        maid = createMaid(edgeX, Y, edgeZ);
        maid.setOpenDoor(true);
        maid.setOpenFenceGate(true);
        maid.setActiveClimbing(true);
        checkRoutes(edgeX + 5, Y, edgeZ, true);
        checkRoutes(edgeX - 2, Y, edgeZ, false);
        require(
            !world.theChunkProviderServer.chunkExists(chunkX - 1, chunkZ),
            "ordinary paths do not load the western chunk");
        fill(edgeX, Y, edgeZ, edgeX + 2, Y + 3, edgeZ, Blocks.air);
        maid.setPosition(edgeX + 0.5D, Y + 2.0D, edgeZ + 0.5D);
        maid.onGround = false;
        PathPoint start = MaidLandNodeEvaluatorProbe.start(maid);
        require(
            start.xCoord == edgeX && start.yCoord == Y && start.zCoord == edgeZ,
            "airborne start descends within its loaded edge column");
        checkRoutes(edgeX + 1, Y, edgeZ, true);
        require(
            !world.theChunkProviderServer.chunkExists(chunkX - 1, chunkZ),
            "airborne start scanning does not load an adjacent chunk");
    }

    private void startMovement() {
        reset();
        PathEntity path = safeRoute(Blocks.fire);
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            maid.tasks.removeTask(entry.action);
        }
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.targetTasks.taskEntries)) {
            maid.targetTasks.removeTask(entry.action);
        }
        maid.forceSpawn = true;
        require(world.spawnEntityInWorld(maid), "spawn the actual land traversal maid");
        require(
            maid.getNavigator()
                .setPath(path, 0.8D),
            "install production safe detour path");
        startEntityTick = maid.ticksExisted;
        startWorldTick = world.getTotalWorldTime();
        moving = true;
        record("MOVEMENT_START actualEntity=true nativeNavigation=true hazard=fire");
    }

    private void checkMovement() {
        require(
            maid.isEntityAlive() && maid.getHealth() == maid.getMaxHealth(),
            "natural traversal remains alive and full health");
        require(!maid.isBurning(), "natural traversal never catches fire");
        require(
            world.getTotalWorldTime() - startWorldTick == movementTicks
                && maid.ticksExisted - startEntityTick == movementTicks,
            "movement advances only through real world and entity ticks");
        int x = MathHelper.floor_double(maid.posX);
        int z = MathHelper.floor_double(maid.posZ);
        require(!isDangerCell(x, z), "native shortcut does not cross fire or adjacent danger cells");
        if (Math.abs(z - Z) >= 2) detourSeen = true;
        if (movementTicks % 20 == 0 || maid.getNavigator()
            .noPath()) {
            record(
                "MOVEMENT tick=" + movementTicks
                    + " x="
                    + maid.posX
                    + " y="
                    + maid.boundingBox.minY
                    + " z="
                    + maid.posZ
                    + " noPath="
                    + maid.getNavigator()
                        .noPath());
        }
        if (maid.getNavigator()
            .noPath()) {
            require(
                maid.getDistanceSq(TARGET_X + 0.5D, Y, Z + 0.5D) < 1.0D,
                "natural navigation reaches the intended destination");
            require(maid.onGround && detourSeen, "natural movement completes the safe grounded detour");
            probes++;
            record(
                "WORLD_FIRE_SAFE_MOVEMENT PASS ticks=" + movementTicks
                    + " health="
                    + maid.getHealth()
                    + " burning=false detour=true nativeTicks=true");
            finish(null);
            return;
        }
        require(movementTicks < 240, "natural safe detour finishes before timeout");
    }

    private static boolean isDangerCell(int x, int z) {
        return Math.abs(x - HAZARD_X) <= 1 && Math.abs(z - Z) <= 1;
    }

    private void fill(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Block block) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) world.setBlock(x, y, z, block, 0, 2);
            }
        }
    }

    private void record(String value) {
        observations.add(value);
        System.out.println("MAID_LAND_PATH " + value);
    }

    private void finish(Throwable failure) {
        done = true;
        if (failure != null) {
            failure.printStackTrace();
            record("FAIL " + failure);
        }
        try {
            if (maid != null) maid.setDead();
            for (ForgeChunkManager.Ticket ticket : tickets) ForgeChunkManager.releaseTicket(ticket);
            record("SUMMARY probes=" + probes + " graphFailures=" + failures + " actualWorld=true");
            Files.write(Paths.get("observations.txt"), observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable cleanupFailure) {
            cleanupFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
