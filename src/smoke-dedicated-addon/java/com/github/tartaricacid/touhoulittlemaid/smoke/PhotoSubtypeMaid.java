package com.github.tartaricacid.touhoulittlemaid.smoke;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** MIT. Registered by the independent addon to exercise photo restoration of a real maid subclass. */
public final class PhotoSubtypeMaid extends EntityMaid {

    public static final String VALUE_NBT = "IndependentPhotoValue";
    public static boolean rejectConstruction;

    private int photoValue;
    private int photoReadCount;

    public PhotoSubtypeMaid(World world) {
        super(world);
        if (rejectConstruction) throw new IllegalStateException("Expected independent photo constructor rejection");
    }

    public int getPhotoValue() {
        return this.photoValue;
    }

    public void setPhotoValue(int value) {
        this.photoValue = value;
    }

    public int getPhotoReadCount() {
        return this.photoReadCount;
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound data) {
        super.writeEntityToNBT(data);
        data.setInteger(VALUE_NBT, this.photoValue);
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound data) {
        super.readEntityFromNBT(data);
        this.photoValue = data.getInteger(VALUE_NBT);
        this.photoReadCount++;
    }
}
