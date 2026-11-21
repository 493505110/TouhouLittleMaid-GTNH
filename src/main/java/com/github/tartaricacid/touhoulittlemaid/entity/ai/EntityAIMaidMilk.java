package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code TaskMilk}. Walks to a cow and turns one empty bucket
 * into a milk bucket. 1.7.10 cows have no per-cow milk cooldown (the vanilla
 * interaction is unbounded too), so the task does not add one.
 */
public class EntityAIMaidMilk extends EntityAIBase {

    private static final double SEARCH_RADIUS = 8.0D;
    private static final double REACH_SQ = 6.25D;

    private final EntityMaid maid;
    private EntityCow target;
    private int scanCooldown;

    public EntityAIMaidMilk(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 10;
        if (findBucket() == null) {
            return false;
        }
        this.target = findCow();
        return this.target != null;
    }

    @Override
    public boolean continueExecuting() {
        return this.target != null && this.maid.isWithinHome(this.target)
            && this.target.isEntityAlive()
            && this.maid.getDistanceSqToEntity(this.target) <= 24.0D * 24.0D;
    }

    @Override
    public void updateTask() {
        if (this.target == null) {
            return;
        }
        if (this.maid.getDistanceSqToEntity(this.target) > REACH_SQ) {
            this.maid.getNavigator()
                .tryMoveToEntityLiving(this.target, EntityMaid.FOLLOW_SPEED);
            return;
        }
        if (consumeBucket()) {
            ItemStack milk = new ItemStack(Items.milk_bucket);
            ItemStack remaining = this.maid.getMaidInventory()
                .addItemStackToInventory(milk);
            if (remaining != null) {
                this.target.entityDropItem(remaining, 0.5F);
            }
            this.maid.worldObj.playSoundAtEntity(this.target, "mob.cow.milk", 1.0F, 1.0F);
        }
        this.target = null;
    }

    @Override
    public void resetTask() {
        this.target = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private EntityCow findCow() {
        List<EntityCow> cows = this.maid.worldObj
            .getEntitiesWithinAABB(EntityCow.class, this.maid.boundingBox.expand(SEARCH_RADIUS, 4.0D, SEARCH_RADIUS));
        EntityCow best = null;
        double bestDistanceSq = Double.MAX_VALUE;
        for (EntityCow cow : cows) {
            if (cow.isDead || !this.maid.isWithinHome(cow)) {
                continue;
            }
            double distanceSq = this.maid.getDistanceSqToEntity(cow);
            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                best = cow;
            }
        }
        return best;
    }

    private ItemStack findBucket() {
        ItemStack main = this.maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        if (main != null && main.getItem() == Items.bucket) {
            return main;
        }
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == Items.bucket) {
                return stack;
            }
        }
        return null;
    }

    private boolean consumeBucket() {
        ItemStack main = this.maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        if (main != null && main.getItem() == Items.bucket) {
            this.maid.getMaidInventory()
                .decrStackSize(MaidInventory.MAIN_HAND, 1);
            return true;
        }
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() == Items.bucket) {
                this.maid.getMaidInventory()
                    .decrStackSize(slot, 1);
                return true;
            }
        }
        return false;
    }
}
