package com.github.tartaricacid.touhoulittlemaid.crafting;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * PORT: the altar recipes from
 * {@code data/touhou_little_maid/recipes/altar/*.json}. Forge item tags are
 * translated to 1.7.10 ore dictionary names; missing 1.20 items are replaced
 * as noted per recipe.
 */
public final class AltarRecipes {

    private static final List<AltarRecipe> RECIPES = new CopyOnWriteArrayList<>();
    private static final List<AltarRecipe> RECIPE_VIEW = Collections.unmodifiableList(RECIPES);

    private AltarRecipes() {}

    public static void init() {
        RECIPES.clear();

        add(
            AltarRecipe.ofItem(
                "craft_bookshelf",
                0.1F,
                block(ModBlocks.BOOKSHELF),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood"),
                of(Items.book),
                ore("gemDiamond")));
        add(
            AltarRecipe.ofItem(
                "craft_broom",
                0.2F,
                new ItemStack(ModItems.BROOM),
                ofBlock(Blocks.hay_block),
                ofBlock(Blocks.hay_block),
                ofBlock(Blocks.hay_block),
                ore("stickWood"),
                ore("stickWood"),
                of(Items.ender_eye)));
        add(
            AltarRecipe.ofItem(
                "craft_camera",
                0.2F,
                new ItemStack(ModItems.CAMERA),
                ore("blockQuartz"),
                ore("blockQuartz"),
                ore("blockQuartz"),
                ore("blockQuartz"),
                ore("obsidian"),
                ore("obsidian")));
        add(
            AltarRecipe.ofItem(
                "craft_cchess",
                0.1F,
                block(ModBlocks.CCHESS),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood"),
                ore("dyeBlack"),
                ore("dyeRed"),
                ore("gemDiamond")));
        add(
            AltarRecipe.ofItem(
                "craft_chisel",
                0.2F,
                new ItemStack(ModItems.CHISEL),
                ore("stickWood"),
                ore("stickWood"),
                ore("ingotIron"),
                ore("ingotIron"),
                ore("dyeYellow"),
                ore("dyeRed")));
        add(
            AltarRecipe.ofItem(
                "craft_computer",
                0.1F,
                block(ModBlocks.COMPUTER),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood"),
                ofBlock(Blocks.noteblock),
                ofBlock(Blocks.lever),
                ore("gemDiamond")));
        add(
            AltarRecipe.ofItem(
                "craft_crafting_table_backpack",
                0.2F,
                new ItemStack(ModItems.CRAFTING_TABLE_BACKPACK),
                of(ModItems.MAID_BACKPACK_MIDDLE),
                ofBlock(Blocks.crafting_table)));
        add(
            AltarRecipe.ofItem(
                "craft_drown_protect_bauble",
                0.2F,
                new ItemStack(ModItems.DROWN_PROTECT_BAUBLE),
                ore("cropNetherWart"),
                ore("dyeLime"),
                ore("listAllfishraw"),
                ore("listAllfishraw"),
                ore("listAllfishraw"),
                ore("listAllfishraw")));
        add(
            AltarRecipe.ofItem(
                "craft_ender_chest_backpack",
                0.2F,
                new ItemStack(ModItems.ENDER_CHEST_BACKPACK),
                of(ModItems.MAID_BACKPACK_MIDDLE),
                ofBlock(Blocks.ender_chest)));
        add(
            AltarRecipe.ofItem(
                "craft_explosion_protect_bauble",
                0.2F,
                new ItemStack(ModItems.EXPLOSION_PROTECT_BAUBLE),
                ore("cropNetherWart"),
                ore("dyeOrange"),
                ore("obsidian"),
                ore("obsidian"),
                ore("obsidian"),
                ore("obsidian")));
        add(
            AltarRecipe.ofItem(
                "craft_extinguisher",
                0.2F,
                new ItemStack(ModItems.EXTINGUISHER),
                of(Items.clay_ball),
                of(Items.clay_ball),
                of(Items.clay_ball),
                of(Items.clay_ball),
                ore("ingotIron"),
                ore("dyeRed")));
        add(
            AltarRecipe.ofItem(
                "craft_fall_protect_bauble",
                0.2F,
                new ItemStack(ModItems.FALL_PROTECT_BAUBLE),
                ore("cropNetherWart"),
                ore("dyeYellow"),
                ore("feather"),
                ore("feather"),
                ore("feather"),
                ore("feather")));
        add(
            AltarRecipe.ofItem(
                "craft_fire_protect_bauble",
                0.2F,
                new ItemStack(ModItems.FIRE_PROTECT_BAUBLE),
                ore("cropNetherWart"),
                ore("dyeRed"),
                of(Items.blaze_powder),
                of(Items.blaze_powder),
                of(Items.blaze_powder),
                of(Items.blaze_powder)));
        add(
            AltarRecipe.ofItem(
                "craft_furnace_backpack",
                0.2F,
                new ItemStack(ModItems.FURNACE_BACKPACK),
                of(ModItems.MAID_BACKPACK_MIDDLE),
                ofBlock(Blocks.furnace)));
        add(
            AltarRecipe.ofItem(
                "craft_gomoku",
                0.1F,
                block(ModBlocks.GOMOKU),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood"),
                ore("dyeBlack"),
                ore("dyeWhite"),
                ore("gemDiamond")));
        add(
            AltarRecipe.ofItem(
                "craft_hakurei_gohei",
                0.15F,
                new ItemStack(ModItems.HAKUREI_GOHEI),
                ore("stickWood"),
                ore("stickWood"),
                ore("stickWood"),
                of(Items.paper),
                of(Items.paper),
                of(Items.paper)));
        add(
            AltarRecipe.ofItem(
                "craft_item_magnet_bauble",
                0.2F,
                new ItemStack(ModItems.ITEM_MAGNET_BAUBLE),
                ore("dustRedstone"),
                ore("dustRedstone"),
                ore("dustRedstone"),
                ore("ingotIron"),
                ore("ingotIron"),
                ore("ingotIron")));
        add(
            AltarRecipe.ofItem(
                "craft_kappa_compass",
                0.1F,
                new ItemStack(ModItems.KAPPA_COMPASS),
                ore("obsidian"),
                ore("obsidian"),
                ore("obsidian"),
                ore("dyeCyan"),
                ore("dustRedstone"),
                ore("dustRedstone")));
        add(
            AltarRecipe.ofItem(
                "craft_keyboard",
                0.1F,
                block(ModBlocks.KEYBOARD),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood"),
                ofBlock(Blocks.noteblock),
                ore("gemDiamond")));
        add(
            AltarRecipe.ofItem(
                "craft_magic_protect_bauble",
                0.2F,
                new ItemStack(ModItems.MAGIC_PROTECT_BAUBLE),
                ore("cropNetherWart"),
                ore("dyeCyan"),
                of(Items.sugar),
                of(Items.sugar),
                of(Items.sugar),
                of(Items.sugar)));
        add(
            AltarRecipe.ofItem(
                "craft_maid_backpack_big",
                0.3F,
                new ItemStack(ModItems.MAID_BACKPACK_BIG),
                wool(7),
                wool(7),
                wool(7),
                wool(7),
                ore("gemDiamond"),
                wool(7)));
        add(
            AltarRecipe.ofItem(
                "craft_maid_backpack_middle",
                0.2F,
                new ItemStack(ModItems.MAID_BACKPACK_MIDDLE),
                wool(6),
                wool(6),
                wool(6),
                wool(6),
                ore("ingotGold"),
                wool(6)));
        add(
            AltarRecipe.ofItem(
                "craft_maid_backpack_small",
                0.1F,
                new ItemStack(ModItems.MAID_BACKPACK_SMALL),
                wool(14),
                wool(14),
                wool(14),
                wool(14),
                ore("ingotIron"),
                wool(14)));
        add(
            AltarRecipe.ofItem(
                "craft_maid_beacon",
                0.2F,
                block(ModBlocks.MAID_BEACON),
                ore("plankWood"),
                ore("dyeRed"),
                ore("plankWood"),
                ore("obsidian"),
                ore("gemDiamond"),
                ore("obsidian")));
        add(
            AltarRecipe.ofItem(
                "craft_maid_bed",
                0.2F,
                block(ModBlocks.MAID_BED),
                wool(6),
                wool(6),
                wool(6),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood")));
        add(
            AltarRecipe.ofItem(
                "craft_mute_bauble",
                0.2F,
                new ItemStack(ModItems.MUTE_BAUBLE),
                ore("blockWool"),
                ore("blockWool"),
                ore("blockWool"),
                of(Items.clay_ball),
                of(Items.clay_ball),
                of(Items.clay_ball)));
        add(
            AltarRecipe.ofItem(
                "craft_nimble_fabric",
                0.2F,
                new ItemStack(ModItems.NIMBLE_FABRIC),
                ore("enderpearl"),
                ore("enderpearl"),
                ore("enderpearl"),
                ore("blockWool"),
                ore("blockWool"),
                ore("blockWool")));
        add(
            AltarRecipe.ofItem(
                "craft_picnic_basket",
                0.2F,
                block(ModBlocks.PICNIC_MAT),
                ore("chestWood"),
                // 1.7.10 has no bamboo.
                of(Items.reeds),
                of(Items.reeds),
                of(Items.reeds),
                of(Items.reeds),
                anyMeta(Item.getItemFromBlock(Blocks.carpet))));
        add(
            AltarRecipe.ofItem(
                "craft_projectile_protect_bauble",
                0.2F,
                new ItemStack(ModItems.PROJECTILE_PROTECT_BAUBLE),
                ore("cropNetherWart"),
                ore("dyeBlue"),
                // 1.7.10 has no shield; iron blocks stand in for it.
                ofBlock(Blocks.iron_block),
                ofBlock(Blocks.iron_block),
                ofBlock(Blocks.iron_block),
                ofBlock(Blocks.iron_block)));
        add(
            AltarRecipe.ofItem(
                "craft_red_fox_scroll",
                0.1F,
                new ItemStack(ModItems.RED_FOX_SCROLL),
                of(Items.paper),
                of(Items.paper),
                of(Items.paper),
                of(Items.paper),
                ore("dyeRed"),
                ore("gemDiamond")));
        add(
            AltarRecipe.ofItem(
                "craft_sanae_gohei",
                0.15F,
                new ItemStack(ModItems.SANAE_GOHEI),
                ore("stickWood"),
                ore("stickWood"),
                ore("stickWood"),
                ore("stickWood"),
                of(Items.paper),
                of(Items.paper)));
        add(
            AltarRecipe.ofItem(
                "craft_scarecrow",
                0.2F,
                block(ModBlocks.SCARECROW),
                ofBlock(Blocks.hay_block),
                ofBlock(Blocks.hay_block),
                granite(),
                granite(),
                ore("dustRedstone"),
                ore("dustRedstone")));
        add(
            AltarRecipe.ofItem(
                "craft_tank_backpack",
                0.2F,
                new ItemStack(ModItems.TANK_BACKPACK),
                of(ModItems.MAID_BACKPACK_MIDDLE),
                of(Items.bucket)));
        add(
            AltarRecipe.ofItem(
                "craft_trumpet",
                0.2F,
                new ItemStack(ModItems.TRUMPET),
                ore("ingotGold"),
                ore("ingotGold"),
                ore("ingotIron"),
                ore("ingotIron"),
                ore("ingotIron"),
                ofBlock(Blocks.noteblock)));
        add(
            AltarRecipe.ofItem(
                "craft_ultramarine_orb_elixir",
                0.3F,
                new ItemStack(ModItems.ULTRAMARINE_ORB_ELIXIR),
                ore("gemEmerald"),
                ore("enderpearl"),
                ore("dyeCyan"),
                ore("dyeCyan"),
                ore("dyeCyan"),
                ore("dyeCyan")));
        add(
            AltarRecipe.ofItem(
                "craft_wchess",
                0.1F,
                block(ModBlocks.WCHESS),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood"),
                ore("dyeBlack"),
                ore("dyeWhite"),
                ore("gemEmerald")));
        add(
            AltarRecipe.ofItem(
                "craft_white_fox_scroll",
                0.1F,
                new ItemStack(ModItems.WHITE_FOX_SCROLL),
                of(Items.paper),
                of(Items.paper),
                of(Items.paper),
                of(Items.paper),
                ore("dyeWhite"),
                ore("gemDiamond")));
        add(
            AltarRecipe.ofItem(
                "craft_wireless_io",
                0.2F,
                new ItemStack(ModItems.WIRELESS_IO),
                ore("enderpearl"),
                ore("chestWood"),
                ofBlock(Blocks.hopper)));
        add(
            AltarRecipe.ofMaid(
                "reborn_maid",
                0.5F,
                of(ModItems.FILM),
                of(ModItems.FILM),
                ore("gemLapis"),
                ore("ingotGold"),
                ore("dustRedstone"),
                ore("ingotIron"),
                ofStack(new ItemStack(Items.coal))));
        add(
            AltarRecipe.ofItem(
                "servant_bell",
                0.2F,
                new ItemStack(ModItems.SERVANT_BELL),
                ore("ingotGold"),
                ore("ingotGold"),
                ore("nuggetGold"),
                ore("nuggetGold"),
                ore("stickWood"),
                ore("stickWood")));
        add(
            AltarRecipe.ofItem(
                "snack_cabinet",
                0.1F,
                block(ModBlocks.SNACK_CABINET),
                // 1.7.10 has no barrel.
                ofBlock(Blocks.chest),
                ore("plankWood"),
                ore("plankWood"),
                ore("plankWood"),
                ore("paneGlass"),
                ore("paneGlass")));
        add(
            AltarRecipe.ofBox(
                "spawn_box",
                0.5F,
                ore("gemDiamond"),
                ore("gemLapis"),
                ore("ingotGold"),
                ore("dustRedstone"),
                ore("ingotIron"),
                ofStack(new ItemStack(Items.coal))));
        add(
            AltarRecipe.ofLightning(
                "spawn_lightning_bolt",
                0.2F,
                ore("gunpowder"),
                ore("gunpowder"),
                ore("gunpowder"),
                of(Items.blaze_powder),
                of(Items.blaze_powder),
                of(Items.blaze_powder)));
    }

    public static AltarRecipe findMatch(List<ItemStack> stacks) {
        for (AltarRecipe recipe : RECIPES) {
            if (recipe.matches(stacks)) {
                return recipe;
            }
        }
        return null;
    }

    public static List<AltarRecipe> getRecipes() {
        return RECIPE_VIEW;
    }

    /** Replace or remove a recipe and return the inverse for script reload, which undoes edits in reverse order. */
    public static synchronized Runnable editRecipe(String id, AltarRecipe replacement) {
        for (int i = 0; i < RECIPES.size(); i++) {
            AltarRecipe previous = RECIPES.get(i);
            if (previous.getId()
                .equals(id)) {
                int index = i;
                if (replacement == null) {
                    RECIPES.remove(index);
                    return () -> RECIPES.add(index, previous);
                }
                RECIPES.set(index, replacement);
                return () -> RECIPES.set(index, previous);
            }
        }
        if (replacement != null) {
            add(replacement);
            return () -> RECIPES.remove(replacement);
        }
        return () -> {};
    }

    private static void add(AltarRecipe recipe) {
        RECIPES.add(recipe);
    }

    private static AltarIngredient ore(String name) {
        return AltarIngredient.ore(name);
    }

    private static AltarIngredient of(Item item) {
        return AltarIngredient.anyMeta(item);
    }

    private static AltarIngredient anyMeta(Item item) {
        return AltarIngredient.anyMeta(item);
    }

    private static AltarIngredient ofBlock(Block block) {
        return AltarIngredient.of(new ItemStack(block, 1));
    }

    private static AltarIngredient ofStack(ItemStack stack) {
        return AltarIngredient.of(stack);
    }

    // PORT: craft_scarecrow.json — GTNH disables Et Futurum stones. Resolve after mod pre-init,
    // and avoid stoneGraniteRed which includes bricks and other processed variants.
    private static AltarIngredient granite() {
        return AltarIngredient.matching(stack -> stack.isItemEqual(graniteStack()), () -> List.of(graniteStack()));
    }

    private static ItemStack graniteStack() {
        Block redGranite = GameRegistry.findBlock("gregtech", "gt.blockgranites");
        if (redGranite != null) {
            return new ItemStack(redGranite, 1, 8);
        }
        Block stone = GameRegistry.findBlock("etfuturum", "stone");
        return stone == null ? new ItemStack(Blocks.stone) : new ItemStack(stone, 1, 1);
    }

    private static AltarIngredient wool(int meta) {
        return AltarIngredient.of(Item.getItemFromBlock(Blocks.wool), meta);
    }

    private static ItemStack block(Block block) {
        return new ItemStack(block, 1);
    }
}
