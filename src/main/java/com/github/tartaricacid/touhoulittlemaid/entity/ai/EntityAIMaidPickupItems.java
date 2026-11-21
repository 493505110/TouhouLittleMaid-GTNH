package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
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
    private EntityItem target;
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
        return canMove() && this.maid.canPickupItem(this.target)
            && this.maid.isWithinHome(this.target)
            && this.maid.getDistanceSqToEntity(this.target) <= MAX_CHASE_DISTANCE_SQ;
    }

    private boolean canMove() {
        return this.maid.isTamed() && !this.maid.isSitting()
            && this.maid.ridingEntity == null
            && !this.maid.isPanicActive()
            && this.maid.getBrain()
                .getActivity() != MaidActivity.PANIC
            && this.maid.isPickupEnabled()
            && this.maid.getPickupType()
                .canPickItem();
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
        this.maid.pickupItem(this.target);
        this.target = null;
    }

    @Override
    public void resetTask() {
        this.target = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private EntityItem findNearest() {
        List<EntityItem> items = this.maid.worldObj
            .getEntitiesWithinAABB(EntityItem.class, this.maid.boundingBox.expand(SEARCH_RADIUS, 4.0D, SEARCH_RADIUS));
        EntityItem best = null;
        double bestDistanceSq = Double.MAX_VALUE;
        for (EntityItem item : items) {
            if (!this.maid.canPickupItem(item) || !this.maid.isWithinHome(item)) {
                continue;
            }
            double distanceSq = this.maid.getDistanceSqToEntity(item);
            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                best = item;
            }
        }
        return best;
    }
}
