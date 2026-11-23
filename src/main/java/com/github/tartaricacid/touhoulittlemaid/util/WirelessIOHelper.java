package com.github.tartaricacid.touhoulittlemaid.util;

import net.minecraft.block.BlockChest;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.gui.AbstractMaidContainer;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;

/**
 * PORT: upstream {@code item/bauble/WirelessIOBauble.java}. Upstream runs the
 * transfer from each equipped maid accessory. Containers use IInventory on 1.7.10.
 */
public final class WirelessIOHelper {

    private static final int INTERVAL = 100;
    private static final double MAX_DISTANCE = 32.0D;

    private WirelessIOHelper() {}

    public static void tick(EntityMaid maid) {
        if (maid.worldObj.isRemote || maid.ticksExisted % INTERVAL != 0) {
            return;
        }
        for (Object entry : maid.worldObj.playerEntities) {
            EntityPlayer player = (EntityPlayer) entry;
            if (player.openContainer instanceof AbstractMaidContainer container && container.getMaid() == maid) {
                return;
            }
        }
        BaubleInventory inventory = maid.getBaubleInventory();
        for (int slot = 0; slot < inventory.getUnlockedSlots(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (ItemWirelessIO.isWirelessIO(stack)) {
                transfer(maid, stack);
            }
        }
    }

    private static void transfer(EntityMaid maid, ItemStack wirelessIO) {
        int[] pos = ItemWirelessIO.getBindingPos(wirelessIO);
        if (pos == null || !maid.worldObj.blockExists(pos[0], pos[1], pos[2])
            || (wirelessIO.hasTagCompound() && wirelessIO.getTagCompound()
                .hasKey("BindingDimension")
                && wirelessIO.getTagCompound()
                    .getInteger("BindingDimension") != maid.dimension)) {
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
        if (tile instanceof TileEntityChest && tile.getBlockType() instanceof BlockChest block) {
            // Vanilla resolves both halves in a stable order. Avoid loading an adjacent chunk to do so.
            if (!maid.worldObj.blockExists(pos[0] - 1, pos[1], pos[2])
                || !maid.worldObj.blockExists(pos[0] + 1, pos[1], pos[2])
                || !maid.worldObj.blockExists(pos[0], pos[1], pos[2] - 1)
                || !maid.worldObj.blockExists(pos[0], pos[1], pos[2] + 1)) {
                return;
            }
            chest = block.func_149951_m(maid.worldObj, pos[0], pos[1], pos[2]);
            if (chest == null || isOpen(maid, (IInventory) tile)) {
                return;
            }
        }
        if (chest == maid.getMaidInventory()) {
            return;
        }
        if (isOpen(maid, chest) || isOpen(maid, maid.getMaidInventory())) {
            return;
        }
        int side = wirelessIO.hasTagCompound() && wirelessIO.getTagCompound()
            .hasKey("BindingSide") ? Math.max(
                0,
                Math.min(
                    5,
                    wirelessIO.getTagCompound()
                        .getInteger("BindingSide")))
                : 1;
        boolean blacklist = ItemWirelessIO.isBlacklist(wirelessIO);
        ItemStack[] filter = ItemWirelessIO.getFilterList(wirelessIO);
        if (ItemWirelessIO.isMaidToChest(wirelessIO)) {
            maidToChest(maid, chest, blacklist, filter, wirelessIO, side);
        } else {
            chestToMaid(chest, maid, blacklist, filter, wirelessIO, side);
        }
    }

    private static void maidToChest(EntityMaid maid, IInventory chest, boolean blacklist, ItemStack[] filter,
        ItemStack config, int side) {
        MaidInventory inventory = maid.getMaidInventory();
        int maxIndex = Math.min(inventory.getAvailableMaxIndex(), MaidInventory.SIZE);
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < maxIndex; slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || ItemWirelessIO.isWirelessIO(stack)) {
                continue;
            }
            if (ItemWirelessIO.isSlotDisabled(config, slot - MaidInventory.EQUIPMENT_SLOTS)
                || !allowMove(stack, blacklist, filter)) {
                continue;
            }
            ItemStack remaining = insertInto(chest, stack.copy(), 0, chest.getSizeInventory(), null, side);
            int moved = stack.stackSize - (remaining == null ? 0 : remaining.stackSize);
            if (moved > 0) {
                inventory.decrStackSize(slot, moved);
            }
        }
    }

    private static void chestToMaid(IInventory chest, EntityMaid maid, boolean blacklist, ItemStack[] filter,
        ItemStack config, int side) {
        MaidInventory inventory = maid.getMaidInventory();
        int maxIndex = Math.min(inventory.getAvailableMaxIndex(), MaidInventory.SIZE);
        for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
            ItemStack stack = chest.getStackInSlot(slot);
            if (stack == null || ItemWirelessIO.isWirelessIO(stack)) {
                continue;
            }
            if (!allowMove(stack, blacklist, filter) || !canExtract(chest, slot, stack, side)) {
                continue;
            }
            ItemStack remaining = insertInto(
                inventory,
                stack.copy(),
                MaidInventory.EQUIPMENT_SLOTS,
                maxIndex,
                config,
                side);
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

    private static boolean isOpen(EntityMaid maid, IInventory inventory) {
        if (inventory instanceof TileEntityChest chest) {
            chest.checkForAdjacentChests();
            for (TileEntityChest half : new TileEntityChest[] { chest, chest.adjacentChestXNeg, chest.adjacentChestXPos,
                chest.adjacentChestZNeg, chest.adjacentChestZPos }) {
                if (half != null && half.numPlayersUsing > 0) {
                    return true;
                }
            }
        }
        for (Object entry : maid.worldObj.playerEntities) {
            net.minecraft.entity.player.EntityPlayer player = (net.minecraft.entity.player.EntityPlayer) entry;
            for (Object value : player.openContainer.inventorySlots) {
                IInventory viewed = ((net.minecraft.inventory.Slot) value).inventory;
                if (viewed == inventory
                    || (viewed instanceof InventoryLargeChest large && large.isPartOfLargeChest(inventory))
                    || (inventory instanceof InventoryLargeChest large && large.isPartOfLargeChest(viewed))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean accessible(IInventory inventory, int slot, int side) {
        if (!(inventory instanceof net.minecraft.inventory.ISidedInventory sided)) {
            return true;
        }
        for (int candidate : sided.getAccessibleSlotsFromSide(side)) {
            if (candidate == slot) {
                return true;
            }
        }
        return false;
    }

    private static boolean canExtract(IInventory inventory, int slot, ItemStack stack, int side) {
        return accessible(inventory, slot, side)
            && (!(inventory instanceof net.minecraft.inventory.ISidedInventory sided)
                || sided.canExtractItem(slot, stack, side));
    }

    private static boolean canInsert(IInventory inventory, int slot, ItemStack stack, ItemStack config, int side) {
        return (config == null || !ItemWirelessIO.isSlotDisabled(config, slot - MaidInventory.EQUIPMENT_SLOTS))
            && inventory.isItemValidForSlot(slot, stack)
            && accessible(inventory, slot, side)
            && (!(inventory instanceof net.minecraft.inventory.ISidedInventory sided)
                || sided.canInsertItem(slot, stack, side));
    }

    /** Stack onto matching slots first, then fill empty slots. */
    private static ItemStack insertInto(IInventory dest, ItemStack stack, int startSlot, int endSlot, ItemStack config,
        int side) {
        if (stack == null) {
            return null;
        }
        ItemStack remaining = stack.copy();
        for (int slot = startSlot; slot < endSlot && remaining.stackSize > 0; slot++) {
            if (!canInsert(dest, slot, remaining, config, side)) {
                continue;
            }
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
            if (dest.getStackInSlot(slot) != null || !canInsert(dest, slot, remaining, config, side)) {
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
