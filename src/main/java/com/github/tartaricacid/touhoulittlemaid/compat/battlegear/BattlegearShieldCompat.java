package com.github.tartaricacid.touhoulittlemaid.compat.battlegear;

import java.lang.reflect.Method;

import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.Loader;

// PORT: Forge 1.20 SHIELD_BLOCK maps to Battlegear 2's optional IShield API.
public final class BattlegearShieldCompat {

    private BattlegearShieldCompat() {}

    public static boolean isShield(ItemStack stack) {
        return stack != null && stack.stackSize > 0
            && Api.SHIELD_TYPE != null
            && Api.SHIELD_TYPE.isInstance(stack.getItem());
    }

    public static boolean canBlock(ItemStack stack, DamageSource source) {
        if (!isShield(stack) || source.isUnblockable()) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(Api.CAN_BLOCK.invoke(stack.getItem(), stack, source));
        } catch (ReflectiveOperationException exception) {
            TouhouLittleMaid.LOGGER.debug("Battlegear shield rejected the damage check", exception);
            return false;
        }
    }

    private static final class Api {

        private static final Class<?> SHIELD_TYPE;
        private static final Method CAN_BLOCK;

        static {
            Class<?> shield = null;
            Method canBlock = null;
            if (Loader.isModLoaded("battlegear2")) {
                try {
                    Class<?> type = Class.forName(
                        "mods.battlegear2.api.shield.IShield",
                        false,
                        BattlegearShieldCompat.class.getClassLoader());
                    canBlock = type.getMethod("canBlock", ItemStack.class, DamageSource.class);
                    shield = type;
                } catch (ReflectiveOperationException | LinkageError exception) {
                    TouhouLittleMaid.LOGGER.debug("Battlegear shield integration is unavailable", exception);
                }
            }
            SHIELD_TYPE = shield;
            CAN_BLOCK = canBlock;
        }
    }
}
