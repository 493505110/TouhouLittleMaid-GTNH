package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;

/**
 * PORT: upstream {@code TileEntitySnackCabinet}. 1.20 extends
 * {@code RandomizableContainerBlockEntity}; 1.7.10 has no such base class, so
 * this is a plain {@code IInventory} with 27 slots.
 */
public class TileEntitySnackCabinet extends TileEntity implements IInventory {

    private static final int SLOT_COUNT = 27;
    private static final String ITEMS_TAG = "Items";

    private final ItemStack[] items = new ItemStack[SLOT_COUNT];
    private String customName;

    @Override
    public int getSizeInventory() {
        return SLOT_COUNT;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return this.items[index];
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        ItemStack stack = this.items[index];
        if (stack == null) {
            return null;
        }
        if (stack.stackSize <= count) {
            this.items[index] = null;
            markDirty();
            return stack;
        }
        ItemStack split = stack.splitStack(count);
        if (stack.stackSize == 0) {
            this.items[index] = null;
        }
        markDirty();
        return split;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        ItemStack stack = this.items[index];
        this.items[index] = null;
        return stack;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        this.items[index] = stack;
        if (stack != null && stack.stackSize > getInventoryStackLimit()) {
            stack.stackSize = getInventoryStackLimit();
        }
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return this.customName != null ? this.customName : "container.touhou_little_maid.snack_cabinet";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return this.customName != null && !this.customName.isEmpty();
    }

    public void setCustomName(String name) {
        this.customName = name;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return this.worldObj.getTileEntity(this.xCoord, this.yCoord, this.zCoord) == this
            && player.getDistanceSq(this.xCoord + 0.5D, this.yCoord + 0.5D, this.zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openInventory() {}

    @Override
    public void closeInventory() {}

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return true;
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        NBTTagList list = new NBTTagList();
        for (int i = 0; i < SLOT_COUNT; ++i) {
            if (this.items[i] != null) {
                NBTTagCompound itemTag = new NBTTagCompound();
                itemTag.setByte("Slot", (byte) i);
                this.items[i].writeToNBT(itemTag);
                list.appendTag(itemTag);
            }
        }
        compound.setTag(ITEMS_TAG, list);
        if (this.customName != null) {
            compound.setString("CustomName", this.customName);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        for (int i = 0; i < SLOT_COUNT; ++i) {
            this.items[i] = null;
        }
        NBTTagList list = compound.getTagList(ITEMS_TAG, 10);
        for (int i = 0; i < list.tagCount(); ++i) {
            NBTTagCompound itemTag = list.getCompoundTagAt(i);
            int slot = itemTag.getByte("Slot") & 255;
            if (slot < SLOT_COUNT) {
                this.items[slot] = ItemStack.loadItemStackFromNBT(itemTag);
            }
        }
        if (compound.hasKey("CustomName")) {
            this.customName = compound.getString("CustomName");
        }
    }
}
