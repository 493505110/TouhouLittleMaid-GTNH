package com.github.tartaricacid.touhoulittlemaid.event.maid;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.item.ItemSmartSlab;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream event/maid/SlabClickEvent — match the empty slab before the maid's default interaction.
public final class SlabClickEvent {

    @SubscribeEvent
    public void onInteractMaid(InteractMaidEvent event) {
        ItemStack stack = event.getStack();
        if (stack == null || stack.getItem() != ModItems.SMART_SLAB_EMPTY) {
            return;
        }
        event.setCanceled(true);
        ItemSmartSlab.captureMaid(event.getPlayer(), event.getMaid());
    }
}
