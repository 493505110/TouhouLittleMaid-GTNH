package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

import com.github.tartaricacid.touhoulittlemaid.item.ItemFilm;

/**
 * PORT: upstream {@code TileEntityShrine.java}. The shrine holds one film and
 * revives the stored maid when a player right-clicks it empty-handed.
 */
public class TileEntityShrine extends TileEntity implements IInventory {

    private static final String STORAGE_TAG = "StorageItem";
    private ItemStack storage;

    public boolean isEmpty() {
        return this.storage == null || this.storage.stackSize <= 0;
    }

    public boolean canInsert(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemFilm;
    }

    public void insertStorageItem(ItemStack stack) {
        this.storage = stack;
        markDirty();
        sync();
    }

    public ItemStack extractStorageItem() {
        return decrStackSize(0, 1);
    }

    public ItemStack getStorageItem() {
        return this.storage;
    }

    private void sync() {
        if (this.worldObj != null && !this.worldObj.isRemote) {
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        if (this.storage != null) {
            NBTTagCompound item = new NBTTagCompound();
            this.storage.writeToNBT(item);
            compound.setTag(STORAGE_TAG, item);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.storage = compound.hasKey(STORAGE_TAG, 10)
            ? ItemStack.loadItemStackFromNBT(compound.getCompoundTag(STORAGE_TAG))
            : null;
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound compound = new NBTTagCompound();
        writeToNBT(compound);
        return new S35PacketUpdateTileEntity(this.xCoord, this.yCoord, this.zCoord, 1, compound);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        readFromNBT(packet.func_148857_g());
    }

    @Override
    public int getSizeInventory() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return this.storage;
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        if (index != 0 || count <= 0 || isEmpty()) return null;
        ItemStack stack = this.storage;
        if (stack.stackSize <= count) {
            this.storage = null;
        } else {
            stack = this.storage.splitStack(count);
        }
        markDirty();
        sync();
        return stack;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        return decrStackSize(index, Integer.MAX_VALUE);
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        this.storage = stack;
        markDirty();
        sync();
    }

    @Override
    public String getInventoryName() {
        return "container.touhou_little_maid.shrine";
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
        return canInsert(stack);
    }
}
