package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code ItemHakureiGohei} is a {@code ProjectileWeaponItem}
 * that also builds the altar multi-block. 1.7.10 has neither; until the altar
 * lands this keeps the durable melee tool and reserves the identity for
 * maid interactions.
 *
 * <p>
 * Upstream registers two instances of the same class ({@code hakurei_gohei}
 * and {@code sanae_gohei}); 1.7.10 items carry their texture on the instance,
 * so the registry name is a constructor argument here.
 * </p>
 */
public class ItemGohei extends Item {

    public ItemGohei(String name) {
        setMaxStackSize(1);
        setMaxDamage(1200);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid." + name);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + name);
    }

    public static boolean isGohei(ItemStack stack) {
        return stack != null && stack.getItem() instanceof ItemGohei;
    }

    @Override
    public boolean hitEntity(ItemStack stack, EntityLivingBase target, EntityLivingBase attacker) {
        stack.damageItem(2, attacker);
        return true;
    }

    /** Upstream {@code appendHoverText} with the {@code <item>.tip} lang key. */
    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(StatCollector.translateToLocal(getUnlocalizedName(stack) + ".tip"));
    }
}
