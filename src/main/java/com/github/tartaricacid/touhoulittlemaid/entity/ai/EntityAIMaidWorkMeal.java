package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** MIT. PORT: upstream MaidWorkMealTask has separate instances in WORK and RIDE_WORK activities. */
public final class EntityAIMaidWorkMeal extends EntityAIMaidPeriodicMeal {

    private final MaidActivity activity;

    public EntityAIMaidWorkMeal(EntityMaid maid, MaidActivity activity) {
        super(maid, MaidMealType.WORK_MEAL);
        if (activity != MaidActivity.WORK && activity != MaidActivity.RIDE_WORK) {
            throw new IllegalArgumentException("Work meal activity must be WORK or RIDE_WORK");
        }
        this.activity = activity;
    }

    @Override
    protected boolean isActivityActive() {
        return this.maid.getBrain()
            .getActivity() == this.activity;
    }

    @Override
    protected boolean canStartMeal() {
        return this.maid.canTakeWorkMeal();
    }
}
