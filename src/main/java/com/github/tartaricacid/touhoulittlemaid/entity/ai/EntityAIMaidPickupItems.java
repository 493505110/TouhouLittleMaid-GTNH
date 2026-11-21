package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code TaskPickup} (pickup-item task). Walks to nearby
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
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 10;
        this.target = findNearest();
        return this.target != null;
    }

    @Override
    public boolean continueExecuting() {
        return this.target != null && this.maid.isWithinHome(this.target)
            && !this.target.isDead
            && this.target.getEntityItem() != null
            && this.maid.getDistanceSqToEntity(this.target) <= MAX_CHASE_DISTANCE_SQ;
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
        ItemStack stack = this.target.getEntityItem();
        ItemStack remaining = this.maid.getMaidInventory()
            .addItemStackToInventory(stack);
        if (remaining == null) {
            this.target.setDead();
        }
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
            if (item.isDead || item.getEntityItem() == null
                || item.delayBeforeCanPickup > 0
                || !this.maid.isWithinHome(item)) {
                continue;
            }
            if (!this.maid.getMaidInventory()
                .canInsert(item.getEntityItem())) {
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
