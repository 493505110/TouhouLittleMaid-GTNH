package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidHome;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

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
            for (int x = 20; x <= 58; x++) for (int z = 29; z <= 35; z++) {
                world.setBlock(x, 79, z, Blocks.stone);
                for (int y = 80; y <= 83; y++) world.setBlockToAir(x, y, z);
            }
            scenario("default_8_rejects_10", 8, 10, false, false);
            scenario("extended_20_accepts_16", 20, 16, false, true);
            scenario("reduced_4_rejects_6", 4, 6, false, false);
            scenario("configured_12_accepts_10", 12, 10, false, true);
            scenario("home_6_ignores_nonhome_3", 3, 5, true, true);
            scenario("home_6_rejects_10_despite_nonhome_20", 20, 10, true, false);
            System.out.println("MAID_HOME_RANGE_PASS cases=6 productionGoal=true nativePaths=true");
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_HOME_RANGE_FAIL " + failure);
            complete("FAIL");
        } finally {
            GeneralConfig.maidNonHomeRange = previousRange;
        }
    }

    private void scenario(String label, int radius, int distance, boolean home, boolean expected) {
        GeneralConfig.maidNonHomeRange = radius;
        EntityMaid maid = new EntityMaid(world);
        maid.setPosition(32.5D, 80.0D, 32.5D);
        maid.onGround = true;
        maid.setTamed(true);
        require(world.spawnEntityInWorld(maid), label + " spawn actual maid");
        if (home) {
            maid.setHomeMode(true);
            maid.setHomeArea(32, 80, 32, 6);
        }
        maid.getBrain()
            .tick();
        int targetX = 32 + distance;
        require(world.setBlock(targetX, 80, 32, ModBlocks.KEYBOARD), label + " place actual keyboard");
        EntityAIMaidHome goal = new EntityAIMaidHome(maid);
        boolean found = goal.shouldExecute();
        require(found == expected, label + " found=" + found + " expected=" + expected);
        if (found) {
            goal.startExecuting();
            PathPoint end = maid.getNavigator()
                .getPath()
                .getFinalPathPoint();
            require(end != null && Math.abs(end.xCoord - targetX) <= 1, label + " native route approaches target");
            goal.resetTask();
        }
        System.out.println("MAID_HOME_RANGE_CASE " + label + " found=" + found);
        world.setBlockToAir(targetX, 80, 32);
        maid.setDead();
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
