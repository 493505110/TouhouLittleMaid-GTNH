package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

/**
 * PORT: upstream {@code TileEntityMaidBed}. 1.20 stores a {@code DyeColor};
 * 1.7.10 has no such enum, so the dye item metadata (0-15) is kept instead.
 * The description packet supplies the dye metadata to the bed renderer.
 */
public class TileEntityMaidBed extends TileEntity {

    private static final String COLOR_TAG = "BedColor";
    /** Upstream default: {@code DyeColor.PINK}. */
    public static final int DEFAULT_COLOR = 6;

    private int color = DEFAULT_COLOR;

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger(COLOR_TAG, this.color);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.color = compound.hasKey(COLOR_TAG) ? compound.getInteger(COLOR_TAG) & 15 : DEFAULT_COLOR;
    }

    public int getColor() {
        return this.color;
    }

    public void setColor(int color) {
        this.color = color & 15;
        markDirty();
        if (worldObj != null && !worldObj.isRemote) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    @Override
    public Packet getDescriptionPacket() {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setInteger(COLOR_TAG, color);
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, tag);
    }

    @Override
    public void onDataPacket(NetworkManager net, S35PacketUpdateTileEntity packet) {
        color = packet.func_148857_g()
            .getInteger(COLOR_TAG) & 15;
    }
}
