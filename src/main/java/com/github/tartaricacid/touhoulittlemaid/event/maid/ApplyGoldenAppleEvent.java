package com.github.tartaricacid.touhoulittlemaid.event.maid;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.api.event.MaidAfterEatEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.task.meal.MaidFoodEffects;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream event/maid/ApplyGoldenAppleEvent — ItemFood#onEaten requires a player in 1.7.10.
public final class ApplyGoldenAppleEvent {

    @SubscribeEvent
    public void onInteractMaid(InteractMaidEvent event) {
        EntityPlayer player = event.getPlayer();
        EntityMaid maid = event.getMaid();
        ItemStack stack = event.getStack();
        if (!player.isSneaking() || stack == null
            || stack.stackSize <= 0
            || stack.getItem() != Items.golden_apple
            || !maid.isEntityAlive()) {
            return;
        }
        event.setCanceled(true);
        if (event.getWorld().isRemote) {
            return;
        }
        MaidFoodEffects.apply(maid, stack);
        // The maid eats the apple even in creative. A new stack bypasses vanilla's creative stack-size restoration.
        ItemStack remaining = stack.copy();
        player.inventory
            .setInventorySlotContents(player.inventory.currentItem, --remaining.stackSize > 0 ? remaining : null);
        ItemStack consumed = stack.copy();
        consumed.stackSize = 1;
        MinecraftForge.EVENT_BUS.post(new MaidAfterEatEvent(maid, consumed));
        maid.playSound("random.eat", 1.0F, 1.0F);
        if (stack.getItemDamage() > 0) {
            MaidAchievements.EAT_ENCHANTED_GOLDEN_APPLE.award(player);
        }
    }
}
