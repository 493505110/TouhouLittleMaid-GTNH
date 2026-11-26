package com.github.tartaricacid.touhoulittlemaid.entity.task.crop;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.ISpecialCropHandler;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream entity/task/crop/NetherWartCropHandler. */
public final class NetherWartCropHandler implements ISpecialCropHandler {

    private static final int MAX_AGE = 3;

    @Override
    public boolean isSeed(EntityMaid maid, ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() == Items.nether_wart;
    }

    @Override
    public boolean canHarvest(EntityMaid maid, int x, int y, int z, Block crop, int metadata) {
        return crop == Blocks.nether_wart && metadata >= MAX_AGE;
    }

    @Override
    public void harvest(EntityMaid maid, int x, int y, int z, Block crop, int metadata, boolean destroyMode) {
        if (destroyMode) {
            EntityAIMaidFarm.breakBlockIntoInventory(maid, x, y, z);
            return;
        }
        EntityAIMaidFarm.storeDrops(maid, x, y, z, List.of(new ItemStack(Items.nether_wart)));
        maid.worldObj.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(crop) | (metadata << 12));
        maid.worldObj.setBlockMetadataWithNotify(x, y, z, 0, 3);
    }

    @Override
    public boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        return isSeed(maid, seed) && EntityAIMaidFarm.canReplaceForPlanting(maid.worldObj, x, y, z)
            && maid.worldObj.getBlock(x, y - 1, z) == Blocks.soul_sand;
    }

    @Override
    public void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        plantAtWorkSite(maid, x, y, z, seed);
    }

    @Override
    public int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        return canPlant(maid, x, y, z, seed) ? EntityAIMaidFarm.placeCrop(maid.worldObj, x, y, z, Blocks.nether_wart, 0)
            : 0;
    }
}
