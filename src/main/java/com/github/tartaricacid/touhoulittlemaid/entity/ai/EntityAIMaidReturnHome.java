package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.ai.EntityAIBase;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream SchedulePos#tick uses Brain walk memories; 1.7.10 uses a priority movement task.
public class EntityAIMaidReturnHome extends EntityAIBase {

    private final EntityMaid maid;
    private int repath;

    public EntityAIMaidReturnHome(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        return maid.isTamed() && maid.isHomeMode()
            && maid.hasHome()
            && !maid.isSitting()
            && maid.ridingEntity == null
            && !maid.isPanicActive()
            && !maid.isWithinHomeDistanceCurrentPosition();
    }

    @Override
    public boolean continueExecuting() {
        return shouldExecute();
    }

    @Override
    public void startExecuting() {
        repath = 0;
    }

    @Override
    public void updateTask() {
        if (--repath > 0) {
            return;
        }
        repath = 20;
        var center = maid.getHomePosition();
        double threshold = maid.func_110174_bM() + 4;
        if (maid.getDistanceSq(center.posX, center.posY, center.posZ) > threshold * threshold
            && maid.teleportToHome()) {
            return;
        }
        maid.getNavigator()
            .tryMoveToXYZ(center.posX + 0.5D, center.posY, center.posZ + 0.5D, EntityMaid.FOLLOW_SPEED);
    }

    @Override
    public void resetTask() {
        maid.getNavigator()
            .clearPathEntity();
    }
}
