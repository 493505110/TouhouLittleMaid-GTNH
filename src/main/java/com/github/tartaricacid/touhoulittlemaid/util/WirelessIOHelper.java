package com.github.tartaricacid.touhoulittlemaid.util;

import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;

/**
 * PORT: upstream {@code item/bauble/WirelessIOBauble.java}. Upstream runs the
 * transfer from a maid bauble slot; the 1.7.10 port has no accessory system,
 * so a wireless IO anywhere in the maid backpack is used instead and the
 * transfer is triggered from {@link EntityMaid#onUpdate}.
 */
public final class WirelessIOHelper {

    private static final int INTERVAL = 100;
    private static final double MAX_DISTANCE = 32.0D;

    private WirelessIOHelper() {}

    public static void tick(EntityMaid maid) {
        if (maid.ticksExisted % INTERVAL != 0) {
            return;
        }
        ItemStack wirelessIO = findWirelessIO(maid);
        if (wirelessIO == null) {
            return;
        }
        int[] pos = ItemWirelessIO.getBindingPos(wirelessIO);
        if (pos == null) {
            return;
        }
        if (maid.getDistanceSq(pos[0] + 0.5D, pos[1] + 0.5D, pos[2] + 0.5D) > MAX_DISTANCE * MAX_DISTANCE) {
            return;
        }
        TileEntity tile = maid.worldObj.getTileEntity(pos[0], pos[1], pos[2]);
        if (!(tile instanceof IInventory)) {
            return;
        }
        IInventory chest = (IInventory) tile;
        if (chest == maid.getMaidInventory()) {
            return;
        }
        boolean blacklist = ItemWirelessIO.isBlacklist(wirelessIO);
        ItemStack[] filter = ItemWirelessIO.getFilterList(wirelessIO);
        if (ItemWirelessIO.isMaidToChest(wirelessIO)) {
            maidToChest(maid, chest, blacklist, filter);
        } else {
            chestToMaid(chest, maid, blacklist, filter);
        }
    }

    private static ItemStack findWirelessIO(EntityMaid maid) {
        MaidInventory inventory = maid.getMaidInventory();
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < MaidInventory.SIZE; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (ItemWirelessIO.isWirelessIO(stack)) {
                return stack;
            }
        }
        return null;
    }

    private static void maidToChest(EntityMaid maid, IInventory chest, boolean blacklist, ItemStack[] filter) {
        MaidInventory inventory = maid.getMaidInventory();
        int maxIndex = Math.min(inventory.getAvailableMaxIndex(), MaidInventory.SIZE);
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < maxIndex; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || ItemWirelessIO.isWirelessIO(stack)) {
                continue;
            }
            if (!allowMove(stack, blacklist, filter)) {
                continue;
            }
            ItemStack remaining = insertItemStacked(chest, stack.copy());
            int moved = stack.stackSize - (remaining == null ? 0 : remaining.stackSize);
            if (moved > 0) {
                inventory.decrStackSize(slot, moved);
            }
        }
    }

    private static void chestToMaid(IInventory chest, EntityMaid maid, boolean blacklist, ItemStack[] filter) {
        MaidInventory inventory = maid.getMaidInventory();
        int maxIndex = Math.min(inventory.getAvailableMaxIndex(), MaidInventory.SIZE);
        for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
            ItemStack stack = chest.getStackInSlot(slot);
            if (stack == null || ItemWirelessIO.isWirelessIO(stack)) {
                continue;
            }
            if (!allowMove(stack, blacklist, filter)) {
                continue;
            }
            ItemStack remaining = insertInto(inventory, stack.copy(), MaidInventory.EQUIPMENT_SLOTS, maxIndex);
            int moved = stack.stackSize - (remaining == null ? 0 : remaining.stackSize);
            if (moved > 0) {
                chest.decrStackSize(slot, moved);
            }
        }
    }

    private static boolean allowMove(ItemStack stack, boolean blacklist, ItemStack[] filter) {
        boolean matched = false;
        for (ItemStack entry : filter) {
            if (entry != null && stack.getItem() == entry.getItem() && stack.getItemDamage() == entry.getItemDamage()) {
                matched = true;
                break;
            }
        }
        return blacklist != matched;
    }

    private static ItemStack insertItemStacked(IInventory dest, ItemStack stack) {
        return insertInto(dest, stack, 0, dest.getSizeInventory());
    }

    /** Stack onto matching slots first, then fill empty slots. */
    private static ItemStack insertInto(IInventory dest, ItemStack stack, int startSlot, int endSlot) {
        if (stack == null) {
            return null;
        }
        ItemStack remaining = stack.copy();
        for (int slot = startSlot; slot < endSlot && remaining.stackSize > 0; slot++) {
            ItemStack existing = dest.getStackInSlot(slot);
            if (existing == null || !existing.isItemEqual(remaining)
                || !ItemStack.areItemStackTagsEqual(existing, remaining)) {
                continue;
            }
            int limit = Math.min(dest.getInventoryStackLimit(), existing.getMaxStackSize());
            int move = Math.min(limit - existing.stackSize, remaining.stackSize);
            if (move > 0) {
                existing.stackSize += move;
                remaining.stackSize -= move;
                dest.markDirty();
            }
        }
        for (int slot = startSlot; slot < endSlot && remaining.stackSize > 0; slot++) {
            if (dest.getStackInSlot(slot) != null) {
                continue;
            }
            int limit = Math.min(dest.getInventoryStackLimit(), remaining.getMaxStackSize());
            int move = Math.min(limit, remaining.stackSize);
            ItemStack placed = remaining.copy();
            placed.stackSize = move;
            dest.setInventorySlotContents(slot, placed);
            remaining.stackSize -= move;
        }
        return remaining.stackSize <= 0 ? null : remaining;
    }
}
