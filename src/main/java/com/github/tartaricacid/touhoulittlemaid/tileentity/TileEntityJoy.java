package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/**
 * PORT: upstream {@code TileEntityJoy}. 1.20 stores the seated entity's
 * {@code UUID}; 1.7.10 entities are addressed by their integer id, so the
 * tile entity keeps {@code SitEntityId} instead.
 */
public abstract class TileEntityJoy extends TileEntity {

    private static final String SIT_ENTITY_ID = "SitEntityId";
    private int sitEntityId = -1;

    @Override
    public void writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setInteger(SIT_ENTITY_ID, this.sitEntityId);
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.sitEntityId = compound.hasKey(SIT_ENTITY_ID) ? compound.getInteger(SIT_ENTITY_ID) : -1;
    }

    public int getSitEntityId() {
        return this.sitEntityId;
    }

    public void setSitEntityId(int sitEntityId) {
        this.sitEntityId = sitEntityId;
        markDirty();
    }
}
