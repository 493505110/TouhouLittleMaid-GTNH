package com.github.tartaricacid.touhoulittlemaid.api.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFarm;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code api.task.IFarmTask}.
 *
 * <p>
 * Upstream variants receive a {@code BlockPos} and {@code BlockState}; 1.7.10
 * passes raw coordinates instead, and the position always denotes the crop
 * block itself (the block that gets harvested or planted), not the soil below
 * it. {@code ISpecialCropHandler} and {@code SpecialCropManager} are not
 * ported: {@code TaskNormalFarm} only handles vanilla {@code BlockCrops}.
 * </p>
 */
public interface IFarmTask extends IMaidTask {

    /** Whether the stack can be planted by this task. */
    boolean isSeed(EntityMaid maid, ItemStack stack);

    /** Whether the block at the position is ready to harvest. */
    boolean canHarvest(EntityMaid maid, int x, int y, int z);

    /**
     * Harvests the block at the position: moves drops into the maid backpack
     * and removes or resets the block. Implementations use the helpers on
     * {@link EntityAIMaidFarm} so drops, particles and overflow behave the same.
     */
    void harvest(EntityMaid maid, int x, int y, int z);

    /** Whether the (empty) block at the position can receive the seed. */
    boolean canPlant(EntityMaid maid, int x, int y, int z, ItemStack seed);

    /** Places the crop block; the caller consumes one seed afterwards. */
    void plant(EntityMaid maid, int x, int y, int z, ItemStack seed);

    /** PORT: upstream {@code IFarmTask#getCloseEnoughDist}. */
    default double getCloseEnoughDist() {
        return 2.5D;
    }

    @Override
    default EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFarm(maid, this);
    }
}
