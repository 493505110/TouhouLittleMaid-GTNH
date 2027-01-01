package com.github.tartaricacid.touhoulittlemaid.util;

import java.util.Arrays;
import java.util.List;

import net.minecraft.block.BlockChest;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.MaidWirelessIOEvent;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.AbstractMaidContainer;
import com.github.tartaricacid.touhoulittlemaid.gui.WirelessIOInventory;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.inventory.chest.ChestManager;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.BaubleInventory;
import com.github.tartaricacid.touhoulittlemaid.inventory.handler.WirelessMaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;

/**
 * PORT: upstream {@code item/bauble/WirelessIOBauble.java}. Upstream runs the
 * transfer from each equipped maid accessory. Containers use IInventory on 1.7.10.
 */
public final class WirelessIOHelper {

    private static final int INTERVAL = 100;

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
        double radius = maid.hasHome() ? maid.func_110174_bM() : GeneralConfig.maidNonHomeRange;
        if (maid.getDistanceSq(pos[0], pos[1], pos[2]) > radius * radius) {
            return;
        }
        TileEntity tile = maid.worldObj.getTileEntity(pos[0], pos[1], pos[2]);
        var chestType = ChestManager.INSTANCE.find(tile);
        if (chestType == null || chestType.getOpenCount(tile) > 0) {
            return;
        }
        IInventory chest = chestType.getInventory(maid.worldObj, pos[0], pos[1], pos[2], tile);
        if (chest == null) {
            return;
        }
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
        if (sharesInventory(chest, maid.getMaidInventory())) {
            return;
        }
        List<IInventory> parts = chestType.getInventoryParts(tile, chest);
        if (parts == null || parts.isEmpty()) {
            return;
        }
        for (IInventory part : parts) {
            if (part == null || sharesInventory(part, maid.getMaidInventory())
                || (part != chest && isOpen(maid, part))) {
                return;
            }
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
        IInventory filter = new WirelessIOInventory(wirelessIO.copy());
        WirelessMaidInventory inventory = new WirelessMaidInventory(maid.getMaidInventory());
        boolean[] disabled = inventory.getDisabledSlots(ItemWirelessIO.getSlotConfig(wirelessIO));
        boolean exporting = ItemWirelessIO.isMaidToChest(wirelessIO);
        MaidWirelessIOEvent event = exporting
            ? new MaidWirelessIOEvent.MaidToChest(maid, inventory, chest, filter, blacklist, disabled)
            : new MaidWirelessIOEvent.ChestToMaid(maid, inventory, chest, filter, blacklist, disabled);
        if (!MinecraftForge.EVENT_BUS.post(event)) {
            int[] maidSlots = getTransferSlots(disabled);
            if (exporting) {
                maidToChest(inventory, maidSlots, chest, blacklist, filter, side);
            } else {
                chestToMaid(chest, inventory, maidSlots, blacklist, filter, side);
            }
        }
        // Upstream awards the owner after a valid attempt, even when a listener cancels the transfer.
        MaidAchievements.USE_WIRELESS_IO.award(maid.getOwner());
    }

    private static int[] getTransferSlots(boolean[] disabledSlots) {
        int[] slots = new int[disabledSlots.length];
        int count = 0;
        for (int slot = 0; slot < disabledSlots.length; slot++) {
            if (!disabledSlots[slot]) {
                slots[count++] = slot;
            }
        }
        return Arrays.copyOf(slots, count);
    }

    private static void maidToChest(IInventory inventory, int[] maidSlots, IInventory chest, boolean blacklist,
        IInventory filter, int side) {
        int[] chestSlots = new int[chest.getSizeInventory()];
        Arrays.setAll(chestSlots, slot -> slot);
        for (int slot : maidSlots) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0 || ItemWirelessIO.isWirelessIO(stack)) {
                continue;
            }
            if (!allowMove(stack, blacklist, filter)) {
                continue;
            }
            ItemStack remaining = insertInto(chest, stack, chestSlots, side);
            int moved = stack.stackSize - (remaining == null ? 0 : remaining.stackSize);
            if (moved > 0) {
                inventory.decrStackSize(slot, moved);
            }
        }
    }

    private static void chestToMaid(IInventory chest, IInventory inventory, int[] maidSlots, boolean blacklist,
        IInventory filter, int side) {
        for (int slot = 0; slot < chest.getSizeInventory(); slot++) {
            ItemStack stack = chest.getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0 || ItemWirelessIO.isWirelessIO(stack)) {
                continue;
            }
            if (!allowMove(stack, blacklist, filter) || !canExtract(chest, slot, stack, side)) {
                continue;
            }
            ItemStack remaining = insertInto(inventory, stack, maidSlots, side);
            int moved = stack.stackSize - (remaining == null ? 0 : remaining.stackSize);
            if (moved > 0) {
                chest.decrStackSize(slot, moved);
            }
        }
    }

    private static boolean allowMove(ItemStack stack, boolean blacklist, IInventory filter) {
        boolean matched = false;
        for (int slot = 0; slot < filter.getSizeInventory(); slot++) {
            ItemStack entry = filter.getStackInSlot(slot);
            if (entry != null && stack.getItem() == entry.getItem() && stack.getItemDamage() == entry.getItemDamage()) {
                matched = true;
                break;
            }
        }
        return blacklist != matched;
    }

    private static boolean isOpen(EntityMaid maid, IInventory inventory) {
        if (inventory instanceof TileEntity tile) {
            var type = ChestManager.INSTANCE.find(tile);
            if (type != null && type.getOpenCount(tile) > 0) {
                return true;
            }
        }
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
                if (sharesInventory(viewed, inventory)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean sharesInventory(IInventory first, IInventory second) {
        first = ChestManager.INSTANCE.getInventoryIdentity(first);
        second = ChestManager.INSTANCE.getInventoryIdentity(second);
        return first == second || (first instanceof InventoryLargeChest large && large.isPartOfLargeChest(second))
            || (second instanceof InventoryLargeChest large && large.isPartOfLargeChest(first));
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

    private static boolean canInsert(IInventory inventory, int slot, ItemStack stack, int side) {
        return inventory.isItemValidForSlot(slot, stack) && accessible(inventory, slot, side)
            && (!(inventory instanceof net.minecraft.inventory.ISidedInventory sided)
                || sided.canInsertItem(slot, stack, side));
    }

    /** Stack onto matching slots first, then fill empty slots. */
    private static ItemStack insertInto(IInventory dest, ItemStack stack, int[] slots, int side) {
        ItemStack remaining = stack.copy();
        for (int slot : slots) {
            if (!canInsert(dest, slot, remaining, side)) {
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
                if (remaining.stackSize == 0) {
                    return null;
                }
            }
        }
        for (int slot : slots) {
            if (dest.getStackInSlot(slot) != null || !canInsert(dest, slot, remaining, side)) {
                continue;
            }
            int limit = Math.min(dest.getInventoryStackLimit(), remaining.getMaxStackSize());
            int move = Math.min(limit, remaining.stackSize);
            ItemStack placed = remaining.copy();
            placed.stackSize = move;
            dest.setInventorySlotContents(slot, placed);
            remaining.stackSize -= move;
            if (remaining.stackSize == 0) {
                return null;
            }
        }
        return remaining.stackSize <= 0 ? null : remaining;
    }
}
