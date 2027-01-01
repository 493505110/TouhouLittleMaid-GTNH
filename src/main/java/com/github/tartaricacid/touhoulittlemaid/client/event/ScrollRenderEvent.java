package com.github.tartaricacid.touhoulittlemaid.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.item.ItemFoxScroll;
import com.github.tartaricacid.touhoulittlemaid.item.ItemServantBell;
import com.github.tartaricacid.touhoulittlemaid.item.TrackingPosition;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// PORT: upstream client/event/ScrollRenderEvent — camera-facing distance label in the 1.7.10 world render pass.
public final class ScrollRenderEvent {

    @SubscribeEvent
    public void render(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.thePlayer;
        if (player == null) {
            return;
        }
        ItemStack held = player.getHeldItem();
        TrackingPosition target = held != null && held.getItem() instanceof ItemServantBell
            ? ItemServantBell.getTrackingPosition(held)
            : ItemFoxScroll.getTrackingPosition(held);
        if (target == null || target.dimension() != player.dimension) {
            return;
        }
        double x = target.x() - player.posX;
        double y = target.y() - player.posY;
        double z = target.z() - player.posZ;
        double distance = Math.sqrt(x * x + y * y + z * z);
        if (distance < 5.0D) {
            return;
        }
        double viewDistance = Math.min(distance, mc.gameSettings.renderDistanceChunks * 16.0D);
        double factor = viewDistance / distance;
        float scale = 0.02F * ((float) viewDistance + 4.0F) / 3.0F;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_TEXTURE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDepthMask(false);
            GL11.glTranslated(
                player.posX + x * factor - RenderManager.renderPosX,
                player.posY + y * factor - RenderManager.renderPosY,
                player.posZ + z * factor - RenderManager.renderPosZ);
            GL11.glRotatef(-RenderManager.instance.playerViewY, 0, 1, 0);
            GL11.glRotatef(RenderManager.instance.playerViewX, 1, 0, 0);
            GL11.glScalef(-scale, -scale, scale);
            FontRenderer font = mc.fontRenderer;
            String label = Math.round(distance) + " m";
            font.drawStringWithShadow(label, -font.getStringWidth(label) / 2, -17, 0xFF8800);
            GL11.glScalef(1.2F, 1.2F, 1.2F);
            font.drawStringWithShadow("▼", -font.getStringWidth("▼") / 2, -5, 0xFF0000);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
