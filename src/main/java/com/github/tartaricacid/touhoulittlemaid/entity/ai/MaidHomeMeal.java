package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidMealManager;

/** MIT. PORT: upstream MaidHomeMealTask — borrow one portion and restore the original hand safely. */
final class MaidHomeMeal {

    private final EntityMaid maid;
    private final List<StoredPart> displaced = new ArrayList<>();
    private IInventory source;
    private int sourceSlot = -1;
    private int hand = -1;
    private ItemStack borrowed;

    MaidHomeMeal(EntityMaid maid) {
        this.maid = maid;
    }

    private int availableHand() {
        return maid.getHeldItem() == null ? MaidInventory.MAIN_HAND : MaidInventory.OFF_HAND;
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
        if (!canStore(original)) {
            maid.showChatBubble("chat_bubble.touhou_little_maid.inner.home_meal.two_hand_is_full", 200);
            return false;
        }
        List<Integer> candidates = new ArrayList<>();
        for (int slot = start; slot < inventory.getSizeInventory(); slot++) {
            if (MaidMealManager.findMeal(MaidMealType.HOME_MEAL, maid, inventory.getStackInSlot(slot), chosenHand)
                != null) {
                candidates.add(slot);
            }
        }
        if (candidates.isEmpty()) {
            maid.showChatBubble("chat_bubble.touhou_little_maid.inner.home_meal.meal_is_empty", 200);
            return false;
        }
        source = inventory;
        sourceSlot = candidates.get(
            maid.getRNG()
                .nextInt(candidates.size()));
        hand = chosenHand;
        parkHand(original);
        maid.getMaidInventory()
            .setInventorySlotContents(hand, null);
        borrowed = source.decrStackSize(sourceSlot, 1);
        if (borrowed != null && borrowed.stackSize > 0) {
            maid.getMaidInventory()
                .setInventorySlotContents(hand, borrowed);
            maid.startMeal(hand, MaidMealType.HOME_MEAL);
        }
        if (!isActive()) {
            // Extensions may consume their portion immediately instead of starting a timed use.
            boolean consumed = borrowed != null && (borrowed.stackSize <= 0 || maid.getItemInHand(hand) != borrowed);
            reset();
            if (consumed) {
                maid.recordHomeMeal();
            }
            return consumed;
        }
        maid.recordHomeMeal();
        return true;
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

    private void parkHand(ItemStack original) {
        if (original == null || original.stackSize <= 0) {
            return;
        }
        MaidInventory inventory = maid.getMaidInventory();
        int remaining = original.stackSize;
        for (int pass = 0; pass < 2; pass++) {
            for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < inventory.getAvailableMaxIndex()
                && remaining > 0; slot++) {
                ItemStack current = inventory.getStackInSlot(slot);
                if (!inventory.isItemValidForSlot(slot, original) || (pass == 0 ? current == null : current != null)
                    || (current != null && !same(current, original))) {
                    continue;
                }
                int moved = Math.min(
                    remaining,
                    Math.min(inventory.getInventoryStackLimit(), original.getMaxStackSize())
                        - (current == null ? 0 : current.stackSize));
                if (moved <= 0) {
                    continue;
                }
                if (current == null) {
                    current = original.copy();
                    current.stackSize = moved;
                    inventory.setInventorySlotContents(slot, current);
                } else {
                    current.stackSize += moved;
                    inventory.markDirty();
                }
                displaced.add(new StoredPart(slot, current, moved));
                remaining -= moved;
            }
        }
    }

    boolean isActive() {
        return hand >= 0 && maid.isUsingItem(borrowed)
            && maid.getUsedItemHand() == hand
            && maid.getItemInHand(hand) == borrowed;
    }

    void reset() {
        if (hand >= 0 && maid.isUsingItem(borrowed) && maid.getUsedItemHand() == hand) {
            maid.stopUsingItem();
        }
        if (hand >= 0 && (maid.getItemInHand(hand) == borrowed || maid.getItemInHand(hand) == null)) {
            MaidInventory inventory = maid.getMaidInventory();
            ItemStack remaining = maid.getItemInHand(hand);
            if (remaining != null && remaining.stackSize > 0) {
                inventory.setInventorySlotContents(hand, null);
                ItemStack rejected = returnPortion(remaining);
                if (rejected != null) {
                    // Keep the uneaten portion in hand and the original item parked in real storage.
                    // In particular, Forge may cancel the EntityItem spawn when no inventory can take it.
                    inventory.setInventorySlotContents(hand, rejected);
                    clear();
                    return;
                }
            }
            ItemStack restored = null;
            for (StoredPart part : displaced) {
                if (inventory.getStackInSlot(part.slot()) == part.stack() && part.stack().stackSize > 0) {
                    ItemStack taken = inventory
                        .decrStackSize(part.slot(), Math.min(part.count(), part.stack().stackSize));
                    if (restored == null) {
                        restored = taken;
                    } else {
                        restored.stackSize += taken.stackSize;
                    }
                }
            }
            inventory.setInventorySlotContents(hand, restored);
        }
        clear();
    }

    private void clear() {
        displaced.clear();
        source = null;
        sourceSlot = -1;
        hand = -1;
        borrowed = null;
    }

    private ItemStack returnPortion(ItemStack portion) {
        boolean available = source != null && (!(source instanceof TileEntity tile)
            || (!tile.isInvalid() && maid.worldObj.blockExists(tile.xCoord, tile.yCoord, tile.zCoord)
                && maid.worldObj.getTileEntity(tile.xCoord, tile.yCoord, tile.zCoord) == tile));
        if (available && source.isItemValidForSlot(sourceSlot, portion)) {
            ItemStack existing = source.getStackInSlot(sourceSlot);
            if (existing == null) {
                source.setInventorySlotContents(sourceSlot, portion);
                return null;
            }
            int limit = Math.min(source.getInventoryStackLimit(), portion.getMaxStackSize());
            if (same(existing, portion) && existing.stackSize + portion.stackSize <= limit) {
                existing.stackSize += portion.stackSize;
                source.markDirty();
                return null;
            }
        }
        ItemStack excess = maid.getMaidInventory()
            .addItemStackToInventory(portion);
        if (excess == null) {
            return null;
        }
        // Entity#entityDropItem ignores this return value on 1.7.10 and would silently lose a rejected drop.
        EntityItem dropped = new EntityItem(maid.worldObj, maid.posX, maid.posY, maid.posZ, excess);
        dropped.delayBeforeCanPickup = 10;
        return maid.worldObj.spawnEntityInWorld(dropped) ? null : excess;
    }

    private static boolean same(ItemStack first, ItemStack second) {
        return first.isItemEqual(second) && ItemStack.areItemStackTagsEqual(first, second);
    }

    private record StoredPart(int slot, ItemStack stack, int count) {}
}
