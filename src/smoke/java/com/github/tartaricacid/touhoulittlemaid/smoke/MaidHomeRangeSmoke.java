package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTaskEnableEvent;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHome;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityShrine;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Actual WorldServer target selection and native paths for non-home activity radii. */
@Mod(
    modid = "tlm_home_range_smoke",
    name = "Maid home search range smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidHomeRangeSmoke {

    private int ticks;
    private boolean done;
    private WorldServer world;
    private int cases;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        int previousRange = GeneralConfig.maidNonHomeRange;
        try {
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            world.getGameRules()
                .setOrCreateGameRule("doDaylightCycle", "false");
            world.setWorldTime(13000L);
            for (int cx = -3; cx <= 6; cx++) for (int cz = -3; cz <= 6; cz++) {
                world.theChunkProviderServer.loadChunk(cx, cz);
            }
            for (int x = 20; x <= 58; x++) for (int z = 20; z <= 35; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                for (int y = 80; y <= 94; y++) world.setBlockToAir(x, y, z);
            }
            verifyBoundaries();
            scenario("default_8_rejects_10", 8, 10, false, false);
            scenario("extended_20_accepts_16", 20, 16, false, true);
            scenario("reduced_4_rejects_6", 4, 6, false, false);
            scenario("configured_12_accepts_10", 12, 10, false, true);
            scenario("home_6_ignores_nonhome_3", 3, 5, true, true);
            scenario("home_6_rejects_10_despite_nonhome_20", 20, 10, true, false);
            scenario("vertical_9_outside_sphere", 8, 0, 9, false, 0, false);
            scenario("diagonal_inside_cylinder_outside_sphere", 8, 6, 6, false, 0, false);
            scenario("other_floor_inside_sphere", 8, 4, 3, false, 0, true);
            scenario("vertical_exact_nonhome_boundary", 8, 0, 8, false, 0, true);
            scenario("diagonal_exact_nonhome_boundary", 5, 3, 4, false, 0, true);
            scenario("home_other_floor_inside_sphere", 20, 4, 3, true, 0, true);
            scenario("home_exact_boundary_remains_excluded", 20, 0, 6, true, 0, false);
            scenario("home_search_uses_center_y", 3, 0, 8, true, 4, true);
            scenario("home_search_rejects_above_center_range", 20, 0, 11, true, 4, false);
            System.out.println(
                "MAID_HOME_RANGE_PASS cases=" + cases + " productionGoal=true nativePaths=true threeDimensional=true");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_HOME_RANGE_FAIL " + failure);
            complete("FAIL");
        } finally {
            GeneralConfig.maidNonHomeRange = previousRange;
        }
    }

    private void verifyBoundaries() {
        EntityMaid maid = new EntityMaid(world);
        maid.setSchedulePoint("work", 0, 80, 0);
        maid.setScheduleDimension(0);
        maid.setScheduleConfigured(true);
        maid.setPosition(32.25D, 80, 0);
        if (maid.getHomeModeError() != null) throw new AssertionError("positive 32 block boundary");
        maid.setPosition(-31.75D, 80, 1);
        if (maid.getHomeModeError() == null) throw new AssertionError("negative block floor");
        maid.setPosition(5, 80, 0);
        maid.setHomeMode(true);
        maid.setSchedule(MaidSchedule.NIGHT);
        maid.getBrain()
            .eraseMemory(MaidBrain.HOME_SCHEDULE_WALK);
        maid.setSchedule(MaidSchedule.ALL);
        if (!maid.getBrain()
            .getMemory(MaidBrain.HOME_SCHEDULE_WALK)
            .isPresent()) throw new AssertionError("night to all");
        world.setWorldTime(1000L);
        maid.getBrain()
            .eraseMemory(MaidBrain.HOME_SCHEDULE_WALK);
        maid.setSchedule(MaidSchedule.DAY);
        if (!maid.getBrain()
            .getMemory(MaidBrain.HOME_SCHEDULE_WALK)
            .isPresent()) throw new AssertionError("all to day");
        world.setWorldTime(13000L);
        MaidTaskEnableEvent event = new MaidTaskEnableEvent(maid.getTask(), maid);
        event.addEnableConditionDesc("home", false);
        event.addEnableConditionDesc("home", m -> !m.isHomeMode());
        maid.setHomeMode(false);
        event.resolveConditions();
        if (event.getEnableConditions()
            .get(0)
            .met()
            || !event.getEnableConditions()
                .get(1)
                .met())
            throw new AssertionError("predicate timing and duplicate keys");
        TileEntityShrine shrine = new TileEntityShrine();
        shrine.insertStorageItem(new ItemStack(Items.paper, 4));
        if (shrine.decrStackSize(0, 0) != null || shrine.extractStorageItem().stackSize != 1
            || shrine.decrStackSize(0, 2).stackSize != 2
            || shrine.getStorageItem().stackSize != 1) throw new AssertionError("shrine extraction");
    }

    private void scenario(String label, int radius, int distance, boolean home, boolean expected) {
        scenario(label, radius, distance, 0, home, 0, expected);
    }

    private void scenario(String label, int radius, int dx, int dy, boolean home, int homeDy, boolean expected) {
        GeneralConfig.maidNonHomeRange = radius;
        List<ChunkCoordinates> routeBlocks = new ArrayList<>();
        int targetX = 32 + dx;
        int targetY = 80 + dy;
        if (dy > 0) buildUpperRoute(targetX, targetY, routeBlocks);
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(32.5D, 80.0D, 32.5D);
        maid.onGround = true;
        maid.setTamed(true);
        require(world.spawnEntityInWorld(maid), label + " spawn actual maid");
        require(world.setBlock(targetX, targetY, 32, ModBlocks.KEYBOARD), label + " place actual keyboard");
        // Check terrain before attaching home: the production navigator deliberately blocks out-of-home nodes.
        requirePath(
            maid,
            maid.getNavigator()
                .getPathToXYZ(targetX + 0.5D, targetY, 32.5D),
            targetX,
            targetY,
            label);
        if (home) {
            maid.setHomeMode(true);
            maid.setHomeArea(32, 80 + homeDy, 32, 6);
        }
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        boolean found = goal.shouldExecute();
        require(found == expected, label + " found=" + found + " expected=" + expected);
        if (found) {
            goal.startExecuting();
            requirePath(
                maid,
                maid.getNavigator()
                    .getPath(),
                targetX,
                targetY,
                label + " chosen");
            goal.resetTask();
        }
        cases++;
        System.out.println("MAID_HOME_RANGE_CASE " + label + " found=" + found);
        world.setBlockToAir(targetX, targetY, 32);
        maid.setDead();
        for (ChunkCoordinates block : routeBlocks) world.setBlockToAir(block.posX, block.posY, block.posZ);
    }

    private void buildUpperRoute(int targetX, int targetY, List<ChunkCoordinates> routeBlocks) {
        int rise = targetY - 80;
        // The compact staircase also stays inside the six-block home used by accepted home scenarios.
        int[][] steps = { { 1, 0 }, { 2, 0 }, { 2, 1 }, { 2, 2 }, { 1, 2 }, { 0, 2 }, { -1, 2 }, { -2, 2 }, { -2, 1 },
            { -2, 0 }, { -2, -1 } };
        require(rise <= steps.length, "staircase supports requested floor");
        for (int step = 0; step < rise; step++) {
            routeBlock(32 + steps[step][0], 80 + step, 32 + steps[step][1], routeBlocks);
        }
        int x = 32 + steps[rise - 1][0];
        int z = 32 + steps[rise - 1][1];
        if (rise <= 4) {
            // Move outside the ascending edge before returning, keeping headroom over its last steps.
            while (x < 35) routeBlock(++x, targetY - 1, z, routeBlocks);
        } else {
            if (z == 34) routeBlock(x, targetY - 1, --z, routeBlocks);
            while (x < 32) routeBlock(++x, targetY - 1, z, routeBlocks);
            while (x > 32) routeBlock(--x, targetY - 1, z, routeBlocks);
        }
        while (z < 32) routeBlock(x, targetY - 1, ++z, routeBlocks);
        while (z > 32) routeBlock(x, targetY - 1, --z, routeBlocks);
        while (x < targetX) routeBlock(++x, targetY - 1, z, routeBlocks);
        while (x > targetX) routeBlock(--x, targetY - 1, z, routeBlocks);
    }

    private void routeBlock(int x, int y, int z, List<ChunkCoordinates> routeBlocks) {
        if (world.getBlock(x, y, z) == Blocks.stone) return;
        require(world.setBlock(x, y, z, Blocks.stone), "place actual staircase support");
        routeBlocks.add(new ChunkCoordinates(x, y, z));
    }

    private static void requirePath(EntityMaid maid, PathEntity path, int targetX, int targetY, String label) {
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        require(
            end != null && Math.abs(end.xCoord - targetX) <= 1
                && Math.abs(end.yCoord - targetY) <= 1
                && Math.abs(end.zCoord - 32) <= 1,
            label + " native route approaches target on the correct floor; start="
                + maid.posX
                + ","
                + maid.boundingBox.minY
                + ","
                + maid.posZ
                + " target="
                + targetX
                + ","
                + targetY
                + ",32 end="
                + (end == null ? "null" : end.xCoord + "," + end.yCoord + "," + end.zCoord));
    }

    private void complete(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException failure) {
            throw new IllegalStateException(failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
