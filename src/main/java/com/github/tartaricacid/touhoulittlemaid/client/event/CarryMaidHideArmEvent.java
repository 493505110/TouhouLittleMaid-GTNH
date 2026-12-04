package com.github.tartaricacid.touhoulittlemaid.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.client.event.RenderHandEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// MIT. PORT: upstream client/event/CarryMaidHideArmEvent — the single 1.7.10 passenger field.
@SideOnly(Side.CLIENT)
public final class CarryMaidHideArmEvent {

    @SubscribeEvent
    public void onRenderHand(RenderHandEvent event) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        if (player != null && player.riddenByEntity instanceof EntityMaid) {
            event.setCanceled(true);
        }
    }
}
