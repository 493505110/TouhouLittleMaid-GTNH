package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;

import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;

// PORT: upstream TaskDanmakuAttack — use the 1.7.10 scheduler and ranged entity sensing.
public class EntityAIMaidDanmaku extends EntityAIBase {

    private final EntityMaid maid;
    private final MaidRangedShot shot;
    private EntityLivingBase target;
    private int scanCooldown;
    private int pathCooldown;

    public EntityAIMaidDanmaku(EntityMaid maid) {
        this.maid = maid;
        this.shot = new MaidRangedShot(maid);
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--scanCooldown > 0 || findGoheiHand() < 0) {
            return false;
        }
        scanCooldown = 10;
        target = IRangedAttackTask.findFirstValidAttackTarget(maid)
            .orElse(null);
        return target != null;
    }

    @Override
    public void startExecuting() {
        maid.setAttackTarget(target);
    }

    @Override
    public boolean continueExecuting() {
        float range = maid.getTask()
            .searchRadius(maid);
        return maid.canAttackTarget(target) && maid.isWithinHome(target)
            && findGoheiHand() >= 0
            && maid.getDistanceSqToEntity(target) <= range * range;
    }

    @Override
    public void updateTask() {
        if (!continueExecuting()) {
            return;
        }
        maid.getLookHelper()
            .setLookPositionWithEntity(target, 30.0F, maid.getVerticalFaceSpeed());
        boolean canShoot = maid.canSee(target) && maid.getDistanceSqToEntity(target) <= 100.0D;
        shot.tick(target, findGoheiHand(), canShoot);
        if (!canShoot) {
            if (maid.ridingEntity == null && --pathCooldown <= 0) {
                maid.getNavigator()
                    .tryMoveToEntityLiving(target, EntityMaid.FOLLOW_SPEED);
                pathCooldown = 10;
            }
            return;
        }
        maid.getNavigator()
            .clearPathEntity();
    }

    private int findGoheiHand() {
        return maid.getMaidInventory()
            .findHand(ItemGohei::isGohei);
    }

    @Override
    public void resetTask() {
        target = null;
        shot.reset();
        maid.setAttackTarget(null);
        maid.getNavigator()
            .clearPathEntity();
        pathCooldown = 0;
    }
}
