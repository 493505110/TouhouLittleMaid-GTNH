package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.function.IntConsumer;

import net.minecraft.item.ItemStack;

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

    int getAvailableHand() {
        return maid.getHeldItem() == null ? MaidInventory.MAIN_HAND : MaidInventory.OFF_HAND;
    }

    void start(int slot, IntConsumer use) {
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack stack = inventory.getStackInSlot(slot);
        if (maid.isUsingItem() || stack == null || stack.stackSize <= 0) {
            return;
        }
        source = slot;
        borrowed = stack;
        hand = slot <= MaidInventory.OFF_HAND ? slot : getAvailableHand();
        if (source != hand) {
            displaced = maid.getItemInHand(hand);
            inventory.setInventorySlotContents(source, displaced);
            inventory.setInventorySlotContents(hand, borrowed);
        }
        use.accept(hand);
        if (!isActive()) {
            reset();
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
            ItemStack remaining = maid.getItemInHand(hand);
            inventory.setInventorySlotContents(source, remaining != null && remaining.stackSize > 0 ? remaining : null);
            inventory.setInventorySlotContents(hand, displaced);
        }
        hand = -1;
        source = -1;
        borrowed = null;
        displaced = null;
    }
}
