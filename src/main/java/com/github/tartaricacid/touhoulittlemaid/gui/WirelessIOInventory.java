package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.item.ItemWirelessIO;

/**
 * PORT: upstream {@code ItemWirelessIO.WirelessIOHandler} (an
 * {@code ItemStackHandler} with a one-item slot limit). 1.7.10 containers
 * need an {@link IInventory}, so the filter list is mirrored in memory and
 * written back on every change.
 */
public class WirelessIOInventory implements IInventory {

    private ItemStack wirelessIO;
    private final ItemStack[] stacks = new ItemStack[ItemWirelessIO.FILTER_LIST_SIZE];

    public WirelessIOInventory(ItemStack wirelessIO) {
        this.wirelessIO = wirelessIO;
        ItemStack[] stored = ItemWirelessIO.getFilterList(wirelessIO);
        System.arraycopy(stored, 0, this.stacks, 0, this.stacks.length);
    }

    public ItemStack getWirelessIO() {
        return this.wirelessIO;
    }

    void rebindWirelessIO(ItemStack wirelessIO) {
        this.wirelessIO = wirelessIO;
    }

    private void save() {
        ItemWirelessIO.setFilterList(this.wirelessIO, this.stacks);
    }

    @Override
    public int getSizeInventory() {
        return this.stacks.length;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index >= 0 && index < this.stacks.length ? this.stacks[index] : null;
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        ItemStack stack = this.stacks[index];
        if (stack == null) {
            return null;
        }
        this.stacks[index] = null;
        markDirty();
        return stack;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        ItemStack stack = this.stacks[index];
        this.stacks[index] = null;
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (stack != null) {
            stack.stackSize = 1;
        }
        this.stacks[index] = stack;
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return "container.touhou_little_maid.wireless_io";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public void markDirty() {
        save();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return ItemWirelessIO.isWirelessIO(this.wirelessIO);
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return index >= 0 && index < this.stacks.length
            && stack != null
            && stack.stackSize > 0
            && !GeneralConfig.containsItem(GeneralConfig.maidBackpackBlacklist, stack);
    }
}
