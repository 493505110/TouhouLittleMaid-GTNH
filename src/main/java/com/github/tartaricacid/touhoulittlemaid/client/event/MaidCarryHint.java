package com.github.tartaricacid.touhoulittlemaid.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.I18n;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

public final class MaidCarryHint {

    private EntityMaid passenger;

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft client = Minecraft.getMinecraft();
        EntityMaid current = client.thePlayer != null && client.thePlayer.riddenByEntity instanceof EntityMaid maid
            ? maid
            : null;
        if (current != null && current != this.passenger) {
            client.ingameGUI.func_110326_a(I18n.format("message.touhou_little_maid.saddle.how_to_eject"), false);
        }
        this.passenger = current;
    }
}
