package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code ItemHakureiGohei} is a {@code ProjectileWeaponItem}
 * that also builds the altar multi-block. 1.7.10 has neither; until the altar
 * lands this keeps the durable melee tool and reserves the identity for
 * maid interactions.
 */
public class ItemGohei extends Item {

    public ItemGohei() {
        setMaxStackSize(1);
        setMaxDamage(1200);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.hakurei_gohei");
        setTextureName(TouhouLittleMaid.MOD_ID + ":hakurei_gohei");
    }

    public static boolean isGohei(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemGohei;
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        stack.damageItem(2, attacker);
        return true;
    }
}
