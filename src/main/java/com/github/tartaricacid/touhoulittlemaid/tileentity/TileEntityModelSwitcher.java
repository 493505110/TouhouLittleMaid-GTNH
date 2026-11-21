package com.github.tartaricacid.touhoulittlemaid.tileentity;

import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;

/**
 * PORT: upstream {@code TileEntityModelSwitcher.java}. Upstream keeps a list
 * of model/name/facing presets edited through a GUI; the 1.7.10 port stores
 * only the bound maid and a skin index, and cycles through the built-in skins.
 */
public class TileEntityModelSwitcher extends TileEntity {

    public static final String ENTITY_UUID = "entity_uuid";
    public static final String LIST_INDEX = "list_index";
    private static final String POWERED_TAG = "powered";

    private String uuid;
    private int index;
    private boolean powered;

    public UUID getUuid() {
        if (this.uuid == null || this.uuid.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(this.uuid);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public void setUuid(UUID uuid) {
        this.uuid = uuid == null ? null : uuid.toString();
        refresh();
    }

    public int getIndex() {
        return this.index;
    }

    public void setIndex(int index) {
        this.index = index;
        refresh();
    }

    public boolean isPowered() {
        return this.powered;
    }

    public void setPowered(boolean powered) {
        this.powered = powered;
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
        if (this.uuid != null) {
            compound.setString(ENTITY_UUID, this.uuid);
        }
        compound.setInteger(LIST_INDEX, this.index);
        compound.setBoolean(POWERED_TAG, this.powered);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.uuid = compound.getString(ENTITY_UUID);
        this.index = compound.getInteger(LIST_INDEX);
        this.powered = compound.getBoolean(POWERED_TAG);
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
}
