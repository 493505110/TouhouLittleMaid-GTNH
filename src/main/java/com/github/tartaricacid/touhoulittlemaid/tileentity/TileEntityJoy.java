package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;

/**
 * PORT: upstream {@code TileEntityJoy}. 1.20 stores the seated entity's
 * {@code UUID}; the port caches a runtime entity id. Occupancy is resolved
 * through the seat's saved block coordinates after a world reload.
 */
public abstract class TileEntityJoy extends TileEntity {

    private int sitEntityId = -1;

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.sitEntityId = -1;
    }

    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        return AxisAlignedBB.getBoundingBox(xCoord - 2, yCoord, zCoord - 2, xCoord + 2, yCoord + 1, zCoord + 2);
    }

    public int getSitEntityId() {
        return this.sitEntityId;
    }

    public void setSitEntityId(int sitEntityId) {
        this.sitEntityId = sitEntityId;
        markDirty();
    }
}
