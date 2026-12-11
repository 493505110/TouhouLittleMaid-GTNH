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
        // Upstream captures FoodProperties before eating; an after-eat listener may mutate metadata.
        boolean enchanted = stack.getItemDamage() > 0;
        MaidFoodEffects.apply(maid, stack);
        // PORT: upstream EntityMaid#eat returns the same stack after shrinking it. Keep that remainder
        // for MaidAfterEatEvent and let native player completion restore creative count or destroy it.
        --stack.stackSize;
        MinecraftForge.EVENT_BUS.post(new MaidAfterEatEvent(maid, stack));
        maid.playSound("random.eat", 1.0F, 1.0F);
        if (enchanted) {
            MaidAchievements.EAT_ENCHANTED_GOLDEN_APPLE.award(player);
        }
    }
}
