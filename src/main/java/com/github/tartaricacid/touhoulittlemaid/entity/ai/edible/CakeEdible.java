package com.github.tartaricacid.touhoulittlemaid.entity.ai.edible;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream CakeEdible using cake metadata bite counts. */
public final class CakeEdible implements IMaidEdibleBlock {

    private static final int MAX_BITES = 6;

    @Override
    public boolean shouldMoveTo(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
        return maid.worldObj.getGameRules()
            .getGameRuleBooleanValue("mobGriefing") && block == Blocks.cake
            && IMaidEdibleBlock.belowIsSnackStand(maid, x, y, z);
    }

    @Override
    public int getFavorabilityPoints(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
        return 1;
    }

    @Override
    public boolean consume(EntityMaid maid, int x, int y, int z, Block block, int metadata) {
        if (!shouldMoveTo(maid, x, y, z, block, metadata)) {
            return false;
        }
        boolean consumed = metadata + 1 >= MAX_BITES ? maid.worldObj.setBlockToAir(x, y, z)
            : maid.worldObj.setBlockMetadataWithNotify(x, y, z, metadata + 1, 2);
        if (!consumed) {
            return false;
        }
        maid.worldObj.playSoundAtEntity(maid, "random.eat", 0.6F, 1.0F);
        return true;
    }

    @Override
    public boolean canPlaceAsFood(EntityMaid maid, ItemStack stack, int slotIndex) {
        return maid.worldObj.getGameRules()
            .getGameRuleBooleanValue("mobGriefing") && stack != null
            && stack.stackSize > 0
            && stack.getItem() == Items.cake;
    }

    @Override
    public boolean placeAsFood(EntityMaid maid, int x, int y, int z, ItemStack stack, int slotIndex) {
        if (!canPlaceAsFood(maid, stack, slotIndex) || !shouldPlaceTo(maid, x, y, z, stack)
            || !Blocks.cake.canPlaceBlockAt(maid.worldObj, x, y, z)
            || !maid.worldObj.setBlock(x, y, z, Blocks.cake)) {
            return false;
        }
        maid.getMaidInventory()
            .decrStackSize(slotIndex, 1);
        return true;
    }
}
