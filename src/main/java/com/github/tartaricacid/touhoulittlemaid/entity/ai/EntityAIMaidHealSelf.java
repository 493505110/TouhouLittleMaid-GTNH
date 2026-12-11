package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** MIT. PORT: upstream brain/task/MaidHealSelfTask — CORE rate checks do not own item-use lifetime. */
public final class EntityAIMaidHealSelf extends EntityAIMaidPeriodicMeal {

    public EntityAIMaidHealSelf(EntityMaid maid) {
        super(maid, MaidMealType.HEAL_MEAL);
    }

    @Override
    protected boolean canStartMeal() {
        return this.maid.getMaxHealth() - this.maid.getHealth() >= 2.0F;
    }
}
