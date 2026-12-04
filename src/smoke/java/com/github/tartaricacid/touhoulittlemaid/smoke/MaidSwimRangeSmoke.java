package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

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

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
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
        require(
            maid.getNavigator()
                .tryMoveToXYZ(X + 40.5D, Y, Z + 0.5D, 1.0D),
            "install native forty-block swimming route");
        requireFullSwim(
            maid.getNavigator()
                .getPath(),
            X + 40,
            Z,
            "actual movement starts with the complete SwimPath");
        startEntityTick = maid.ticksExisted;
        startWorldTick = world.getTotalWorldTime();
        started = true;
        record("MOVEMENT_START nativeWorld=true nativeNavigation=true distance=40");
    }

    private void checkMovement() {
        require(
            maid.isEntityAlive() && maid.getHealth() == maid.getMaxHealth(),
            "real swimmer remains alive and unharmed");
        require(maid.isInsideOfMaterial(Material.water), "real swimmer stays submerged in the covered tunnel");
        if (maid.getNavigator()
            .noPath()) {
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
