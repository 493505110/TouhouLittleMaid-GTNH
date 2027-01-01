package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import net.minecraft.item.Item;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemHoe;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemSword;

import com.github.tartaricacid.touhoulittlemaid.compat.battlegear.BattlegearShieldCompat;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;

/**
 * PORT: upstream {@code InnerClassify}. 1.20's item classes are mapped to
 * their 1.7.10 counterparts, including optional Battlegear shields.
 */
public final class InnerClassify {

    private static final String EMPTY = "";

    private InnerClassify() {}

    public static String doClassifyTest(String extraPre, ItemStack stack) {
        if (stack == null) {
            return EMPTY;
        }
        Item item = stack.getItem();
        if (item instanceof ItemGohei) {
            return extraPre + "gohei";
        }
        if (item instanceof ItemSword) {
            return extraPre + "sword";
        }
        if (item instanceof ItemAxe) {
            return extraPre + "axe";
        }
        if (item instanceof ItemPickaxe) {
            return extraPre + "pickaxe";
        }
        if (item instanceof ItemSpade) {
            return extraPre + "shovel";
        }
        if (item instanceof ItemHoe) {
            return extraPre + "hoe";
        }
        if (item instanceof ItemPotion && ItemPotion.isSplash(stack.getItemDamage())) {
            return extraPre + "throwable_potion";
        }
        if (BattlegearShieldCompat.isShield(stack)) {
            return extraPre + "shield";
        }
        return EMPTY;
    }
}
