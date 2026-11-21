package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code TaskFeedOwner}. The maid walks to a hungry owner and
 * feeds one food item from the backpack. 1.7.10 has no component-based food
 * data, so the vanilla {@code ItemFood#onEaten} hook is reused.
 */
public class EntityAIMaidFeedOwner extends EntityAIBase {

    private static final double REACH_SQ = 6.25D;

    private final EntityMaid maid;
    private EntityPlayer owner;
    private int scanCooldown;

    public EntityAIMaidFeedOwner(EntityMaid maid) {
        this.maid = maid;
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
        if (!this.owner.getFoodStats()
            .needFood()) {
            return false;
        }
        return findFoodSlot() >= 0;
    }

    @Override
    public boolean continueExecuting() {
        return this.owner != null && this.maid.isWithinHome(this.owner)
            && this.owner.isEntityAlive()
            && this.owner.getFoodStats()
                .needFood()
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
        int slot = findFoodSlot();
        if (slot < 0) {
            return;
        }
        ItemStack food = this.maid.getMaidInventory()
            .getStackInSlot(slot);
        if (food == null || !(food.getItem() instanceof ItemFood)) {
            return;
        }
        ItemStack result = ((ItemFood) food.getItem()).onEaten(food, this.maid.worldObj, this.owner);
        this.maid.getMaidInventory()
            .setInventorySlotContents(slot, result == null || result.stackSize <= 0 ? null : result);
    }

    private int findFoodSlot() {
        ItemStack main = this.maid.getMaidInventory()
            .getStackInSlot(MaidInventory.MAIN_HAND);
        if (main != null && main.getItem() instanceof ItemFood) {
            return MaidInventory.MAIN_HAND;
        }
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack != null && stack.getItem() instanceof ItemFood) {
                return slot;
            }
        }
        return -1;
    }
}
