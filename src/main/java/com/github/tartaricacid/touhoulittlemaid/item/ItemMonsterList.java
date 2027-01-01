package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code ItemMonsterList}, deprecated since 1.1.13. It only
 * exists for old saves and creative inventories.
 */
public class ItemMonsterList extends Item {

    public ItemMonsterList() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.monster_list");
        setTextureName(TouhouLittleMaid.MOD_ID + ":monster_list");
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            EnumChatFormatting.DARK_RED
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.monster_list.desc"));
    }
}
