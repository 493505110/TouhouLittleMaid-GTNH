package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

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
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        return field_150939_a.canPlaceBlockAt(world, x, y, z)
            && super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, metadata)
            && world.getBlock(x, y, z) == field_150939_a
            && world.getBlock(x, y + 1, z) == field_150939_a;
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
