package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.EnumPlantType;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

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

/** MIT. Support block gates and separate seed placement dispatch in an actual WorldServer. */
@Mod(
    modid = "tlm_base_crop_route_smoke",
    name = "Maid base crop route smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBaseCropRouteSmoke {

    private static final int X = 8, Y = 80, Z = 8;
    private static Block crop;
    private static SupportBlock baseAllow, baseVeto, baseDefault, baseNative, baseNativeDeny;
    private static PlantSeed cropSeed, nullPlantSeed, airPlantSeed;
    private static Item allowSeed, vetoSeed, legacySeed, unsupportedSeed;
    private final BaseGate allowBaseGate = new BaseGate(true);
    private final BaseGate vetoBaseGate = new BaseGate(false);
    private final SeedGate allowSeedGate = new SeedGate(true, 2);
    private final SeedGate vetoSeedGate = new SeedGate(false, 2);
    private final LegacyGate legacyGate = new LegacyGate();
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer world;
    private EntityMaid maid;
    private TaskNormalFarm farm;
    private int ticks, cases;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        crop = new Block(Material.plants) {};
        crop.setBlockName("route_crop");
        GameRegistry.registerBlock(crop, "route_crop");
        baseAllow = support("allow_base", false);
        baseVeto = support("veto_base", true);
        baseDefault = support("default_base", true);
        baseNative = support("native_base", true);
        baseNativeDeny = support("native_deny_base", false);
        cropSeed = seed("crop_seed", crop);
        nullPlantSeed = seed("null_plant_seed", null);
        airPlantSeed = seed("air_plant_seed", Blocks.air);
        allowSeed = item("allow_seed");
        vetoSeed = item("veto_seed");
        legacySeed = item("legacy_seed");
        unsupportedSeed = item("unsupported_seed");
    }

    private static SupportBlock support(String name, boolean nativeSupport) {
        SupportBlock block = new SupportBlock(nativeSupport);
        block.setBlockName(name);
        GameRegistry.registerBlock(block, name);
        return block;
    }

    private static PlantSeed seed(String name, Block plant) {
        PlantSeed item = new PlantSeed(plant);
        item.setUnlocalizedName(name);
        GameRegistry.registerItem(item, name);
        return item;
    }

    private static Item item(String name) {
        Item item = new Item().setUnlocalizedName(name);
        GameRegistry.registerItem(item, name);
        return item;
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        SpecialCropManager.addCrop(baseAllow, this.allowBaseGate);
        SpecialCropManager.addCrop(baseVeto, this.vetoBaseGate);
        SpecialCropManager.addCrop(baseDefault, new ISpecialCropHandler() {});
        SpecialCropManager.addSeed(allowSeed, this.allowSeedGate);
        SpecialCropManager.addSeed(vetoSeed, this.vetoSeedGate);
        SpecialCropManager.addSeed(legacySeed, this.legacyGate);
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
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            this.world.setWorldTime(1000L);
            this.world.theChunkProviderServer.loadChunk(0, 0);
            require(MaidTaskManager.get(TaskNormalFarm.ID) instanceof TaskNormalFarm, "registered normal farm");
            this.farm = (TaskNormalFarm) MaidTaskManager.get(TaskNormalFarm.ID);
            record(
                "START label=" + System.getProperty("tlm.base.crop.route.case", "fixed")
                    + " java="
                    + System.getProperty("java.version")
                    + " productionGoal=true schedulerDriven=false");
            runCase("base_only_allow_default_plant", this::baseOnlyAllow);
            runCase("base_only_veto_native_support", this::baseOnlyVeto);
            runCase("base_veto_seed_allow", this::baseVetoSeedAllow);
            runCase("base_allow_seed_veto_cost_two", this::baseAllowSeedVeto);
            runCase("base_changed_before_work", this::baseChanged);
            runCase("legacy_seed_no_base", this::legacyNoBase);
            runCase("seed_veto_no_base", this::seedVetoNoBase);
            runCase(
                "inherited_default_base_handler",
                () -> plant(baseDefault, cropSeed, 3, 1, 3, MaidInventory.MAIN_HAND));
            runCase(
                "native_default_no_base",
                () -> plant(baseNative, cropSeed, 3, 1, 3, MaidInventory.EQUIPMENT_SLOTS));
            runCase("native_refusal_no_base", () -> reject(baseNativeDeny, cropSeed));
            runCase("unsupported_item_direct", () -> directNoPlacement(new ItemStack(unsupportedSeed, 3)));
            runCase("null_stack_direct", () -> directNoPlacement(null));
            runCase("empty_stack_direct", () -> directNoPlacement(new ItemStack(cropSeed, 0)));
            runCase("null_plant_direct", () -> directNoPlacement(new ItemStack(nullPlantSeed, 3)));
            runCase("air_plant_direct", () -> directNoPlacement(new ItemStack(airPlantSeed, 3)));
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 15 && this.failures.isEmpty(), "complete base/seed route matrix: " + this.failures);
            System.out.println("MAID_BASE_CROP_ROUTE_PASS cases=15 registeredTask=true separateGateAndPlant=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            this.allowBaseGate.calls = this.vetoBaseGate.calls = 0;
            this.allowSeedGate.targetGateCalls = this.vetoSeedGate.targetGateCalls = 0;
            this.allowSeedGate.plantCalls = this.vetoSeedGate.plantCalls = 0;
            this.legacyGate.gateCalls = this.legacyGate.plantCalls = 0;
            for (int x = 4; x <= 12; x++) for (int z = 4; z <= 12; z++) {
                this.world.setBlock(x, Y - 1, z, Blocks.stone);
                for (int y = Y; y <= Y + 2; y++) this.world.setBlockToAir(x, y, z);
            }
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X + 0.5D, Y, Z + 1.5D);
            this.maid.setTamed(true);
            this.maid.setPickupEnabled(false);
            this.maid.setMaidBackpackId("small_backpack");
            this.maid.setHomeMode(true);
            require(this.maid.isHomeMode() && this.maid.hasHome(), "real home-mode restriction");
            require(this.maid.setTask(TaskNormalFarm.ID), "select registered normal farm");
            this.maid.forceSpawn = true;
            require(this.world.spawnEntityInWorld(this.maid), "spawn actual maid");
            require(
                this.maid.getDistanceSq(X + 0.5D, Y - 0.5D, Z + 0.5D) < 2.5D * 2.5D,
                "plot within work reach; no native navigation required");
            scenario.run();
            record("CASE_PASS " + name);
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            record("CASE_FAIL " + name + " " + failure);
            failure.printStackTrace();
        } finally {
            if (this.maid != null) this.world.removePlayerEntityDangerously(this.maid);
            this.maid = null;
        }
    }

    private void baseOnlyAllow() {
        require(
            !baseAllow.canSustainPlant(this.world, X, Y - 1, Z, ForgeDirection.UP, cropSeed),
            "native support refuses probe");
        plant(baseAllow, cropSeed, 3, 1, 3, MaidInventory.MAIN_HAND);
        require(this.allowBaseGate.calls > 0, "support gate selected at crop-height coordinates");
    }

    private void baseOnlyVeto() {
        require(
            baseVeto.canSustainPlant(this.world, X, Y - 1, Z, ForgeDirection.UP, cropSeed),
            "native support would accept probe");
        reject(baseVeto, cropSeed);
        require(this.vetoBaseGate.calls > 0, "support gate veto selected");
    }

    private void baseVetoSeedAllow() {
        reject(baseVeto, allowSeed);
        require(
            this.vetoBaseGate.calls > 0 && this.allowSeedGate.targetGateCalls == 0,
            "base veto final; no seed fallback at this target");
        require(this.allowSeedGate.plantCalls == 0, "no seed placement after base veto");
    }

    private void baseAllowSeedVeto() {
        plant(baseAllow, vetoSeed, 4, 2, 5, MaidInventory.OFF_HAND);
        require(
            this.allowBaseGate.calls > 0 && this.vetoSeedGate.targetGateCalls == 0,
            "base allow bypasses seed planting gate at this target");
        require(this.vetoSeedGate.plantCalls == 1, "seed placement dispatched exactly once, explicit cost retained");
    }

    private void baseChanged() {
        this.world.setBlock(X, Y - 1, Z, baseAllow);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(allowSeed, 4));
        EntityAIBase goal = goal();
        require(goal.shouldExecute(), "initial support permits production target");
        this.world.setBlock(X, Y - 1, Z, baseVeto);
        require(goal.continueExecuting(), "a temporarily vetoed plot stays available for retry");
        goal.updateTask();
        require(
            this.world.isAirBlock(X, Y, Z) && this.maid.getHeldItem().stackSize == 4
                && !this.maid.isSwingInProgress
                && this.allowSeedGate.plantCalls == 0,
            "changed support prevents placement, cost and swing");
        require(this.vetoBaseGate.calls > 0, "changed support gate rechecked at work");
        this.world.setBlock(X, Y - 1, Z, baseAllow);
        goal.updateTask();
        require(this.allowSeedGate.plantCalls == 1, "restored support permits exactly one retry");
        goal.resetTask();
    }

    private void legacyNoBase() {
        plant(baseNative, legacySeed, 3, 1, 4, MaidInventory.MAIN_HAND);
        require(
            this.legacyGate.gateCalls > 0 && this.legacyGate.plantCalls == 1,
            "no-base legacy gate and virtual void plant remain usable");
    }

    private void seedVetoNoBase() {
        reject(baseNative, vetoSeed);
        require(
            this.vetoSeedGate.targetGateCalls > 0 && this.vetoSeedGate.plantCalls == 0,
            "no-base seed gate still authoritative");
    }

    private EntityAIBase goal() {
        EntityAIBase goal = this.farm.createTask(this.maid);
        require(goal instanceof EntityAIMaidFarm, "registered task creates actual production goal");
        return goal;
    }

    private void plant(Block support, Item item, int count, int cost, int metadata, int slot) {
        this.world.setBlock(X, Y - 1, Z, support);
        ItemStack seed = new ItemStack(item, count);
        require(this.farm.isSeed(this.maid, seed), "inventory seed accepted");
        this.maid.getMaidInventory()
            .setInventorySlotContents(slot, seed);
        EntityAIBase goal = goal();
        require(goal.shouldExecute(), "production goal selects target");
        goal.startExecuting();
        require(goal.continueExecuting(), "production target remains valid");
        goal.updateTask();
        require(
            this.world.getBlock(X, Y, Z) == crop && this.world.getBlockMetadata(X, Y, Z) == metadata,
            "real crop and metadata placed at crop height");
        ItemStack remaining = this.maid.getMaidInventory()
            .getStackInSlot(slot);
        require(
            remaining != null && remaining.getItem() == item && remaining.stackSize == count - cost,
            "actual inventory uses declared seed cost from original slot");
        require(
            this.maid.isSwingInProgress && this.maid.getSwingingHand()
                == (slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND),
            "correct work hand swings");
        goal.resetTask();
        record("PLANTED slot=" + slot + " cost=" + cost + " metadata=" + metadata);
    }

    private void reject(Block support, Item item) {
        this.world.setBlock(X, Y - 1, Z, support);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(item, 3));
        require(!goal().shouldExecute(), "production goal refuses target");
        require(
            this.world.isAirBlock(X, Y, Z) && this.maid.getHeldItem().stackSize == 3 && !this.maid.isSwingInProgress,
            "rejection leaves world, seed and swing unchanged");
    }

    private void directNoPlacement(ItemStack seed) {
        this.world.setBlock(X, Y - 1, Z, baseAllow);
        ItemStack before = seed == null ? null : seed.copy();
        require(
            !this.farm.isSeed(this.maid, seed),
            "direct API case deliberately excluded from production seed filter");
        require(
            this.farm.canPlant(this.maid, X, Y, Z, seed),
            "custom support gate remains authoritative for direct caller");
        require(
            this.farm.plantAtWorkSite(this.maid, X, Y, Z, seed) == 0,
            "unsupported default placement returns cost zero");
        require(
            this.world.isAirBlock(X, Y, Z) && ItemStack.areItemStacksEqual(before, seed)
                && !this.maid.isSwingInProgress,
            "direct default no-op preserves world and seed");
        record("DIRECT_NOOP item=" + (seed == null ? "null" : Item.itemRegistry.getNameForObject(seed.getItem())));
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_BASE_CROP_ROUTE " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        if (failure != null) failure.printStackTrace();
        try {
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

    private static boolean atTarget(int x, int y, int z) {
        return x == X && y == Y && z == Z;
    }

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private interface Scenario {

        void run() throws Exception;
    }

    private static final class SupportBlock extends Block {

        private final boolean nativeSupport;

        SupportBlock(boolean nativeSupport) {
            super(Material.rock);
            this.nativeSupport = nativeSupport;
        }

        @Override
        public boolean canSustainPlant(IBlockAccess world, int x, int y, int z, ForgeDirection direction,
            IPlantable plantable) {
            return this.nativeSupport;
        }
    }

    private static final class PlantSeed extends Item implements IPlantable {

        private final Block plant;

        PlantSeed(Block plant) {
            this.plant = plant;
        }

        @Override
        public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
            return EnumPlantType.Crop;
        }

        @Override
        public Block getPlant(IBlockAccess world, int x, int y, int z) {
            return this.plant;
        }

        @Override
        public int getPlantMetadata(IBlockAccess world, int x, int y, int z) {
            return 3;
        }
    }

    private static final class BaseGate implements ISpecialCropHandler {

        private final boolean allow;
        private int calls;

        BaseGate(boolean allow) {
            this.allow = allow;
        }

        @Override
        public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            require(atTarget(x, y, z), "base gate retains published crop-height coordinates");
            ++this.calls;
            return this.allow;
        }

        @Override
        public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            throw new AssertionError("base gate must not receive seed placement dispatch");
        }

        @Override
        public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            throw new AssertionError("base gate must not receive work-site placement dispatch");
        }
    }

    private static final class SeedGate implements ISpecialCropHandler {

        private final boolean allow;
        private final int cost;
        private int targetGateCalls, plantCalls;

        SeedGate(boolean allow, int cost) {
            this.allow = allow;
            this.cost = cost;
        }

        @Override
        public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            if (!atTarget(x, y, z)) return false;
            ++this.targetGateCalls;
            return this.allow;
        }

        @Override
        public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            require(atTarget(x, y, z), "seed placement retains crop-height coordinates");
            ++this.plantCalls;
            require(maid.worldObj.setBlock(x, y, z, crop, 5, 3), "seed callback really places crop");
            return this.cost;
        }
    }

    private static final class LegacyGate implements ISpecialCropHandler {

        private int gateCalls, plantCalls;

        @Override
        public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            if (!atTarget(x, y, z)) return false;
            ++this.gateCalls;
            return true;
        }

        @Override
        public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            require(atTarget(x, y, z), "legacy void placement retains crop-height coordinates");
            ++this.plantCalls;
            require(maid.worldObj.setBlock(x, y, z, crop, 4, 3), "legacy callback really places crop");
        }
    }
}
