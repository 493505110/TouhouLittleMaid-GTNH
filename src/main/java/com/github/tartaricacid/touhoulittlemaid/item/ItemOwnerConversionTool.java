package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream registers {@code owner_conversion_tool} as a plain
 * {@code Item}; the transfer logic lives in {@code EntityMaid#tameMaid}
 * (see {@link com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid}
 * {@code interact}). Kept as its own class so the item has a stable type.
 */
public class ItemOwnerConversionTool extends Item {

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return EnumRarity.epic;
    }

    public ItemOwnerConversionTool() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.owner_conversion_tool");
        setTextureName(TouhouLittleMaid.MOD_ID + ":owner_conversion_tool");
    }
}
