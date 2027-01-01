package com.github.tartaricacid.touhoulittlemaid.event.maid;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream ItemSubstituteJizo#onEntityInteract — protect the owner’s maid before opening its GUI.
public final class UseSubstituteJizoEvent {

    @SubscribeEvent
    public void onInteractMaid(InteractMaidEvent event) {
        ItemStack stack = event.getStack();
        if (stack == null || stack.stackSize <= 0 || stack.getItem() != ModItems.SUBSTITUTE_JIZO) {
            return;
        }

        EntityMaid maid = event.getMaid();
        EntityPlayer player = event.getPlayer();
        if (!maid.isOwnedBy(player) || maid.isMaidInvulnerable()) {
            return;
        }

        event.setCanceled(true);
        maid.setMaidInvulnerable(true);
        --stack.stackSize;
        // PORT: upstream ItemSubstituteJizo only shrinks here. Preserve the original remainder
        // through InteractMaidEvent; native player completion destroys the exhausted survival stack.
    }
}
