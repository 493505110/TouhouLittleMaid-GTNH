package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.EnumSkyBlock;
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
import com.github.tartaricacid.touhoulittlemaid.task.TaskNormalFarm;
import com.github.tartaricacid.touhoulittlemaid.util.MaidBlockPlacement;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/** MIT. Real light propagation and production farm placement, with explicitly labelled direct helper control. */
@Mod(
    modid = "tlm_farm_survival_smoke",
    name = "Maid farm survival smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFarmSurvivalSmoke {

    private static final int X = 16, Y = 80, Z = 16;
    private static Block extensionCrop;
    private static Item extensionSeed, inheritedSeed, customSeed, wheatBlockItem;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer overworld, nether, world;
    private EntityMaid maid;
    private EntityAIBase goal;
    private TaskNormalFarm farm;
    private ItemStack source;
    private int x, y, z, slot, ticks, cases, customCalls;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        extensionCrop = new ExtensionCrop().setBlockName("survival_extension_crop");
        GameRegistry.registerBlock(extensionCrop, "survival_extension_crop");
        extensionSeed = registerSeed("survival_extension_seed", extensionCrop);
        inheritedSeed = registerSeed("survival_inherited_wheat", Blocks.wheat);
        customSeed = new Item().setUnlocalizedName("survival_custom_wheat");
        GameRegistry.registerItem(customSeed, "survival_custom_wheat");
        wheatBlockItem = new ItemBlock(Blocks.wheat).setUnlocalizedName("survival_wheat_block_item");
        GameRegistry.registerItem(wheatBlockItem, "survival_wheat_block_item");
    }

    private static Item registerSeed(String name, Block plant) {
        Item seed = new PlantSeed(plant).setUnlocalizedName(name);
        GameRegistry.registerItem(seed, name);
        return seed;
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        SpecialCropManager.addSeed(inheritedSeed, new ISpecialCropHandler() {});
        SpecialCropManager.addSeed(customSeed, new ISpecialCropHandler() {

            @Override
            public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
                return maid.worldObj.isAirBlock(x, y, z) && maid.worldObj.getBlock(x, y - 1, z) == Blocks.farmland;
            }

            @Override
            public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
                ++customCalls;
                require(seed == source, "custom callback receives real source stack");
                require(maid.worldObj.setBlock(x, y, z, Blocks.wheat, 2, 3), "custom callback actually places wheat");
            }
        });
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) return;
        try {
            setup();
            runCase("wheat_raw7_refused", () -> boundary(Items.wheat_seeds, Blocks.wheat, 7, MaidInventory.MAIN_HAND));
            runCase("carrot_raw7_refused", () -> boundary(Items.carrot, Blocks.carrots, 7, MaidInventory.OFF_HAND));
            runCase(
                "potato_raw7_refused",
                () -> boundary(Items.potato, Blocks.potatoes, 7, MaidInventory.EQUIPMENT_SLOTS));
            runCase("wheat_raw8_allowed", () -> boundary(Items.wheat_seeds, Blocks.wheat, 8, MaidInventory.MAIN_HAND));
            runCase("carrot_raw8_allowed", () -> boundary(Items.carrot, Blocks.carrots, 8, MaidInventory.OFF_HAND));
            runCase(
                "potato_raw8_allowed",
                () -> boundary(Items.potato, Blocks.potatoes, 8, MaidInventory.EQUIPMENT_SLOTS));
            runCase("night_roof_uses_raw_not_daylight_adjusted", this::nightRoof);
            runCase("nether_heightmap_sky_does_not_bypass_darkness", this::netherControl);
            runCase(
                "dark_pumpkin_stem_keeps_native_rule",
                () -> darkOther(Items.pumpkin_seeds, Blocks.pumpkin_stem, Blocks.farmland));
            runCase(
                "dark_melon_stem_keeps_native_rule",
                () -> darkOther(Items.melon_seeds, Blocks.melon_stem, Blocks.farmland));
            runCase(
                "dark_nether_wart_keeps_native_rule",
                () -> darkOther(Items.nether_wart, Blocks.nether_wart, Blocks.soul_sand));
            runCase(
                "dark_extension_blockcrops_keeps_own_rule",
                () -> darkOther(extensionSeed, extensionCrop, Blocks.farmland));
            runCase("custom_seed_override_keeps_own_rule", this::customOverride);
            runCase("inherited_default_seed_handler_obeys_survival", this::inheritedDefault);
            runCase("work_time_light_rechecked_in_both_directions", this::workTimeChange);
            runCase("direct_itemblock_place_entry_shares_survival", this::directPlace);
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 16 && this.failures.isEmpty(), "complete farm survival matrix: " + this.failures);
            System.out.println(
                "MAID_FARM_SURVIVAL_PASS cases=16 productionCases=15 directHelperCases=1 realLightPropagation=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void setup() {
        this.overworld = MinecraftServer.getServer()
            .worldServerForDimension(0);
        this.nether = MinecraftServer.getServer()
            .worldServerForDimension(-1);
        require(
            this.overworld != null && this.nether != null && this.nether.provider.hasNoSky,
            "actual Overworld and Nether servers");
        require(MaidTaskManager.get(TaskNormalFarm.ID) instanceof TaskNormalFarm, "registered normal farm task");
        this.farm = (TaskNormalFarm) MaidTaskManager.get(TaskNormalFarm.ID);
        loadLightNeighborhood(this.overworld, X, Z);
        loadLightNeighborhood(this.overworld, 64, Z);
        loadLightNeighborhood(this.nether, X, Z);
        this.overworld.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        this.overworld.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        this.nether.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        night(this.overworld);
        // Sealed air chamber with a real stone roof/walls; no light-map writes.
        for (int bx = 6; bx <= 28; bx++) for (int bz = 10; bz <= 22; bz++) for (int by = Y - 1; by <= Y + 4; by++) {
            boolean shell = bx == 6 || bx == 28 || bz == 10 || bz == 22 || by == Y - 1 || by == Y + 4;
            this.overworld.setBlock(bx, by, bz, shell ? Blocks.stone : Blocks.air, 0, 2);
        }
        // Detached roof for genuine nighttime lateral skylight, open on every side.
        for (int bx = 57; bx <= 71; bx++) for (int bz = 9; bz <= 23; bz++) {
            this.overworld.setBlock(bx, Y - 1, bz, Blocks.stone, 0, 2);
            for (int by = Y; by < Y + 4; by++) this.overworld.setBlockToAir(bx, by, bz);
            this.overworld.setBlock(bx, Y + 4, bz, Blocks.stone, 0, 2);
        }
        for (int cx = 0; cx <= 1; cx++) for (int cz = 0; cz <= 1; cz++) this.overworld.getChunkFromChunkCoords(cx, cz)
            .generateSkylightMap();
        for (int cx = 3; cx <= 4; cx++) for (int cz = 0; cz <= 1; cz++) this.overworld.getChunkFromChunkCoords(cx, cz)
            .generateSkylightMap();
        relight(this.overworld, 7, Y, 11, 27, Y + 3, 21);
        relight(this.overworld, 55, Y, 7, 73, Y + 4, 25);
        // Above the real Nether ceiling. Native height-map sees the sky; provider still has no sky engine.
        for (int bx = X - 2; bx <= X + 9; bx++) for (int bz = Z - 2; bz <= Z + 2; bz++) {
            this.nether.setBlock(bx, 199, bz, Blocks.stone, 0, 2);
            for (int by = 200; by < 256; by++) this.nether.setBlockToAir(bx, by, bz);
        }
        this.nether.getChunkFromChunkCoords(1, 1)
            .generateSkylightMap();
        relight(this.nether, X - 1, 200, Z - 1, X + 8, 203, Z + 1);
        record(
            "START label=" + System.getProperty("tlm.farm.survival.case", "fixed")
                + " java="
                + System.getProperty("java.version")
                + " directGoal=true naturalTravel=false manualLightmap=false");
    }

    private static void loadLightNeighborhood(WorldServer world, int x, int z) {
        for (int cx = (x >> 4) - 2; cx <= (x >> 4) + 2; cx++)
            for (int cz = (z >> 4) - 2; cz <= (z >> 4) + 2; cz++) world.theChunkProviderServer.loadChunk(cx, cz);
    }

    private static void night(WorldServer world) {
        world.setWorldTime(18000L);
        world.skylightSubtracted = world.calculateSkylightSubtracted(1.0F);
    }

    private static void relight(WorldServer world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        require(
            world.checkChunksExist(minX - 17, minY - 17, minZ - 17, maxX + 17, maxY + 17, maxZ + 17),
            "native light propagation has its complete loaded 17-block neighborhood");
        for (int pass = 0; pass < 2; pass++) for (int bx = minX; bx <= maxX; bx++)
            for (int bz = minZ; bz <= maxZ; bz++) for (int by = minY; by <= maxY; by++)
                require(world.func_147451_t(bx, by, bz), "native light update is available in loaded world");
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
        if (this.world != null) this.world.setBlockToAir(this.x, this.y, this.z);
        this.source = null;
    }

    private void plot(WorldServer selectedWorld, int px, int py, int pz, Block soil) {
        cleanup();
        this.world = selectedWorld;
        this.x = px;
        this.y = py;
        this.z = pz;
        selectedWorld.setBlock(px, py - 1, pz, soil, soil == Blocks.farmland ? 7 : 0, 3);
        selectedWorld.setBlockToAir(px, py, pz);
        this.maid = new EntityMaid(selectedWorld);
        this.maid.setPosition(px + 0.5D, py, pz + 1.5D);
        this.maid.setTamed(true);
        this.maid.setPickupEnabled(false);
        this.maid.setMaidBackpackId("small_backpack");
        this.maid.setSchedulePoint("work", px, py, pz);
        this.maid.setSchedulePoint("idle", px, py, pz);
        this.maid.setSchedulePoint("rest", px, py, pz);
        this.maid.setScheduleDimension(selectedWorld.provider.dimensionId);
        this.maid.setScheduleConfigured(true);
        this.maid.setHomeMode(true);
        require(this.maid.setTask(TaskNormalFarm.ID), "select registered production normal farm");
        this.maid.forceSpawn = true;
        require(selectedWorld.spawnEntityInWorld(this.maid), "spawn real farm maid");
        require(
            this.maid.hasHome() && this.maid.isHomeMode()
                && this.maid.getDistanceSq(px + 0.5D, py - 0.5D, pz + 0.5D) < 2.5D * 2.5D,
            "actual plot inside home and interaction reach");
    }

    private void source(Item item, int selectedSlot) {
        this.slot = selectedSlot;
        this.source = new ItemStack(item, 4);
        this.maid.getMaidInventory()
            .setInventorySlotContents(selectedSlot, this.source);
        require(this.farm.isSeed(this.maid, this.source), "real normal-farm seed recognition");
    }

    private void select() {
        this.goal = this.farm.createTask(this.maid);
        require(
            this.goal instanceof EntityAIMaidFarm && this.goal.shouldExecute(),
            "production goal selects soil-valid target even below placement survival threshold");
        this.goal.startExecuting();
        require(this.goal.continueExecuting(), "production target remains valid before actual work");
    }

    private void result(Block crop, boolean success) {
        require(
            success ? this.world.getBlock(this.x, this.y, this.z) == crop
                : this.world.isAirBlock(this.x, this.y, this.z),
            "real world crop placement matches survival result");
        require(
            this.maid.getMaidInventory()
                .getStackInSlot(this.slot) == this.source && this.source.stackSize == (success ? 3 : 4)
                && this.maid.isSwingInProgress == success,
            "real source slot count and swing match one action or refusal");
        if (success) require(
            this.maid.getSwingingHand()
                == (this.slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND),
            "actual source hand swings");
    }

    private void chamberLight(int raw) {
        this.overworld.setBlockToAir(X + 7, Y, Z);
        this.overworld.setBlockToAir(X + 8, Y, Z);
        if (raw == 8) this.overworld.setBlock(X + 7, Y, Z, Blocks.glowstone, 0, 3);
        else if (raw == 7) this.overworld.setBlock(X + 8, Y, Z, Blocks.glowstone, 0, 3);
        else require(raw == 0, "known real-source light fixture");
        relight(this.overworld, X - 1, Y, Z - 1, X + 8, Y + 2, Z + 1);
        require(
            this.overworld.getFullBlockLightValue(X, Y, Z) == raw
                && this.overworld.getSavedLightValue(EnumSkyBlock.Sky, X, Y, Z) == 0
                && !this.overworld.canBlockSeeTheSky(X, Y, Z),
            "sealed room has exact native raw light and no sky");
    }

    private void light(String phase) {
        record(
            "LIGHT phase=" + phase
                + " dim="
                + this.world.provider.dimensionId
                + " pos="
                + this.x
                + ","
                + this.y
                + ","
                + this.z
                + " raw="
                + this.world.getFullBlockLightValue(this.x, this.y, this.z)
                + " adjusted="
                + this.world.getBlockLightValue_do(this.x, this.y, this.z, false)
                + " savedSky="
                + this.world.getSavedLightValue(EnumSkyBlock.Sky, this.x, this.y, this.z)
                + " savedBlock="
                + this.world.getSavedLightValue(EnumSkyBlock.Block, this.x, this.y, this.z)
                + " heightmapSeeSky="
                + this.world.canBlockSeeTheSky(this.x, this.y, this.z)
                + " hasNoSky="
                + this.world.provider.hasNoSky);
    }

    private void boundary(Item seed, Block crop, int raw, int hand) {
        plot(this.overworld, X, Y, Z, Blocks.farmland);
        chamberLight(raw);
        light("boundary");
        source(seed, hand);
        select();
        this.goal.updateTask();
        result(crop, raw >= 8);
    }

    private void nightRoof() {
        int targetX = -1, targetZ = -1;
        for (int bx = 58; bx <= 70 && targetX < 0; bx++) for (int bz = 10; bz <= 22; bz++) {
            int raw = this.overworld.getFullBlockLightValue(bx, Y, bz);
            if (!this.overworld.canBlockSeeTheSky(bx, Y, bz) && raw >= 8
                && this.overworld.getBlockLightValue_do(bx, Y, bz, false) < 8
                && this.overworld.getSavedLightValue(EnumSkyBlock.Block, bx, Y, bz) == 0) {
                targetX = bx;
                targetZ = bz;
                break;
            }
        }
        require(
            targetX >= 0,
            "native roof propagation provides scattered sky bright enough only before daylight subtraction");
        plot(this.overworld, targetX, Y, targetZ, Blocks.farmland);
        light("night_roof");
        require(
            !this.world.canBlockSeeTheSky(this.x, this.y, this.z)
                && this.world.getFullBlockLightValue(this.x, this.y, this.z) >= 8
                && this.world.getBlockLightValue_do(this.x, this.y, this.z, false) < 8,
            "native nighttime scattered-light precondition");
        source(Items.wheat_seeds, MaidInventory.MAIN_HAND);
        select();
        this.goal.updateTask();
        result(Blocks.wheat, true);
    }

    private void netherControl() {
        plot(this.nether, X, 200, Z, Blocks.farmland);
        this.nether.setBlockToAir(X + 7, 200, Z);
        relight(this.nether, X - 1, 200, Z - 1, X + 8, 202, Z + 1);
        light("nether_dark");
        require(
            this.nether.provider.hasNoSky && this.nether.canBlockSeeTheSky(X, 200, Z)
                && this.nether.getFullBlockLightValue(X, 200, Z) == 0,
            "actual Nether raw0 despite legacy heightmap sky visibility");
        source(Items.wheat_seeds, MaidInventory.MAIN_HAND);
        select();
        this.goal.updateTask();
        result(Blocks.wheat, false);
        this.goal = null;
        this.nether.setBlock(X + 7, 200, Z, Blocks.glowstone, 0, 3);
        relight(this.nether, X - 1, 200, Z - 1, X + 8, 202, Z + 1);
        light("nether_lit");
        require(this.nether.getFullBlockLightValue(X, 200, Z) == 8, "actual Nether source gives boundary raw8");
        select();
        this.goal.updateTask();
        result(Blocks.wheat, true);
    }

    private void darkOther(Item seed, Block crop, Block soil) {
        plot(this.overworld, X, Y, Z, soil);
        chamberLight(0);
        light("dark_other");
        source(seed, MaidInventory.EQUIPMENT_SLOTS);
        select();
        this.goal.updateTask();
        result(crop, true);
    }

    private void customOverride() {
        this.customCalls = 0;
        darkOther(customSeed, Blocks.wheat, Blocks.farmland);
        require(
            this.customCalls == 1 && this.world.getBlockMetadata(X, Y, Z) == 2,
            "custom void handler retains independent placement behavior and one-seed cost");
    }

    private void inheritedDefault() {
        plot(this.overworld, X, Y, Z, Blocks.farmland);
        chamberLight(0);
        light("inherited_default");
        source(inheritedSeed, MaidInventory.OFF_HAND);
        select();
        this.goal.updateTask();
        result(Blocks.wheat, false);
    }

    private void workTimeChange() {
        plot(this.overworld, X, Y, Z, Blocks.farmland);
        chamberLight(8);
        source(Items.wheat_seeds, MaidInventory.MAIN_HAND);
        select();
        chamberLight(7);
        light("selected8_work7");
        this.goal.updateTask();
        result(Blocks.wheat, false);
        this.goal = null;
        select();
        chamberLight(8);
        light("selected7_work8");
        this.goal.updateTask();
        result(Blocks.wheat, true);
    }

    private void directPlace() {
        plot(this.overworld, X, Y, Z, Blocks.farmland);
        ItemStack stack = new ItemStack(wheatBlockItem, 4);
        chamberLight(7);
        light("direct_place7");
        require(
            !MaidBlockPlacement.place(this.world, X, Y, Z, stack) && stack.stackSize == 4
                && this.world.isAirBlock(X, Y, Z),
            "direct ItemBlock place entry refuses raw7 without standard consumption");
        chamberLight(8);
        light("direct_place8");
        require(
            MaidBlockPlacement.place(this.world, X, Y, Z, stack) && stack.stackSize == 3
                && this.world.getBlock(X, Y, Z) == Blocks.wheat,
            "direct ItemBlock place entry accepts raw8 with its own one-item cost");
        record("DIRECT_HELPER noProductionGoal=true entry=place raw7=refused raw8=placed");
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_FARM_SURVIVAL " + line);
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

    private static final class ExtensionCrop extends BlockCrops {

        @Override
        public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
            return EnumPlantType.Crop;
        }
    }

    private static final class PlantSeed extends Item implements IPlantable {

        private final Block crop;

        private PlantSeed(Block crop) {
            this.crop = crop;
        }

        @Override
        public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
            return EnumPlantType.Crop;
        }

        @Override
        public Block getPlant(IBlockAccess world, int x, int y, int z) {
            return this.crop;
        }

        @Override
        public int getPlantMetadata(IBlockAccess world, int x, int y, int z) {
            return 0;
        }
    }
}
