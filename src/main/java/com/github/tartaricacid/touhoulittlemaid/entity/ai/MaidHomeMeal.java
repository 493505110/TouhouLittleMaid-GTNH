package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.IMaidMeal;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;

/** MIT. PORT: upstream MaidHomeMealTask — simulate capacity, then borrow one portion and remember the hand. */
final class MaidHomeMeal {

    private final EntityMaid maid;
    private int hand = -1;
    private ItemStack borrowed;

    MaidHomeMeal(EntityMaid maid) {
        this.maid = maid;
    }

    private int availableHand() {
        ItemStack main = maid.getHeldItem();
        return main == null || main.stackSize <= 0 ? MaidInventory.MAIN_HAND : MaidInventory.OFF_HAND;
    }

    boolean hasFood(IInventory inventory, int start) {
        int chosenHand = availableHand();
        for (int slot = start; slot < inventory.getSizeInventory(); slot++) {
            if (MaidMealManager.findMeal(MaidMealType.HOME_MEAL, maid, inventory.getStackInSlot(slot), chosenHand)
                != null) {
                return true;
            }
        }
        return false;
    }

    boolean start(IInventory inventory, int start) {
        if (maid.worldObj.isRemote || maid.isUsingItem() || hand >= 0) {
            return false;
        }
        int chosenHand = availableHand();
        ItemStack original = maid.getItemInHand(chosenHand);
        ItemStack remembered = original == null ? null : original.copy();
        if (!canStore(original)) {
            maid.showChatBubble("chat_bubble.touhou_little_maid.inner.home_meal.two_hand_is_full", 200);
            return false;
        }
        List<Integer> candidates = new ArrayList<>();
        List<IMaidMeal> rules = MaidMealManager.getMaidMeals(MaidMealType.HOME_MEAL);
        for (int slot = start; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0) continue;
            // PORT: MaidHomeMealTask adds this slot once for every matching registered rule.
            for (IMaidMeal rule : rules) {
                if (rule.canMaidEat(maid, stack, chosenHand)) candidates.add(slot);
            }
        }
        if (candidates.isEmpty()) {
            maid.showChatBubble("chat_bubble.touhou_little_maid.inner.home_meal.meal_is_empty", 200);
            return false;
        }
        int sourceSlot = candidates.get(
            maid.getRNG()
                .nextInt(candidates.size()));
        // Reject stack-size-dependent rules before moving either the food or the original hand.
        ItemStack candidate = inventory.getStackInSlot(sourceSlot);
        if (candidate == null || candidate.stackSize <= 0) return false;
        ItemStack sample = candidate.copy();
        sample.stackSize = 1;
        IMaidMeal rule = MaidMealManager.findMeal(MaidMealType.HOME_MEAL, maid, sample, chosenHand);
        if (rule == null) return false;
        ItemStack portion = inventory.decrStackSize(sourceSlot, 1);
        if (portion == null || portion.stackSize <= 0) {
            return false;
        }
        hand = chosenHand;
        borrowed = portion;
        maid.getMaidInventory()
            .setInventorySlotContents(hand, borrowed);
        maid.memoryHandItemStack(remembered);
        maid.startMeal(rule, borrowed, hand);
        boolean started = isActive();
        boolean consumed = borrowed.stackSize <= 0 || maid.getItemInHand(hand) != borrowed;
        // Preserve the port's immediate custom-meal contract, while normal timed completion is centralized.
        if (started || consumed) {
            maid.recordHomeMeal();
        }
        if (!started) {
            if (!maid.isUsingItem() && hand == MaidInventory.OFF_HAND) {
                maid.finishUsingHandItems();
            }
            reset();
        }
        return started || consumed;
    }

    private boolean canStore(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return true;
        }
        MaidInventory inventory = maid.getMaidInventory();
        int remaining = stack.stackSize;
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getAvailableMaxIndex(); slot++) {
            ItemStack current = inventory.getStackInSlot(slot);
            if (inventory.isItemValidForSlot(slot, stack) && (current == null || same(current, stack))) {
                remaining -= Math.max(
                    0,
                    Math.min(inventory.getInventoryStackLimit(), stack.getMaxStackSize())
                        - (current == null ? 0 : current.stackSize));
                if (remaining <= 0) {
                    return true;
                }
            }
        }
        return false;
    }

    boolean isActive() {
        return hand >= 0 && maid.isUsingItem(borrowed)
            && maid.getUsedItemHand() == hand
            && maid.getItemInHand(hand) == borrowed;
    }

    void reset() {
        // Like MaidHomeMealTask#stop, release only the task's references. The actual hand and hidden
        // inventory survive cancellation/reload; a later normal use completion runs hand-back.
        hand = -1;
        borrowed = null;
    }

    private static boolean same(ItemStack first, ItemStack second) {
        return first.isItemEqual(second) && ItemStack.areItemStackTagsEqual(first, second);
    }
}
