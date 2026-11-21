package com.github.tartaricacid.touhoulittlemaid.capability;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;

/**
 * PORT: upstream {@code capability/PowerCapability}. 1.7.10 has no Forge
 * capability system; the value lives in the player's {@code PlayerPersisted}
 * tag so it survives death and dimension changes like the upstream capability.
 */
public final class PowerCapability {

    public static final float MAX_POWER = 5.0F;

    private static final String PERSISTED_TAG = "PlayerPersisted";
    private static final String POWER_TAG = "MaidPower";

    private PowerCapability() {}

    public static float get(EntityPlayer player) {
        return player.getEntityData()
            .getCompoundTag(PERSISTED_TAG)
            .getFloat(POWER_TAG);
    }

    public static void set(EntityPlayer player, float power) {
        float clamped = Math.max(0.0F, Math.min(power, MAX_POWER));
        NBTTagCompound data = player.getEntityData();
        NBTTagCompound persisted = data.getCompoundTag(PERSISTED_TAG);
        persisted.setFloat(POWER_TAG, clamped);
        data.setTag(PERSISTED_TAG, persisted);
    }

    public static void add(EntityPlayer player, float points) {
        set(player, get(player) + points);
    }

    public static void min(EntityPlayer player, float points) {
        set(player, get(player) - points);
    }
}
