package com.github.tartaricacid.touhoulittlemaid.event.maid;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.api.event.InteractMaidEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream UseNameTagEvent — the owner interaction runs on both sides, and the editor opens on the client.
public final class UseNameTagEvent {

    @SubscribeEvent
    public void onInteractMaid(InteractMaidEvent event) {
        ItemStack stack = event.getStack();
        if (stack == null || stack.getItem() != Items.name_tag
            || stack.stackSize <= 0
            || stack.hasDisplayName()
            || !event.getMaid()
                .isEntityAlive()) {
            return;
        }
        event.setCanceled(true);
        if (event.getWorld().isRemote) {
            TouhouLittleMaid.PROXY.openMaidNameTag(event.getMaid());
        }
    }
}
