package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemSeeds;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.api.task.ISpecialCropHandler;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.crop.NetherWartCropHandler;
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

/** MIT. Real registered farm planting callbacks, native world changes and legacy extension dispatch. */
@Mod(
    modid = "tlm_special_crop_planting_smoke",
    name = "Maid special-crop default planting smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidSpecialCropPlantingSmoke {

    private static final int X = 8, Y = 80, Z = 8, META = 2;
    private static ReplaceableCrop crop;
    private static ProbeSeed seedItem;
    private static int subinterfaceCalls;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer world;
    private EntityMaid maid;
    private TaskNormalFarm farm;
    private int ticks;
    private int cases;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        crop = new ReplaceableCrop();
        GameRegistry.registerBlock(crop, "replaceable_crop");
        seedItem = new ProbeSeed();
        GameRegistry.registerItem(seedItem, "probe_seed");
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
            require(!this.world.isRemote, "actual WorldServer");
            this.world.theChunkProviderServer.loadChunk(X >> 4, Z >> 4);
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            this.world.setWorldTime(1000L);
            Object task = MaidTaskManager.get(TaskNormalFarm.ID);
            require(task instanceof TaskNormalFarm, "registered production normal-farm task");
            this.farm = (TaskNormalFarm) task;
            runCase("registered_default_air", () -> defaultPlant(false, false));
            runCase("registered_default_grass", () -> defaultPlant(true, false));
            runCase("direct_default_air", () -> defaultPlant(false, true));
            runCase("direct_default_grass", () -> defaultPlant(true, true));
            runCase("water_rejected", () -> rejected(Blocks.water, new ItemStack(seedItem, 5)));
            runCase("lava_rejected", () -> rejected(Blocks.lava, new ItemStack(seedItem, 5)));
            runCase("solid_rejected", () -> rejected(Blocks.stone, new ItemStack(seedItem, 5)));
            runCase("wrong_item_rejected", () -> rejected(Blocks.air, new ItemStack(Items.stick, 5)));
            runCase("null_seed_rejected", () -> rejected(Blocks.air, null));
            runCase("empty_seed_rejected", () -> rejected(Blocks.air, new ItemStack(seedItem, 0)));
            runCase("native_no_change_cost_zero", this::unchangedCost);
            runCase("legacy_plant_override", () -> legacy(new LegacyPlant()));
            runCase("inherited_plant_override", () -> legacy(new LegacyChild()));
            runCase("subinterface_default_plant_override", this::subinterface);
            runCase("explicit_work_site_cost", this::explicitCost);
            runCase("original_nether_wart", this::netherWart);
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 16, "complete default/legacy planting matrix");
            require(this.failures.isEmpty(), "special planting failures: " + this.failures);
            System.out.println("MAID_SPECIAL_CROP_PLANTING_PASS cases=16 registeredCallback=true nativeWorld=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X + 0.5D, Y, Z + 0.5D);
            site(Blocks.air, 0);
            seedItem.clearObservations();
            scenario.run();
            record("CASE_PASS " + name);
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            record("CASE_FAIL " + name + " " + failure);
            failure.printStackTrace();
        }
    }

    private void defaultPlant(boolean grass, boolean direct) {
        ISpecialCropHandler handler = defaults();
        if (grass) site(Blocks.tallgrass, 1);
        require(!grass || !this.world.isAirBlock(X, Y, Z), "real non-air grass remains until planting");
        require(!grass || Blocks.tallgrass.isReplaceable(this.world, X, Y, Z), "actual grass replaceability");
        ItemStack seed = new ItemStack(seedItem, 5);
        require(this.farm.isSeed(this.maid, seed), "registered seed handler selected");
        require(this.farm.canPlant(this.maid, X, Y, Z, seed), "registered default can plant at native site");
        if (direct) handler.plant(this.maid, X, Y, Z, seed);
        else require(this.farm.plantAtWorkSite(this.maid, X, Y, Z, seed) == 1, "one seed cost after actual placement");
        record(
            "DEFAULT grass=" + grass
                + " direct="
                + direct
                + " block="
                + this.world.getBlock(X, Y, Z)
                + " metadata="
                + this.world.getBlockMetadata(X, Y, Z)
                + " plantCalls="
                + seedItem.plantCalls
                + " plantPos="
                + seedItem.plantX
                + ","
                + seedItem.plantY
                + ","
                + seedItem.plantZ
                + " metadataCalls="
                + seedItem.metadataCalls
                + " metadataPos="
                + seedItem.metadataX
                + ","
                + seedItem.metadataY
                + ","
                + seedItem.metadataZ);
        require(
            this.world.getBlock(X, Y, Z) == crop && this.world.getBlockMetadata(X, Y, Z) == META,
            "IPlantable crop and nonzero metadata preserved");
        require(
            seedItem.plantCalls > 0 && seedItem.plantX == X && seedItem.plantY == Y && seedItem.plantZ == Z,
            "plant queried at crop coordinates");
        require(
            seedItem.metadataCalls > 0 && seedItem.metadataX == X && seedItem.metadataY == Y && seedItem.metadataZ == Z,
            "metadata queried at crop coordinates");
        require(
            seed.stackSize == 5 && seed.getItemDamage() == 0,
            "callback reports cost without consuming caller seed");
    }

    private void rejected(Block occupying, ItemStack seed) {
        ISpecialCropHandler handler = defaults();
        site(occupying, 0);
        ItemStack before = seed == null ? null : seed.copy();
        require(!handler.canPlant(this.maid, X, Y, Z, seed), "default handler rejects invalid site/seed");
        require(!this.farm.canPlant(this.maid, X, Y, Z, seed), "registered task rejects invalid site/seed");
        require(this.farm.plantAtWorkSite(this.maid, X, Y, Z, seed) == 0, "invalid site/seed has zero reported cost");
        require(this.world.getBlock(X, Y, Z) == occupying, "rejection preserves native occupying block");
        require(ItemStack.areItemStacksEqual(before, seed), "rejection preserves supplied seed stack");
    }

    private void unchangedCost() {
        defaults();
        site(crop, META);
        require(crop.isReplaceable(this.world, X, Y, Z), "test crop permits replacement for no-change native call");
        require(
            !this.world.setBlock(X, Y, Z, crop, META, 3),
            "native World.setBlock reports identical state as no change");
        ItemStack seed = new ItemStack(seedItem, 5);
        require(this.farm.canPlant(this.maid, X, Y, Z, seed), "same-state fixture reaches default planting attempt");
        require(
            this.farm.plantAtWorkSite(this.maid, X, Y, Z, seed) == 0,
            "native no-change placement cannot consume seed cost");
        require(
            this.world.getBlock(X, Y, Z) == crop && this.world.getBlockMetadata(X, Y, Z) == META && seed.stackSize == 5,
            "no-change preserves real crop metadata and seed");
    }

    private void legacy(LegacyPlant handler) {
        SpecialCropManager.addSeed(seedItem, handler);
        ItemStack seed = new ItemStack(seedItem, 5);
        require(
            this.farm.plantAtWorkSite(this.maid, X, Y, Z, seed) == 1,
            "legacy void callback keeps one-seed contract");
        require(handler.calls == 1, "virtual legacy callback called exactly once");
        require(
            this.world.getBlock(X, Y, Z) == Blocks.carrots && this.world.getBlockMetadata(X, Y, Z) == 4,
            "legacy callback's own crop state preserved");
        require(seed.stackSize == 5, "legacy caller retains seed until reported cost is applied");
    }

    private void subinterface() {
        subinterfaceCalls = 0;
        SpecialCropManager.addSeed(seedItem, new LegacyDefault() {});
        ItemStack seed = new ItemStack(seedItem, 5);
        require(this.farm.plantAtWorkSite(this.maid, X, Y, Z, seed) == 1, "subinterface default keeps legacy cost");
        require(
            subinterfaceCalls == 1 && this.world.getBlock(X, Y, Z) == Blocks.carrots
                && this.world.getBlockMetadata(X, Y, Z) == 4,
            "subinterface's own default plant is invoked exactly once");
        require(seed.stackSize == 5, "subinterface seed untouched by compatibility dispatcher");
    }

    private void explicitCost() {
        final int[] calls = new int[2];
        ISpecialCropHandler handler = new ISpecialCropHandler() {

            @Override
            public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
                ++calls[0];
            }

            @Override
            public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
                ++calls[1];
                maid.worldObj.setBlock(x, y, z, Blocks.carrots, 5, 3);
                return 2;
            }
        };
        SpecialCropManager.addSeed(seedItem, handler);
        ItemStack seed = new ItemStack(seedItem, 5);
        require(
            this.farm.plantAtWorkSite(this.maid, X, Y, Z, seed) == 2,
            "explicit reported-cost override remains authoritative");
        require(
            calls[0] == 0 && calls[1] == 1 && seed.stackSize == 5,
            "explicit work-site override runs once without legacy fallback");
        require(
            this.world.getBlock(X, Y, Z) == Blocks.carrots && this.world.getBlockMetadata(X, Y, Z) == 5,
            "explicit work-site placement preserved");
    }

    private void netherWart() {
        require(
            SpecialCropManager.getItemSeedHandler(Items.nether_wart) instanceof NetherWartCropHandler,
            "original registered nether-wart handler retained");
        this.world.setBlock(X, Y - 1, Z, Blocks.soul_sand, 0, 3);
        ItemStack seed = new ItemStack(Items.nether_wart, 5);
        require(this.farm.canPlant(this.maid, X, Y, Z, seed), "original nether wart still plants on native soul sand");
        require(
            this.farm.plantAtWorkSite(this.maid, X, Y, Z, seed) == 1,
            "original nether-wart work-site cost unchanged");
        require(
            this.world.getBlock(X, Y, Z) == Blocks.nether_wart && this.world.getBlockMetadata(X, Y, Z) == 0
                && seed.stackSize == 5,
            "original nether-wart crop/metadata/seed contract unchanged");
    }

    private ISpecialCropHandler defaults() {
        ISpecialCropHandler handler = new ISpecialCropHandler() {};
        SpecialCropManager.addSeed(seedItem, handler);
        return handler;
    }

    private void site(Block block, int metadata) {
        this.world.setBlockToAir(X, Y, Z);
        this.world.setBlock(X, Y - 1, Z, Blocks.farmland, 7, 3);
        require(this.world.getBlock(X, Y - 1, Z) == Blocks.farmland, "native farmland support");
        if (block != Blocks.air)
            require(this.world.setBlock(X, Y, Z, block, metadata, 3), "native fixture block placed");
        require(this.world.getBlock(X, Y, Z) == block, "native fixture block remains present");
    }

    private void record(String value) {
        this.observations.add(value);
        System.out.println("MAID_SPECIAL_CROP_PLANTING " + value);
    }

    private void finish(Throwable failure) {
        this.done = true;
        try {
            if (failure != null) {
                failure.printStackTrace();
                record("FAIL " + failure);
            }
            Files.write(Paths.get("observations.txt"), this.observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable outputFailure) {
            outputFailure.printStackTrace();
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class ReplaceableCrop extends BlockCrops {

        @Override
        public boolean isReplaceable(IBlockAccess world, int x, int y, int z) {
            return true;
        }
    }

    private static final class ProbeSeed extends ItemSeeds {

        private int plantCalls, plantX, plantY, plantZ;
        private int metadataCalls, metadataX, metadataY, metadataZ;

        private ProbeSeed() {
            super(crop, Blocks.farmland);
        }

        @Override
        public Block getPlant(IBlockAccess world, int x, int y, int z) {
            ++this.plantCalls;
            this.plantX = x;
            this.plantY = y;
            this.plantZ = z;
            return crop;
        }

        @Override
        public int getPlantMetadata(IBlockAccess world, int x, int y, int z) {
            ++this.metadataCalls;
            this.metadataX = x;
            this.metadataY = y;
            this.metadataZ = z;
            return META;
        }

        private void clearObservations() {
            this.plantCalls = 0;
            this.metadataCalls = 0;
            this.plantX = this.plantY = this.plantZ = -1;
            this.metadataX = this.metadataY = this.metadataZ = -1;
        }
    }

    private static class LegacyPlant implements ISpecialCropHandler {

        private int calls;

        @Override
        public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            ++this.calls;
            maid.worldObj.setBlock(x, y, z, Blocks.carrots, 4, 3);
        }
    }

    private static final class LegacyChild extends LegacyPlant {
    }

    private interface LegacyDefault extends ISpecialCropHandler {

        @Override
        default void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
            ++subinterfaceCalls;
            maid.worldObj.setBlock(x, y, z, Blocks.carrots, 4, 3);
        }
    }

    private interface Scenario {

        void run();
    }
}
