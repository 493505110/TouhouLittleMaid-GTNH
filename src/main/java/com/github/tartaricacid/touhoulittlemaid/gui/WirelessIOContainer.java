package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;

/**
 * PORT: upstream {@code inventory/container/other/WirelessIOContainer.java}.
 * Nine filter slots, then the player inventory. Clicking the hotbar slot that
 * holds the open wireless IO is blocked like upstream.
 */
public class WirelessIOContainer extends Container {

    public static final int SLOT_ACTION_START = 100;

    private final WirelessIOInventory inventory;
    private final int handSlot;

    public WirelessIOContainer(InventoryPlayer playerInventory, ItemStack wirelessIO, int handSlot) {
        this.inventory = new WirelessIOInventory(wirelessIO);
        this.handSlot = handSlot;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlotToContainer(new Slot(this.inventory, col + row * 3, 62 + col * 18, 17 + row * 18));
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
    public ItemStack slotClick(int slotId, int clickedButton, int mode, EntityPlayer player) {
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
        } else if (!mergeItemStack(stack, 0, ItemWirelessIO.FILTER_LIST_SIZE, false)) {
            return null;
        }
        if (stack.stackSize == 0) {
            slot.putStack(null);
        } else {
            slot.onSlotChanged();
        }
        return copy;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        ItemStack held = player.inventory.getStackInSlot(this.handSlot);
        return ItemWirelessIO.isWirelessIO(held) && held == this.inventory.getWirelessIO();
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int action) {
        // C11PacketEnchantItem reads the action as a signed byte.
        int slot = (action & 0xFF) - SLOT_ACTION_START;
        if (player.worldObj.isRemote || !canInteractWith(player) || slot < 0 || slot >= MaidInventory.BACKPACK_SLOTS) {
            return false;
        }
        ItemWirelessIO.toggleSlot(getWirelessIO(), slot);
        player.inventory.markDirty();
        detectAndSendChanges();
        return true;
    }
}
