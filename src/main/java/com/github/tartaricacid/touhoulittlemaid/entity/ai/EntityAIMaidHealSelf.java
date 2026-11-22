package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/** PORT: upstream entity/ai/brain/task/MaidHealSelfTask — timed food use on either hand. */
public class EntityAIMaidHealSelf extends EntityAIBase {

    private final EntityMaid maid;
    private int cooldown;
    private int hand = -1;
    private int foodSlot = -1;
    private ItemStack foodStack;
    private ItemStack displacedItem;

    public EntityAIMaidHealSelf(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--this.cooldown > 0) {
            return false;
        }
        this.cooldown = 50;
        if (!this.maid.isTamed() || !this.maid.isEntityAlive()
            || this.maid.isSleeping()
            || this.maid.isUsingItem()
            || this.maid.getMaxHealth() - this.maid.getHealth() < 2.0F) {
            return false;
        }
        MaidInventory inventory = this.maid.getMaidInventory();
        this.foodSlot = inventory.findItem(EntityAIMaidHealSelf::isFood);
        if (this.foodSlot < 0) {
            return false;
        }
        this.hand = this.foodSlot <= MaidInventory.OFF_HAND ? this.foodSlot
            : this.maid.getHeldItem() == null ? MaidInventory.MAIN_HAND : MaidInventory.OFF_HAND;
        return true;
    }

    @Override
    public void startExecuting() {
        MaidInventory inventory = this.maid.getMaidInventory();
        this.foodStack = inventory.getStackInSlot(this.foodSlot);
        if (this.foodStack == null || !isFood(this.foodStack)) {
            return;
        }
        if (this.foodSlot != this.hand) {
            // Swap into the food's original backpack slot; occupied hands are never lost or dropped.
            this.displacedItem = this.maid.getItemInHand(this.hand);
            inventory.setInventorySlotContents(this.foodSlot, this.displacedItem);
            inventory.setInventorySlotContents(this.hand, this.foodStack);
        }
        this.maid.getNavigator()
            .clearPathEntity();
        this.maid.startUsingItem(this.hand);
    }

    @Override
    public boolean continueExecuting() {
        return this.maid.isEntityAlive() && !this.maid.isSleeping()
            && this.maid.isUsingItem()
            && this.maid.getUsedItemHand() == this.hand;
    }

    @Override
    public void resetTask() {
        if (this.maid.isUsingItem() && this.maid.getUsedItemHand() == this.hand) {
            this.maid.stopUsingItem();
        }
        MaidInventory inventory = this.maid.getMaidInventory();
        if (this.foodSlot >= MaidInventory.EQUIPMENT_SLOTS && this.hand >= 0
            && this.foodSlot < inventory.getAvailableMaxIndex()
            && inventory.getStackInSlot(this.foodSlot) == this.displacedItem
            && (this.maid.getItemInHand(this.hand) == this.foodStack || this.maid.getItemInHand(this.hand) == null)) {
            inventory.setInventorySlotContents(this.foodSlot, this.maid.getItemInHand(this.hand));
            inventory.setInventorySlotContents(this.hand, this.displacedItem);
        }
        this.hand = -1;
        this.foodSlot = -1;
        this.foodStack = null;
        this.displacedItem = null;
    }

    private static boolean isFood(ItemStack stack) {
        return stack.getItem() instanceof ItemFood food && food.func_150905_g(stack) > 0
            && !GeneralConfig.containsItem(GeneralConfig.maidHealMealsBlockList, stack);
    }
}
