package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code entity/ai/brain/task/MaidPickupEntitiesTask}. Walks to nearby
 * dropped items and merges them into the maid backpack.
 */
public class EntityAIMaidPickupItems extends EntityAIBase {

    private static final double SEARCH_RADIUS = 8.0D;
    private static final double PICKUP_DISTANCE_SQ = 2.25D;
    private static final double MAX_CHASE_DISTANCE_SQ = 16.0D * 16.0D;

    private final EntityMaid maid;
    private Entity target;
    private int scanCooldown;

    public EntityAIMaidPickupItems(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (!canMove() || --this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 10;
        this.target = findNearest();
        return this.target != null;
    }

    @Override
    public boolean continueExecuting() {
        return canMove() && canPickup(this.target)
            && this.maid.isWithinHome(this.target)
            && this.maid.getDistanceSqToEntity(this.target) <= MAX_CHASE_DISTANCE_SQ;
    }

    private boolean canMove() {
        return this.maid.isTamed() && !this.maid.isSitting()
            && this.maid.ridingEntity == null
            && !this.maid.isPanicActive()
            && this.maid.getBrain()
                .getActivity() != MaidActivity.PANIC
            && this.maid.isPickupEnabled();
    }

    @Override
    public void updateTask() {
        if (this.target == null) {
            return;
        }
        if (this.maid.getDistanceSqToEntity(this.target) > PICKUP_DISTANCE_SQ) {
            this.maid.getNavigator()
                .tryMoveToEntityLiving(this.target, EntityMaid.FOLLOW_SPEED);
            return;
        }
        if (this.target instanceof EntityItem item) {
            this.maid.pickupItem(item);
        } else if (this.target instanceof EntityPowerPoint point) {
            this.maid.pickupPowerPoint(point);
        }
        this.target = null;
    }

    @Override
    public void resetTask() {
        this.target = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private boolean canPickup(Entity entity) {
        return (entity instanceof EntityItem item && this.maid.canPickupItem(item))
            || (entity instanceof EntityPowerPoint point && this.maid.canPickupPowerPoint(point));
    }

    private Entity findNearest() {
        var range = this.maid.boundingBox.expand(SEARCH_RADIUS, 4.0D, SEARCH_RADIUS);
        Entity best = null;
        double bestDistanceSq = Double.MAX_VALUE;
        for (Object candidate : this.maid.worldObj.getEntitiesWithinAABBExcludingEntity(this.maid, range)) {
            Entity entity = (Entity) candidate;
            if (!canPickup(entity) || !this.maid.isWithinHome(entity)) {
                continue;
            }
            double distanceSq = this.maid.getDistanceSqToEntity(entity);
            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                best = entity;
            }
        }
        return best;
    }
}
