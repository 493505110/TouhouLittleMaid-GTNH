package com.github.tartaricacid.touhoulittlemaid.event.maid;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream event/maid/ApplyPotionEffectEvent — ItemPotion#onEaten requires a player in 1.7.10.
public final class ApplyPotionEffectEvent {

    @SubscribeEvent
    public void onInteractMaid(InteractMaidEvent event) {
        EntityPlayer player = event.getPlayer();
        ItemStack stack = event.getStack();
        if (!player.isSneaking() || stack == null || stack.stackSize <= 0) {
            return;
        }
        boolean milk = stack.getItem() == Items.milk_bucket;
        boolean drinkablePotion = stack.getItem() == Items.potionitem && !ItemPotion.isSplash(stack.getItemDamage());
        if (!milk && !drinkablePotion) {
            return;
        }
        event.setCanceled(true);
        if (event.getWorld().isRemote) {
            return;
        }

        EntityMaid maid = event.getMaid();
        if (milk) {
            maid.curePotionEffects(stack);
            MaidAchievements.CLEAR_MAID_EFFECTS.award(player);
        } else {
            maid.applyDrinkingPotion(stack, Items.potionitem);
        }
        maid.playSound(
            "random.drink",
            0.6F,
            0.8F + maid.getRNG()
                .nextFloat() * 0.4F);
        if (!player.capabilities.isCreativeMode) {
            ItemStack container = new ItemStack(milk ? Items.bucket : Items.glass_bottle);
            if (--stack.stackSize == 0) {
                player.inventory.setInventorySlotContents(player.inventory.currentItem, container);
            } else if (!player.inventory.addItemStackToInventory(container)) {
                player.dropPlayerItemWithRandomChoice(container, false);
            }
        }
    }
}
