package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** A block position stored on a tracking item, using a 1.7.10 dimension ID. */
public record TrackingPosition(int dimension, int x, int y, int z) {

    public static TrackingPosition read(ItemStack stack, String key) {
        if (!stack.hasTagCompound() || !stack.getTagCompound()
            .hasKey(key, 10)) {
            return null;
        }
        NBTTagCompound data = stack.getTagCompound()
            .getCompoundTag(key);
        if (!data.hasKey("Dimension", 3) || !data.hasKey("X", 3) || !data.hasKey("Y", 3) || !data.hasKey("Z", 3)) {
            return null;
        }
        return new TrackingPosition(
            data.getInteger("Dimension"),
            data.getInteger("X"),
            data.getInteger("Y"),
            data.getInteger("Z"));
    }

    public void write(ItemStack stack, String key) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        NBTTagCompound data = new NBTTagCompound();
        data.setInteger("Dimension", dimension);
        data.setInteger("X", x);
        data.setInteger("Y", y);
        data.setInteger("Z", z);
        stack.getTagCompound()
            .setTag(key, data);
    }
}
