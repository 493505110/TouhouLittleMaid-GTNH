package com.github.tartaricacid.touhoulittlemaid.item.enchantment;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

public final class ModEnchantments {

    public static Enchantment SPEEDY;
    public static Enchantment IMPEDING;
    public static Enchantment ENDERS_ENDER;
    public static Enchantment MULTISHOT;
    public static Enchantment QUICK_CHARGE;

    private ModEnchantments() {}

    public static void register() {
        SPEEDY = new GoheiEnchantment(GeneralConfig.speedyEnchantmentId, "speedy", 2, 2, 25, 10);
        IMPEDING = new GoheiEnchantment(GeneralConfig.impedingEnchantmentId, "impeding", 5, 4, 10, 8);
        ENDERS_ENDER = new GoheiEnchantment(GeneralConfig.endersEnderEnchantmentId, "enders_ender", 1, 1, 20, 0);
        MULTISHOT = new GoheiEnchantment(GeneralConfig.multishotEnchantmentId, "multishot", 2, 1, 20, 0);
        QUICK_CHARGE = new GoheiEnchantment(GeneralConfig.quickChargeEnchantmentId, "quick_charge", 5, 3, 12, 20, 50);
        Enchantment.addToBookList(SPEEDY);
        Enchantment.addToBookList(IMPEDING);
        Enchantment.addToBookList(ENDERS_ENDER);
        Enchantment.addToBookList(MULTISHOT);
        Enchantment.addToBookList(QUICK_CHARGE);
    }

    public static int level(ItemStack stack, Enchantment enchantment) {
        return stack == null || enchantment == null ? 0
            : Math.min(enchantment.getMaxLevel(), EnchantmentHelper.getEnchantmentLevel(enchantment.effectId, stack));
    }
}
