package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.entity.item.EntityBoat;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldManager;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidTaskEnableEvent;
import com.github.tartaricacid.touhoulittlemaid.block.BlockMaidBed;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHome;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidPanic;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidReturnHome;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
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
            verifyReturn();
            verifyHurt();
            verifySleep();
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

    private void verifyHurt() {
        EntityMaid maid = new EntityMaid(world);
        maid.setTamed(true);
        maid.setPosition(38.5, 80, 32.5);
        require(maid.attackEntityFrom(DamageSource.generic, 1), "first hit");
        require(maid.getPanicTicks() == 100, "start hurt window");
        MaidBrain brain = maid.getBrain();
        brain.tick();
        require(
            brain.getActivity() == MaidActivity.PANIC && !new EntityAIMaidPanic(maid).shouldExecute(),
            "hurt without a flee target");
        require(
            !maid.attackEntityFrom(DamageSource.generic, 1) && maid.getPanicTicks() == 99,
            "rejected hit does not refresh");
        require(
            maid.attackEntityFrom(DamageSource.generic, 2) && maid.getPanicTicks() == 100,
            "stronger hit refreshes");
        for (int i = 0; i < 99; i++) brain.tick();
        require(maid.getPanicTicks() == 1 && brain.getActivity() == MaidActivity.PANIC, "last hurt tick");
        brain.tick();
        require(!maid.isPanicActive() && brain.getActivity() != MaidActivity.PANIC, "hurt expires");
        System.out.println("MAID_HURT_MEMORY_PASS");
    }

    private void verifyBedChoice() {
        world.setBlock(40, 80, 33, ModBlocks.MAID_BED, 0, 2);
        world.setBlock(40, 80, 32, ModBlocks.MAID_BED, 8, 2);
        for (int x = 31; x <= 33; x++) for (int z = 31; z <= 34; z++) {
            if (x == 32 && (z == 32 || z == 33)) continue;
            for (int y = 80; y <= 82; y++) world.setBlock(x, y, z, Blocks.stone);
        }
        EntityMaid maid = new EntityMaid(world);
        maid.setTamed(true);
        maid.setPosition(35.5, 80, 32.5);
        maid.onGround = true;
        maid.setSchedule(MaidSchedule.DAY);
        maid.getBrain()
            .tick();
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        require(goal.shouldExecute(), "reachable far bed");
        goal.startExecuting();
        maid.setPosition(39.5, 80, 32.5);
        goal.updateTask();
        require(
            maid.ridingEntity instanceof EntitySit && BlockMaidBed.isOccupied(world.getBlockMetadata(40, 80, 32))
                && !BlockMaidBed.isOccupied(world.getBlockMetadata(32, 80, 32)),
            "skip sealed nearer bed");
        EntitySit seat = (EntitySit) maid.ridingEntity;
        maid.hurtTime = 1;
        seat.onUpdate();
        for (int x = 31; x <= 33; x++) for (int z = 31; z <= 34; z++) {
            if (x == 32 && (z == 32 || z == 33)) continue;
            for (int y = 80; y <= 82; y++) world.setBlockToAir(x, y, z);
        }
        world.setBlockToAir(40, 80, 32);
        world.setBlockToAir(40, 80, 33);
        System.out.println("MAID_BED_CHOICE_PASS");
    }

    private void verifySleep() {
        world.setWorldTime(18000L);
        world.setBlock(32, 80, 33, ModBlocks.MAID_BED, 0, 2);
        world.setBlock(32, 80, 32, ModBlocks.MAID_BED, 8, 2);
        verifyBedChoice();
        EntityMaid[] sleepers = { new EntityMaid(world), new EntityMaid(world) };
        EntityAIMaidHome[] goals = new EntityAIMaidHome[2];
        for (int i = 0; i < 2; i++) {
            EntityMaid maid = sleepers[i];
            maid.setTamed(true);
            maid.setPosition(34.5, 80, 32.5);
            maid.onGround = true;
            maid.setSchedule(MaidSchedule.DAY);
            maid.getBrain()
                .tick();
            goals[i] = new EntityAIMaidHome(maid);
            require(goals[i].shouldExecute(), "select bed " + i);
            goals[i].startExecuting();
            goals[i].updateTask();
            require(maid.ridingEntity == null, "two horizontal blocks");
            maid.setPosition(33.5, 80, 32.5);
        }
        goals[0].updateTask();
        goals[1].updateTask();
        require(
            sleepers[0].ridingEntity instanceof EntitySit && sleepers[1].ridingEntity == null
                && BlockMaidBed.isOccupied(world.getBlockMetadata(32, 80, 32)),
            "bed reserved once");
        EntitySit seat = (EntitySit) sleepers[0].ridingEntity;
        seat.onUpdate();
        require(!seat.isDead, "sleep before injury");
        sleepers[0].hurtTime = 1;
        seat.onUpdate();
        require(
            seat.isDead && sleepers[0].ridingEntity == null
                && !BlockMaidBed.isOccupied(world.getBlockMetadata(32, 80, 32)),
            "injury releases bed");
        world.setBlockToAir(32, 80, 32);
        world.setBlockToAir(32, 80, 33);
        world.setWorldTime(13000L);
        System.out.println("MAID_SLEEP_RACE_PASS");
    }

    private void verifyReturn() {
        EntityMaid maid = new EntityMaid(world);
        maid.setTamed(true);
        maid.onGround = true;
        maid.setPosition(38.5, 80, 32.5);
        for (String point : new String[] { "work", "idle", "rest" }) maid.setSchedulePoint(point, 32, 80, 32);
        maid.setScheduleDimension(0);
        maid.setScheduleConfigured(true);
        maid.setHomeMode(true);
        maid.setSchedule(MaidSchedule.NIGHT);
        maid.getBrain()
            .tick();
        EntityAIMaidReturnHome goal = new EntityAIMaidReturnHome(maid);
        for (int i = 0; i < 3; i++) {
            world.setWorldTime(i == 1 ? 1000L : 13000L);
            maid.ticksExisted += 40;
            maid.getBrain()
                .eraseMemory(MaidBrain.HOME_SCHEDULE_WALK);
            if (i < 2) maid.setSchedule(i == 0 ? MaidSchedule.ALL : MaidSchedule.DAY);
            maid.getBrain()
                .tick();
            maid.setHomeArea(32, 80, 32, 12);
            require(
                maid.getBrain()
                    .getMemory(MaidBrain.HOME_SCHEDULE_WALK)
                    .isPresent(),
                "phase " + i);
            maid.mountEntity(new EntityBoat(world));
            require(!goal.shouldExecute(), "mounted");
            maid.mountEntity(null);
            maid.mountEntity(new EntitySit(world));
            require(!goal.shouldExecute(), "seated");
            maid.mountEntity(null);
            maid.setPosition(38.5, 80, 32.5);
            maid.onGround = true;
            require(goal.shouldExecute(), "return " + i);
            goal.startExecuting();
            require(goal.continueExecuting(), "walk " + i);
            maid.rotationYawHead = maid.renderYawOffset = 0;
            goal.updateTask();
            maid.getLookHelper()
                .onUpdateLook();
            require(maid.rotationYawHead > 0, "look west " + i);
            goal.resetTask();
        }
        maid.setPosition(54.5, 80, 32.5);
        maid.setHomeArea(32, 80, 32, 6);
        require(
            maid.getNavigator()
                .tryMoveToXYZ(32.5, 80, 32.5, 1.4),
            "center path");
        require(goal.shouldExecute(), "far");
        goal.startExecuting();
        goal.updateTask();
        require(maid.posX == 54.5, "keep center path");
        goal.resetTask();
        maid.getRNG()
            .setSeed(42L);
        goal.startExecuting();
        goal.updateTask();
        require(maid.isWithinHomeDistanceCurrentPosition() && maid.posY == 80, "safe teleport");
        for (int floor : new int[] { 80, 78, 79 }) {
            for (int x = 30; x <= 34; x++) for (int z = 30; z <= 34; z++) {
                for (int y = 78; y <= 80; y++) world.setBlock(x, y, z, y <= floor ? Blocks.stone : Blocks.air);
            }
            maid.setPosition(54.5, 80, 32.5);
            maid.getRNG()
                .setSeed(42L);
            List<List<Double>> sounds = new ArrayList<>();
            WorldManager listener = new WorldManager(MinecraftServer.getServer(), world) {

                @Override
                public void playSound(String name, double x, double y, double z, float volume, float pitch) {
                    if ("mob.endermen.portal".equals(name)) {
                        require(volume == 1 && pitch == 1, "portal volume and pitch");
                        sounds.add(Arrays.asList(x, y, z));
                    }
                }
            };
            world.addWorldAccess(listener);
            try {
                require(maid.teleportToHome() && maid.posY == floor + 1, "landing floor " + floor);
            } finally {
                world.removeWorldAccess(listener);
            }
            require(
                sounds.equals(
                    Arrays.asList(Arrays.asList(54.5, 80.0, 32.5), Arrays.asList(maid.posX, maid.posY, maid.posZ))),
                "ordered portal sounds " + sounds);
        }
        System.out.println("MAID_RETURN_PASS phases=3");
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
