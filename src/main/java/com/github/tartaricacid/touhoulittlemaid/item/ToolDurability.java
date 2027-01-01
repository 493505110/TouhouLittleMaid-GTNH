package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;

// PORT: upstream ItemStack.hurtAndBreak — 1.7.10 damageItem only breaks past the limit.
public final class ToolDurability {

    private ToolDurability() {}

    public static void hurtAndBreak(ItemStack stack, int amount, EntityLivingBase user) {
        if (user.worldObj.isRemote || stack.stackSize <= 0
            || !stack.isItemStackDamageable()
            || (user instanceof EntityPlayer player && player.capabilities.isCreativeMode)) {
            return;
        }
        // Let Forge apply Unbreaking and item damage hooks once, including for multi-point hits.
        stack.attemptDamageItem(amount, user.getRNG());
        if (stack.getItemDamage() < stack.getMaxDamage()) {
            return;
        }
        user.renderBrokenItemStack(stack);
        --stack.stackSize;
        if (user instanceof EntityPlayer player) {
            player.addStat(StatList.objectBreakStats[Item.getIdFromItem(stack.getItem())], 1);
        }
        stack.setItemDamage(0);
    }
}
