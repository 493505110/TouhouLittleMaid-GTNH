package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;

/**
 * PORT: upstream {@code TileEntityStatue.java}. 1.7.10 has no
 * {@code BlockState}, so the tiny flag lives in block metadata and the size /
 * facing / part list live here. The four sizes (1x1x1 up to 3x6x3) and the
 * core-block concept are kept from upstream.
 */
public class TileEntityStatue extends TileEntity {

    private static final String SIZE_TAG = "StatueSize";
    private static final String CORE_TAG = "CoreBlock";
    private static final String CORE_POS_TAG = "CoreBlockPos";
    private static final String FACING_TAG = "StatueFacing";
    private static final String ALL_BLOCKS_TAG = "AllBlocks";
    private static final String EXTRA_TAG = "ExtraMaidData";

    private Size size = Size.SMALL;
    private boolean coreBlock;
    private int coreX;
    private int coreY;
    private int coreZ;
    /** 0 = north, 1 = east, 2 = south, 3 = west. */
    private int facing;
    /** Flat {@code x, y, z} triples for every block of the statue. */
    private int[] allBlocks = new int[0];
    private NBTTagCompound extraMaidData;

    public void setForgeData(Size size, boolean coreBlock, int coreX, int coreY, int coreZ, int facing, int[] allBlocks,
        NBTTagCompound extraMaidData) {
        this.size = size;
        this.coreBlock = coreBlock;
        this.coreX = coreX;
        this.coreY = coreY;
        this.coreZ = coreZ;
        this.facing = facing;
        this.allBlocks = allBlocks == null ? new int[0] : allBlocks;
        this.extraMaidData = AbstractStoreMaidItem.migrateLegacyMaidData(extraMaidData);
        refresh();
    }

    public Size getSize() {
        return this.size;
    }

    public boolean isCoreBlock() {
        return this.coreBlock;
    }

    public int getCoreX() {
        return this.coreX;
    }

    public int getCoreY() {
        return this.coreY;
    }

    public int getCoreZ() {
        return this.coreZ;
    }

    public int getFacing() {
        return this.facing;
    }

    public int[] getAllBlocks() {
        return this.allBlocks;
    }

    public NBTTagCompound getExtraMaidData() {
        return this.extraMaidData;
    }

    public void refresh() {
        markDirty();
        if (this.worldObj != null && !this.worldObj.isRemote) {
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger(SIZE_TAG, this.size.ordinal());
        compound.setBoolean(CORE_TAG, this.coreBlock);
        compound.setTag(CORE_POS_TAG, new NBTTagIntArray(new int[] { this.coreX, this.coreY, this.coreZ }));
        compound.setInteger(FACING_TAG, this.facing);
        compound.setTag(ALL_BLOCKS_TAG, new NBTTagIntArray(this.allBlocks));
        if (this.extraMaidData != null) {
            compound.setTag(EXTRA_TAG, this.extraMaidData);
        }
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.size = Size.getSizeByIndex(compound.getInteger(SIZE_TAG));
        this.coreBlock = compound.getBoolean(CORE_TAG);
        int[] core = compound.getIntArray(CORE_POS_TAG);
        if (core.length == 3) {
            this.coreX = core[0];
            this.coreY = core[1];
            this.coreZ = core[2];
        }
        this.facing = compound.getInteger(FACING_TAG);
        this.allBlocks = compound.getIntArray(ALL_BLOCKS_TAG);
        this.extraMaidData = AbstractStoreMaidItem
            .migrateLegacyMaidData(compound.hasKey(EXTRA_TAG, 10) ? compound.getCompoundTag(EXTRA_TAG) : null);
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
            this.xCoord - 5,
            this.yCoord - 1,
            this.zCoord - 5,
            this.xCoord + 5,
            this.yCoord + 10,
            this.zCoord + 5);
    }

    public enum Size {

        TINY(0.5F, 1, 1, 1),
        SMALL(1.0F, 1, 2, 1),
        MIDDLE(2.0F, 2, 4, 2),
        BIG(3.0F, 3, 6, 3);

        private final float scale;
        private final int sizeX;
        private final int sizeY;
        private final int sizeZ;

        Size(float scale, int sizeX, int sizeY, int sizeZ) {
            this.scale = scale;
            this.sizeX = sizeX;
            this.sizeY = sizeY;
            this.sizeZ = sizeZ;
        }

        public static Size getSizeByIndex(int index) {
            Size[] values = Size.values();
            return values[Math.max(0, Math.min(index, values.length - 1))];
        }

        public float getScale() {
            return this.scale;
        }

        public int getSizeX() {
            return this.sizeX;
        }

        public int getSizeY() {
            return this.sizeY;
        }

        public int getSizeZ() {
            return this.sizeZ;
        }
    }
}
