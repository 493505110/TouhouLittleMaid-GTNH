package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

/**
 * PORT: upstream {@code BlockScarecrow#appendHoverText}. 1.7.10 block
 * tooltips live on the {@code ItemBlock}.
 */
public class ItemBlockScarecrow extends ItemBlock {

    public ItemBlockScarecrow(Block block) {
        super(block);
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            StatCollector.translateToLocalFormatted(
                "tooltips.touhou_little_maid.scarecrow.desc",
                GeneralConfig.scarecrowRange,
                GeneralConfig.scarecrowRange));
    }
}
