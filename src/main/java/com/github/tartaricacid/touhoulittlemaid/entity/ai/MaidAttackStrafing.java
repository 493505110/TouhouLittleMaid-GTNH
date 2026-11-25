package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/ai/brain/task/MaidAttackStrafingTask — apply strafing to the 1.7.10 travel step.
final class MaidAttackStrafing {

    // Default projectile range of upstream BowItem and ItemHakureiGohei.
    private static final float PROJECTILE_RANGE = 15.0F;

    private final EntityMaid maid;
    private boolean clockwise;
    private boolean backwards;
    private int strafingTime = -1;

    MaidAttackStrafing(EntityMaid maid) {
        this.maid = maid;
    }

    void tick(EntityLivingBase target, boolean canStrafe) {
        float range = maid.getTask()
            .searchRadius(maid);
        double distanceSq = maid.getDistanceSqToEntity(target);
        if (!canStrafe || distanceSq >= range * range) {
            stop();
            return;
        }
        if (++strafingTime >= 20) {
            if (maid.getRNG()
                .nextFloat() < 0.3F) {
                clockwise = !clockwise;
            }
            if (maid.getRNG()
                .nextFloat() < 0.3F) {
                backwards = !backwards;
            }
            strafingTime = 0;
        }
        float approachDistance = PROJECTILE_RANGE * 0.5F;
        float retreatDistance = PROJECTILE_RANGE * 0.2F;
        if (distanceSq > approachDistance * approachDistance) {
            backwards = false;
        } else if (distanceSq < retreatDistance * retreatDistance) {
            backwards = true;
        }
        int ownerRange = GeneralConfig.maidNonHomeRange;
        if (!maid.hasHome() && maid.getOwner() instanceof EntityPlayer player
            && maid.getDistanceSqToEntity(player) >= ownerRange * ownerRange) {
            maid.setCombatStrafe(0.0F, 0.0F);
        } else {
            maid.setCombatStrafe(backwards ? -0.5F : 0.5F, clockwise ? 0.5F : -0.5F);
        }
    }

    void stop() {
        strafingTime = -1;
        maid.setCombatStrafe(0.0F, 0.0F);
    }
}
