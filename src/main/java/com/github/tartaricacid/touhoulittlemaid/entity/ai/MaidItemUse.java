package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.function.IntConsumer;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/** MIT. PORT: upstream meal/breath tasks start use; persistent hidden state owns displaced hand items. */
final class MaidItemUse {

    private final EntityMaid maid;
    private int hand = -1;
    private ItemStack borrowed;

    MaidItemUse(EntityMaid maid) {
        this.maid = maid;
    }

    int getAvailableHand() {
        ItemStack main = maid.getHeldItem();
        return main == null || main.stackSize <= 0 ? MaidInventory.MAIN_HAND : MaidInventory.OFF_HAND;
    }

    void start(int slot, IntConsumer use) {
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack stack = inventory.getStackInSlot(slot);
        if (maid.isUsingItem() || stack == null || stack.stackSize <= 0) {
            return;
        }
        hand = slot <= MaidInventory.OFF_HAND ? slot : getAvailableHand();
        if (slot != hand) {
            ItemStack original = maid.getItemInHand(hand);
            borrowed = inventory.decrStackSize(slot, stack.stackSize);
            ItemStack remembered = original == null ? null : original.copy();
            inventory.setInventorySlotContents(hand, borrowed);
            maid.memoryHandItemStack(remembered);
        } else {
            borrowed = stack;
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
        // The upstream Behavior ends independently of item use. Neither a goal stop nor an interrupted
        // use swaps leftovers back to the source slot; only normal completion restores hidden state.
        hand = -1;
        borrowed = null;
    }
}
