package com.github.tartaricacid.touhoulittlemaid.capability;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentTranslation;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

// PORT: upstream capability/MaidNumCapability -- PlayerPersisted replaces Forge capabilities in 1.7.10.
public final class MaidNumCapability {

    private static final String COUNT_TAG = "MaidOwnedCount";

    private MaidNumCapability() {}

    public static int get(EntityPlayer player) {
        return Math.max(
            0,
            player.getEntityData()
                .getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG)
                .getInteger(COUNT_TAG));
    }

    public static void set(EntityPlayer player, int count) {
        NBTTagCompound data = player.getEntityData();
        NBTTagCompound persisted = data.getCompoundTag(EntityPlayer.PERSISTED_NBT_TAG);
        persisted.setInteger(COUNT_TAG, Math.max(0, Math.min(count, GeneralConfig.ownerMaxMaidNum)));
        data.setTag(EntityPlayer.PERSISTED_NBT_TAG, persisted);
    }

    public static void add(EntityPlayer player, int count) {
        set(player, (int) Math.min(Integer.MAX_VALUE, (long) get(player) + Math.max(0, count)));
    }

    public static void min(EntityPlayer player, int count) {
        set(player, Math.max(0, get(player) - Math.max(0, count)));
    }

    public static boolean canAdd(EntityPlayer player) {
        return player.capabilities.isCreativeMode || get(player) < GeneralConfig.ownerMaxMaidNum;
    }

    public static boolean checkLimit(EntityPlayer player) {
        if (canAdd(player)) {
            return true;
        }
        if (!player.worldObj.isRemote) {
            player.addChatMessage(
                new ChatComponentTranslation(
                    "message.touhou_little_maid.owner_maid_num.can_not_add",
                    get(player),
                    GeneralConfig.ownerMaxMaidNum));
        }
        return false;
    }

    /** Upstream counts successful survival acquisitions, not currently living or loaded maids. */
    public static void recordAcquisition(EntityPlayer player) {
        if (!player.capabilities.isCreativeMode) {
            add(player, 1);
        }
    }
}
