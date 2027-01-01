package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.task.crop.SpecialCropManager;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskNormalFarm;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native crop harvest callback, exact inventory capacity and actual overflow entities. */
@Mod(
    modid = "tlm_farm_overflow_smoke",
    name = "Maid farm overflow smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFarmOverflowSmoke {

    private static final int X = 8;
    private static final int Y = 80;
    private static final int Z = 8;
    private static final long DROP_SEED = 0L;
    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private WorldServer world;
    private EntityMaid maid;
    private TaskNormalFarm farm;
    private int ticks;
    private int cases;
    private boolean done;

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
            require(!this.world.isRemote, "actual server world");
            this.world.theChunkProviderServer.loadChunk(X >> 4, Z >> 4);
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            this.world.setWorldTime(1000L);
            Object task = MaidTaskManager.get(TaskNormalFarm.ID);
            require(task instanceof TaskNormalFarm, "registered production normal-farm task");
            require(SpecialCropManager.getBlockCropHandler(Blocks.carrots) == null, "native carrot default path");
            this.farm = (TaskNormalFarm) task;
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X + 0.5D, Y, Z + 1.34D);
            this.maid.setMaidBackpackId("small_backpack");
            for (boolean destroy : new boolean[] { false, true }) {
                for (String capacity : new String[] { "room", "partial", "full" }) {
                    for (boolean tileDrops : new boolean[] { true, false }) {
                        for (boolean restoring : new boolean[] { false, true }) {
                            runCase(destroy, capacity, tileDrops, restoring);
                        }
                    }
                }
            }
            require(this.cases == 24, "complete harvest/capacity/gamerule/snapshot matrix");
            record("SUMMARY cases=" + this.cases + " failures=" + this.failures.size());
            require(this.failures.isEmpty(), "farm overflow assertions failed: " + this.failures.size());
            System.out.println("MAID_FARM_OVERFLOW_PASS cases=24 nativeDrops=true registeredCallback=true");
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void runCase(boolean destroy, String capacity, boolean tileDrops, boolean restoring) {
        boolean previousDrops = this.world.getGameRules()
            .getGameRuleBooleanValue("doTileDrops");
        boolean previousRestoring = this.world.restoringBlockSnapshots;
        String label = "destroy=" + destroy
            + " capacity="
            + capacity
            + " tileDrops="
            + tileDrops
            + " restoring="
            + restoring;
        try {
            this.world.restoringBlockSnapshots = false;
            clearWorldDrops();
            placeCarrot();
            require(this.farm.canHarvest(this.maid, X, Y, Z), "native mature carrot harvestable");
            int quantity = nativeQuantity();
            require(quantity > 1 && quantity <= 64, "native yield exposes partial-capacity overflow");
            ItemStack[] expected = prepareInventory(capacity, destroy);
            int stored = "room".equals(capacity) ? quantity : "partial".equals(capacity) ? 1 : 0;
            int first = MaidInventory.EQUIPMENT_SLOTS;
            if (stored > 0) {
                if (expected[first] == null) expected[first] = new ItemStack(Items.carrot, stored);
                else expected[first].stackSize += stored;
            }
            this.world.getGameRules()
                .setOrCreateGameRule("doTileDrops", Boolean.toString(tileDrops));
            this.world.restoringBlockSnapshots = restoring;
            this.world.rand.setSeed(DROP_SEED);
            this.farm.harvest(this.maid, X, Y, Z);
            MaidInventory inventory = this.maid.getMaidInventory();
            for (int slot = 0; slot < expected.length; slot++) {
                check(
                    ItemStack.areItemStacksEqual(expected[slot], inventory.getStackInSlot(slot)),
                    label + " inventory slot=" + slot);
            }
            check(
                destroy ? this.world.isAirBlock(X, Y, Z)
                    : this.world.getBlock(X, Y, Z) == Blocks.carrots && this.world.getBlockMetadata(X, Y, Z) == 0,
                label + " native crop removal/regrowth");
            int dropped = 0;
            List<Integer> delays = new ArrayList<Integer>();
            for (Object entity : this.world.loadedEntityList) {
                if (!(entity instanceof EntityItem) || ((EntityItem) entity).isDead) continue;
                EntityItem item = (EntityItem) entity;
                ItemStack stack = item.getEntityItem();
                check(
                    stack.getItem() == Items.carrot && stack.getItemDamage() == 0,
                    label + " only native carrot overflow");
                dropped += stack.stackSize;
                delays.add(item.delayBeforeCanPickup);
                check(
                    item.delayBeforeCanPickup == 10,
                    label + " pickup delay expected=10 actual=" + item.delayBeforeCanPickup);
            }
            int expectedDropped = tileDrops && !restoring ? quantity - stored : 0;
            check(dropped == expectedDropped, label + " overflow expected=" + expectedDropped + " actual=" + dropped);
            int storedActual = carrotCount() - ("partial".equals(capacity) ? 63 : 0);
            record(
                "CASE " + label
                    + " native="
                    + quantity
                    + " stored="
                    + storedActual
                    + " overflow="
                    + dropped
                    + " expectedOverflow="
                    + expectedDropped
                    + " delays="
                    + delays);
            this.cases++;
        } finally {
            this.world.restoringBlockSnapshots = previousRestoring;
            this.world.getGameRules()
                .setOrCreateGameRule("doTileDrops", Boolean.toString(previousDrops));
            clearWorldDrops();
        }
    }

    private void placeCarrot() {
        this.world.setBlockToAir(X, Y, Z);
        this.world.setBlock(X, Y - 1, Z, Blocks.farmland, 7, 3);
        require(this.world.getBlock(X, Y - 1, Z) == Blocks.farmland, "native farmland support");
        require(this.world.setBlock(X, Y, Z, Blocks.carrots, 7, 3), "native mature carrot placed");
    }

    private int nativeQuantity() {
        this.world.rand.setSeed(DROP_SEED);
        int count = 0;
        for (ItemStack stack : Blocks.carrots.getDrops(this.world, X, Y, Z, 7, 0)) {
            require(stack.getItem() == Items.carrot && stack.getItemDamage() == 0, "native carrot yield contract");
            count += stack.stackSize;
        }
        return count;
    }

    private ItemStack[] prepareInventory(String capacity, boolean destroy) {
        MaidInventory inventory = this.maid.getMaidInventory();
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) inventory.setInventorySlotContents(slot, null);
        require(inventory.getAvailableMaxIndex() > MaidInventory.EQUIPMENT_SLOTS, "real usable backpack capacity");
        if (!"room".equals(capacity)) {
            for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getAvailableMaxIndex(); slot++) {
                inventory.setInventorySlotContents(slot, new ItemStack(Blocks.cobblestone, 64));
            }
            if ("partial".equals(capacity)) {
                inventory.setInventorySlotContents(MaidInventory.EQUIPMENT_SLOTS, new ItemStack(Items.carrot, 63));
            }
        }
        if (destroy) inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.diamond_hoe));
        ItemStack[] expected = new ItemStack[inventory.getSizeInventory()];
        for (int slot = 0; slot < expected.length; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            expected[slot] = stack == null ? null : stack.copy();
        }
        return expected;
    }

    private int carrotCount() {
        MaidInventory inventory = this.maid.getMaidInventory();
        int count = 0;
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == Items.carrot) count += stack.stackSize;
        }
        return count;
    }

    private void clearWorldDrops() {
        for (Object entity : this.world.loadedEntityList) {
            if (entity instanceof EntityItem) ((EntityItem) entity).setDead();
        }
    }

    private void check(boolean condition, String message) {
        if (condition) return;
        this.failures.add(message);
        record("ASSERT_FAIL " + message);
    }

    private void record(String value) {
        this.observations.add(value);
        System.out.println("MAID_FARM_OVERFLOW " + value);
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
}
