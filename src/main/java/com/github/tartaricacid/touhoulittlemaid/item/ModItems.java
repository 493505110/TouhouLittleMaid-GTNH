package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.registry.GameRegistry;

/**
 * 1.7.10 item registry. Upstream uses a {@code DeferredRegister}; on 1.7.10
 * items are plain singletons registered through {@code GameRegistry}.
 */
public final class ModItems {

    public static final CreativeTabs TAB = new CreativeTabs(TouhouLittleMaid.MOD_ID) {

        @Override
        public Item getTabIconItem() {
            return HAKUREI_GOHEI;
        }
    };

    public static Item MAID_SPAWN_EGG;
    public static Item HAKUREI_GOHEI;

    private ModItems() {}

    public static void register() {
        MAID_SPAWN_EGG = new ItemMaidSpawnEgg();
        HAKUREI_GOHEI = new ItemGohei();
        GameRegistry.registerItem(MAID_SPAWN_EGG, "maid_spawn_egg");
        GameRegistry.registerItem(HAKUREI_GOHEI, "hakurei_gohei");
        // PORT: upstream recipe/hakurei_gohei.json (shaped, forge tags).
        GameRegistry.addRecipe(
            new ShapedOreRecipe(
                new ItemStack(HAKUREI_GOHEI),
                "  D",
                " SP",
                "S P",
                'S',
                "stick",
                'D',
                "gemDiamond",
                'P',
                Items.paper));
        // PORT: upstream spawn_box is an altar recipe. Until the altar
        // multi-block exists, mirror its ingredient list on a crafting table.
        GameRegistry.addRecipe(
            new ShapelessOreRecipe(
                new ItemStack(MAID_SPAWN_EGG),
                "gemDiamond",
                "gemLapis",
                "ingotGold",
                "dustRedstone",
                "ingotIron",
                new ItemStack(Items.coal)));
    }
}
