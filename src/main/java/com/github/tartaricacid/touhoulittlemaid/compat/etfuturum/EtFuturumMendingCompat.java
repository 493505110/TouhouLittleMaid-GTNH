package com.github.tartaricacid.touhoulittlemaid.compat.etfuturum;

import net.minecraft.enchantment.Enchantment;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

import cpw.mods.fml.common.Loader;

/** Optional Et Futurum 2.6.65-GTNH Mending lookup without a compile-time dependency. */
public final class EtFuturumMendingCompat {

    private static final String ENCHANTMENTS_CLASS = "ganymedes01.etfuturum.ModEnchantments";

    private static boolean resolved;
    private static Enchantment mending;

    private EtFuturumMendingCompat() {}

    public static Enchantment getMendingEnchantment() {
        if (!Loader.isModLoaded("etfuturum")) {
            return null;
        }
        if (!resolved) {
            resolveMendingEnchantment();
        }
        return mending;
    }

    private static void resolveMendingEnchantment() {
        resolved = true;
        try {
            Class<?> enchantments = Class
                .forName(ENCHANTMENTS_CLASS, false, EtFuturumMendingCompat.class.getClassLoader());
            Object value = enchantments.getField("mending")
                .get(null);
            if (value instanceof Enchantment enchantment) {
                mending = enchantment;
            }
        } catch (ReflectiveOperationException | LinkageError exception) {
            TouhouLittleMaid.LOGGER.warn("Et Futurum Mending compatibility is unavailable", exception);
        }
    }
}
