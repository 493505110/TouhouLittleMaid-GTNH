package com.github.tartaricacid.touhoulittlemaid.api.task;

import java.util.List;
import java.util.Optional;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream IAttackTask using the 1.7.10 task scheduler and entity senses. */
public interface IAttackTask extends IMaidTask {

    String MAID_NO_ATTACK_TAG = "MaidNoAttack";

    static Optional<? extends EntityLivingBase> findFirstValidAttackTarget(EntityMaid maid) {
        return maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(List.of())
            .stream()
            .filter(maid::canAttackTarget)
            .filter(target -> maid.isWithinHome(target))
            .filter(
                target -> maid.getEntitySenses()
                    .canSee(target))
            .findFirst();
    }

    default boolean canAttack(EntityMaid maid, EntityLivingBase target) {
        return maid.getAttackList()
            .canAttack(maid, target);
    }

    default boolean hasExtraAttack(EntityMaid maid, Entity target) {
        return false;
    }

    default boolean doExtraAttack(EntityMaid maid, Entity target) {
        return false;
    }

    default boolean isWeapon(EntityMaid maid, ItemStack stack) {
        return false;
    }

    @Override
    default AxisAlignedBB searchDimension(EntityMaid maid) {
        return IMaidTask.super.searchDimension(maid);
    }

    @Override
    default boolean enablePanic(EntityMaid maid) {
        return false;
    }
}
