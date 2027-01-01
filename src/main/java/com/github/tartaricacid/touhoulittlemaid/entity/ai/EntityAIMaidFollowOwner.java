package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * 1.7.10 adaptation of upstream {@code MaidFollowOwnerTask}.
 *
 * <p>
 * Upstream uses Brain + {@code MoveToTargetSink}; the port keeps the same
 * numbers: {@code restrictRadius - 2} starts following outside the stop range,
 * {@code restrictRadius + 2} teleports, stop distance 2, and a 0.5 speed modifier (equivalent to a 0.35 attribute
 * with a 1.0 navigation multiplier).
 * </p>
 *
 * <p>
 * PORT: 1.7.10 has no Brain runtime, so this is an {@code EntityAIBase}. The
 * target sink is approximated by periodically refreshing the owner target and
 * retrying completed or failed paths while the follow goal remains active.
 * </p>
 */
public class EntityAIMaidFollowOwner extends EntityAIBase {

    private static final double STOP_DISTANCE = 2.0D;
    private static final int REPATH_INTERVAL = 10;
    /** Recompute when the owner wandered this far from the current path end. */
    private static final double TARGET_MOVE_SQ = 4.0D;

    private final EntityMaid maid;
    private EntityLivingBase owner;
    private int repathCooldown;
    private double pathTargetX;
    private double pathTargetY;
    private double pathTargetZ;
    private boolean hasPathTarget;

    public EntityAIMaidFollowOwner(EntityMaid maid) {
        this.maid = maid;
        // The Brain's movement sink runs beside work behaviors. Keep those goals
        // active and let this later-scheduled goal own the final navigation update.
        setMutexBits(0);
    }

    @Override
    public boolean shouldExecute() {
        EntityLivingBase candidate = maid.getOwner();
        if (!canFollow(candidate)) {
            return false;
        }
        // A three-block activity radius must not restart movement inside the fixed stop range.
        double startDistance = GeneralConfig.maidNonHomeRange - 2.0D;
        double distanceSq = maid.getDistanceSqToEntity(candidate);
        if (distanceSq <= STOP_DISTANCE * STOP_DISTANCE || distanceSq < startDistance * startDistance) {
            return false;
        }
        this.owner = candidate;
        this.hasPathTarget = false;
        TouhouLittleMaid.LOGGER.debug(
            "maid {} starts following owner at {} blocks",
            maid.getEntityId(),
            String.format("%.2f", Math.sqrt(maid.getDistanceSqToEntity(candidate))));
        return true;
    }

    @Override
    public void startExecuting() {
        this.repathCooldown = 0;
    }

    @Override
    public boolean continueExecuting() {
        // Home mode can be toggled from the GUI while following is already
        // running; continueExecuting has to see it too, otherwise the maid
        // keeps chasing the owner until it reaches STOP_DISTANCE.
        return canFollow(this.owner) && maid.isOwnedBy(this.owner)
            && maid.getDistanceSqToEntity(this.owner) > STOP_DISTANCE * STOP_DISTANCE;
    }

    private boolean canFollow(EntityLivingBase candidate) {
        return candidate != null && candidate.worldObj == maid.worldObj
            && candidate.isEntityAlive()
            && !maid.isSitting()
            && !maid.isHomeMode()
            && !maid.isSleeping()
            && maid.ridingEntity == null
            && !maid.getLeashed();
    }

    @Override
    public void updateTask() {
        if (this.owner == null) {
            return;
        }
        double distanceSq = maid.getDistanceSqToEntity(this.owner);
        if (distanceSq >= teleportDistanceSq()) {
            maid.teleportToOwner(this.owner);
            maid.getNavigator()
                .clearPathEntity();
            this.hasPathTarget = false;
            this.repathCooldown = REPATH_INTERVAL;
            return;
        }
        if (--this.repathCooldown <= 0) {
            this.repathCooldown = REPATH_INTERVAL;
            boolean targetMoved = !this.hasPathTarget
                || this.owner.getDistanceSq(this.pathTargetX, this.pathTargetY, this.pathTargetZ) > TARGET_MOVE_SQ;
            if (maid.getNavigator()
                .noPath() || targetMoved) {
                maid.getNavigator()
                    .tryMoveToEntityLiving(this.owner, EntityMaid.FOLLOW_SPEED);
                this.pathTargetX = this.owner.posX;
                this.pathTargetY = this.owner.posY;
                this.pathTargetZ = this.owner.posZ;
                this.hasPathTarget = true;
            }
        }
        maid.getLookHelper()
            .setLookPositionWithEntity(this.owner, 10.0F, maid.getVerticalFaceSpeed());
    }

    static double teleportDistanceSq() {
        double distance = GeneralConfig.maidNonHomeRange + 2.0D;
        return distance * distance;
    }

    @Override
    public void resetTask() {
        this.owner = null;
        this.hasPathTarget = false;
        maid.getNavigator()
            .clearPathEntity();
    }
}
