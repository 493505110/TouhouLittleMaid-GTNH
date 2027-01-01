package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

import net.minecraftforge.common.util.ForgeDirection;

/**
 * PORT: upstream {@code TileEntityAltar.java}. Every altar cell carries this
 * tile entity; the cell the player clicked is flagged as the render core. The
 * original block is stored per cell so the altar can be restored when broken.
 */
public class TileEntityAltar extends TileEntity implements IInventory {

    private static final String STORAGE_ITEM_TAG = "StorageItem";
    private static final String IS_RENDER_TAG = "IsRender";
    private static final String CAN_PLACE_ITEM_TAG = "CanPlaceItem";
    private static final String STORAGE_BLOCK_TAG = "StorageBlockId";
    private static final String STORAGE_META_TAG = "StorageBlockMeta";
    private static final String DIRECTION_TAG = "Direction";
    private static final String STORAGE_BLOCK_LIST_TAG = "StorageBlockList";
    private static final String CAN_PLACE_ITEM_POS_LIST_TAG = "CanPlaceItemPosList";

    private boolean isRender;
    private boolean canPlaceItem;
    private Block storageBlock = Blocks.air;
    private int storageMeta;
    /** {@link ForgeDirection} ordinal. */
    private int direction = ForgeDirection.NORTH.ordinal();
    /** Flat {@code x, y, z} triples for every altar cell. */
    private int[] blockPosList = new int[0];
    /** Flat {@code x, y, z} triples for the cells that accept an item. */
    private int[] canPlaceItemPosList = new int[0];
    private ItemStack storageItem;
    private boolean restoringOriginal;

    public void setForgeData(Block storageBlock, int storageMeta, boolean isRender, boolean canPlaceItem, int direction,
        int[] blockPosList, int[] canPlaceItemPosList) {
        this.storageBlock = storageBlock;
        this.storageMeta = storageMeta;
        this.isRender = isRender;
        this.canPlaceItem = canPlaceItem;
        this.direction = direction;
        this.blockPosList = blockPosList == null ? new int[0] : blockPosList;
        this.canPlaceItemPosList = canPlaceItemPosList == null ? new int[0] : canPlaceItemPosList;
        refresh();
    }

    public void refresh() {
        markDirty();
        if (this.worldObj != null && !this.worldObj.isRemote) {
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }
    }

    public boolean isRender() {
        return this.isRender;
    }

    public boolean isCanPlaceItem() {
        return this.canPlaceItem;
    }

    public Block getStorageBlock() {
        return this.storageBlock;
    }

    public int getStorageMeta() {
        return this.storageMeta;
    }

    public boolean isRestoringOriginal() {
        return this.restoringOriginal;
    }

    public void restoreOriginal() {
        this.restoringOriginal = true;
        try {
            this.worldObj.setBlock(this.xCoord, this.yCoord, this.zCoord, this.storageBlock, this.storageMeta, 3);
        } finally {
            this.restoringOriginal = false;
        }
    }

    public int getDirection() {
        return this.direction;
    }

    public int[] getBlockPosList() {
        return this.blockPosList;
    }

    public int[] getCanPlaceItemPosList() {
        return this.canPlaceItemPosList;
    }

    public ItemStack getStorageItem() {
        return this.canPlaceItem ? this.storageItem : null;
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setBoolean(IS_RENDER_TAG, this.isRender);
        compound.setBoolean(CAN_PLACE_ITEM_TAG, this.canPlaceItem);
        compound.setInteger(STORAGE_BLOCK_TAG, Block.getIdFromBlock(this.storageBlock));
        compound.setInteger(STORAGE_META_TAG, this.storageMeta);
        compound.setInteger(DIRECTION_TAG, this.direction);
        compound.setIntArray(STORAGE_BLOCK_LIST_TAG, this.blockPosList);
        compound.setIntArray(CAN_PLACE_ITEM_POS_LIST_TAG, this.canPlaceItemPosList);
        if (this.storageItem != null) {
            NBTTagCompound item = new NBTTagCompound();
            this.storageItem.writeToNBT(item);
            compound.setTag(STORAGE_ITEM_TAG, item);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.isRender = compound.getBoolean(IS_RENDER_TAG);
        this.canPlaceItem = compound.getBoolean(CAN_PLACE_ITEM_TAG);
        this.storageBlock = Block.getBlockById(compound.getInteger(STORAGE_BLOCK_TAG));
        if (this.storageBlock == null) {
            this.storageBlock = Blocks.air;
        }
        this.storageMeta = compound.getInteger(STORAGE_META_TAG);
        this.direction = compound.getInteger(DIRECTION_TAG);
        this.blockPosList = compound.hasKey(STORAGE_BLOCK_LIST_TAG) ? compound.getIntArray(STORAGE_BLOCK_LIST_TAG)
            : new int[0];
        this.canPlaceItemPosList = compound.hasKey(CAN_PLACE_ITEM_POS_LIST_TAG)
            ? compound.getIntArray(CAN_PLACE_ITEM_POS_LIST_TAG)
            : new int[0];
        this.storageItem = compound.hasKey(STORAGE_ITEM_TAG, 10)
            ? ItemStack.loadItemStackFromNBT(compound.getCompoundTag(STORAGE_ITEM_TAG))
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
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(
            this.xCoord - 9,
            this.yCoord - 5,
            this.zCoord - 9,
            this.xCoord + 10,
            this.yCoord + 6,
            this.zCoord + 10);
    }

    @Override
    public int getSizeInventory() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return this.storageItem;
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        if (this.storageItem == null) {
            return null;
        }
        ItemStack stack = this.storageItem;
        this.storageItem = null;
        markDirty();
        sync();
        return stack;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int index) {
        return decrStackSize(index, 1);
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        this.storageItem = stack;
        markDirty();
        sync();
    }

    @Override
    public String getInventoryName() {
        return "container.touhou_little_maid.altar";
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
        return this.canPlaceItem;
    }

    private void sync() {
        if (this.worldObj != null && !this.worldObj.isRemote) {
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }
    }
}
