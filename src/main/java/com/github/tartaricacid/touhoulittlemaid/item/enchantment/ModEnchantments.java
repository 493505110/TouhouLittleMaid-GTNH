package com.github.tartaricacid.touhoulittlemaid.item.enchantment;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

public final class ModEnchantments {

    public static Enchantment SPEEDY;
    public static Enchantment IMPEDING;
    public static Enchantment ENDERS_ENDER;

    private ModEnchantments() {}

    public static void register() {
        SPEEDY = new GoheiEnchantment(GeneralConfig.speedyEnchantmentId, "speedy", 2, 2, 25, 10);
        IMPEDING = new GoheiEnchantment(GeneralConfig.impedingEnchantmentId, "impeding", 5, 4, 10, 8);
        ENDERS_ENDER = new GoheiEnchantment(GeneralConfig.endersEnderEnchantmentId, "enders_ender", 1, 1, 20, 0);
        Enchantment.addToBookList(SPEEDY);
        Enchantment.addToBookList(IMPEDING);
        Enchantment.addToBookList(ENDERS_ENDER);
    }

    public static int level(ItemStack stack, Enchantment enchantment) {
        return stack == null || enchantment == null ? 0
            : Math.min(enchantment.getMaxLevel(), EnchantmentHelper.getEnchantmentLevel(enchantment.effectId, stack));
    }
}
