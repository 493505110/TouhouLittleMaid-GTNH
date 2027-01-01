package com.github.tartaricacid.touhoulittlemaid.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.item.PlayerItemCooldowns;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// MIT. PORT: draw the vanilla cooldown mask over the 1.7.10 hotbar after the item pass.
public final class ItemCooldownOverlay {

    @SubscribeEvent
    public void render(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.HOTBAR) return;
        var player = Minecraft.getMinecraft().thePlayer;
        if (player == null) return;
        int left = event.resolution.getScaledWidth() / 2 - 88;
        int bottom = event.resolution.getScaledHeight() - 3;
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.inventory.getStackInSlot(slot);
            if (stack == null) continue;
            int height = (int) Math.ceil(16 * PlayerItemCooldowns.fraction(player, stack.getItem()));
            if (height <= 0) continue;
            int x = left + slot * 20;
            GL11.glPushAttrib(
                GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
            try {
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glDepthMask(false);
                Gui.drawRect(x, bottom - height, x + 16, bottom, 0x7FFFFFFF);
            } finally {
                GL11.glPopAttrib();
            }
        }
    }
}
