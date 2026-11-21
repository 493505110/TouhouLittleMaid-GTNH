package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code item/ItemAdvancementIcon.java}. 1.20 registers one
 * icon item per advancement; 1.7.10 has no advancement system, so these are
 * plain items kept for parity (creative-menu and command use only).
 */
public class ItemAdvancementIcon extends Item {

    public ItemAdvancementIcon(String textureName) {
        setMaxStackSize(1);
        setUnlocalizedName("touhou_little_maid.advancement_icon");
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + textureName);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.advancement_icon.desc"));
    }
}
