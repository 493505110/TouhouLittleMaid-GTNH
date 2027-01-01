package com.github.tartaricacid.touhoulittlemaid.api.task;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** Special-case rules for crops used by the normal farm task. */
public interface ISpecialCropHandler {

    default boolean isSeed(EntityMaid maid, ItemStack stack) {
        return true;
    }

    default boolean canHarvest(EntityMaid maid, int x, int y, int z, Block crop, int metadata) {
        return false;
    }

    default void harvest(EntityMaid maid, int x, int y, int z, Block crop, int metadata, boolean destroyMode) {
        if (destroyMode) {
            EntityAIMaidFarm.breakBlockIntoInventory(maid, x, y, z);
        } else if (crop instanceof BlockCrops) {
            World world = maid.worldObj;
            EntityAIMaidFarm.storeDrops(maid, x, y, z, crop.getDrops(world, x, y, z, metadata, 0));
            world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(crop) | (metadata << 12));
            world.setBlockMetadataWithNotify(x, y, z, 0, 3);
        }
    }

    /**
     * Checks the crop-height position; its support block is at y-1. The normal farm uses the support
     * handler first, falling back to a seed handler only when the support has no registered handler.
     */
    default boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        return SpecialCropPlanting.canPlant(maid, x, y, z, seed);
    }

    default void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        SpecialCropPlanting.plant(maid, x, y, z, seed);
    }

    /** Plants at a validated site and reports the seed cost to the farm AI. */
    default int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        if (SpecialCropPlanting.usesDefaultPlant(this)) {
            return SpecialCropPlanting.plant(maid, x, y, z, seed);
        }
        // Legacy overrides have a void contract; preserve their callback and one-seed cost.
        plant(maid, x, y, z, seed);
        return 1;
    }
}
