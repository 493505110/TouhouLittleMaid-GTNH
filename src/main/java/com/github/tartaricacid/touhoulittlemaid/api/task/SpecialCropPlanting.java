package com.github.tartaricacid.touhoulittlemaid.api.task;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream api/task/ISpecialCropHandler — 1.7.10 plant metadata and legacy void callbacks.
final class SpecialCropPlanting {

    private static final ClassValue<Boolean> DEFAULT_PLANT = new ClassValue<>() {

        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("plant", EntityMaid.class, int.class, int.class, int.class, ItemStack.class)
                    .getDeclaringClass() == ISpecialCropHandler.class;
            } catch (NoSuchMethodException exception) {
                throw new IllegalStateException("Missing special crop planting contract", exception);
            }
        }
    };

    private SpecialCropPlanting() {}

    static boolean usesDefaultPlant(ISpecialCropHandler handler) {
        return DEFAULT_PLANT.get(handler.getClass());
    }

    static boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        World world = maid.worldObj;
        if (seed == null || seed.stackSize <= 0
            || !(seed.getItem() instanceof IPlantable plantable)
            || !EntityAIMaidFarm.canReplaceForPlanting(world, x, y, z)) {
            return false;
        }
        Block crop = plantable.getPlant(world, x, y, z);
        return crop != null && crop != Blocks.air
            && world.getBlock(x, y - 1, z)
                .canSustainPlant(world, x, y - 1, z, ForgeDirection.UP, plantable);
    }

    static int plant(EntityMaid maid, int x, int y, int z, ItemStack seed) {
        World world = maid.worldObj;
        if (seed == null || seed.stackSize <= 0
            || !(seed.getItem() instanceof IPlantable plantable)
            || !EntityAIMaidFarm.canReplaceForPlanting(world, x, y, z)) {
            return 0;
        }
        Block crop = plantable.getPlant(world, x, y, z);
        return crop == null || crop == Blocks.air ? 0
            : EntityAIMaidFarm.placeCrop(world, x, y, z, crop, plantable.getPlantMetadata(world, x, y, z));
    }
}
