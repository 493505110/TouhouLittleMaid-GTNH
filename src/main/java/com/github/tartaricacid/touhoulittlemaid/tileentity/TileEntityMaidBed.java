package com.github.tartaricacid.touhoulittlemaid.tileentity;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;

/**
 * PORT: upstream {@code TileEntityMaidBed}. 1.20 stores a {@code DyeColor};
 * 1.7.10 has no such enum, so the dye item metadata (0-15) is kept instead.
 * The colour is server-side only because the placeholder block model has no
 * per-colour appearance yet.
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
    }
}
