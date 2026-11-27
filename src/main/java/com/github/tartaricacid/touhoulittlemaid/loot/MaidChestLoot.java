package com.github.tartaricacid.touhoulittlemaid.loot;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.WeightedRandom;
import net.minecraft.util.WeightedRandomChestContent;
import net.minecraftforge.common.ChestGenHooks;
import net.minecraftforge.fluids.FluidContainerRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.item.ItemBoardState;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import cpw.mods.fml.common.Loader;

// PORT: upstream datagen/LootTableGenerator and loot/RandomBoardStateFunction.
// Forge 1.7.10 adds entries to the shared chest pool instead of rolling a separate loot table.
public final class MaidChestLoot {

    private MaidChestLoot() {}

    public static void register() {
        addBackpacks(ChestGenHooks.MINESHAFT_CORRIDOR, 16.0D / 66);
        add(ChestGenHooks.DUNGEON_CHEST, 0.2D, ModItems.FURNACE_BACKPACK, ModItems.CRAFTING_TABLE_BACKPACK);
        add(ChestGenHooks.STRONGHOLD_CORRIDOR, 0.2D, ModItems.ENDER_CHEST_BACKPACK);
        add(ChestGenHooks.STRONGHOLD_LIBRARY, 0.1D, Item.getItemFromBlock(ModBlocks.SHRINE));
        addRareBaubleLoot(ChestGenHooks.PYRAMID_DESERT_CHEST);
        addRareBaubleLoot(ChestGenHooks.PYRAMID_JUNGLE_CHEST);
        registerBoardStates();
    }

    // PORT: upstream GlobalLootModifier village_temple and village_cartographer.
    public static void registerVillageLoot() {
        if (!Loader.isModLoaded("VillageNames")) {
            return;
        }
        addVillagePool("vn_temple", MaidChestLoot::addTempleLoot);
        List<BoardLoot> boards = loadBoardLoot();
        if (!boards.isEmpty()) {
            addVillagePool("vn_cartographer", (random, chest) -> {
                ItemStack stack = boards.get(random.nextInt(boards.size()))
                    .createStack(random);
                putBonusLoot(random, chest, findEmptySlots(chest), stack);
            });
        }
    }

    private static void addVillagePool(String category, BiConsumer<Random, IInventory> bonus) {
        ChestGenHooks chest = ChestGenHooks.getInfo(category);
        if (WeightedRandom.getTotalWeight(chest.getItems(new Random(0))) > 0) {
            chest.addItem(new VillageLootMarker(bonus));
        }
    }

    public static void addVillageLoot(Random random, IInventory chest, WeightedRandomChestContent[] contents) {
        for (WeightedRandomChestContent entry : contents) {
            if (entry instanceof VillageLootMarker marker) {
                marker.bonus.accept(random, chest);
                return;
            }
        }
    }

    private static void addTempleLoot(Random random, IInventory chest) {
        Item[] baubles = { ModItems.EXPLOSION_PROTECT_BAUBLE, ModItems.FIRE_PROTECT_BAUBLE,
            ModItems.PROJECTILE_PROTECT_BAUBLE, ModItems.MAGIC_PROTECT_BAUBLE, ModItems.FALL_PROTECT_BAUBLE,
            ModItems.DROWN_PROTECT_BAUBLE };
        List<Integer> emptySlots = findEmptySlots(chest);
        int rolls = 1 + random.nextInt(3);
        for (int i = 0; i < rolls; i++) {
            int roll = random.nextInt(120);
            if (roll < 30) {
                ItemStack stack = new ItemStack(baubles[roll / 5]);
                if (roll % 5 == 0) {
                    enchantBauble(random, stack);
                }
                putBonusLoot(random, chest, emptySlots, stack);
            }
        }
    }

    // Retain the Forge category through getItems without affecting any of its weighted draws.
    private static final class VillageLootMarker extends WeightedRandomChestContent {

        private final BiConsumer<Random, IInventory> bonus;

        private VillageLootMarker(BiConsumer<Random, IInventory> bonus) {
            super(new ItemStack(ModItems.POWER_POINT), 1, 1, 0);
            this.bonus = bonus;
        }
    }

    // PORT: upstream LootTableGenerator.SPAWN_BONUS and CHEST_POWER_POINT are independent loot pools.
    public static void addSpawnBonusLoot(Random random, IInventory chest) {
        List<Integer> emptySlots = findEmptySlots(chest);
        int backpackRoll = random.nextInt(16);
        Item backpack = backpackRoll < 3 ? ModItems.MAID_BACKPACK_SMALL
            : backpackRoll < 12 ? ModItems.MAID_BACKPACK_MIDDLE : ModItems.MAID_BACKPACK_BIG;
        putBonusLoot(random, chest, emptySlots, new ItemStack(backpack));
        putBonusLoot(random, chest, emptySlots, new ItemStack(ModItems.POWER_POINT, 3 + random.nextInt(7)));
        if (random.nextInt(3) == 0) {
            putBonusLoot(random, chest, emptySlots, new ItemStack(ModItems.POWER_POINT, 1 + random.nextInt(2)));
        }
    }

    // PORT: upstream LootTableGenerator.TANK_BACKPACK — one independent roll for each fortress chest.
    public static void addNetherFortressLoot(Random random, IInventory chest) {
        int buckets = switch (random.nextInt(15)) {
            case 0 -> 9;
            case 1 -> 4;
            case 2 -> 3;
            default -> 0;
        };
        if (buckets == 0) {
            return;
        }
        List<Integer> emptySlots = findEmptySlots(chest);
        if (!emptySlots.isEmpty()) {
            ItemStack backpack = new ItemStack(ModItems.TANK_BACKPACK);
            BackpackTank.writeToItem(
                backpack,
                new FluidStack(FluidRegistry.LAVA, buckets * FluidContainerRegistry.BUCKET_VOLUME));
            putBonusLoot(random, chest, emptySlots, backpack);
        }
    }

    private static List<Integer> findEmptySlots(IInventory chest) {
        List<Integer> emptySlots = new ArrayList<>();
        for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
            if (chest.getStackInSlot(slot) == null) {
                emptySlots.add(slot);
            }
        }
        return emptySlots;
    }

    private static void putBonusLoot(Random random, IInventory chest, List<Integer> emptySlots, ItemStack stack) {
        if (!emptySlots.isEmpty()) {
            int slot = emptySlots.remove(random.nextInt(emptySlots.size()));
            chest.setInventorySlotContents(slot, stack);
        }
    }

    private static void addRareBaubleLoot(String category) {
        int weight = Math.max(1, Math.round((float) poolWeight(category, 0.5D) / 3.0F));
        addItem(category, ModItems.NIMBLE_FABRIC, weight);
        ChestGenHooks.addItem(category, new EnchantedBaubleContent(ModItems.NIMBLE_FABRIC, weight));
        addItem(category, ModItems.ITEM_MAGNET_BAUBLE, weight);
    }

    private static void addBackpacks(String category, double expectedCount) {
        int weight = poolWeight(category, expectedCount);
        addItem(category, ModItems.MAID_BACKPACK_SMALL, Math.max(1, Math.round(weight * 3F / 16)));
        addItem(category, ModItems.MAID_BACKPACK_MIDDLE, Math.max(1, Math.round(weight * 9F / 16)));
        addItem(category, ModItems.MAID_BACKPACK_BIG, Math.max(1, Math.round(weight * 4F / 16)));
    }

    private static void add(String category, double expectedCount, Item... items) {
        int weight = Math.max(1, Math.round((float) poolWeight(category, expectedCount) / items.length));
        for (Item item : items) {
            addItem(category, item, weight);
        }
    }

    private static void addItem(String category, Item item, int weight) {
        ChestGenHooks.addItem(category, new WeightedRandomChestContent(new ItemStack(item), 1, 1, weight));
    }

    private static final class EnchantedBaubleContent extends WeightedRandomChestContent {

        private EnchantedBaubleContent(Item item, int weight) {
            super(new ItemStack(item), 1, 1, weight);
        }

        @Override
        protected ItemStack[] generateChestContent(Random random, IInventory chest) {
            ItemStack[] contents = super.generateChestContent(random, chest);
            enchantBauble(random, contents[0]);
            return contents;
        }
    }

    private static void enchantBauble(Random random, ItemStack stack) {
        List<Enchantment> applicable = new ArrayList<>();
        for (Enchantment enchantment : Enchantment.enchantmentsList) {
            if (enchantment != null && enchantment.canApply(stack)) {
                applicable.add(enchantment);
            }
        }
        if (!applicable.isEmpty()) {
            Enchantment enchantment = applicable.get(random.nextInt(applicable.size()));
            int level = enchantment.getMinLevel()
                + random.nextInt(enchantment.getMaxLevel() - enchantment.getMinLevel() + 1);
            stack.addEnchantment(enchantment, level);
        }
    }

    private static int poolWeight(String category, double expectedCount) {
        ChestGenHooks chest = ChestGenHooks.getInfo(category);
        int totalWeight = WeightedRandom.getTotalWeight(chest.getItems(new Random(0)));
        double maxRolls = Math.max(chest.getMin(), chest.getMax() - 1);
        double rolls = (chest.getMin() + maxRolls) / 2.0D;
        return Math.max(1, (int) Math.round(totalWeight * expectedCount / Math.max(1, rolls - expectedCount)));
    }

    private static void registerBoardStates() {
        String category = ChestGenHooks.STRONGHOLD_LIBRARY;
        int weight = Math.max(1, Math.round(poolWeight(category, 1) / 3F));
        for (BoardLoot board : loadBoardLoot()) {
            ChestGenHooks.addItem(category, new WeightedRandomChestContent(new ItemStack(board.item()), 1, 1, weight) {

                @Override
                protected ItemStack[] generateChestContent(Random random, IInventory chest) {
                    return new ItemStack[] { board.createStack(random) };
                }
            });
        }
    }

    private static List<BoardLoot> loadBoardLoot() {
        List<BoardLoot> boards = new ArrayList<>();
        addBoardStates(boards, ModItems.GOMOKU_BOARD_STATE, "gomoku");
        addBoardStates(boards, ModItems.CCHESS_BOARD_STATE, "xiangqi");
        addBoardStates(boards, ModItems.WCHESS_BOARD_STATE, "chess");
        return boards;
    }

    private static void addBoardStates(List<BoardLoot> boards, Item item, String game) {
        String resource = "/assets/" + TouhouLittleMaid.MOD_ID + "/board_states/" + game + ".json";
        List<BoardState> states = new ArrayList<>();
        try (InputStream stream = MaidChestLoot.class.getResourceAsStream(resource)) {
            if (stream == null) {
                TouhouLittleMaid.LOGGER.error("Missing board state resource {}", resource);
                return;
            }
            var entries = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
                .getAsJsonArray();
            for (JsonElement entry : entries) {
                JsonObject state = entry.getAsJsonObject();
                int stateWeight = state.get("weight")
                    .getAsInt();
                if (stateWeight <= 0) {
                    continue;
                }
                for (JsonElement tag : state.getAsJsonArray("tags")) {
                    if ("library".equals(tag.getAsString())) {
                        states.add(new BoardState(state));
                        break;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.error("Failed to read board states from {}", resource, e);
            return;
        }
        if (!states.isEmpty()) {
            boards.add(new BoardLoot(item, states));
        }
    }

    private record BoardLoot(Item item, List<BoardState> states) {

        private ItemStack createStack(Random random) {
            BoardState state = WeightedRandom.getRandomItem(random, states);
            ItemStack stack = new ItemStack(item);
            ItemBoardState.setState(stack, state.data, state.description, state.author);
            return stack;
        }
    }

    private static final class BoardState extends WeightedRandom.Item {

        private final String data;
        private final String description;
        private final String author;

        private BoardState(JsonObject state) {
            super(
                state.get("weight")
                    .getAsInt());
            data = state.get("data")
                .getAsString();
            JsonObject display = state.getAsJsonObject("display");
            description = display.get("description")
                .getAsString();
            author = display.get("author")
                .getAsString();
        }
    }
}
