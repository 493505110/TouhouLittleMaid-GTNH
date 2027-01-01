package com.github.tartaricacid.touhoulittlemaid.inventory.handler;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;

/** Live equivalent of upstream getAvailableInv(false) for a wireless transfer. */
public final class WirelessMaidInventory implements IInventory {

    private final MaidInventory inventory;
    private final int storageSlots;

    public WirelessMaidInventory(MaidInventory inventory) {
        this.inventory = inventory;
        this.storageSlots = inventory.getAvailableMaxIndex() - MaidInventory.EQUIPMENT_SLOTS;
    }

    public boolean[] getDisabledSlots(long disabledMask) {
        boolean[] disabled = new boolean[getSizeInventory()];
        for (int slot = 0; slot < this.storageSlots; slot++) {
            disabled[slot] = (disabledMask & (1L << slot)) != 0;
        }
        disabled[this.storageSlots] = (disabledMask & (1L << ItemWirelessIO.MAIN_HAND_CONFIG_SLOT)) != 0;
        disabled[this.storageSlots + 1] = (disabledMask & (1L << ItemWirelessIO.OFF_HAND_CONFIG_SLOT)) != 0;
        return disabled;
    }

    private int inventorySlot(int slot) {
        if (slot < 0 || slot >= getSizeInventory()) {
            return -1;
        }
        if (slot < this.storageSlots) {
            return MaidInventory.EQUIPMENT_SLOTS + slot;
        }
        return slot == this.storageSlots ? MaidInventory.MAIN_HAND : MaidInventory.OFF_HAND;
    }

    @Override
    public int getSizeInventory() {
        return this.storageSlots + 2;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return this.inventory.getStackInSlot(inventorySlot(slot));
    }

    @Override
    public ItemStack decrStackSize(int slot, int count) {
        return this.inventory.decrStackSize(inventorySlot(slot), count);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        int index = inventorySlot(slot);
        return index < 0 ? null : this.inventory.getStackInSlotOnClosing(index);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        this.inventory.setInventorySlotContents(inventorySlot(slot), stack);
    }

    @Override
    public String getInventoryName() {
        return this.inventory.getInventoryName();
    }

    @Override
    public boolean hasCustomInventoryName() {
        return this.inventory.hasCustomInventoryName();
    }

    @Override
    public int getInventoryStackLimit() {
        return this.inventory.getInventoryStackLimit();
    }

    @Override
    public void markDirty() {
        this.inventory.markDirty();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return this.inventory.isUseableByPlayer(player);
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return !GeneralConfig.containsItem(GeneralConfig.maidBackpackBlacklist, stack)
            && this.inventory.isItemValidForSlot(inventorySlot(slot), stack);
    }
}
