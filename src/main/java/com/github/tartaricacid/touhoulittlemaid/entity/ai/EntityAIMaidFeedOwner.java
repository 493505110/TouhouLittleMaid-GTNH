package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFeedTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFeedOwner;

/**
 * PORT: upstream {@code TaskFeedOwner}. The maid can feed a hungry or low-health
 * owner and use milk to clear harmful effects. Vanilla eating hooks preserve
 * item containers and effects.
 */
public class EntityAIMaidFeedOwner extends EntityAIBase {

    private static final double REACH_SQ = 6.25D;

    private final EntityMaid maid;
    private final IFeedTask task;
    private EntityPlayer owner;
    private int scanCooldown;

    public EntityAIMaidFeedOwner(EntityMaid maid) {
        this(maid, new TaskFeedOwner());
    }

    public EntityAIMaidFeedOwner(EntityMaid maid, IFeedTask task) {
        this.maid = maid;
        this.task = task;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        EntityLivingBase ownerBase = this.maid.getOwner();
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 20;
        if (!(ownerBase instanceof EntityPlayer) || !ownerBase.isEntityAlive()
            || ownerBase.dimension != this.maid.dimension
            || !this.maid.isWithinHome(ownerBase)) {
            return false;
        }
        this.owner = (EntityPlayer) ownerBase;
        return findFoodSlot(this.owner) >= 0 || requestFood(this.owner);
    }

    @Override
    public boolean continueExecuting() {
        return this.owner != null && this.maid.isWithinHome(this.owner)
            && this.owner.isEntityAlive()
            && findFoodSlot(this.owner) >= 0
            && this.maid.getDistanceSqToEntity(this.owner) <= 16.0D * 16.0D;
    }

    @Override
    public void updateTask() {
        if (this.owner == null) {
            return;
        }
        if (this.maid.getDistanceSqToEntity(this.owner) > REACH_SQ) {
            this.maid.getNavigator()
                .tryMoveToEntityLiving(this.owner, EntityMaid.FOLLOW_SPEED);
            return;
        }
        feed();
    }

    @Override
    public void resetTask() {
        this.owner = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private void feed() {
        int slot = findFoodSlot(this.owner);
        if (slot < 0) {
            return;
        }
        ItemStack food = this.maid.getMaidInventory()
            .getStackInSlot(slot);
        if (food == null || !this.task.isFood(food, this.owner)) {
            return;
        }
        this.maid.swingHand(slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND);
        ItemStack result = this.task.feed(food, this.owner);
        this.maid.getMaidInventory()
            .setInventorySlotContents(slot, result == null || result.stackSize <= 0 ? null : result);
    }

    private boolean requestFood(EntityPlayer player) {
        boolean dying = player.getHealth() * 2.0F < player.getMaxHealth();
        return this.maid.getMaidInventory()
            .findItemOrRequest(
                stack -> this.task.isFood(stack, player) && switch (this.task.getPriority(stack, player)) {
                case HIGH, LOW -> true;
                case LOWEST -> dying;
                case NONE -> false;
                }) >= 0;
    }

    private int findFoodSlot(EntityPlayer player) {
        int highPrioritySlot = -1;
        int lowPrioritySlot = -1;
        int lowestPrioritySlot = -1;
        boolean dying = player.getHealth() * 2.0F < player.getMaxHealth();
        for (int slot = 0; slot < this.maid.getAvailableBackpackIndex(); slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0 || !this.task.isFood(stack, player)) {
                continue;
            }
            switch (this.task.getPriority(stack, player)) {
                case HIGH:
                    if (highPrioritySlot < 0) {
                        highPrioritySlot = slot;
                    }
                    break;
                case LOW:
                    if (lowPrioritySlot < 0) {
                        lowPrioritySlot = slot;
                    }
                    break;
                case LOWEST:
                    if (dying && lowestPrioritySlot < 0) {
                        lowestPrioritySlot = slot;
                    }
                    break;
                case NONE:
                    break;
                default:
                    throw new IllegalArgumentException("Unknown feed priority");
            }
        }
        if (highPrioritySlot >= 0) {
            return highPrioritySlot;
        }
        return lowPrioritySlot >= 0 ? lowPrioritySlot : lowestPrioritySlot;
    }
}
