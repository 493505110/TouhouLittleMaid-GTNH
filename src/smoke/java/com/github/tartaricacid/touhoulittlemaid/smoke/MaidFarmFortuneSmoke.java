package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.task.crop.NetherWartCropHandler;
import com.github.tartaricacid.touhoulittlemaid.entity.task.crop.SpecialCropManager;
import com.github.tartaricacid.touhoulittlemaid.task.MaidTaskManager;
import com.github.tartaricacid.touhoulittlemaid.task.TaskNormalFarm;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real crop/world drops and the registered farm callback, without replacing vanilla loot. */
@Mod(
    modid = "tlm_farm_fortune_smoke",
    name = "Maid farm Fortune smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidFarmFortuneSmoke {

    private static final int X = 8;
    private static final int Y = 80;
    private static final int Z = 8;
    private static final long DROP_SEED = 0L;
    private final List<String> observations = new ArrayList<String>();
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
            this.world.theChunkProviderServer.loadChunk(X >> 4, Z >> 4);
            this.world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            this.world.setWorldTime(1000L);
            Object task = MaidTaskManager.get(TaskNormalFarm.ID);
            require(task instanceof TaskNormalFarm, "registered production normal-farm task");
            this.farm = (TaskNormalFarm) task;
            this.maid = new EntityMaid(this.world);
            this.maid.setPosition(X + 0.5D, Y, Z + 1.34D);
            this.maid.setMaidBackpackId("small_backpack");
            for (Block crop : new Block[] { Blocks.wheat, Blocks.carrots, Blocks.potatoes }) testCrop(crop);
            testOriginalHandler();
            record(
                "PASS crops=3 cases=" + this.cases + " modernDrops=true registeredCallback=true dropSeed=" + DROP_SEED);
            System.out.println("MAID_FARM_FORTUNE_PASS crops=3 cases=" + this.cases);
            finish(null);
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void testCrop(Block crop) {
        require(SpecialCropManager.getBlockCropHandler(crop) == null, "vanilla crop reaches normal-farm default");
        place(crop, 7);
        Map<String, Integer> plain = expectedDrops(crop, 2);
        Map<String, Integer> fortune = expectedDrops(crop, 3);
        require(!plain.equals(fortune), "fixed seed exposes Fortune yield difference for " + crop);
        runCase(crop, "empty-hand", null, null, plain, false);
        runCase(crop, "plain-main-tool", new ItemStack(Items.diamond_pickaxe), null, plain, false);
        runCase(crop, "fortune-main-tool", enchanted(Items.diamond_pickaxe), null, fortune, false);
        runCase(
            crop,
            "fortune-offhand-only",
            new ItemStack(Items.diamond_pickaxe),
            enchanted(Items.diamond_pickaxe),
            plain,
            false);
        runCase(crop, "fortune-destroying-hoe", enchanted(Items.diamond_hoe), null, plain, true);
    }

    private void runCase(Block crop, String name, ItemStack main, ItemStack off, Map<String, Integer> expected,
        boolean destroy) {
        clearInventory();
        MaidInventory inventory = this.maid.getMaidInventory();
        inventory.setInventorySlotContents(MaidInventory.MAIN_HAND, main);
        inventory.setInventorySlotContents(MaidInventory.OFF_HAND, off);
        ItemStack mainBefore = main == null ? null : main.copy();
        ItemStack offBefore = off == null ? null : off.copy();
        place(crop, 7);
        require(this.farm.canHarvest(this.maid, X, Y, Z), "actual mature crop is harvestable");
        this.world.rand.setSeed(DROP_SEED);
        this.farm.harvest(this.maid, X, Y, Z);
        Map<String, Integer> actual = storedDrops();
        require(expected.equals(actual), crop + " / " + name + " expected=" + expected + " actual=" + actual);
        require(
            destroy ? this.world.isAirBlock(X, Y, Z)
                : this.world.getBlock(X, Y, Z) == crop && this.world.getBlockMetadata(X, Y, Z) == 0,
            "same crop regrowth / destruction outcome for " + name);
        require(
            ItemStack.areItemStacksEqual(mainBefore, inventory.getStackInSlot(MaidInventory.MAIN_HAND)),
            "main tool unchanged");
        require(
            ItemStack.areItemStacksEqual(offBefore, inventory.getStackInSlot(MaidInventory.OFF_HAND)),
            "offhand unchanged");
        this.cases++;
        record("CASE crop=" + Block.blockRegistry.getNameForObject(crop) + " name=" + name + " drops=" + actual);
    }

    private void testOriginalHandler() {
        require(
            SpecialCropManager.getBlockCropHandler(Blocks.nether_wart) instanceof NetherWartCropHandler,
            "original registered NetherWart handler remains first");
        clearInventory();
        this.maid.getMaidInventory()
            .setInventorySlotContents(MaidInventory.MAIN_HAND, enchanted(Items.diamond_pickaxe));
        place(Blocks.nether_wart, 3);
        require(this.farm.canHarvest(this.maid, X, Y, Z), "existing handler recognizes mature wart");
        this.world.rand.setSeed(DROP_SEED);
        this.farm.harvest(this.maid, X, Y, Z);
        Map<String, Integer> expected = new TreeMap<String, Integer>();
        add(expected, new ItemStack(Items.nether_wart));
        require(expected.equals(storedDrops()), "existing special handler keeps its exact single-item regrowth yield");
        require(
            this.world.getBlock(X, Y, Z) == Blocks.nether_wart && this.world.getBlockMetadata(X, Y, Z) == 0,
            "existing handler still resets its own crop metadata");
        this.cases++;
        record("CASE originalHandler=NetherWartCropHandler fortuneMain=3 drops=" + storedDrops());
    }

    private void place(Block crop, int metadata) {
        this.world.setBlockToAir(X, Y, Z);
        Block soil = crop == Blocks.nether_wart ? Blocks.soul_sand : Blocks.farmland;
        this.world.setBlock(X, Y - 1, Z, soil, crop == Blocks.nether_wart ? 0 : 7, 3);
        require(this.world.getBlock(X, Y - 1, Z) == soil, "native crop support placed");
        require(this.world.setBlock(X, Y, Z, crop, metadata, 3), "native mature crop placed");
    }

    // Seed 0 hits rolls 3 and 6. Neither subsequent poison roll (4 or 7) succeeds.
    private Map<String, Integer> expectedDrops(Block crop, int seedCount) {
        Map<String, Integer> result = new TreeMap<String, Integer>();
        if (crop == Blocks.wheat) {
            add(result, new ItemStack(Items.wheat));
            add(result, new ItemStack(Items.wheat_seeds, seedCount));
        } else {
            add(result, new ItemStack(crop == Blocks.carrots ? Items.carrot : Items.potato, seedCount + 1));
        }
        return result;
    }

    private Map<String, Integer> storedDrops() {
        Map<String, Integer> result = new TreeMap<String, Integer>();
        MaidInventory inventory = this.maid.getMaidInventory();
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getSizeInventory(); slot++) {
            add(result, inventory.getStackInSlot(slot));
        }
        return result;
    }

    private void clearInventory() {
        MaidInventory inventory = this.maid.getMaidInventory();
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) inventory.setInventorySlotContents(slot, null);
    }

    private static void add(Map<String, Integer> result, ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) return;
        String key = Item.itemRegistry.getNameForObject(stack.getItem()) + ":" + stack.getItemDamage();
        Integer before = result.get(key);
        result.put(key, (before == null ? 0 : before.intValue()) + stack.stackSize);
    }

    private static ItemStack enchanted(Item item) {
        ItemStack stack = new ItemStack(item);
        stack.addEnchantment(Enchantment.fortune, 3);
        return stack;
    }

    private void record(String value) {
        this.observations.add(value);
        System.out.println("MAID_FARM_FORTUNE " + value);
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

    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
