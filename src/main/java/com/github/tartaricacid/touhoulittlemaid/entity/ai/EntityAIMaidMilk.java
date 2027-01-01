package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityCow;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code TaskMilk}. Walks to a cow and turns one empty bucket
 * into a milk bucket. 1.7.10 cows have no per-cow milk cooldown (the vanilla
 * interaction is unbounded too), so the task does not add one.
 */
public class EntityAIMaidMilk extends EntityAIBase {

    private static final double REACH_SQ = 4.0D;

    private final EntityMaid maid;
    private EntityCow target;
    private int nextScanTick;
    private int targetTicks;

    public EntityAIMaidMilk(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (this.maid.ticksExisted < this.nextScanTick) {
            return false;
        }
        this.nextScanTick = maid.ticksExisted + 41
            + this.maid.getRNG()
                .nextInt(40);
        if (findBucket() == null || !hasEmptyAvailableSlot()) {
            return false;
        }
        this.targetTicks = 0;
        this.target = findCow();
        return this.target != null;
    }

    @Override
    public boolean continueExecuting() {
        return this.target != null && this.maid.isWithinHome(this.target)
            && this.target.isEntityAlive()
            && !this.target.isChild()
            && ++targetTicks < 300;
    }

    @Override
    public void updateTask() {
        if (this.target == null) {
            return;
        }
        if (this.maid.getDistanceSqToEntity(this.target) >= REACH_SQ) {
            if (!MaidAnimalPath.follow(maid, target)) resetTask();
            return;
        }
        if (maid.getEntitySenses()
            .canSee(target) && consumeBucket()) {
            ItemStack milk = new ItemStack(Items.milk_bucket);
            ItemStack remaining = storeMilk(milk);
            if (remaining != null) {
                this.target.entityDropItem(remaining, 0.5F);
            }
            // 1.7.10 has no cow milking event. Use the item pickup sound at the maid.
            this.maid.playSound("random.pop", 1.0F, 1.0F);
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
        List<EntityLivingBase> nearby = this.maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(List.of());
        EntityCow best = null;
        double bestDistanceSq = Double.MAX_VALUE;
        for (EntityLivingBase entity : nearby) {
            if (!(entity instanceof EntityCow cow) || !cow.isEntityAlive()
                || cow.isChild()
                || !this.maid.isWithinHome(cow)
                || !this.maid.getEntitySenses()
                    .canSee(cow)) {
                continue;
            }
            double distanceSq = this.maid.getDistanceSqToEntity(cow);
            if (distanceSq < bestDistanceSq && MaidAnimalPath.find(maid, cow) != null) {
                bestDistanceSq = distanceSq;
                best = cow;
            }
        }
        return best;
    }

    private boolean hasEmptyAvailableSlot() {
        MaidInventory inventory = this.maid.getMaidInventory();
        if (inventory.getStackInSlot(MaidInventory.MAIN_HAND) == null
            || inventory.getStackInSlot(MaidInventory.OFF_HAND) == null) {
            return true;
        }
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < this.maid.getAvailableBackpackIndex(); slot++) {
            if (inventory.getStackInSlot(slot) == null) {
                return true;
            }
        }
        return false;
    }

    private ItemStack storeMilk(ItemStack milk) {
        MaidInventory inventory = this.maid.getMaidInventory();
        ItemStack remaining = inventory.addItemStackToInventory(milk);
        if (remaining == null) {
            return null;
        }
        for (int hand = MaidInventory.MAIN_HAND; hand <= MaidInventory.OFF_HAND; hand++) {
            if (inventory.getStackInSlot(hand) == null) {
                inventory.setInventorySlotContents(hand, remaining);
                return null;
            }
        }
        return remaining;
    }

    private ItemStack findBucket() {
        return this.maid.getMaidInventory()
            .getStackInSlot(findBucketSlot(true));
    }

    // PORT: MaidMilkTask checks hands first at startup and backpack first at the actual action.
    private int findBucketSlot(boolean handsFirst) {
        return this.maid.getMaidInventory()
            .findItemOrRequest(stack -> stack.getItem() == Items.bucket, handsFirst);
    }

    private boolean consumeBucket() {
        int slot = findBucketSlot(false);
        if (slot < 0) {
            return false;
        }
        this.maid.swingHand(slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND);
        this.maid.getMaidInventory()
            .decrStackSize(slot, 1);
        return true;
    }
}
