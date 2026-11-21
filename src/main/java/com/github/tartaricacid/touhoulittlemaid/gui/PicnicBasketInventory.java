package com.github.tartaricacid.touhoulittlemaid.gui;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.item.ItemPicnicBasket;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;

/**
 * PORT: upstream {@code ItemStackHandler} backed by the picnic basket item
 * NBT. 1.7.10 containers need an {@link IInventory}, so this wrapper keeps the
 * slot array in memory and writes it back on every change.
 */
public class PicnicBasketInventory implements IInventory {

    private final ItemStack basket;
    private final ItemStack[] stacks = new ItemStack[ItemPicnicBasket.SLOT_COUNT];

    public PicnicBasketInventory(ItemStack basket) {
        this.basket = basket;
        ItemStack[] stored = ItemPicnicBasket.readContainer(basket);
        System.arraycopy(stored, 0, this.stacks, 0, this.stacks.length);
    }

    public ItemStack getBasket() {
        return this.basket;
    }

    private void save() {
        ItemPicnicBasket.writeContainer(this.basket, this.stacks);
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
        if (stack.stackSize <= count) {
            this.stacks[index] = null;
            markDirty();
            return stack;
        }
        ItemStack split = stack.splitStack(count);
        if (stack.stackSize == 0) {
            this.stacks[index] = null;
        }
        markDirty();
        return split;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        ItemStack stack = this.stacks[index];
        this.stacks[index] = null;
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        this.stacks[index] = stack;
        if (stack != null && stack.stackSize > getInventoryStackLimit()) {
            stack.stackSize = getInventoryStackLimit();
        }
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return "container.touhou_little_maid.picnic_basket";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public void markDirty() {
        save();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return ItemPicnicBasket.isBasket(this.basket);
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return TileEntityPicnicMat.isFood(stack);
    }
}
