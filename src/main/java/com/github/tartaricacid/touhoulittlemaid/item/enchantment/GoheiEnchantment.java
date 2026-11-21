package com.github.tartaricacid.touhoulittlemaid.item.enchantment;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnumEnchantmentType;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;

// PORT: upstream Speedy/Impeding/EndersEnder enchantments -- configurable numeric 1.7.10 IDs.
public class GoheiEnchantment extends Enchantment {

    private final int levels;
    private final int baseCost;
    private final int step;

    public GoheiEnchantment(int id, String name, int weight, int levels, int baseCost, int step) {
        super(id, weight, EnumEnchantmentType.bow);
        this.levels = levels;
        this.baseCost = baseCost;
        this.step = step;
        setName("touhou_little_maid." + name);
    }

    @Override
    public int getMaxLevel() {
        return levels;
    }

    @Override
    public int getMinEnchantability(int level) {
        return baseCost + (level - 1) * step;
    }

    @Override
    public int getMaxEnchantability(int level) {
        return levels == 1 ? 50 : getMinEnchantability(level) + 5;
    }

    @Override
    public boolean canApply(ItemStack stack) {
        return ItemGohei.isGohei(stack);
    }
}
