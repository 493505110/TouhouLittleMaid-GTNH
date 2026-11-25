package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChunkCoordinates;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/ai/brain/task/MaidRangedWalkToTarget — use the 1.7.10 navigator in place of WALK_TARGET.
final class MaidRangedWalkToTarget {

    private final EntityMaid maid;
    private int pathCooldown;

    MaidRangedWalkToTarget(EntityMaid maid) {
        this.maid = maid;
    }

    boolean tick(EntityLivingBase target, boolean visible) {
        if (maid.ridingEntity != null || maid.isSitting()) {
            stop();
            return false;
        }
        if (visible && !shouldApproach(target)) {
            stop();
            return true;
        }
        if (--pathCooldown <= 0) {
            maid.getNavigator()
                .tryMoveToEntityLiving(target, EntityMaid.TASK_SPEED);
            pathCooldown = 10;
        }
        return false;
    }

    private boolean shouldApproach(EntityLivingBase target) {
        float radius = GeneralConfig.maidNonHomeRange;
        double distanceSq = 64.0D;
        if (maid.hasHome()) {
            ChunkCoordinates center = maid.getHomePosition();
            radius = maid.func_110174_bM();
            distanceSq = target.getDistanceSq(center.posX, center.posY, center.posZ);
        } else if (maid.getOwner() instanceof EntityPlayer player) {
            distanceSq = target.getDistanceSqToEntity(player);
        }
        float limit = radius - 2.0F;
        return limit > 4.0F && distanceSq > 16.0D && distanceSq < limit * limit;
    }

    void stop() {
        maid.getNavigator()
            .clearPathEntity();
        pathCooldown = 0;
    }
}
