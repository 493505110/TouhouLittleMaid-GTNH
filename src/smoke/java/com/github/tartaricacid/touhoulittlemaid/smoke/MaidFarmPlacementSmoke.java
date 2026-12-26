package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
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

/** MIT. Real normal-farm goal, native planting hooks, source-stack mutation and target redirection. */
@Mod(
    modid = "tlm_farm_placement_smoke",
    name = "Maid farm placement smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFarmPlacementSmoke {

    private static final int X = 8, Y = 80, Z = 8;
    private static final ProbeState PROBE = new ProbeState();
    private static ProbeCrop crop, itemCrop;
    private static SupportBlock allowedBase, nativeBase;
    private static Block obstruction;
    private static PlantSeed plainSeed, inheritedSeed;
    private static ProbeItemBlock blockSeed;
    private static Item legacySeed, costSeed, vetoSeed;
    private static int legacyCalls, costCalls;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer world;
    private EntityMaid maid;
    private EntityCow collider;
    private TaskNormalFarm farm;
    private EntityAIBase goal;
    private int ticks, cases;
    private boolean done;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        crop = new ProbeCrop();
        crop.setBlockName("placement_crop");
        GameRegistry.registerBlock(crop, "placement_crop");
        itemCrop = new ProbeCrop();
        itemCrop.setBlockName("placement_item_crop");
        GameRegistry.registerBlock(itemCrop, ProbeItemBlock.class, "placement_item_crop");
        blockSeed = (ProbeItemBlock) Item.getItemFromBlock(itemCrop);
        allowedBase = support("placement_allowed_base");
        nativeBase = support("placement_native_base");
        obstruction = new Block(Material.rock) {

            @Override
            public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
                return null;
            }
        }.setBlockName("placement_obstruction");
        GameRegistry.registerBlock(obstruction, "placement_obstruction");
        plainSeed = seed("placement_plain_seed");
        inheritedSeed = seed("placement_inherited_seed");
        legacySeed = item("placement_legacy_seed");
        costSeed = item("placement_cost_seed");
        vetoSeed = item("placement_veto_seed");
    }

    private static SupportBlock support(String name) {
        SupportBlock block = new SupportBlock();
        block.setBlockName(name);
        GameRegistry.registerBlock(block, name);
        return block;
    }

    private static PlantSeed seed(String name) {
        PlantSeed seed = new PlantSeed();
        seed.setUnlocalizedName(name);
        GameRegistry.registerItem(seed, name);
        return seed;
    }

    private static Item item(String name) {
        Item item = new Item().setUnlocalizedName(name);
        GameRegistry.registerItem(item, name);
        return item;
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        SpecialCropManager.addCrop(allowedBase, new ISpecialCropHandler() {

            @Override
            public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack stack) {
                return x == X && y == Y && z == Z;
            }

            @Override
            public void plant(EntityMaid maid, int x, int y, int z, ItemStack stack) {
                throw new AssertionError("support handler cannot receive seed placement dispatch");
            }

            @Override
            public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack stack) {
                throw new AssertionError("support handler cannot receive work-site placement dispatch");
            }
        });
        SpecialCropManager.addSeed(inheritedSeed, new ISpecialCropHandler() {});
        SpecialCropManager.addSeed(legacySeed, new ISpecialCropHandler() {

            @Override
            public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack stack) {
                return atTarget(x, y, z);
            }

            @Override
            public void plant(EntityMaid maid, int x, int y, int z, ItemStack stack) {
                ++legacyCalls;
                require(stack == PROBE.source, "legacy override receives real source stack");
                require(maid.worldObj.setBlock(x, y, z, crop, 6, 3), "legacy callback performs actual placement");
            }
        });
        SpecialCropManager.addSeed(costSeed, new ISpecialCropHandler() {

            @Override
            public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack stack) {
                return atTarget(x, y, z);
            }

            @Override
            public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack stack) {
                ++costCalls;
                require(stack == PROBE.source, "explicit-cost override receives real source stack");
                require(
                    maid.worldObj.setBlock(x, y, z, crop, 7, 3),
                    "explicit-cost callback performs actual placement");
                return 2;
            }
        });
        SpecialCropManager.addSeed(vetoSeed, new ISpecialCropHandler() {

            @Override
            public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack stack) {
                return false;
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
            this.world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            this.world.getGameRules()
                .setOrCreateGameRule("doDaylightCycle", "false");
            this.world.setWorldTime(1000L);
            this.world.theChunkProviderServer.loadChunk(0, 0);
            require(MaidTaskManager.get(TaskNormalFarm.ID) instanceof TaskNormalFarm, "registered normal farm task");
            this.farm = (TaskNormalFarm) MaidTaskManager.get(TaskNormalFarm.ID);
            record(
                "START label=" + System.getProperty("tlm.farm.placement.case", "fixed")
                    + " java="
                    + System.getProperty("java.version")
                    + " productionGoal=true naturalTravel=false");
            runCase("native_can_replace_veto_is_final", this::nativeVeto);
            runCase("native_metadata_hooks_and_original_nbt", this::nativeHooks);
            runCase("hook_mutates_real_source_before_standard_cost", this::sourceMutation);
            runCase("dynamic_itemblock_override_refusal", () -> itemBlock(false));
            runCase("dynamic_itemblock_override_success", () -> itemBlock(true));
            runCase("actual_entity_collision_refuses", () -> collision(true));
            runCase("actual_entity_noncollision_control", () -> collision(false));
            runCase("occupied_crop_redirects_up_with_zero_hit_y", this::redirectUp);
            runCase("occupied_up_cell_refuses_after_goal_selection", this::redirectBlocked);
            runCase("occupied_no_base_handler_preserves_old_gate", this::noBaseOccupied);
            runCase("inherited_seed_handler_uses_default_hooks", this::inheritedDefault);
            runCase("legacy_void_seed_handler_retains_dispatch", this::legacyOverride);
            runCase("explicit_cost_seed_handler_retains_dispatch", this::costOverride);
            runCase("seed_handler_veto_retains_dispatch", this::seedVeto);
            runCase("nether_wart_default_soul_sand_placement", this::netherWart);
            runCase("post_hook_removal_still_costs_one_action", this::postRemovesBlock);
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.cases == 16 && this.failures.isEmpty(), "complete farm placement matrix: " + this.failures);
            System.out
                .println("MAID_FARM_PLACEMENT_PASS cases=16 registeredTask=true nativeHooks=true naturalTravel=false");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void runCase(String name, Scenario scenario) {
        ++this.cases;
        try {
            PROBE.reset();
            legacyCalls = costCalls = 0;
            for (int x = 4; x <= 12; x++) for (int z = 4; z <= 12; z++) {
                this.world.setBlock(x, Y - 1, z, Blocks.stone);
                for (int y = Y; y <= Y + 3; y++) this.world.setBlockToAir(x, y, z);
            }
            this.world.setBlock(X, Y - 1, Z, allowedBase);
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X + 0.5D, Y, Z + 1.5D);
            this.maid.setTamed(true);
            this.maid.setPickupEnabled(false);
            this.maid.setMaidBackpackId("small_backpack");
            this.maid.setHomeMode(true);
            require(this.maid.hasHome() && this.maid.isHomeMode(), "real home-mode task restrictions");
            require(this.maid.setTask(TaskNormalFarm.ID), "select real normal farm task");
            this.maid.forceSpawn = true;
            require(this.world.spawnEntityInWorld(this.maid), "spawn actual maid");
            require(
                this.maid.getDistanceSq(X + 0.5D, Y - 0.5D, Z + 0.5D) < 2.5D * 2.5D,
                "actual original plot within native goal work reach");
            scenario.run();
            record("CASE_PASS " + name);
        } catch (Throwable failure) {
            this.failures.add(name + ": " + failure);
            record("CASE_FAIL " + name + " " + failure);
            failure.printStackTrace();
        } finally {
            if (this.goal != null) this.goal.resetTask();
            this.goal = null;
            if (this.collider != null) this.world.removePlayerEntityDangerously(this.collider);
            this.collider = null;
            if (this.maid != null) this.world.removePlayerEntityDangerously(this.maid);
            this.maid = null;
        }
    }

    private ItemStack supply(Item item, int slot) {
        ItemStack stack = new ItemStack(item, 4);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("original", "real_source");
        stack.setTagCompound(tag);
        PROBE.source = stack;
        this.maid.getMaidInventory()
            .setInventorySlotContents(slot, stack);
        require(this.farm.isSeed(this.maid, stack), "registered production seed recognition");
        return stack;
    }

    private void work() {
        selectPlot();
        this.goal.updateTask();
    }

    private void selectPlot() {
        this.goal = this.farm.createTask(this.maid);
        require(this.goal instanceof EntityAIMaidFarm, "registered task creates actual farm goal");
        require(this.goal.shouldExecute(), "production goal selects validated plot before native placement");
        this.goal.startExecuting();
        require(this.goal.continueExecuting(), "production target remains valid before native placement");
    }

    private void remaining(int slot, int count, boolean swung) {
        ItemStack actual = this.maid.getMaidInventory()
            .getStackInSlot(slot);
        require(actual == PROBE.source && actual.stackSize == count, "real original source slot retains exact count");
        require(this.maid.isSwingInProgress == swung, "work swing follows accepted planting attempt");
        if (swung) require(
            this.maid.getSwingingHand()
                == (slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND),
            "actual work hand matches source");
        record("INVENTORY slot=" + slot + " remaining=" + count + " swing=" + swung + " trace=" + PROBE.trace);
    }

    private void hooks(String trace) {
        require(
            PROBE.trace.toString()
                .equals(trace),
            "actual native callback order: " + PROBE.trace);
        require(
            PROBE.gateCalls > 0 && PROBE.byCalls == 1 && PROBE.postCalls == 1,
            "native gate plus placed-by and post callbacks each execute");
        require(
            PROBE.source.getTagCompound()
                .getBoolean("by")
                && PROBE.source.getTagCompound()
                    .getBoolean("post")
                && "real_source".equals(
                    PROBE.source.getTagCompound()
                        .getString("original")),
            "callback NBT survives in actual seed slot");
    }

    private void nativeVeto() {
        PROBE.veto = true;
        supply(plainSeed, MaidInventory.MAIN_HAND);
        work();
        require(
            this.world.isAirBlock(X, Y, Z) && PROBE.gateCalls > 0 && PROBE.trace.isEmpty(),
            "native canReplace veto prevents world placement and placement callbacks");
        remaining(MaidInventory.MAIN_HAND, 4, true);
    }

    private void nativeHooks() {
        supply(plainSeed, MaidInventory.OFF_HAND);
        work();
        require(
            this.world.getBlock(X, Y, Z) == crop && this.world.getBlockMetadata(X, Y, Z) == 5,
            "native metadata replaces plant metadata3 with5");
        require(PROBE.metadataY == Y, "non-ItemBlock seed metadata uses final target coordinates");
        hooks("[meta, by, post]");
        remaining(MaidInventory.OFF_HAND, 3, true);
    }

    private void sourceMutation() {
        PROBE.decrement = true;
        supply(plainSeed, MaidInventory.EQUIPMENT_SLOTS);
        work();
        hooks("[meta, by, post]");
        remaining(MaidInventory.EQUIPMENT_SLOTS, 2, true);
    }

    private void itemBlock(boolean allow) {
        PROBE.itemAccept = allow;
        supply(blockSeed, MaidInventory.MAIN_HAND);
        work();
        require(PROBE.itemCalls == 1, "real ItemBlock override is dynamically dispatched once");
        if (allow) {
            require(
                this.world.getBlock(X, Y, Z) == itemCrop && this.world.getBlockMetadata(X, Y, Z) == 5,
                "ItemBlock backing block receives native metadata");
            hooks("[meta, item, by, post]");
            remaining(MaidInventory.MAIN_HAND, 3, true);
        } else {
            require(
                this.world.isAirBlock(X, Y, Z) && PROBE.trace.toString()
                    .equals("[meta, item]") && PROBE.byCalls == 0 && PROBE.postCalls == 0,
                "dynamic false causes no default placement or post hooks");
            remaining(MaidInventory.MAIN_HAND, 4, true);
        }
    }

    private void collision(boolean overlap) {
        PROBE.collision = true;
        this.collider = new EntityCow(this.world);
        this.collider.setPosition(X + (overlap ? 0.5D : 3.5D), Y, Z + 0.5D);
        this.collider.forceSpawn = true;
        require(
            this.world.spawnEntityInWorld(this.collider) && this.collider.preventEntitySpawning,
            "actual collision-blocking cow spawned");
        AxisAlignedBB box = crop.getCollisionBoundingBoxFromPool(this.world, X, Y, Z);
        require(
            box != null && this.world.checkNoEntityCollision(box) != overlap,
            "real collision precondition distinguishes control");
        require(
            this.world.getBlock(X, Y + 1, Z)
                .getCollisionBoundingBoxFromPool(this.world, X, Y + 1, Z) == null,
            "plot-above prefilter cannot explain native collision refusal");
        supply(plainSeed, MaidInventory.MAIN_HAND);
        work();
        if (overlap) {
            require(
                this.world.isAirBlock(X, Y, Z) && PROBE.trace.isEmpty(),
                "native entity collision refuses after goal selects plot");
            remaining(MaidInventory.MAIN_HAND, 4, true);
        } else {
            require(this.world.getBlock(X, Y, Z) == crop, "nonoverlapping actual entity permits native placement");
            hooks("[meta, by, post]");
            remaining(MaidInventory.MAIN_HAND, 3, true);
        }
    }

    private void redirectUp() {
        // Initially occupied plots fail BFS. Change the target after selection to exercise native redirection.
        supply(plainSeed, MaidInventory.OFF_HAND);
        selectPlot();
        this.world.setBlock(X, Y, Z, Blocks.stone);
        PROBE.finalY = Y + 1;
        PROBE.hitY = 0.0F;
        PROBE.coordinatePlant = true;
        require(
            plainSeed.getPlant(this.world, X, Y, Z) == Blocks.air
                && plainSeed.getPlant(this.world, X, Y + 1, Z) == crop,
            "coordinate-sensitive seed is valid at redirected cell and recognition origin");
        this.goal.updateTask();
        require(
            this.world.getBlock(X, Y, Z) == Blocks.stone && this.world.getBlock(X, Y + 1, Z) == crop
                && this.world.getBlockMetadata(X, Y + 1, Z) == 5,
            "occupied clicked cell remains while native placement redirects up");
        require(PROBE.metadataY == Y + 1, "redirected seed metadata uses final coordinates");
        hooks("[meta, by, post]");
        remaining(MaidInventory.OFF_HAND, 3, true);
    }

    private void redirectBlocked() {
        // Initially occupied plots fail BFS. Change the target after selection to exercise native redirection.
        supply(plainSeed, MaidInventory.MAIN_HAND);
        selectPlot();
        this.world.setBlock(X, Y, Z, Blocks.stone);
        this.world.setBlock(X, Y + 1, Z, obstruction);
        require(
            !obstruction.isReplaceable(this.world, X, Y + 1, Z)
                && obstruction.getCollisionBoundingBoxFromPool(this.world, X, Y + 1, Z) == null,
            "upper obstruction is nonreplaceable but passes goal's block-collision prefilter");
        PROBE.finalY = Y + 1;
        PROBE.hitY = 0.0F;
        this.goal.updateTask();
        require(
            this.world.getBlock(X, Y, Z) == Blocks.stone && this.world.getBlock(X, Y + 1, Z) == obstruction
                && PROBE.trace.isEmpty(),
            "blocked redirected target preserves both existing cells");
        remaining(MaidInventory.MAIN_HAND, 4, true);
    }

    private void noBaseOccupied() {
        this.world.setBlock(X, Y - 1, Z, nativeBase);
        this.world.setBlock(X, Y, Z, Blocks.stone);
        supply(plainSeed, MaidInventory.MAIN_HAND);
        this.goal = this.farm.createTask(this.maid);
        require(
            !this.goal.shouldExecute(),
            "no-base native planting gate still refuses occupied crop before placement");
        require(
            this.world.getBlock(X, Y, Z) == Blocks.stone && PROBE.trace.isEmpty(),
            "old no-base candidate gate retains world");
        remaining(MaidInventory.MAIN_HAND, 4, false);
    }

    private void inheritedDefault() {
        supply(inheritedSeed, MaidInventory.MAIN_HAND);
        work();
        require(
            this.world.getBlock(X, Y, Z) == crop && this.world.getBlockMetadata(X, Y, Z) == 5,
            "inherited default seed handler uses native default placement");
        hooks("[meta, by, post]");
        remaining(MaidInventory.MAIN_HAND, 3, true);
    }

    private void legacyOverride() {
        supply(legacySeed, MaidInventory.MAIN_HAND);
        work();
        require(
            legacyCalls == 1 && this.world.getBlockMetadata(X, Y, Z) == 6 && PROBE.trace.isEmpty(),
            "legacy void seed callback retains its own placement semantics");
        remaining(MaidInventory.MAIN_HAND, 3, true);
    }

    private void costOverride() {
        supply(costSeed, MaidInventory.OFF_HAND);
        work();
        require(
            costCalls == 1 && this.world.getBlockMetadata(X, Y, Z) == 7 && PROBE.trace.isEmpty(),
            "explicit-cost seed callback retains its own placement semantics");
        remaining(MaidInventory.OFF_HAND, 2, true);
    }

    private void seedVeto() {
        this.world.setBlock(X, Y - 1, Z, nativeBase);
        supply(vetoSeed, MaidInventory.MAIN_HAND);
        this.goal = this.farm.createTask(this.maid);
        require(
            !this.goal.shouldExecute() && this.world.isAirBlock(X, Y, Z) && PROBE.trace.isEmpty(),
            "seed-only handler veto stays authoritative without base handler");
        remaining(MaidInventory.MAIN_HAND, 4, false);
    }

    private void netherWart() {
        this.world.setBlock(X, Y - 1, Z, Blocks.soul_sand);
        supply(Items.nether_wart, MaidInventory.EQUIPMENT_SLOTS);
        work();
        require(
            this.world.getBlock(X, Y, Z) == Blocks.nether_wart && this.world.getBlockMetadata(X, Y, Z) == 0,
            "real built-in NetherWart default places on actual soul sand");
        remaining(MaidInventory.EQUIPMENT_SLOTS, 3, true);
    }

    private void postRemovesBlock() {
        PROBE.removeAfter = true;
        supply(plainSeed, MaidInventory.MAIN_HAND);
        work();
        require(this.world.isAirBlock(X, Y, Z), "post-placement hook may remove its own actual block");
        hooks("[meta, by, post]");
        remaining(MaidInventory.MAIN_HAND, 3, true);
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_FARM_PLACEMENT " + line);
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

    private static final class ProbeState {

        private ItemStack source;
        private int finalY, metadataY, gateCalls, byCalls, postCalls, itemCalls;
        private float hitY;
        private boolean veto, decrement, collision, itemAccept, removeAfter, coordinatePlant;
        private final List<String> trace = new ArrayList<String>();

        private void reset() {
            this.source = null;
            this.finalY = Y;
            this.metadataY = Integer.MIN_VALUE;
            this.gateCalls = this.byCalls = this.postCalls = this.itemCalls = 0;
            this.hitY = 1.0F;
            this.veto = this.decrement = this.collision = this.removeAfter = this.coordinatePlant = false;
            this.itemAccept = true;
            this.trace.clear();
        }
    }

    private static final class SupportBlock extends Block {

        SupportBlock() {
            super(Material.rock);
        }

        @Override
        public boolean canSustainPlant(IBlockAccess world, int x, int y, int z, ForgeDirection side, IPlantable plant) {
            return true;
        }
    }

    private static final class ProbeCrop extends Block {

        ProbeCrop() {
            super(Material.plants);
        }

        @Override
        public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
            return PROBE.collision ? AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 1, z + 1) : null;
        }

        @Override
        public boolean canReplace(World world, int x, int y, int z, int side, ItemStack stack) {
            ++PROBE.gateCalls;
            require(
                x == X && y == PROBE.finalY && z == Z && side == 1 && stack == PROBE.source,
                "native placement gate receives final coordinates, UP and actual seed stack");
            return !PROBE.veto && super.canReplace(world, x, y, z, side, stack);
        }

        @Override
        public int onBlockPlaced(World world, int x, int y, int z, int side, float hitX, float hitY, float hitZ,
            int metadata) {
            require(
                x == X && y == PROBE.finalY
                    && z == Z
                    && side == 1
                    && hitX == 0.5F
                    && hitY == PROBE.hitY
                    && hitZ == 0.5F
                    && metadata == 3,
                "native metadata callback gets original world-space UP hit");
            PROBE.trace.add("meta");
            return 5;
        }

        @Override
        public void onBlockPlacedBy(World world, int x, int y, int z, EntityLivingBase actor, ItemStack stack) {
            require(
                x == X && y == PROBE.finalY && z == Z && actor != null && stack == PROBE.source,
                "placed-by receives actual source and actor at final coordinates");
            require(
                world.getBlock(x, y, z) == this && world.getBlockMetadata(x, y, z) == 5,
                "placed-by observes actual native metadata");
            ++PROBE.byCalls;
            PROBE.trace.add("by");
            stack.getTagCompound()
                .setBoolean("by", true);
            if (PROBE.decrement) --stack.stackSize;
        }

        @Override
        public void onPostBlockPlaced(World world, int x, int y, int z, int metadata) {
            require(
                x == X && y == PROBE.finalY && z == Z && metadata == 5 && PROBE.byCalls == 1,
                "post callback follows placed-by with native final metadata");
            ++PROBE.postCalls;
            PROBE.trace.add("post");
            PROBE.source.getTagCompound()
                .setBoolean("post", true);
            if (PROBE.removeAfter) world.setBlockToAir(x, y, z);
        }
    }

    private static final class PlantSeed extends Item implements IPlantable {

        @Override
        public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
            return EnumPlantType.Crop;
        }

        @Override
        public Block getPlant(IBlockAccess world, int x, int y, int z) {
            return PROBE.coordinatePlant && atTarget(x, y, z) ? Blocks.air : crop;
        }

        @Override
        public int getPlantMetadata(IBlockAccess world, int x, int y, int z) {
            require(x == X && z == Z, "plant metadata queried at actual target X/Z");
            PROBE.metadataY = y;
            return 3;
        }
    }

    public static final class ProbeItemBlock extends ItemBlock implements IPlantable {

        public ProbeItemBlock(Block block) {
            super(block);
        }

        @Override
        public int getMetadata(int damage) {
            return 3;
        }

        @Override
        public EnumPlantType getPlantType(IBlockAccess world, int x, int y, int z) {
            return EnumPlantType.Crop;
        }

        @Override
        public Block getPlant(IBlockAccess world, int x, int y, int z) {
            return this.field_150939_a;
        }

        @Override
        public int getPlantMetadata(IBlockAccess world, int x, int y, int z) {
            return 3;
        }

        @Override
        public boolean placeBlockAt(ItemStack stack, EntityPlayer actor, World world, int x, int y, int z, int side,
            float hitX, float hitY, float hitZ, int metadata) {
            ++PROBE.itemCalls;
            PROBE.trace.add("item");
            require(
                stack == PROBE.source && actor != null
                    && x == X
                    && y == PROBE.finalY
                    && z == Z
                    && side == 1
                    && hitX == 0.5F
                    && hitY == PROBE.hitY
                    && hitZ == 0.5F
                    && metadata == 5,
                "dynamic ItemBlock override receives native arguments and original source");
            return PROBE.itemAccept
                && super.placeBlockAt(stack, actor, world, x, y, z, side, hitX, hitY, hitZ, metadata);
        }
    }
}
