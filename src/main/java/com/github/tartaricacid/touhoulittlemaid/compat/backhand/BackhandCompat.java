package com.github.tartaricacid.touhoulittlemaid.compat.backhand;

import net.minecraft.entity.player.EntityPlayer;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Optional;
import xonin.backhand.api.core.BackhandUtils;

/** Player-only compatibility. Maid equipment remains in its own inventory. */
public final class BackhandCompat {

    private BackhandCompat() {}

    public static boolean isLoaded() {
        return Loader.isModLoaded("backhand");
    }

    public static boolean isOffhandUse(EntityPlayer player) {
        return isLoaded() && isUsingOffhand(player);
    }

    @Optional.Method(modid = "backhand")
    public static int getOffhandSlot(EntityPlayer player) {
        return BackhandUtils.getOffhandSlot(player);
    }

    @Optional.Method(modid = "backhand")
    public static boolean isUsingOffhand(EntityPlayer player) {
        return BackhandUtils.isUsingOffhand(player);
    }
}
