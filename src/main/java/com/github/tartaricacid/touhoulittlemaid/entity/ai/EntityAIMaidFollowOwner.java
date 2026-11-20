package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * 1.7.10 adaptation of upstream {@code MaidFollowOwnerTask}.
 *
 * <p>
 * Upstream uses Brain + {@code MoveToTargetSink}; the port keeps the same
 * numbers: {@code restrictRadius - 2} starts following, {@code +4} teleports,
 * stop distance 2, and a 0.5 speed modifier (equivalent to a 0.35 attribute
 * with a 1.0 navigation multiplier).
 * </p>
 */
public class EntityAIMaidFollowOwner extends EntityAIBase {

    private static final double START_DISTANCE = EntityMaid.RESTRICT_RADIUS - 2.0D;
    private static final double TELEPORT_DISTANCE = START_DISTANCE + 4.0D;
    private static final double STOP_DISTANCE = 2.0D;

    private final EntityMaid maid;
    private EntityLivingBase owner;
    private int repathCooldown;
    private int debugCooldown;

    public EntityAIMaidFollowOwner(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        EntityLivingBase candidate = maid.getOwner();
        if (candidate == null || maid.isSitting()
            || !candidate.isEntityAlive()
            || candidate.dimension != maid.dimension) {
            return false;
        }
        if (maid.getDistanceSqToEntity(candidate) <= START_DISTANCE * START_DISTANCE) {
            return false;
        }
        this.owner = candidate;
        TouhouLittleMaid.LOGGER
            .info("follow start: dist={}", String.format("%.2f", Math.sqrt(maid.getDistanceSqToEntity(candidate))));
        return true;
    }

    @Override
    public void startExecuting() {
        this.repathCooldown = 0;
    }

    @Override
    public boolean continueExecuting() {
        return !maid.isSitting() && this.owner != null
            && this.owner.isEntityAlive()
            && maid.getDistanceSqToEntity(this.owner) > STOP_DISTANCE * STOP_DISTANCE;
    }

    @Override
    public void updateTask() {
        if (this.owner == null) {
            return;
        }
        double distanceSq = maid.getDistanceSqToEntity(this.owner);
        if (distanceSq > TELEPORT_DISTANCE * TELEPORT_DISTANCE) {
            if (maid.teleportToOwner(this.owner)) {
                if (--this.debugCooldown <= 0) {
                    this.debugCooldown = 20;
                    TouhouLittleMaid.LOGGER.info("follow: teleported to owner");
                }
                return;
            }
        }
        if (--this.debugCooldown <= 0) {
            this.debugCooldown = 20;
            TouhouLittleMaid.LOGGER.info(
                "follow tick: dist={} noPath={}",
                String.format("%.2f", Math.sqrt(distanceSq)),
                maid.getNavigator()
                    .noPath());
        }
        if (--this.repathCooldown <= 0) {
            this.repathCooldown = 10;
            maid.getNavigator()
                .tryMoveToEntityLiving(this.owner, EntityMaid.FOLLOW_SPEED);
        }
        maid.getLookHelper()
            .setLookPositionWithEntity(this.owner, 10.0F, maid.getVerticalFaceSpeed());
    }

    @Override
    public void resetTask() {
        this.owner = null;
        maid.getNavigator()
            .clearPathEntity();
    }
}
