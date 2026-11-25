package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/** Holds a borrowed item in hand until use completes or the goal is interrupted. */
final class MaidItemUse {

    private final EntityMaid maid;
    private int hand = -1;
    private int source = -1;
    private ItemStack borrowed;
    private ItemStack displaced;

    MaidItemUse(EntityMaid maid) {
        this.maid = maid;
    }

    void start(int slot, MaidMealType mealType) {
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack stack = inventory.getStackInSlot(slot);
        if (maid.isUsingItem() || stack == null || stack.stackSize <= 0 || stack.getMaxItemUseDuration() <= 0) {
            return;
        }
        source = slot;
        borrowed = stack;
        hand = slot <= MaidInventory.OFF_HAND ? slot
            : maid.getHeldItem() == null ? MaidInventory.MAIN_HAND : MaidInventory.OFF_HAND;
        if (source != hand) {
            displaced = maid.getItemInHand(hand);
            inventory.setInventorySlotContents(source, displaced);
            inventory.setInventorySlotContents(hand, borrowed);
        }
        if (mealType != null) {
            maid.startMeal(hand, mealType);
        } else {
            maid.startUsingItem(hand);
        }
    }

    boolean isActive() {
        return hand >= 0 && maid.isUsingItem()
            && maid.getUsedItemHand() == hand
            && maid.getItemInHand(hand) == borrowed;
    }

    void reset() {
        if (isActive()) {
            maid.stopUsingItem();
        }
        MaidInventory inventory = maid.getMaidInventory();
        if (source >= MaidInventory.EQUIPMENT_SLOTS && source < inventory.getAvailableMaxIndex()
            && inventory.getStackInSlot(source) == displaced
            && (maid.getItemInHand(hand) == borrowed || maid.getItemInHand(hand) == null)) {
            inventory.setInventorySlotContents(source, maid.getItemInHand(hand));
            inventory.setInventorySlotContents(hand, displaced);
        }
        hand = -1;
        source = -1;
        borrowed = null;
        displaced = null;
    }
}
