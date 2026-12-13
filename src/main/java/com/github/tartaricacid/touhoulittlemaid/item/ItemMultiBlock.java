package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

// Forge decrements the stack if placeBlockAt succeeds, even if onBlockPlacedBy removed the anchor.
public class ItemMultiBlock extends ItemBlock {

    public ItemMultiBlock(Block block) {
        super(block);
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        return field_150939_a.canPlaceBlockAt(world, x, y, z)
            && super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, metadata)
            && world.getBlock(x, y, z) == field_150939_a;
    }
}
