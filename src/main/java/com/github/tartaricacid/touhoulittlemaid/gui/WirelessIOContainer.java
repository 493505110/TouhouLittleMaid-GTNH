package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code inventory/container/other/WirelessIOContainer.java}.
 * Nine filter slots, then the player inventory. Clicking the hotbar slot that
 * holds the open wireless IO is blocked like upstream.
 */
public class WirelessIOContainer extends Container {

    private final WirelessIOInventory inventory;
    private final InventoryPlayer playerInventory;
    private final int handSlot;

    public WirelessIOContainer(InventoryPlayer playerInventory, ItemStack wirelessIO, int handSlot) {
        this.inventory = new WirelessIOInventory(wirelessIO);
        this.playerInventory = playerInventory;
        this.handSlot = handSlot;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlotToContainer(new FilterSlot(this.inventory, col + row * 3, 62 + col * 18, 17 + row * 18));
            }
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlotToContainer(new Slot(playerInventory, col, 8 + col * 18, 142));
        }
    }

    public ItemStack getWirelessIO() {
        return this.inventory.getWirelessIO();
    }

    @Override
    public void putStackInSlot(int index, ItemStack stack) {
        super.putStackInSlot(index, stack);
        if (index == 36 + this.handSlot) {
            rebindClientWirelessIO();
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void putStacksInSlots(ItemStack[] stacks) {
        super.putStacksInSlots(stacks);
        rebindClientWirelessIO();
    }

    private void rebindClientWirelessIO() {
        if (this.playerInventory.player.worldObj.isRemote) {
            ItemStack held = this.playerInventory.getStackInSlot(this.handSlot);
            if (ItemWirelessIO.isWirelessIO(held)) {
                // Native S30/S2F replaces this object; local click prediction must write to its replacement.
                this.inventory.rebindWirelessIO(held);
            }
        }
    }

    @Override
    public ItemStack slotClick(int slotId, int clickedButton, int mode, EntityPlayer player) {
        // Window-0 hotbar updates bypass this container's putStackInSlot override.
        rebindClientWirelessIO();
        if (mode == 2) {
            return null;
        }
        if (slotId == 36 + handSlot) {
            return null;
        }
        return super.slotClick(slotId, clickedButton, mode, player);
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < 0 || index >= inventorySlots.size() || index == 36 + handSlot) {
            return null;
        }
        Slot slot = this.inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) {
            return null;
        }
        ItemStack stack = slot.getStack();
        ItemStack copy = stack.copy();
        if (index < ItemWirelessIO.FILTER_LIST_SIZE) {
            if (!mergeItemStack(stack, ItemWirelessIO.FILTER_LIST_SIZE, this.inventorySlots.size(), true)) {
                return null;
            }
        } else if (!moveToFilter(stack)) {
            return null;
        }
        if (stack.stackSize == 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    private boolean moveToFilter(ItemStack stack) {
        if (!this.inventory.isItemValidForSlot(0, stack)) {
            return false;
        }
        boolean moved = false;
        // Vanilla 1.7.10 mergeItemStack ignores slot validation and one-item limits.
        for (int index = 0; index < ItemWirelessIO.FILTER_LIST_SIZE && stack.stackSize > 0; index++) {
            Slot target = this.inventorySlots.get(index);
            if (!target.getHasStack()) {
                target.putStack(stack.splitStack(1));
                moved = true;
            }
        }
        return moved;
    }

    private static final class FilterSlot extends Slot {

        private FilterSlot(WirelessIOInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            return this.inventory.isItemValidForSlot(getSlotIndex(), stack);
        }
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        ItemStack held = player.inventory.getStackInSlot(this.handSlot);
        return ItemWirelessIO.isWirelessIO(held) && held == this.inventory.getWirelessIO();
    }

}
