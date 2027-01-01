package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

/**
 * PORT: upstream {@code TileEntityGarageKit.java}. Holds the display facing
 * and the entity data the renderer draws.
 */
public class TileEntityGarageKit extends TileEntity {

    private static final String FACING_TAG = "GarageKitFacing";
    private static final String EXTRA_TAG = "ExtraData";

    /** 0 = north, 1 = east, 2 = south, 3 = west. */
    private int facing;
    private NBTTagCompound extraData = new NBTTagCompound();

    public int getFacing() {
        return this.facing;
    }

    public NBTTagCompound getExtraData() {
        return this.extraData;
    }

    public void setData(int facing, NBTTagCompound extraData) {
        this.facing = facing & 3;
        this.extraData = extraData == null ? new NBTTagCompound() : (NBTTagCompound) extraData.copy();
        markDirty();
        if (this.worldObj != null && !this.worldObj.isRemote) {
            this.worldObj.markBlockForUpdate(this.xCoord, this.yCoord, this.zCoord);
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger(FACING_TAG, this.facing);
        compound.setTag(EXTRA_TAG, this.extraData);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.facing = compound.getInteger(FACING_TAG);
        this.extraData = compound.hasKey(EXTRA_TAG, 10) ? compound.getCompoundTag(EXTRA_TAG) : new NBTTagCompound();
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
            this.xCoord,
            this.yCoord,
            this.zCoord,
            this.xCoord + 1,
            this.yCoord + 1.5D,
            this.zCoord + 1);
    }
}
