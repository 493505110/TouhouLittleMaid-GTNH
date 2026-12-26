package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayerFactory;

import com.github.tartaricacid.touhoulittlemaid.api.task.ISpecialCropHandler;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.task.crop.SpecialCropManager;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskNormalFarm;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Real server farm goal lifecycle using native 1.7.10 navigation and inventory. */
@Mod(
    modid = "tlm_farm_lifecycle_smoke",
    name = "Maid farm lifecycle smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFarmLifecycleSmoke {

    private static final int X = 90, Y = 4, Z = 80;
    private static ProbeSeed probeSeed;
    private static final ProbeHandler HANDLER = new ProbeHandler();
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer world;
    private EntityMaid maid;
    private TaskNormalFarm farm;
    private EntityAIBase goal;
    private ItemStack source;
    private int ticks, cases;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        probeSeed = new ProbeSeed();
        probeSeed.setUnlocalizedName("farm_lifecycle_probe_seed");
        GameRegistry.registerItem(probeSeed, "farm_lifecycle_probe_seed");
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        SpecialCropManager.addSeed(probeSeed, HANDLER);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            this.world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            require(this.world != null, "actual Overworld WorldServer");
            require(MaidTaskManager.get(TaskNormalFarm.ID) instanceof TaskNormalFarm, "registered normal farm task");
            this.farm = (TaskNormalFarm) MaidTaskManager.get(TaskNormalFarm.ID);
            for (int cx = 4; cx <= 6; cx++) for (int cz = 4; cz <= 6; cz++) {
                this.world.theChunkProviderServer.loadChunk(cx, cz);
            }
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            this.world.setWorldTime(1000L);
            record(
                "START java=" + System.getProperty("java.version")
                    + " actualWorldServer=true registeredGoal=true explicitPositionControl=true naturalTravel=false");
            runCase("scan_deadlines", this::scanDeadlines);
            runCase("inaccessible_plot_is_skipped", this::inaccessiblePlotIsSkipped);
            runCase("missing_seed_retains_target_then_restored", this::missingSeedRetry);
            runCase("vetoed_candidates_retain_target_then_retry", this::vetoRetry);
            runCase("can_plant_attempt_with_zero_cost_clears_target", this::zeroCostAttempt);
            runCase("harvest_then_replant_in_same_update", this::harvestThenReplant);
            runCase("harvest_without_seed_still_clears_target", this::harvestWithoutSeed);
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 7 && this.failures.isEmpty(), "complete farm lifecycle matrix: " + this.failures);
            System.out.println("MAID_FARM_LIFECYCLE_PASS cases=7 nativeWorld=true explicitPositionControl=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void scanDeadlines() {
        setup(false);
        this.goal = this.farm.createTask(this.maid);
        require(!this.goal.shouldExecute(), "no candidate without seed");
        source(MaidInventory.MAIN_HAND, 4);
        int start = this.maid.ticksExisted;
        do {
            this.maid.ticksExisted++;
        } while (!this.goal.shouldExecute() && this.maid.ticksExisted - start < 241);
        int elapsed = this.maid.ticksExisted - start;
        require(elapsed >= 121 && elapsed <= 240, "failed scan deadline");
        this.goal.resetTask();
        this.maid.ticksExisted += 5;
        require(!this.goal.shouldExecute(), "skip five eligible ticks");
        this.maid.ticksExisted++;
        require(this.goal.shouldExecute(), "selection + six ticks");
        this.maid.ticksExisted += 40;
        this.goal.resetTask();
        require(this.goal.shouldExecute(), "long movement does not restart cooldown");
        this.goal.startExecuting();
        this.goal.updateTask();
        require(this.source.stackSize == 3, "single charge after retry");
    }

    private void inaccessiblePlotIsSkipped() {
        setup(true);
        source(MaidInventory.MAIN_HAND, 4);
        for (int dy = 0; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        this.world.setBlock(X + dx, Y + dy, Z + dz, Blocks.stone, 0, 3);
                    }
                }
            }
        }
        this.goal = this.farm.createTask(this.maid);
        require(!this.goal.shouldExecute(), "shared reachability search rejects the sealed farm plot");
        require(
            this.world.isAirBlock(X, Y, Z) && this.source.stackSize == 4,
            "unreachable plot is neither planted nor charged");
    }

    private void missingSeedRetry() {
        setup(false);
        source(MaidInventory.MAIN_HAND, 4);
        select();
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        require(this.goal.continueExecuting(), "selected work target remains active when its seed is removed");
        this.goal.updateTask();
        require(
            this.world.isAirBlock(X, Y, Z) && !this.maid.isSwingInProgress,
            "missing seed performs no placement or swing and preserves target");
        require(this.goal.continueExecuting(), "target remains available for a later inventory retry");
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, this.source);
        this.goal.updateTask();
        require(this.world.getBlock(X, Y, Z) == Blocks.wheat, "restored seed plants at the retained target");
        require(this.source.stackSize == 3 && this.maid.isSwingInProgress, "successful retry consumes once and swings");
        require(!this.goal.continueExecuting(), "successful planting clears the target");
    }

    private void vetoRetry() {
        setup(false);
        source(MaidInventory.MAIN_HAND, 4);
        ItemStack offhand = new ItemStack(probeSeed, 4);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.OFF_HAND, offhand);
        select();
        HANDLER.allow = false;
        HANDLER.canPlantCalls = 0;
        this.goal.updateTask();
        this.goal.updateTask();
        require(this.goal.continueExecuting(), "all current seed candidates vetoed keeps target");
        require(HANDLER.canPlantCalls == 4, "each retry rechecks both available candidates");
        require(
            this.world.isAirBlock(X, Y, Z) && this.source.stackSize == 4 && !this.maid.isSwingInProgress,
            "vetoed retries have no world, inventory, or swing side effects");
        HANDLER.allow = true;
        this.goal.updateTask();
        require(this.world.getBlock(X, Y, Z) == Blocks.wheat, "lifting the veto retries the same target");
        require(this.source.stackSize == 3 && offhand.stackSize == 4, "first accepted hand is charged once");
        require(!this.goal.continueExecuting(), "accepted planting clears target");
    }

    private void zeroCostAttempt() {
        setup(false);
        HANDLER.zeroCost = true;
        HANDLER.plantCalls = 0;
        source(MaidInventory.MAIN_HAND, 4);
        select();
        this.goal.updateTask();
        require(HANDLER.plantCalls == 1, "canPlant=true invokes custom plant attempt once");
        require(
            this.world.isAirBlock(X, Y, Z) && this.source.stackSize == 4,
            "zero-cost callback leaves block and source stack untouched");
        require(this.maid.isSwingInProgress, "attempt swings even when callback reports zero cost");
        require(!this.goal.continueExecuting(), "attempt clears target even when callback reports zero cost");
    }

    private void harvestThenReplant() {
        setup(false);
        this.world.setBlock(X, Y, Z, Blocks.wheat, 7, 3);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.diamond_hoe));
        source(MaidInventory.EQUIPMENT_SLOTS, 4);
        select();
        this.goal.updateTask();
        require(
            this.world.getBlock(X, Y, Z) == Blocks.wheat && this.world.getBlockMetadata(X, Y, Z) == 2,
            "mature crop is removed and replacement crop planted in one update");
        require(
            this.source.stackSize == 3 && this.maid.isSwingInProgress,
            "same-update harvest and planting retain one seed cost and work swing");
        require(!this.goal.continueExecuting(), "same-update harvest and planting clear target");
    }

    private void harvestWithoutSeed() {
        setup(false);
        this.world.setBlock(X, Y, Z, Blocks.wheat, 7, 3);
        select();
        this.goal.updateTask();
        require(
            this.world.getBlock(X, Y, Z) == Blocks.wheat && this.world.getBlockMetadata(X, Y, Z) == 0
                && this.maid.isSwingInProgress,
            "successful no-seed harvest regrows crop and swings");
        require(!this.goal.continueExecuting(), "successful harvest clears target when no seed follows");
    }

    private void setup(boolean far) {
        cleanup();
        HANDLER.zeroCost = false;
        HANDLER.allow = true;
        HANDLER.canPlantCalls = 0;
        HANDLER.plantCalls = 0;
        for (int px = X - 11; px <= X + 1; px++) for (int pz = Z - 2; pz <= Z + 2; pz++) {
            this.world.setBlock(px, Y - 1, pz, Blocks.stone, 0, 3);
            this.world.setBlockToAir(px, Y, pz);
            this.world.setBlockToAir(px, Y + 1, pz);
        }
        this.world.setBlock(X, Y - 1, Z, Blocks.farmland, 7, 3);
        this.maid = new EntityMaid(this.world);
        this.maid.setPosition(X + (far ? -9.5D : 0.5D), Y, Z + 0.5D);
        this.maid.setTamed(true);
        EntityPlayer owner = FakePlayerFactory.getMinecraft(this.world);
        this.maid.setMaidOwner(owner);
        this.maid.setPickupEnabled(false);
        this.maid.setMaidBackpackId("small_backpack");
        this.maid.setSchedulePoint("work", X, Y, Z);
        this.maid.setSchedulePoint("idle", X, Y, Z);
        this.maid.setSchedulePoint("rest", X, Y, Z);
        this.maid.setScheduleDimension(this.world.provider.dimensionId);
        this.maid.setScheduleConfigured(true);
        this.maid.setHomeMode(true);
        this.maid.setHomeArea(X, Y, Z, 16);
        require(this.maid.setTask(TaskNormalFarm.ID), "select registered normal-farm task");
        this.maid.forceSpawn = true;
        this.maid.onGround = true;
        require(this.world.spawnEntityInWorld(this.maid), "spawn real farm maid");
        require(this.maid.hasHome() && this.maid.isHomeMode(), "real home restriction is active");
    }

    private void source(int slot, int count) {
        this.source = new ItemStack(probeSeed, count);
        this.maid.getMaidInventory()
            .setInventorySlotContents(slot, this.source);
        require(this.farm.isSeed(this.maid, this.source), "registered probe seed recognized by production task");
    }

    private void select() {
        this.goal = this.farm.createTask(this.maid);
        require(
            this.goal instanceof EntityAIMaidFarm && this.goal.shouldExecute(),
            "registered production goal selects plot");
        this.goal.startExecuting();
        require(this.goal.continueExecuting(), "selected farm goal remains valid");
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            scenario.run();
            record("CASE_PASS " + name);
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            record("CASE_FAIL " + name + " " + failure);
            failure.printStackTrace();
        } finally {
            cleanup();
        }
    }

    private void cleanup() {
        if (this.goal != null) this.goal.resetTask();
        this.goal = null;
        if (this.maid != null) this.world.removePlayerEntityDangerously(this.maid);
        this.maid = null;
        if (this.world != null) {
            this.world.setBlockToAir(X, Y, Z);
            this.world.setBlockToAir(X, Y + 1, Z);
            this.world.setBlock(X, Y - 1, Z, Blocks.stone, 0, 3);
        }
        this.source = null;
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_FARM_LIFECYCLE " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        if (failure != null) failure.printStackTrace();
        try {
            cleanup();
            record(failure == null ? "PASS" : "FAIL " + failure);
            Files.write(Paths.get("observations.txt"), this.observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable outputFailure) {
            outputFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private interface Scenario {

        void run() throws Exception;
    }

    private static final class ProbeSeed extends Item {
    }

    private static final class ProbeHandler implements ISpecialCropHandler {

        private boolean allow;
        private boolean zeroCost;
        private int canPlantCalls;
        private int plantCalls;

        @Override
        public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            ++this.canPlantCalls;
            return this.allow && maid.worldObj.isAirBlock(x, y, z)
                && maid.worldObj.getBlock(x, y - 1, z) == Blocks.farmland;
        }

        @Override
        public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            ++this.plantCalls;
            if (this.zeroCost) return 0;
            this.plant(maid, x, y, z, seed);
            return 1;
        }

        @Override
        public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            maid.worldObj.setBlock(x, y, z, Blocks.wheat, 2, 3);
        }
    }
}
