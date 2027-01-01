package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream MaidFollowOwnerVehicleTask — adapt Et Futurum's extra boat seat without linking its API.
public final class EntityAIMaidFollowOwnerVehicle extends EntityAIBase {

    private static final double INTERACTION_RANGE_SQUARED = 9.0D;
    private static final double STOP_DISTANCE_SQUARED = 2.25D;
    private static final int DISMOUNT_COOLDOWN_TICKS = 60;
    private static final int REPATH_INTERVAL = 5;
    private static final double TARGET_MOVE_SQUARED = 4.0D;

    private final EntityMaid maid;
    private Entity vehicle;
    private Action action = Action.NONE;
    private int ownerVehicleSeenTick = Integer.MIN_VALUE;
    private int repathCooldown;
    private double pathTargetX;
    private double pathTargetY;
    private double pathTargetZ;

    public EntityAIMaidFollowOwnerVehicle(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        this.action = Action.NONE;
        this.vehicle = null;
        EntityLivingBase owner = this.maid.getOwner();
        if (!canUse(owner)) {
            return false;
        }

        Entity ownerVehicle = VehicleManager.INSTANCE.getVehicle(owner.ridingEntity);
        Entity maidVehicle = VehicleManager.INSTANCE.getVehicle(this.maid.ridingEntity);
        if (ownerVehicle != null) {
            this.ownerVehicleSeenTick = this.maid.ticksExisted;
        }
        if (maidVehicle != null && maidVehicle == ownerVehicle) {
            return false;
        }

        if (maidVehicle != null) {
            if (ownerVehicle != null && ownerVehicle != maidVehicle) {
                if (!VehicleManager.INSTANCE.canAddMaid(ownerVehicle)) {
                    return false;
                }
                this.vehicle = ownerVehicle;
                this.action = this.maid.getDistanceSqToEntity(ownerVehicle) < INTERACTION_RANGE_SQUARED ? Action.BOARD
                    : Action.APPROACH;
                return true;
            }
            boolean ownerDismounted = this.ownerVehicleSeenTick != Integer.MIN_VALUE && owner.ridingEntity == null
                && this.maid.ticksExisted - this.ownerVehicleSeenTick <= DISMOUNT_COOLDOWN_TICKS;
            if (ownerDismounted && this.maid.getDistanceSqToEntity(owner) < INTERACTION_RANGE_SQUARED) {
                this.vehicle = maidVehicle;
                this.action = Action.DISMOUNT;
                return true;
            }
            return false;
        }

        if (ownerVehicle == null || this.maid.ridingEntity != null
            || !VehicleManager.INSTANCE.canAddMaid(ownerVehicle)) {
            return false;
        }
        this.vehicle = ownerVehicle;
        this.action = this.maid.getDistanceSqToEntity(ownerVehicle) < INTERACTION_RANGE_SQUARED ? Action.BOARD
            : Action.APPROACH;
        return true;
    }

    @Override
    public void startExecuting() {
        if (this.action == Action.BOARD) {
            Entity previousVehicle = this.maid.ridingEntity;
            if (previousVehicle != null) {
                this.maid.mountEntity(null);
            }
            if (!VehicleManager.INSTANCE.addMaid(this.vehicle, this.maid) && this.maid.ridingEntity == null
                && previousVehicle != null
                && !previousVehicle.isDead) {
                this.maid.mountEntity(previousVehicle);
            }
        } else if (this.action == Action.DISMOUNT) {
            this.maid.mountEntity(null);
        } else if (this.action == Action.APPROACH) {
            if (this.maid.ridingEntity != null) {
                this.maid.mountEntity(null);
            }
            this.repathCooldown = 0;
        }
    }

    @Override
    public boolean continueExecuting() {
        EntityLivingBase owner = this.maid.getOwner();
        if (this.action != Action.APPROACH || !canUse(owner)) {
            return false;
        }
        Entity ownerVehicle = VehicleManager.INSTANCE.getVehicle(owner.ridingEntity);
        return ownerVehicle == this.vehicle && VehicleManager.INSTANCE.canAddMaid(ownerVehicle)
            && this.maid.ridingEntity == null
            && this.maid.getDistanceSqToEntity(ownerVehicle) > STOP_DISTANCE_SQUARED;
    }

    @Override
    public void updateTask() {
        if (this.action != Action.APPROACH || this.vehicle == null) {
            return;
        }
        boolean targetMoved = this.vehicle.getDistanceSq(this.pathTargetX, this.pathTargetY, this.pathTargetZ)
            > TARGET_MOVE_SQUARED;
        if (--this.repathCooldown <= 0 || this.maid.getNavigator()
            .noPath() || targetMoved) {
            this.repathCooldown = REPATH_INTERVAL;
            this.maid.getNavigator()
                .tryMoveToEntityLiving(this.vehicle, EntityMaid.FOLLOW_SPEED);
            this.pathTargetX = this.vehicle.posX;
            this.pathTargetY = this.vehicle.posY;
            this.pathTargetZ = this.vehicle.posZ;
        }
    }

    @Override
    public void resetTask() {
        this.vehicle = null;
        this.action = Action.NONE;
    }

    private boolean canUse(EntityLivingBase owner) {
        return this.maid.isTamed() && owner != null
            && owner.worldObj == this.maid.worldObj
            && owner.isEntityAlive()
            && this.maid.isOwnedBy(owner)
            && this.maid.isRideable()
            && !this.maid.isBoardingOnCooldown()
            && !this.maid.isSitting()
            && !this.maid.isHomeMode()
            && !this.maid.isSleeping()
            && !this.maid.getLeashed();
    }

    private enum Action {
        NONE,
        APPROACH,
        BOARD,
        DISMOUNT
    }
}
