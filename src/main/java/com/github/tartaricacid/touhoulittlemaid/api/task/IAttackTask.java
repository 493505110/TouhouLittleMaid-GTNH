package com.github.tartaricacid.touhoulittlemaid.api.task;

import net.minecraft.util.AxisAlignedBB;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream IAttackTask — selects the shared attack configuration page. */
public interface IAttackTask extends IMaidTask {

    String MAID_NO_ATTACK_TAG = "MaidNoAttack";

    @Override
    default AxisAlignedBB searchDimension(EntityMaid maid) {
        return IMaidTask.super.searchDimension(maid);
    }

    @Override
    default boolean enablePanic(EntityMaid maid) {
        return false;
    }
}
