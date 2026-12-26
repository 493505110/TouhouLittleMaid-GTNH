package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.material.Material;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.EnumPlantType;
import net.minecraftforge.common.IPlantable;

import com.github.tartaricacid.touhoulittlemaid.api.task.ISpecialCropHandler;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.task.crop.SpecialCropManager;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskMelon;
import com.github.tartaricacid.touhoulittlemaid.task.TaskNormalFarm;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Normal-farm CROP recognition, production goal planting and legacy seed callbacks. */
@Mod(
    modid = "tlm_farm_seed_smoke",
    name = "Maid normal-farm seed smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFarmSeedSmoke {

    private static final int X = 8, Y = 80, Z = 8;
    private static Block probeCrop;
    private static ProbeSeed cropSeed, plainsSeed, airSeed, nullSeed, vetoSeed;
    private static Item legacySeed;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer world;
    private EntityMaid maid;
    private TaskNormalFarm farm;
    private int ticks, cases;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        probeCrop = new ProbeCrop();
        GameRegistry.registerBlock(probeCrop, "probe_crop");
        cropSeed = seed("crop_seed", probeCrop, EnumPlantType.Crop, 3);
        plainsSeed = seed("plains_seed", Blocks.wheat, EnumPlantType.Plains, 0);
        airSeed = seed("air_seed", Blocks.air, EnumPlantType.Crop, 0);
        nullSeed = seed("null_seed", null, EnumPlantType.Crop, 0);
        vetoSeed = seed("veto_seed", probeCrop, EnumPlantType.Crop, 3);
        legacySeed = new Item().setUnlocalizedName("legacy_seed");
        GameRegistry.registerItem(legacySeed, "legacy_seed");
    }

    private static ProbeSeed seed(String name, Block crop, EnumPlantType type, int metadata) {
        ProbeSeed item = new ProbeSeed(crop, type, metadata);
        item.setUnlocalizedName(name);
        GameRegistry.registerItem(item, name);
        return item;
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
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
            require(MaidTaskManager.get(TaskMelon.ID) instanceof TaskMelon, "separate registered fruit harvest task");
            record(
                "START label=" + System.getProperty("tlm.farm.seed.case", "fixed")
                    + " java="
                    + System.getProperty("java.version")
                    + " directProductionGoal=true schedulerDriven=false");
            runCase(
                "pumpkin_main_hand",
                () -> grow(
                    new ItemStack(Items.pumpkin_seeds, 3),
                    MaidInventory.MAIN_HAND,
                    Blocks.pumpkin_stem,
                    0,
                    false,
                    Blocks.farmland));
            runCase(
                "melon_off_hand_grass",
                () -> grow(
                    new ItemStack(Items.melon_seeds, 3),
                    MaidInventory.OFF_HAND,
                    Blocks.melon_stem,
                    0,
                    true,
                    Blocks.farmland));
            runCase(
                "vanilla_wheat_backpack",
                () -> grow(
                    new ItemStack(Items.wheat_seeds, 3),
                    MaidInventory.EQUIPMENT_SLOTS,
                    Blocks.wheat,
                    0,
                    false,
                    Blocks.farmland));
            runCase("custom_crop_metadata", this::customCrop);
            runCase("non_crop_type_rejected", () -> reject(new ItemStack(plainsSeed, 3)));
            runCase("air_crop_rejected", () -> reject(new ItemStack(airSeed, 3)));
            runCase("null_crop_rejected", () -> reject(new ItemStack(nullSeed, 3)));
            runCase("null_stack_rejected", () -> reject(null));
            runCase("empty_stack_rejected", () -> reject(new ItemStack(cropSeed, 0)));
            runCase("legacy_plain_item_handler", this::legacy);
            runCase("legacy_handler_veto", this::veto);
            runCase(
                "original_nether_wart",
                () -> grow(
                    new ItemStack(Items.nether_wart, 3),
                    MaidInventory.MAIN_HAND,
                    Blocks.nether_wart,
                    0,
                    false,
                    Blocks.soul_sand));
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 12 && this.failures.isEmpty(), "complete farm seed matrix: " + this.failures);
            System.out
                .println("MAID_FARM_SEED_PASS cases=12 registeredTask=true productionGoal=true actualSeedCost=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            for (int x = 4; x <= 12; x++) for (int z = 4; z <= 12; z++) {
                this.world.setBlock(x, Y - 1, z, Blocks.stone);
                for (int y = Y; y <= Y + 2; y++) this.world.setBlockToAir(x, y, z);
            }
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X + 0.5D, Y, Z + 1.34D);
            this.maid.setTamed(true);
            this.maid.setPickupEnabled(false);
            this.maid.setMaidBackpackId("small_backpack");
            this.maid.setHomeMode(true);
            require(this.maid.isHomeMode() && this.maid.hasHome(), "real home-mode restriction");
            require(this.maid.setTask(TaskNormalFarm.ID), "select registered farm task");
            this.maid.forceSpawn = true;
            require(this.world.spawnEntityInWorld(this.maid), "spawn actual maid");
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

    private void grow(ItemStack seed, int slot, Block expectedCrop, int metadata, boolean grass, Block soil) {
        require(this.farm.isSeed(this.maid, seed), "normal farm recognizes supplied seed");
        this.world.setBlock(X, Y - 1, Z, soil, 7, 3);
        this.world.setBlock(X, Y, Z, grass ? Blocks.tallgrass : Blocks.air, grass ? 1 : 0, 3);
        require(this.farm.canPlant(this.maid, X, Y, Z, seed), "actual support accepts plantable");
        this.maid.getMaidInventory()
            .setInventorySlotContents(slot, seed);
        EntityAIBase goal = this.farm.createTask(this.maid);
        require(goal instanceof EntityAIMaidFarm, "registered task production farm goal");
        require(goal.shouldExecute(), "production goal discovers seed and actual planting plot");
        goal.startExecuting();
        require(goal.continueExecuting(), "native plot remains valid");
        goal.updateTask();
        require(
            this.world.getBlock(X, Y, Z) == expectedCrop && this.world.getBlockMetadata(X, Y, Z) == metadata,
            "actual crop/metadata planted");
        ItemStack remaining = this.maid.getMaidInventory()
            .getStackInSlot(slot);
        require(
            remaining != null && remaining.getItem() == seed.getItem() && remaining.stackSize == 2,
            "actual production goal consumes exactly one seed from original slot");
        require(
            this.maid.isSwingInProgress && this.maid.getSwingingHand()
                == (slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND),
            "correct production hand swings");
        goal.resetTask();
        record(
            "PLANTED item=" + Item.itemRegistry.getNameForObject(seed.getItem())
                + " slot="
                + slot
                + " block="
                + Block.blockRegistry.getNameForObject(expectedCrop)
                + " metadata="
                + metadata
                + " remaining="
                + remaining.stackSize
                + " grass="
                + grass);
    }

    private void customCrop() {
        require(!(probeCrop instanceof BlockCrops), "custom CROP plant is genuinely not BlockCrops");
        cropSeed.metadataCalls = 0;
        grow(new ItemStack(cropSeed, 3), MaidInventory.EQUIPMENT_SLOTS, probeCrop, 3, false, Blocks.farmland);
        require(
            cropSeed.metadataCalls == 1 && cropSeed.metadataX == X
                && cropSeed.metadataY == Y
                && cropSeed.metadataZ == Z,
            "metadata queried at actual crop coordinates once");
        require(
            cropSeed.plantX == X && cropSeed.plantY == Y && cropSeed.plantZ == Z,
            "last plant query uses actual crop coordinates");
    }

    private void reject(ItemStack seed) {
        require(!this.farm.isSeed(this.maid, seed), "invalid seed not accepted by normal farm");
        this.world.setBlock(X, Y - 1, Z, Blocks.farmland, 7, 3);
        this.world.setBlockToAir(X, Y, Z);
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, seed);
        ItemStack before = seed == null ? null : seed.copy();
        EntityAIBase goal = this.farm.createTask(this.maid);
        require(!goal.shouldExecute(), "production goal cannot select rejected seed");
        require(this.world.isAirBlock(X, Y, Z), "rejected seed does not place crop");
        require(ItemStack.areItemStacksEqual(before, this.maid.getHeldItem()), "rejected seed remains unchanged");
        require(!this.maid.isSwingInProgress, "no work swing for rejected seed");
    }

    private void legacy() {
        final int[] calls = new int[2];
        SpecialCropManager.addSeed(legacySeed, new ISpecialCropHandler() {

            @Override
            public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
                ++calls[0];
                return x == X && y == Y && z == Z && maid.worldObj.isAirBlock(x, y, z);
            }

            @Override
            public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
                ++calls[1];
                maid.worldObj.setBlock(x, y, z, Blocks.carrots, 4, 3);
            }
        });
        require(!(legacySeed instanceof IPlantable), "legacy plain item relies solely on registered handler");
        grow(new ItemStack(legacySeed, 3), MaidInventory.MAIN_HAND, Blocks.carrots, 4, false, Blocks.farmland);
        require(calls[0] > 0 && calls[1] == 1, "legacy canPlant and virtual void plant retain dispatch");
    }

    private void veto() {
        final int[] calls = new int[1];
        SpecialCropManager.addSeed(vetoSeed, new ISpecialCropHandler() {

            @Override
            public boolean isSeed(EntityMaid maid, ItemStack stack) {
                ++calls[0];
                return false;
            }
        });
        reject(new ItemStack(vetoSeed, 3));
        require(calls[0] > 0, "registered handler can veto default CROP recognition");
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_FARM_SEED " + line);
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

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private interface Scenario {

        void run() throws Exception;
    }

    private static final class ProbeCrop extends Block {

        ProbeCrop() {
            super(Material.plants);
            setBlockName("probe_crop");
        }
    }

    private static final class ProbeSeed extends Item implements IPlantable {

        private final Block crop;
        private final EnumPlantType type;
        private final int metadata;
        private int plantX, plantY, plantZ;
        private int metadataX, metadataY, metadataZ;
        private int metadataCalls;

        ProbeSeed(Block crop, EnumPlantType type, int metadata) {
            this.crop = crop;
            this.type = type;
            this.metadata = metadata;
        }

        @Override
        public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
            return this.type;
        }

        @Override
        public Block getPlant(IBlockAccess world, int x, int y, int z) {
            this.plantX = x;
            this.plantY = y;
            this.plantZ = z;
            return this.crop;
        }

        @Override
        public int getPlantMetadata(IBlockAccess world, int x, int y, int z) {
            ++this.metadataCalls;
            this.metadataX = x;
            this.metadataY = y;
            this.metadataZ = z;
            return this.metadata;
        }
    }
}
