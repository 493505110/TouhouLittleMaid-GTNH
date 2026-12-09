package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentData;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent.ItemCraftedEvent;
import cpw.mods.fml.common.registry.GameRegistry;

/**
 * 1.7.10 item registry. Upstream uses a {@code DeferredRegister}; on 1.7.10
 * items are plain singletons registered through {@code GameRegistry}.
 */
public final class ModItems {

    /**
     * PORT: upstream {@code InitCreativeTabs} registers three tabs — main,
     * chair and garage kit. Indices 12-14 put them on 1.7.10's second tab page.
     */
    public static final CreativeTabs TAB = new CreativeTabs(TouhouLittleMaid.MOD_ID) {

        @Override
        public Item getTabIconItem() {
            return HAKUREI_GOHEI;
        }

        @Override
        public String getTranslatedTabLabel() {
            return "item_group.touhou_little_maid.main";
        }

        @Override
        @SuppressWarnings("unchecked")
        public void displayAllReleventItems(List list) {
            fillMainTab(list);
        }
    };

    public static final CreativeTabs CHAIR_TAB = new CreativeTabs(TouhouLittleMaid.MOD_ID + ".chair") {

        @Override
        public Item getTabIconItem() {
            return CHAIR;
        }

        @Override
        public String getTranslatedTabLabel() {
            return "item_group.touhou_little_maid.chair";
        }

        @Override
        @SuppressWarnings("unchecked")
        public void displayAllReleventItems(List list) {
            if (CHAIR != null) {
                CHAIR.getSubItems(CHAIR, this, list);
            }
        }
    };

    public static final CreativeTabs GARAGE_KIT_TAB = new CreativeTabs(TouhouLittleMaid.MOD_ID + ".garage_kit") {

        @Override
        public Item getTabIconItem() {
            return Item.getItemFromBlock(ModBlocks.GARAGE_KIT);
        }

        @Override
        public String getTranslatedTabLabel() {
            return "item_group.touhou_little_maid.garage_kit";
        }

        @Override
        @SuppressWarnings("unchecked")
        public void displayAllReleventItems(List list) {
            if (ModBlocks.GARAGE_KIT != null) {
                Item garageKit = Item.getItemFromBlock(ModBlocks.GARAGE_KIT);
                if (garageKit != null) {
                    garageKit.getSubItems(garageKit, this, list);
                }
            }
        }
    };

    public static Item MAID_SPAWN_EGG;
    public static Item MEMORIZABLE_GENSOKYO;
    public static Item HAKUREI_GOHEI;
    public static Item SANAE_GOHEI;
    public static Item EXTINGUISHER;
    public static Item FAVORABILITY_TOOL_ADD;
    public static Item FAVORABILITY_TOOL_REDUCE;
    public static Item FAVORABILITY_TOOL_FULL;
    public static Item KAPPA_COMPASS;
    public static Item MONSTER_LIST;
    public static Item ENTITY_ID_COPY;
    public static Item OWNER_CONVERSION_TOOL;
    public static Item MAID_BACKPACK_SMALL;
    public static Item MAID_BACKPACK_MIDDLE;
    public static Item MAID_BACKPACK_BIG;
    public static Item CRAFTING_TABLE_BACKPACK;
    public static Item ENDER_CHEST_BACKPACK;
    public static Item FURNACE_BACKPACK;
    public static Item TANK_BACKPACK;
    public static Item CHAIR_SHOW;
    public static Item SUBSTITUTE_JIZO;
    public static Item TRUMPET;
    public static Item CHAIR;
    public static Item POWER_POINT;
    public static Item BROOM;
    public static Item SMART_SLAB_INIT;
    public static Item SMART_SLAB_EMPTY;
    public static Item SMART_SLAB_HAS_MAID;
    public static Item PHOTO;
    public static Item FILM;
    public static Item CAMERA;
    public static Item WIRELESS_IO;
    public static Item SERVANT_BELL;
    public static Item RED_FOX_SCROLL;
    public static Item WHITE_FOX_SCROLL;
    public static Item CHISEL;
    public static Item ULTRAMARINE_ORB_ELIXIR;
    public static Item EXPLOSION_PROTECT_BAUBLE;
    public static Item FIRE_PROTECT_BAUBLE;
    public static Item PROJECTILE_PROTECT_BAUBLE;
    public static Item MAGIC_PROTECT_BAUBLE;
    public static Item FALL_PROTECT_BAUBLE;
    public static Item DROWN_PROTECT_BAUBLE;
    public static Item NIMBLE_FABRIC;
    public static Item ITEM_MAGNET_BAUBLE;
    public static Item MUTE_BAUBLE;
    public static Item FAIRY_SPAWN_EGG;
    public static Item ENTITY_PLACEHOLDER;
    public static Item GOMOKU_BOARD_STATE;
    public static Item CCHESS_BOARD_STATE;
    public static Item WCHESS_BOARD_STATE;
    public static Item CHANGE_CHAIR_MODEL;
    public static Item CHANGE_MAID_MODEL;
    public static Item MAID_100_HEALTHY;
    public static Item KILL_100;
    public static Item KILL_SLIME_300;
    public static Item ALL_NETHERITE_EQUIPMENT;
    public static Item KILL_WITHER;
    public static Item KILL_DRAGON;
    public static Item TACZ_GUN_ICON;
    /** The picnic mat's {@code ItemBlock}; assigned by {@code ModBlocks.register}. */
    public static Item PICNIC_BASKET;

    private ModItems() {}

    public static void register() {
        MEMORIZABLE_GENSOKYO = new ItemMemorizableGensokyo();
        MAID_SPAWN_EGG = new ItemMaidSpawnEgg();
        HAKUREI_GOHEI = new ItemGohei("hakurei_gohei");
        SANAE_GOHEI = new ItemGohei("sanae_gohei");
        EXTINGUISHER = new ItemExtinguisher();
        FAVORABILITY_TOOL_ADD = new ItemFavorabilityTool("add");
        FAVORABILITY_TOOL_REDUCE = new ItemFavorabilityTool("reduce");
        FAVORABILITY_TOOL_FULL = new ItemFavorabilityTool("full");
        KAPPA_COMPASS = new ItemKappaCompass();
        MONSTER_LIST = new ItemMonsterList();
        ENTITY_ID_COPY = new ItemEntityIdCopy();
        OWNER_CONVERSION_TOOL = new ItemOwnerConversionTool();
        MAID_BACKPACK_SMALL = new ItemMaidBackpack("maid_backpack_small");
        MAID_BACKPACK_MIDDLE = new ItemMaidBackpack("maid_backpack_middle");
        MAID_BACKPACK_BIG = new ItemMaidBackpack("maid_backpack_big");
        CRAFTING_TABLE_BACKPACK = new ItemMaidBackpack("crafting_table_backpack");
        ENDER_CHEST_BACKPACK = new ItemMaidBackpack("ender_chest_backpack");
        FURNACE_BACKPACK = new ItemMaidBackpack("furnace_backpack");
        TANK_BACKPACK = new ItemTankBackpack();
        CHAIR_SHOW = new ItemChairShow();
        SUBSTITUTE_JIZO = new ItemSubstituteJizo();
        TRUMPET = new ItemTrumpet();
        CHAIR = new ItemChair();
        POWER_POINT = new ItemPowerPoint();
        BROOM = new ItemBroom();
        SMART_SLAB_INIT = new ItemSmartSlab("smart_slab_init", ItemSmartSlab.Type.INIT);
        SMART_SLAB_EMPTY = new ItemSmartSlab("smart_slab_empty", ItemSmartSlab.Type.EMPTY);
        SMART_SLAB_HAS_MAID = new ItemSmartSlab("smart_slab_has_maid", ItemSmartSlab.Type.HAS_MAID);
        PHOTO = new ItemPhoto();
        FILM = new ItemFilm();
        CAMERA = new ItemCamera();
        WIRELESS_IO = new ItemWirelessIO();
        SERVANT_BELL = new ItemServantBell();
        RED_FOX_SCROLL = new ItemFoxScroll("red_fox_scroll", true);
        WHITE_FOX_SCROLL = new ItemFoxScroll("white_fox_scroll", false);
        CHISEL = new ItemChisel();
        ULTRAMARINE_ORB_ELIXIR = new ItemMaidBauble("ultramarine_orb_elixir", 6);
        EXPLOSION_PROTECT_BAUBLE = new ItemMaidBauble("explosion_protect_bauble", 32);
        FIRE_PROTECT_BAUBLE = new ItemMaidBauble("fire_protect_bauble", 128);
        PROJECTILE_PROTECT_BAUBLE = new ItemMaidBauble("projectile_protect_bauble", 64);
        MAGIC_PROTECT_BAUBLE = new ItemMaidBauble("magic_protect_bauble", 128);
        FALL_PROTECT_BAUBLE = new ItemMaidBauble("fall_protect_bauble", 32);
        DROWN_PROTECT_BAUBLE = new ItemMaidBauble("drown_protect_bauble", 64);
        NIMBLE_FABRIC = new ItemMaidBauble("nimble_fabric", 64);
        ITEM_MAGNET_BAUBLE = new ItemMaidBauble("item_magnet_bauble", 0);
        MUTE_BAUBLE = new ItemMaidBauble("mute_bauble", 0);
        FAIRY_SPAWN_EGG = new ItemFairySpawnEgg();
        ENTITY_PLACEHOLDER = new ItemEntityPlaceholder();
        GOMOKU_BOARD_STATE = new ItemBoardState("gomoku_board_state");
        CCHESS_BOARD_STATE = new ItemBoardState("cchess_board_state");
        WCHESS_BOARD_STATE = new ItemBoardState("wchess_board_state");
        CHANGE_CHAIR_MODEL = new ItemAdvancementIcon("change_chair_model");
        CHANGE_MAID_MODEL = new ItemAdvancementIcon("change_maid_model");
        MAID_100_HEALTHY = new ItemAdvancementIcon("maid_100_healthy");
        KILL_100 = new ItemAdvancementIcon("kill_100");
        KILL_SLIME_300 = new ItemAdvancementIcon("kill_slime_300");
        ALL_NETHERITE_EQUIPMENT = new ItemAdvancementIcon("all_netherite_equipment");
        KILL_WITHER = new ItemAdvancementIcon("kill_wither");
        KILL_DRAGON = new ItemAdvancementIcon("kill_dragon");
        TACZ_GUN_ICON = new ItemAdvancementIcon("tacz_gun_icon");

        GameRegistry.registerItem(MEMORIZABLE_GENSOKYO, ItemMemorizableGensokyo.ID);
        GameRegistry.registerItem(MAID_SPAWN_EGG, "maid_spawn_egg");
        GameRegistry.registerItem(HAKUREI_GOHEI, "hakurei_gohei");
        GameRegistry.registerItem(SANAE_GOHEI, "sanae_gohei");
        GameRegistry.registerItem(EXTINGUISHER, "extinguisher");
        GameRegistry.registerItem(FAVORABILITY_TOOL_ADD, "favorability_tool_add");
        GameRegistry.registerItem(FAVORABILITY_TOOL_REDUCE, "favorability_tool_reduce");
        GameRegistry.registerItem(FAVORABILITY_TOOL_FULL, "favorability_tool_full");
        GameRegistry.registerItem(KAPPA_COMPASS, "kappa_compass");
        GameRegistry.registerItem(MONSTER_LIST, "monster_list");
        GameRegistry.registerItem(ENTITY_ID_COPY, "entity_id_copy");
        GameRegistry.registerItem(OWNER_CONVERSION_TOOL, "owner_conversion_tool");
        GameRegistry.registerItem(MAID_BACKPACK_SMALL, "maid_backpack_small");
        GameRegistry.registerItem(MAID_BACKPACK_MIDDLE, "maid_backpack_middle");
        GameRegistry.registerItem(MAID_BACKPACK_BIG, "maid_backpack_big");
        GameRegistry.registerItem(CRAFTING_TABLE_BACKPACK, "crafting_table_backpack");
        GameRegistry.registerItem(ENDER_CHEST_BACKPACK, "ender_chest_backpack");
        GameRegistry.registerItem(FURNACE_BACKPACK, "furnace_backpack");
        GameRegistry.registerItem(TANK_BACKPACK, "tank_backpack");
        GameRegistry.registerItem(CHAIR_SHOW, "chair_show");
        GameRegistry.registerItem(SUBSTITUTE_JIZO, "substitute_jizo");
        GameRegistry.registerItem(TRUMPET, "trumpet");
        GameRegistry.registerItem(CHAIR, "chair");
        GameRegistry.registerItem(POWER_POINT, "power_point");
        GameRegistry.registerItem(BROOM, "broom");
        GameRegistry.registerItem(SMART_SLAB_INIT, "smart_slab_init");
        GameRegistry.registerItem(SMART_SLAB_EMPTY, "smart_slab_empty");
        GameRegistry.registerItem(SMART_SLAB_HAS_MAID, "smart_slab_has_maid");
        GameRegistry.registerItem(PHOTO, "photo");
        GameRegistry.registerItem(FILM, "film");
        GameRegistry.registerItem(CAMERA, "camera");
        GameRegistry.registerItem(WIRELESS_IO, "wireless_io");
        GameRegistry.registerItem(SERVANT_BELL, "servant_bell");
        GameRegistry.registerItem(RED_FOX_SCROLL, "red_fox_scroll");
        GameRegistry.registerItem(WHITE_FOX_SCROLL, "white_fox_scroll");
        GameRegistry.registerItem(CHISEL, "chisel");
        GameRegistry.registerItem(ULTRAMARINE_ORB_ELIXIR, "ultramarine_orb_elixir");
        GameRegistry.registerItem(EXPLOSION_PROTECT_BAUBLE, "explosion_protect_bauble");
        GameRegistry.registerItem(FIRE_PROTECT_BAUBLE, "fire_protect_bauble");
        GameRegistry.registerItem(PROJECTILE_PROTECT_BAUBLE, "projectile_protect_bauble");
        GameRegistry.registerItem(MAGIC_PROTECT_BAUBLE, "magic_protect_bauble");
        GameRegistry.registerItem(FALL_PROTECT_BAUBLE, "fall_protect_bauble");
        GameRegistry.registerItem(DROWN_PROTECT_BAUBLE, "drown_protect_bauble");
        GameRegistry.registerItem(NIMBLE_FABRIC, "nimble_fabric");
        GameRegistry.registerItem(ITEM_MAGNET_BAUBLE, "item_magnet_bauble");
        GameRegistry.registerItem(MUTE_BAUBLE, "mute_bauble");
        GameRegistry.registerItem(FAIRY_SPAWN_EGG, "fairy_spawn_egg");
        GameRegistry.registerItem(ENTITY_PLACEHOLDER, "entity_placeholder");
        GameRegistry.registerItem(GOMOKU_BOARD_STATE, "gomoku_board_state");
        GameRegistry.registerItem(CCHESS_BOARD_STATE, "cchess_board_state");
        GameRegistry.registerItem(WCHESS_BOARD_STATE, "wchess_board_state");
        GameRegistry.registerItem(CHANGE_CHAIR_MODEL, "change_chair_model");
        GameRegistry.registerItem(CHANGE_MAID_MODEL, "change_maid_model");
        GameRegistry.registerItem(MAID_100_HEALTHY, "maid_100_healthy");
        GameRegistry.registerItem(KILL_100, "kill_100");
        GameRegistry.registerItem(KILL_SLIME_300, "kill_slime_300");
        GameRegistry.registerItem(ALL_NETHERITE_EQUIPMENT, "all_netherite_equipment");
        GameRegistry.registerItem(KILL_WITHER, "kill_wither");
        GameRegistry.registerItem(KILL_DRAGON, "kill_dragon");
        GameRegistry.registerItem(TACZ_GUN_ICON, "tacz_gun_icon");

        MaidSpawnEggDispenseBehavior spawnEggBehavior = new MaidSpawnEggDispenseBehavior();
        BlockDispenser.dispenseBehaviorRegistry.putObject(MAID_SPAWN_EGG, spawnEggBehavior);
        BlockDispenser.dispenseBehaviorRegistry.putObject(FAIRY_SPAWN_EGG, spawnEggBehavior);

        registerCraftingRecipes();
    }

    // PORT: upstream data/touhou_little_maid/recipes — translate ingredient tags to 1.7.10.
    private static void registerCraftingRecipes() {
        registerAchievementRecipe(
            new ShapedOreRecipe(
                new ItemStack(HAKUREI_GOHEI),
                "  D",
                " SP",
                "S P",
                'S',
                "stickWood",
                'D',
                "gemDiamond",
                'P',
                Items.paper),
            MaidAchievements.CRAFT_GOHEI);
        // PORT: upstream recipe/sanae_gohei.json (different pattern, same keys).
        registerAchievementRecipe(
            new ShapedOreRecipe(
                new ItemStack(SANAE_GOHEI),
                " PD",
                " SP",
                "S  ",
                'S',
                "stickWood",
                'D',
                "gemDiamond",
                'P',
                Items.paper),
            MaidAchievements.CRAFT_GOHEI);
        // PORT: upstream recipe/entity_id_copy.json (shapeless leather + paper).
        GameRegistry.addRecipe(new ShapelessOreRecipe(new ItemStack(ENTITY_ID_COPY), Items.leather, Items.paper));
        ItemStack wool = new ItemStack(Blocks.wool, 1, OreDictionary.WILDCARD_VALUE);
        ItemStack cushion = ItemChair
            .setData(new ItemStack(CHAIR), new ItemChair.Data(ItemChair.DEFAULT_MODEL_ID, 0.0F, true, false));
        registerAchievementRecipe(
            new ShapedOreRecipe(cushion, "WWW", "IPI", 'W', wool, 'I', "ingotIron", 'P', "plankWood"),
            MaidAchievements.CRAFT_CHAIR);
        GameRegistry.addRecipe(
            new ShapedOreRecipe(
                new ItemStack(CHAIR_SHOW),
                " R ",
                "WWW",
                "IPI",
                'R',
                "dustRedstone",
                'W',
                wool,
                'I',
                "ingotIron",
                'P',
                "plankWood"));
        GameRegistry
            .addRecipe(new ShapelessOreRecipe(new ItemStack(MEMORIZABLE_GENSOKYO), "dyeWhite", "dyeRed", Items.book));
    }

    private static void registerAchievementRecipe(IRecipe recipe, MaidAchievements achievement) {
        GameRegistry.addRecipe(recipe);
        FMLCommonHandler.instance()
            .bus()
            .register(new RecipeCraftingAchievement(recipe, achievement));
    }

    // PORT: upstream BaseAdvancement uses recipe IDs; Forge posts the crafting event without one.
    public static final class RecipeCraftingAchievement {

        private final IRecipe recipe;
        private final MaidAchievements achievement;

        private RecipeCraftingAchievement(IRecipe recipe, MaidAchievements achievement) {
            this.recipe = recipe;
            this.achievement = achievement;
        }

        @SubscribeEvent
        public void onCraft(ItemCraftedEvent event) {
            if (event.player.worldObj.isRemote || event.crafting == null
                || event.crafting.getItem() != recipe.getRecipeOutput()
                    .getItem()
                || !(event.craftMatrix instanceof InventoryCrafting matrix)) {
                return;
            }
            // The result slot fires this event before consuming the inputs. Use the same recipe order as the workbench.
            for (IRecipe candidate : CraftingManager.getInstance()
                .getRecipeList()) {
                if (candidate.matches(matrix, event.player.worldObj)) {
                    if (candidate == recipe) {
                        achievement.award(event.player);
                    }
                    return;
                }
            }
        }
    }

    /**
     * PORT: upstream {@code InitCreativeTabs.MAIN_TAB} fills the main tab
     * explicitly, so the order is part of the UI. The embedded guide has its own
     * registered item. Entity placeholders are generated from the altar recipe list the same
     * way upstream generates them from the recipe manager.
     */
    @SuppressWarnings("unchecked")
    private static void fillMainTab(List list) {
        addItem(list, MEMORIZABLE_GENSOKYO);
        addItem(list, MAID_SPAWN_EGG);
        addItem(list, FAIRY_SPAWN_EGG);
        addItem(list, HAKUREI_GOHEI);
        addItem(list, SANAE_GOHEI);
        addItem(list, POWER_POINT);
        addItem(list, SMART_SLAB_EMPTY);
        addItem(list, SMART_SLAB_INIT);
        addItem(list, MAID_BACKPACK_SMALL);
        addItem(list, MAID_BACKPACK_MIDDLE);
        addItem(list, MAID_BACKPACK_BIG);
        addItem(list, CRAFTING_TABLE_BACKPACK);
        addItem(list, ENDER_CHEST_BACKPACK);
        addItem(list, FURNACE_BACKPACK);
        addItem(list, TANK_BACKPACK);
        addItem(list, SUBSTITUTE_JIZO);
        addItem(list, ULTRAMARINE_ORB_ELIXIR);
        addItem(list, EXPLOSION_PROTECT_BAUBLE);
        addItem(list, FIRE_PROTECT_BAUBLE);
        addItem(list, PROJECTILE_PROTECT_BAUBLE);
        addItem(list, MAGIC_PROTECT_BAUBLE);
        addItem(list, FALL_PROTECT_BAUBLE);
        addItem(list, DROWN_PROTECT_BAUBLE);
        addItem(list, NIMBLE_FABRIC);
        addItem(list, ITEM_MAGNET_BAUBLE);
        addItem(list, MUTE_BAUBLE);
        addItem(list, WIRELESS_IO);
        addItem(list, TRUMPET);
        addItem(list, RED_FOX_SCROLL);
        addItem(list, WHITE_FOX_SCROLL);
        addItem(list, SERVANT_BELL);
        addItem(list, KAPPA_COMPASS);
        addItem(list, EXTINGUISHER);
        addBlock(list, ModBlocks.GOMOKU);
        addBlock(list, ModBlocks.CCHESS);
        addBlock(list, ModBlocks.WCHESS);
        addItem(list, GOMOKU_BOARD_STATE);
        addItem(list, CCHESS_BOARD_STATE);
        addItem(list, WCHESS_BOARD_STATE);
        addBlock(list, ModBlocks.KEYBOARD);
        addBlock(list, ModBlocks.BOOKSHELF);
        addBlock(list, ModBlocks.COMPUTER);
        addItem(list, FAVORABILITY_TOOL_ADD);
        addItem(list, FAVORABILITY_TOOL_REDUCE);
        addItem(list, FAVORABILITY_TOOL_FULL);
        addItem(list, CAMERA);
        addItem(list, PHOTO);
        addItem(list, FILM);
        addItem(list, CHISEL);
        addBlock(list, ModBlocks.MAID_BED);
        addItem(list, PICNIC_BASKET);
        addBlock(list, ModBlocks.MAID_BEACON);
        addBlock(list, ModBlocks.SNACK_CABINET);
        addBlock(list, ModBlocks.SHRINE);
        addBlock(list, ModBlocks.MODEL_SWITCHER);
        addItem(list, CHAIR_SHOW);
        addItem(list, BROOM);
        addBlock(list, ModBlocks.SCARECROW);
        addItem(list, ENTITY_ID_COPY);
        addItem(list, OWNER_CONVERSION_TOOL);
        for (AltarRecipe recipe : AltarRecipes.getRecipes()) {
            if (!recipe.isItemCraft() && ENTITY_PLACEHOLDER != null) {
                ItemStack stack = new ItemStack(ENTITY_PLACEHOLDER);
                ItemEntityPlaceholder.setRecipeId(stack, recipe.getId());
                list.add(stack);
            }
        }
        for (Enchantment enchantment : new Enchantment[] { ModEnchantments.IMPEDING, ModEnchantments.SPEEDY,
            ModEnchantments.ENDERS_ENDER }) {
            if (enchantment != null) {
                list.add(
                    Items.enchanted_book
                        .getEnchantedItemStack(new EnchantmentData(enchantment, enchantment.getMaxLevel())));
            }
        }
    }

    /**
     * GTNH's creative tab code can call this before ModBlocks has registered
     * (the item registry is filled first), so every lookup has to tolerate
     * not-yet-assigned fields.
     */
    @SuppressWarnings("unchecked")
    private static void addItem(List list, Item item) {
        if (item != null) {
            item.getSubItems(item, TAB, list);
        }
    }

    private static void addBlock(List list, Block block) {
        if (block != null) {
            addItem(list, Item.getItemFromBlock(block));
        }
    }

}
