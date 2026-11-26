package com.github.tartaricacid.touhoulittlemaid.api.task;

import net.minecraft.block.Block;
import net.minecraft.block.BlockCrops;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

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

    default boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        World world = maid.worldObj;
        if (!world.isAirBlock(x, y, z) || seed == null || !(seed.getItem() instanceof IPlantable plantable)) {
            return false;
        }
        Block soil = world.getBlock(x, y - 1, z);
        return soil.canSustainPlant(world, x, y - 1, z, ForgeDirection.UP, plantable);
    }

    default void plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        if (seed != null && seed.getItem() instanceof IPlantable plantable) {
            Block crop = plantable.getPlant(maid.worldObj, x, y - 1, z);
            if (crop != null && maid.worldObj.isAirBlock(x, y, z)) {
                maid.worldObj.setBlock(x, y, z, crop, 0, 3);
            }
        }
    }

    /** Plants at a validated site and reports the seed cost to the farm AI. */
    default int plantAtWorkSite(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        plant(maid, x, y, z, seed);
        return 1;
    }
}
