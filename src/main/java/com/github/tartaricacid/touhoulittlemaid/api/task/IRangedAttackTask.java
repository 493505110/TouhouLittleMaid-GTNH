package com.github.tartaricacid.touhoulittlemaid.api.task;

import java.util.List;
import java.util.Optional;

import net.minecraft.entity.EntityLivingBase;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream api/task/IRangedAttackTask — use EntitySenses and the 1.7.10 revenge target.
public interface IRangedAttackTask extends IAttackTask {

    static Optional<EntityLivingBase> findFirstValidAttackTarget(EntityMaid maid) {
        EntityLivingBase attacker = maid.getAITarget();
        if (isVisibleAttackTarget(maid, attacker)) {
            return Optional.of(attacker);
        }
        for (EntityLivingBase target : maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(List.of())) {
            if (isVisibleAttackTarget(maid, target)) {
                return Optional.of(target);
            }
        }
        return Optional.empty();
    }

    private static boolean isVisibleAttackTarget(EntityMaid maid, EntityLivingBase target) {
        return maid.canAttackTarget(target) && maid.isWithinHome(target) && maid.canSee(target);
    }

    static boolean targetConditionsTest(EntityMaid maid, EntityLivingBase target, float range) {
        return maid.getDistanceSqToEntity(target) <= range * range && maid.getEntitySenses()
            .canSee(target);
    }

    default boolean canSee(EntityMaid maid, EntityLivingBase target) {
        return targetConditionsTest(maid, target, searchRadius(maid));
    }

    void performRangedAttack(EntityMaid shooter, EntityLivingBase target, float distanceFactor);
}
