package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.ChunkCoordIntPair;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeChunkManager;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidPathFindingBFS;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidSwimPathFinder;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.task.TaskIdle;
import com.gtnewhorizon.gtnhlib.blockpos.BlockPos;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real-world graph regressions shared by ordinary water paths and food reachability. */
@Mod(
    modid = "tlm_swim_evaluator_smoke",
    name = "Maid swim evaluator smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSwimEvaluatorSmoke {

    private static final int X = 24;
    private static final int Y = 80;
    private static final int Z = 24;
    private static final MovementCase[] MOVEMENT_CASES = { new MovementCase("WORLD_SHORE_STEP_MOVEMENT", 1, 1.0D, true),
        new MovementCase("WORLD_CUSTOM_SHORE_STEP_MOVEMENT", 2, 1.0D, false),
        new MovementCase("WORLD_CUSTOM_SIX_STEP_MOVEMENT", 6, 0.625D, false),
        new MovementCase("WORLD_SLOW_SHORE_STEP_MOVEMENT", 1, 0.5D, true),
        new MovementCase("WORLD_SLOW_CUSTOM_SHORE_STEP_MOVEMENT", 2, 0.5D, true),
        new MovementCase("WORLD_SLOW_CUSTOM_SIX_STEP_MOVEMENT", 6, 0.5D, true),
        new MovementCase("WORLD_NON_DIVISIBLE_SHORE_STEP_MOVEMENT", 1, 0.7D, true),
        new MovementCase("WORLD_LOWER_SLAB_SHORE_MOVEMENT", 1, 0.5D, true, "slab", Y + 1.5D),
        new MovementCase("WORLD_SOUL_SAND_SHORE_MOVEMENT", 1, 0.5D, true, "soul_sand", Y + 1.875D) };

    private static final class MovementCase {

        private final String name;
        private final int rise;
        private final double requestedSpeed;
        private final boolean requireLandNavigation;
        private final String floorKind;
        private final double floorY;

        private MovementCase(String name, int rise, double requestedSpeed, boolean requireLandNavigation) {
            this(name, rise, requestedSpeed, requireLandNavigation, null, Double.NaN);
        }

        private MovementCase(String name, int rise, double requestedSpeed, boolean requireLandNavigation,
            String floorKind, double floorY) {
            this.name = name;
            this.rise = rise;
            this.requestedSpeed = requestedSpeed;
            this.requireLandNavigation = requireLandNavigation;
            this.floorKind = floorKind;
            this.floorY = floorY;
        }
    }

    private final List<String> observations = new ArrayList<String>();
    private final List<ForgeChunkManager.Ticket> tickets = new ArrayList<ForgeChunkManager.Ticket>();
    private WorldServer world;
    private EntityMaid maid;
    private int ticks;
    private int probes;
    private int failures;
    private int movementTicks;
    private int movementTargetY;
    private int movementTargetX;
    private int movementScenario;
    private int startEntityTick;
    private long startWorldTick;
    private boolean moving;
    private boolean landNavigationSeen;
    private boolean previousLandNavigation;
    private boolean movementFloorSeen;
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
            probe("OPEN_WATER_UP", () -> openWater(3));
            probe("OPEN_WATER_DOWN", () -> openWater(-3));
            probe("WATER_BORDER_UP_REJECTED", () -> borderWater(3));
            probe("WATER_BORDER_DOWN_REJECTED", () -> borderWater(-3));
            probe("WATER_BORDER_HORIZONTAL", this::borderHorizontal);
            probe("SURFACE_RISE", () -> surface(false));
            probe("SURFACE_ROOF_REJECTED", () -> surface(true));
            probe("DRY_SHORE_STEP", this::shoreStep);
            probe("DRY_SHORE_SAFE_FALL", () -> shoreFall(3));
            probe("DRY_SHORE_EXCESS_FALL_REJECTED", () -> shoreFall(4));
            probe("FIRE_POSITIVE_COST_REACHABLE", this::fireCorridor);
            probe("FIRE_ROUTE_AVOIDANCE", () -> avoidHazard(Blocks.fire, true));
            probe("CACTUS_NEIGHBOR_ROUTE_AVOIDANCE", () -> avoidHazard(Blocks.cactus, false));
            probe("LAVA_NEIGHBOR_ROUTE_AVOIDANCE", () -> avoidHazard(Blocks.lava, false));
            probe("CACTUS_NEGATIVE_COST_REJECTED", this::cactusCorridor);
            probe("DEFAULT_TWO_BLOCK_STEP_REJECTED", () -> customShoreStep(2, -1.0F, false, false));
            probe("CUSTOM_STEP_1_99_TWO_BLOCK_REJECTED", () -> customShoreStep(2, 1.99F, false, false));
            probe("CUSTOM_STEP_2_TWO_BLOCK", () -> customShoreStep(2, 2.0F, false, true));
            probe("CUSTOM_STEP_2_99_THREE_BLOCK_REJECTED", () -> customShoreStep(3, 2.99F, false, false));
            probe("CUSTOM_STEP_3_THREE_BLOCK", () -> customShoreStep(3, 3.0F, false, true));
            probe("CUSTOM_STEP_2_HEADROOM_REJECTED", () -> customShoreStep(2, 2.0F, true, false));
            probe("CUSTOM_STEP_6_SIX_BLOCK", () -> customShoreStep(6, 6.0F, false, true));
            probe("LOWER_STONE_SLAB_FLOOR", () -> fractionalFloor(Blocks.stone_slab, 0, 0.5D));
            probe("UPPER_STONE_SLAB_FLOOR", () -> fractionalFloor(Blocks.stone_slab, 8, 1.0D));
            probe("WOOD_SLAB_METADATA_FLOORS", this::woodSlabFloors);
            probe("STAIR_MULTI_BOX_FLOORS", this::stairFloors);
            probe("SNOW_COLLISION_FLOORS", this::snowFloors);
            probe("SOUL_SAND_COLLISION_FLOOR", () -> fractionalFloor(Blocks.soul_sand, 0, 0.875D));
            probe("FARMLAND_COLLISION_FLOOR", () -> fractionalFloor(Blocks.farmland, 7, 1.0D));
            probe("LILY_PAD_COLLISION_FLOOR", () -> fractionalFloor(Blocks.waterlily, 0, 0.015625D));
            probe("FRACTIONAL_FLOOR_LOW_CEILING_REJECTED", this::fractionalLowCeiling);
            probe("FRACTIONAL_FLOOR_RISE_LIMIT", this::fractionalRiseLimit);
            probe("RAW_SPECIAL_PATH_TYPES", this::rawSpecialTypes);
            probe("DOOR_AND_GATE_PATH_TYPES", this::doorAndGateTypes);
            probe("TRAPDOOR_ACTUAL_COLLISION", this::trapdoorTypes);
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
        ForgeChunkManager.Ticket ticket = ForgeChunkManager.requestTicket(this, world, ForgeChunkManager.Type.NORMAL);
        require(ticket != null, "allocate graph fixture chunks");
        tickets.add(ticket);
        for (int cx = 0; cx <= 2; cx++) {
            for (int cz = 0; cz <= 2; cz++) {
                world.theChunkProviderServer.loadChunk(cx, cz);
                ForgeChunkManager.forceChunk(ticket, new ChunkCoordIntPair(cx, cz));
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
        maid = null;
        // A fully enclosed box prevents paths around the side or below a test obstacle.
        fill(X - 4, 72, Z - 4, X + 8, 90, Z + 4, Blocks.stone);
    }

    private void spawnAt(int feetY) {
        maid = new EntityMaid(world);
        maid.setPosition(X + 0.5D, feetY, Z + 0.5D);
        require(maid.setTask(TaskIdle.ID), "select real idle task for food search bounds");
        require(maid.width == 0.6F && maid.height == 1.8F, "standing collision dimensions remain unchanged");
        require(
            maid.handleWaterMovement() && maid.isInWater(),
            "real water detection selects the shared swim evaluator");
    }

    private void openWater(int dy) {
        fill(X - 2, 75, Z - 2, X + 2, 86, Z + 2, Blocks.water);
        spawnAt(Y);
        checkRoutes(X, Y + dy, Z, true);
    }

    private void borderWater(int dy) {
        fill(X, 75, Z, X, 86, Z, Blocks.water);
        spawnAt(Y);
        // The one-block shaft is physically clear but every vertical destination touches stone.
        checkRoutes(X, Y + dy, Z, false);
    }

    private void borderHorizontal() {
        fill(X, Y, Z, X + 4, Y + 2, Z, Blocks.water);
        spawnAt(Y);
        checkRoutes(X + 4, Y, Z, true);
    }

    private void surface(boolean roof) {
        fill(X, Y - 3, Z, X, Y, Z, Blocks.water);
        fill(X, Y + 1, Z, X, Y + 5, Z, Blocks.air);
        if (roof) world.setBlock(X, Y + 2, Z, Blocks.stone, 0, 2);
        spawnAt(Y);
        // The custom surface node is an exception to vertical WATER-only neighbors, not to collision.
        checkRoutes(X, Y + 1, Z, !roof);
    }

    private void shoreStep() {
        customShoreStep(1, -1.0F, false, true);
    }

    private void customShoreStep(int rise, float stepHeight, boolean roof, boolean expected) {
        waterExit(Y);
        // Two dry approach cells keep the full-block rise separate from water's half-block floor proxy.
        fill(X + 1, Y + 1, Z, X + 2, Y + rise + 3, Z, Blocks.air);
        fill(X + 3, Y + 1 + rise, Z, X + 4, Y + rise + 3, Z, Blocks.air);
        if (roof) world.setBlock(X + 2, Y + 4, Z, Blocks.stone, 0, 2);
        spawnAt(Y);
        if (stepHeight >= 0.0F) maid.stepHeight = stepHeight;
        record("CUSTOM_STEP rise=" + rise + " stepHeight=" + maid.stepHeight + " roof=" + roof);
        checkRoutes(X + 4, Y + 1 + rise, Z, expected);
    }

    private void shoreFall(int drop) {
        final int waterY = Y + 3;
        final int shoreY = waterY + 1;
        waterExit(waterY);
        fill(X + 1, shoreY, Z, X + 2, shoreY + 3, Z, Blocks.air);
        fill(X + 3, shoreY - drop, Z, X + 4, shoreY + 3, Z, Blocks.air);
        spawnAt(waterY);
        require(maid.getMaxSafePointTries() == 3, "fixture targets the native three-block safe fall limit");
        checkRoutes(X + 4, shoreY - drop, Z, drop <= maid.getMaxSafePointTries());
    }

    private void waterExit(int waterY) {
        fill(X, waterY - 3, Z, X, waterY, Z, Blocks.water);
        fill(X, waterY + 1, Z, X, waterY + 5, Z, Blocks.air);
    }

    private void floorRoom() {
        waterExit(Y);
        fill(X + 1, Y + 1, Z, X + 6, Y + 5, Z, Blocks.air);
        // The two final full blocks give the actual movement fixture an unambiguous dry destination.
        fill(X + 5, Y + 1, Z, X + 6, Y + 1, Z, Blocks.stone);
    }

    private void placeFloor(Block block, int meta) {
        floorRoom();
        for (int x = X + 3; x <= X + 4; x++) {
            if (block == Blocks.waterlily) world.setBlock(x, Y, Z, Blocks.water, 0, 2);
            world.setBlock(x, Y + 1, Z, block, meta, 2);
        }
        spawnAt(Y);
    }

    private void fractionalFloor(Block block, int meta, double top) {
        placeFloor(block, meta);
        MaidSwimPathFinder.SwimPath path = checkRoutes(X + 6, Y + 2, Z, true);
        checkFloorPoint(path, X + 3, Y + 1 + top);
        checkFloorPoint(path, X + 4, Y + 1 + top);
        record("COLLISION_FLOOR block=" + block.getUnlocalizedName() + " meta=" + meta + " physicalY=" + (Y + 1 + top));
    }

    private void checkFloorPoint(PathEntity path, int x, double expectedY) {
        boolean found = false;
        for (int i = 0; i < path.getCurrentPathLength(); i++) {
            PathPoint point = path.getPathPointFromIndex(i);
            if (point.xCoord == x && point.zCoord == Z
                && Math.abs(path.getVectorFromIndex(maid, i).yCoord - expectedY) < 1.0E-6D) {
                found = true;
            }
        }
        record("PHYSICAL_FLOOR_POINT x=" + x + " expectedY=" + expectedY + " found=" + found);
        require(found, "the actual path contains the collision-floor height at x=" + x + " y=" + expectedY);
        AxisAlignedBB feet = maid.boundingBox
            .getOffsetBoundingBox(x + 0.5D - maid.posX, expectedY - maid.boundingBox.minY, Z + 0.5D - maid.posZ);
        require(
            world.func_147461_a(feet)
                .isEmpty(),
            "the standing path volume clears the actual floor geometry");
        require(
            !world.func_147461_a(feet.getOffsetBoundingBox(0, -0.001D, 0))
                .isEmpty(),
            "the claimed physical floor has actual collision immediately beneath the feet");
    }

    private void woodSlabFloors() {
        floorRoom();
        int[] metadata = { 0, 8, 1, 9 };
        for (int i = 0; i < metadata.length; i++)
            world.setBlock(X + 2 + i, Y + 1, Z, Blocks.wooden_slab, metadata[i], 2);
        spawnAt(Y);
        MaidSwimPathFinder.SwimPath path = checkRoutes(X + 6, Y + 2, Z, true);
        for (int i = 0; i < metadata.length; i++)
            checkFloorPoint(path, X + 2 + i, Y + 1 + ((metadata[i] & 8) == 0 ? 0.5D : 1.0D));
    }

    private void stairFloors() {
        for (int meta = 0; meta < 8; meta++) {
            reset();
            fractionalFloor(Blocks.stone_stairs, meta, 1.0D);
            checkStairBoxes(X + 3, 2);
        }
        for (int corner = 0; corner < 2; corner++) {
            reset();
            placeFloor(Blocks.stone_stairs, 0);
            // East-facing stair: a perpendicular front neighbor forms the outer corner; a back neighbor the inner.
            world.setBlock(corner == 0 ? X + 4 : X + 2, Y + 1, Z, Blocks.stone_stairs, 3, 2);
            MaidSwimPathFinder.SwimPath path = checkRoutes(X + 6, Y + 2, Z, true);
            checkFloorPoint(path, X + 3, Y + 2);
            checkStairBoxes(X + 3, corner == 0 ? 2 : 3);
        }
    }

    private void checkStairBoxes(int x, int expectedCount) {
        List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
        world.getBlock(x, Y + 1, Z)
            .addCollisionBoxesToList(
                world,
                x,
                Y + 1,
                Z,
                AxisAlignedBB.getBoundingBox(x, Y + 1, Z, x + 1, Y + 2, Z + 1),
                boxes,
                maid);
        record("STAIR_BOXES x=" + x + " meta=" + world.getBlockMetadata(x, Y + 1, Z) + " count=" + boxes.size());
        require(
            boxes.size() == expectedCount,
            "the stair fixture exposes its real straight/inner/outer collision boxes");
    }

    private void snowFloors() {
        int[] layers = { 0, 1, 7 };
        for (int meta : layers) {
            reset();
            // 1.7.10 collision is metadata/8, while the visible snow is (metadata+1)/8.
            fractionalFloor(Blocks.snow_layer, meta, meta / 8.0D);
        }
    }

    private void fractionalLowCeiling() {
        placeFloor(Blocks.stone_slab, 0);
        fill(X + 3, Y + 3, Z, X + 6, Y + 5, Z, Blocks.stone);
        checkRoutes(X + 4, Y + 2, Z, false);
    }

    private void fractionalRiseLimit() {
        for (int scenario = 0; scenario < 2; scenario++) {
            reset();
            placeFloor(scenario == 0 ? Blocks.stone_slab : Blocks.soul_sand, 0);
            fill(X + 4, Y + 1, Z, X + 6, Y + 2, Z, Blocks.stone);
            boolean expected = scenario == 1;
            // Actual rises are 1.5 (rejected) and exactly 1.125 (accepted), although logical nodes differ by one.
            checkRoutes(X + 6, Y + 3, Z, expected);
        }
    }

    private void rawSpecialTypes() {
        hazardRoom(false);
        spawnAt(Y);
        world.setBlock(X + 3, Y + 1, Z, Blocks.cocoa, 0, 2);
        checkTerrain(X + 3, Y + 1, Z, "COCOA", -1);
        checkRoutes(X + 6, Y + 1, Z, false);
        world.setBlock(X + 3, Y + 1, Z, Blocks.leaves, 4, 2);
        checkTerrain(X + 3, Y + 1, Z, "LEAVES", -1);
        checkRoutes(X + 6, Y + 1, Z, false);
        world.setBlock(X + 3, Y + 1, Z, Blocks.fence, 0, 2);
        checkTerrain(X + 3, Y + 1, Z, "FENCE", -1);
        checkRoutes(X + 6, Y + 1, Z, false);
        world.setBlock(X + 3, Y + 1, Z, Blocks.rail, 1, 2);
        checkTerrain(X + 3, Y + 1, Z, "UNPASSABLE_RAIL", -1);
        checkRoutes(X + 6, Y + 1, Z, false);
        maid.setPosition(X + 3.5D, Y + 1, Z + 0.5D);
        checkTerrain(X + 3, Y + 1, Z, "RAIL", 0);
    }

    private void doorAndGateTypes() {
        Block[] doors = { Blocks.wooden_door, Blocks.iron_door };
        for (Block door : doors) {
            reset();
            hazardRoom(false);
            spawnAt(Y);
            world.setBlock(X + 3, Y + 1, Z, door, 0, 2);
            world.setBlock(X + 3, Y + 2, Z, door, 8, 2);
            String type = door == Blocks.wooden_door ? "DOOR_WOOD_CLOSED" : "DOOR_IRON_CLOSED";
            maid.setOpenDoor(true);
            checkTerrain(X + 3, Y + 1, Z, type, -1);
            checkTerrain(X + 3, Y + 2, Z, type, -1);
            checkRoutes(X + 6, Y + 1, Z, false);
            maid.setOpenDoor(false);
            world.setBlockMetadataWithNotify(X + 3, Y + 1, Z, 4, 2);
            checkTerrain(X + 3, Y + 1, Z, "DOOR_OPEN", 0);
            checkTerrain(X + 3, Y + 2, Z, "DOOR_OPEN", 0);
            checkRoutes(X + 6, Y + 1, Z, true);
        }
        reset();
        hazardRoom(false);
        spawnAt(Y);
        world.setBlock(X + 3, Y + 1, Z, Blocks.fence_gate, 1, 2);
        checkTerrain(X + 3, Y + 1, Z, "FENCE", -1);
        checkRoutes(X + 6, Y + 1, Z, false);
        world.setBlockMetadataWithNotify(X + 3, Y + 1, Z, 5, 2);
        checkRoutes(X + 6, Y + 1, Z, true);
    }

    private void trapdoorTypes() {
        hazardRoom(false);
        spawnAt(Y);
        world.setBlock(X + 3, Y + 1, Z, Blocks.trapdoor, 0, 2);
        checkTerrain(X + 3, Y + 1, Z, "TRAPDOOR", 0);
        checkRoutes(X + 6, Y + 1, Z, false);
        world.setBlockMetadataWithNotify(X + 3, Y + 1, Z, 6, 2);
        checkTerrain(X + 3, Y + 1, Z, "TRAPDOOR", 0);
        checkRoutes(X + 6, Y + 1, Z, false);
    }

    private void hazardRoom(boolean alternative) {
        waterExit(Y);
        int radius = alternative ? 2 : 0;
        // A two-block roof prevents routes from climbing over the hazard or its neighboring cells.
        fill(X + 1, Y + 1, Z - radius, X + 6, Y + 2, Z + radius, Blocks.air);
    }

    private void fireCorridor() {
        hazardRoom(false);
        world.setBlock(X + 3, Y + 1, Z, Blocks.fire, 0, 2);
        spawnAt(Y);
        checkRoutes(X + 6, Y + 1, Z, true);
        checkTerrain(X + 3, Y + 1, Z, "DAMAGE_FIRE", 16);
        checkTerrain(X + 3, Y + 2, Z, "DAMAGE_FIRE", 16);
        checkTerrain(X + 2, Y + 1, Z, "DANGER_FIRE", 8);
        world.setBlock(X + 2, Y + 1, Z, Blocks.tallgrass, 1, 2);
        checkTerrain(X + 2, Y + 1, Z, "DANGER_FIRE", 8);
        checkRoutes(X + 6, Y + 1, Z, true);
        world.setBlock(X + 2, Y + 1, Z, Blocks.red_flower, 0, 2);
        checkTerrain(X + 2, Y + 1, Z, "DANGER_FIRE", 8);
        checkRoutes(X + 6, Y + 1, Z, true);
        require(
            new MaidPathFindingBFS(maid).canReachEdible(X + 6, Y + 1, Z),
            "positive-cost fire leaves the actual food-neighborhood query reachable");
    }

    private void avoidHazard(Block hazard, boolean inCorridor) {
        hazardRoom(true);
        int hazardZ = inCorridor ? Z : Z + 1;
        world.setBlock(X + 3, Y + 1, hazardZ, hazard, 0, 2);
        spawnAt(Y);
        MaidSwimPathFinder.SwimPath path = checkRoutes(X + 6, Y + 1, Z, true);
        boolean detoured = false;
        boolean crossedHazard = false;
        StringBuilder route = new StringBuilder();
        for (int i = 0; i < path.getCurrentPathLength(); i++) {
            PathPoint point = path.getPathPointFromIndex(i);
            route.append('(')
                .append(point.xCoord)
                .append(',')
                .append(point.yCoord)
                .append(',')
                .append(point.zCoord)
                .append(')');
            if (point.zCoord != Z) detoured = true;
            if (point.yCoord != Y + 1) continue;
            if (inCorridor) {
                if (point.xCoord == X + 3 && point.zCoord == hazardZ) crossedHazard = true;
            } else if (Math.abs(point.xCoord - X - 3) <= 1 && Math.abs(point.zCoord - hazardZ) <= 1) {
                crossedHazard = true;
            }
        }
        record(
            "HAZARD_ROUTE block=" + hazard.getUnlocalizedName()
                + " detoured="
                + detoured
                + " crossedHazard="
                + crossedHazard
                + " route="
                + route);
        require(detoured && !crossedHazard, "ordinary search prefers the available safe dry route");
        require(
            new MaidPathFindingBFS(maid).canReachEdible(X + 6, Y + 1, Z),
            "the shared food graph still accepts positive-cost neighbors");
    }

    private void cactusCorridor() {
        hazardRoom(false);
        world.setBlock(X + 3, Y + 1, Z, Blocks.cactus, 0, 2);
        spawnAt(Y);
        checkRoutes(X + 6, Y + 1, Z, false);
        checkTerrain(X + 3, Y + 1, Z, "DAMAGE_OTHER", -1);
        checkTerrain(X + 3, Y + 2, Z, "DAMAGE_OTHER", -1);
    }

    private void checkTerrain(int x, int y, int z, String expectedType, int expectedMalus) {
        try {
            MaidSwimPathFinder finder = new MaidSwimPathFinder(maid);
            Method classify = MaidSwimPathFinder.class.getDeclaredMethod("terrainAt", int.class, int.class, int.class);
            classify.setAccessible(true);
            Enum<?> type = (Enum<?>) classify.invoke(finder, x, y, z);
            Field malus = type.getClass()
                .getDeclaredField("malus");
            malus.setAccessible(true);
            int cost = malus.getInt(type);
            record("HAZARD_TYPE cell=" + x + "," + y + "," + z + " type=" + type.name() + " malus=" + cost);
            require(
                type.name()
                    .equals(expectedType) && cost == expectedMalus,
                "hazard classification matches " + expectedType + "=" + expectedMalus);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("inspect the production hazard classifier", failure);
        }
    }

    private void startMovement() {
        startMovement(0);
    }

    private void startMovement(int scenario) {
        reset();
        MovementCase movement = MOVEMENT_CASES[scenario];
        int rise = movement.rise;
        double requestedSpeed = movement.requestedSpeed;
        if (movement.floorKind == null) {
            customShoreStep(rise, rise == 1 ? -1.0F : rise, false, true);
        } else {
            fractionalFloor(
                "slab".equals(movement.floorKind) ? Blocks.stone_slab : Blocks.soul_sand,
                0,
                movement.floorY - Y - 1);
        }
        movementScenario = scenario;
        movementTargetX = movement.floorKind == null ? X + 4 : X + 6;
        movementTargetY = Y + 1 + rise;
        movementTicks = 0;
        landNavigationSeen = false;
        previousLandNavigation = false;
        movementFloorSeen = false;
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.tasks.taskEntries)) {
            maid.tasks.removeTask(entry.action);
        }
        for (EntityAITasks.EntityAITaskEntry entry : new ArrayList<EntityAITasks.EntityAITaskEntry>(
            maid.targetTasks.taskEntries)) {
            maid.targetTasks.removeTask(entry.action);
        }
        maid.setHomeMode(false);
        // Keep the native land navigator's range+8 chunk cache inside the forced fixture area.
        maid.getEntityAttribute(SharedMonsterAttributes.followRange)
            .setBaseValue(rise == 6 ? 12.0D : 8.0D);
        maid.setPickupEnabled(false);
        maid.forceSpawn = true;
        require(world.spawnEntityInWorld(maid), "spawn the actual shore-traversal maid");
        require(
            maid.getNavigator()
                .tryMoveToXYZ(movementTargetX + 0.5D, movementTargetY, Z + 0.5D, requestedSpeed),
            "install the native water-to-staircase route");
        PathEntity path = maid.getNavigator()
            .getPath();
        require(
            path instanceof MaidSwimPathFinder.SwimPath && ((MaidSwimPathFinder.SwimPath) path).canReach(),
            "actual traversal starts with a reached swimming route");
        startEntityTick = maid.ticksExisted;
        startWorldTick = world.getTotalWorldTime();
        moving = true;
        record(
            "MOVEMENT_START case=" + movement.name
                + " nativeWorld=true nativeNavigation=true surface=true dryFlatCells=2 stairHeight="
                + rise
                + " stepHeight="
                + maid.stepHeight
                + " requestedSpeed="
                + requestedSpeed
                + " requireLandNavigation="
                + movement.requireLandNavigation);
    }

    private void checkMovement() {
        require(
            maid.isEntityAlive() && maid.getHealth() == maid.getMaxHealth(),
            "shore traversal stays alive and unharmed");
        require(
            maid.width == 0.6F && maid.height == 1.8F,
            "real shore traversal keeps the standing collision dimensions");
        require(
            world.getTotalWorldTime() - startWorldTick == movementTicks
                && maid.ticksExisted - startEntityTick == movementTicks,
            "movement runs through real world and entity ticks");
        PathEntity path = maid.getNavigator()
            .getPath();
        boolean landNavigation = path != null && !(path instanceof MaidSwimPathFinder.SwimPath);
        if (landNavigation) landNavigationSeen = true;
        if (movementTicks <= 15 || landNavigation != previousLandNavigation) {
            movementDiagnostic(path, landNavigation);
        }
        previousLandNavigation = landNavigation;
        MovementCase activeMovement = MOVEMENT_CASES[movementScenario];
        if (activeMovement.floorKind != null && !movementFloorSeen
            && maid.posX >= X + 3.1D
            && maid.posX <= X + 4.7D
            && Math.abs(maid.boundingBox.minY - activeMovement.floorY) < 1.0E-4D) {
            movementFloorSeen = true;
            record(
                "WORLD_COLLISION_FLOOR_CONTACT case=" + activeMovement.name
                    + " tick="
                    + movementTicks
                    + " x="
                    + maid.posX
                    + " physicalY="
                    + maid.boundingBox.minY
                    + " onGround="
                    + maid.onGround);
        }
        boolean nearTarget = maid.getDistanceSq(movementTargetX + 0.5D, movementTargetY, Z + 0.5D) < 1.0D
            && Math.abs(maid.boundingBox.minY - movementTargetY) < 0.1D;
        if (maid.getNavigator()
            .noPath()) {
            record(
                "MOVEMENT_STOP tick=" + movementTicks
                    + " position="
                    + maid.posX
                    + ","
                    + maid.boundingBox.minY
                    + ","
                    + maid.posZ
                    + " nearTarget="
                    + nearTarget
                    + " landNavigation="
                    + landNavigationSeen);
            require(nearTarget, "native navigation cannot stop before reaching the raised dry destination");
            MovementCase movement = MOVEMENT_CASES[movementScenario];
            if (movement.requireLandNavigation) {
                require(landNavigationSeen, "water navigation hands the dry shore route to native land navigation");
            }
            require(maid.onGround && !maid.isInWater(), "final raised shore destination is dry and grounded");
            require(
                movement.floorKind == null || movementFloorSeen,
                "the real moving maid traversed the required fractional collision floor");
            probes++;
            record(
                movement.name + " PASS ticks="
                    + movementTicks
                    + " landNavigation="
                    + landNavigationSeen
                    + " standing=0.6x1.8 stepHeight="
                    + maid.stepHeight);
            if (movementScenario + 1 == MOVEMENT_CASES.length) {
                finish(null);
            } else {
                startMovement(movementScenario + 1);
            }
            return;
        }
        if (movementTicks % 20 == 0) {
            record(
                "MOVEMENT_PROGRESS tick=" + movementTicks
                    + " x="
                    + maid.posX
                    + " feetY="
                    + maid.boundingBox.minY
                    + " water="
                    + maid.isInWater()
                    + " onGround="
                    + maid.onGround
                    + " landNavigation="
                    + landNavigationSeen);
        }
        require(movementTicks < 300, "native water-to-staircase movement finishes before timeout");
    }

    private void movementDiagnostic(PathEntity path, boolean landNavigation) {
        int belowX = MathHelper.floor_double(maid.posX);
        int belowY = MathHelper.floor_double(maid.boundingBox.minY - 0.06D);
        int belowZ = MathHelper.floor_double(maid.posZ);
        record(
            "MOVEMENT_DETAIL tick=" + movementTicks
                + " position="
                + maid.posX
                + ","
                + maid.boundingBox.minY
                + ","
                + maid.posZ
                + " onGround="
                + maid.onGround
                + " water="
                + maid.isInWater()
                + " motionY="
                + maid.motionY
                + " path="
                + (path == null ? "null"
                    : path.getClass()
                        .getSimpleName())
                + " pathIndex="
                + (path == null ? -1 : path.getCurrentPathIndex())
                + " pathLength="
                + (path == null ? -1 : path.getCurrentPathLength())
                + " below="
                + belowX
                + ","
                + belowY
                + ","
                + belowZ
                + ":"
                + world.getBlock(belowX, belowY, belowZ)
                    .getUnlocalizedName()
                + " noClip="
                + maid.noClip
                + " landNavigation="
                + landNavigation);
    }

    private MaidSwimPathFinder.SwimPath checkRoutes(int x, int y, int z, boolean expected) {
        int loadedBefore = world.theChunkProviderServer.getLoadedChunkCount();
        PathEntity path = new MaidSwimPathFinder(maid)
            .findPath(Collections.singleton(new BlockPos(x, y, z)), 64.0F, 0, 1.0F);
        require(path instanceof MaidSwimPathFinder.SwimPath, "ordinary query returns its production route type");
        boolean reached = ((MaidSwimPathFinder.SwimPath) path).canReach();
        boolean arrival = new MaidPathFindingBFS(maid).canPathReach(x, y, z);
        boolean chunksUnchanged = world.theChunkProviderServer.getLoadedChunkCount() == loadedBefore;
        record(
            "ROUTES target=" + x
                + ","
                + y
                + ","
                + z
                + " expected="
                + expected
                + " ordinary="
                + reached
                + " foodBfs="
                + arrival
                + " steps="
                + path.getCurrentPathLength()
                + " chunksAdded="
                + (world.theChunkProviderServer.getLoadedChunkCount() - loadedBefore));
        require(
            reached == expected && arrival == expected,
            "ordinary and food reachability match expected=" + expected);
        require(chunksUnchanged, "graph searches load no additional chunk");
        return (MaidSwimPathFinder.SwimPath) path;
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
        System.out.println("MAID_SWIM_EVALUATOR " + value);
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
            record("SUMMARY probes=" + probes + " failures=" + failures + " actualWorld=true standing=0.6x1.8");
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
