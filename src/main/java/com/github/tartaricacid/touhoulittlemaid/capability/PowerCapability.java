package com.github.tartaricacid.touhoulittlemaid.capability;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;

import com.github.tartaricacid.touhoulittlemaid.network.SyncPowerMessage;
import com.github.tartaricacid.touhoulittlemaid.proxy.CommonProxy;

/**
 * PORT: upstream {@code capability/PowerCapability}. 1.7.10 has no Forge
 * capability system; the value lives in the player's {@code PlayerPersisted}
 * tag so it survives player replacement. Death loss is handled by PowerEvent.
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
        if (!Float.isFinite(power)) {
            return;
        }
        float clamped = Math.max(0.0F, Math.min(power, MAX_POWER));
        if (clamped == get(player)) {
            return;
        }
        NBTTagCompound data = player.getEntityData();
        NBTTagCompound persisted = data.getCompoundTag(PERSISTED_TAG);
        persisted.setFloat(POWER_TAG, clamped);
        data.setTag(PERSISTED_TAG, persisted);
        sync(player);
    }

    public static void add(EntityPlayer player, float points) {
        set(player, get(player) + points);
    }

    public static void min(EntityPlayer player, float points) {
        set(player, get(player) - points);
    }

    public static void sync(EntityPlayer player) {
        if (player instanceof EntityPlayerMP target && target.playerNetServerHandler != null) {
            CommonProxy.NETWORK.sendTo(new SyncPowerMessage(get(player)), target);
        }
    }
}
