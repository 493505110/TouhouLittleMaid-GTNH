package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.IMob;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code TaskAttack}. Finds the nearest hostile mob and melees
 * it. Range/attack-strength tuning mirrors the default follow speed.
 */
public class EntityAIMaidAttack extends EntityAIBase {

    private static final double SEARCH_RADIUS = 8.0D;
    private static final double ATTACK_REACH_SQ = 4.0D;
    private static final double MAX_CHASE_DISTANCE_SQ = 24.0D * 24.0D;

    private final EntityMaid maid;
    private EntityLivingBase target;
    private int scanCooldown;
    private int attackCooldown;

    public EntityAIMaidAttack(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 10;
        this.target = findTarget();
        if (this.target == null) {
            return false;
        }
        this.maid.setAttackTarget(this.target);
        return true;
    }

    @Override
    public boolean continueExecuting() {
        return this.target != null && this.maid.isWithinHome(this.target)
            && this.target.isEntityAlive()
            && this.maid.getDistanceSqToEntity(this.target) <= MAX_CHASE_DISTANCE_SQ;
    }

    @Override
    public void updateTask() {
        if (this.target == null) {
            return;
        }
        if (--this.attackCooldown > 0) {
            return;
        }
        if (this.maid.getDistanceSqToEntity(this.target) > ATTACK_REACH_SQ) {
            this.maid.getNavigator()
                .tryMoveToEntityLiving(this.target, EntityMaid.FOLLOW_SPEED);
        } else {
            this.maid.attackEntityAsMob(this.target);
            this.attackCooldown = 20;
        }
        this.maid.getLookHelper()
            .setLookPositionWithEntity(this.target, 10.0F, this.maid.getVerticalFaceSpeed());
    }

    @Override
    public void resetTask() {
        this.target = null;
        this.maid.setAttackTarget(null);
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private EntityLivingBase findTarget() {
        List<EntityLivingBase> candidates = this.maid.worldObj.getEntitiesWithinAABB(
            EntityLivingBase.class,
            this.maid.boundingBox.expand(SEARCH_RADIUS, 4.0D, SEARCH_RADIUS));
        EntityLivingBase best = null;
        double bestDistanceSq = Double.MAX_VALUE;
        EntityLivingBase owner = this.maid.getOwner();
        for (EntityLivingBase candidate : candidates) {
            if (!(candidate instanceof IMob) || candidate == owner
                || candidate.isDead
                || GeneralConfig.ignoresMaidTarget(candidate)
                || !this.maid.isWithinHome(candidate)) {
                continue;
            }
            double distanceSq = this.maid.getDistanceSqToEntity(candidate);
            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                best = candidate;
            }
        }
        return best;
    }
}
