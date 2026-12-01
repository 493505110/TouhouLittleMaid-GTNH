package com.github.tartaricacid.touhoulittlemaid.client.overlay;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream client/overlay/BroomTipsOverlay — draw the warning at the crosshair on the 1.7.10 overlay event.
@SideOnly(Side.CLIENT)
public final class BroomTipsOverlay {

    private static final ResourceLocation ICON = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/gui/broom_warning.png");

    @SubscribeEvent
    public void render(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.hideGUI || mc.thePlayer == null
            || !(mc.thePlayer.ridingEntity instanceof EntityBroom broom)
            || broom.getMaidPassenger() != null) {
            return;
        }

        List<String> lines = mc.fontRenderer
            .listFormattedStringToWidth(I18n.format("message.touhou_little_maid.broom.unable_fly"), 150);
        int screenWidth = event.resolution.getScaledWidth();
        int offset = event.resolution.getScaledHeight() / 2 - 5 - lines.size() * 10;

        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LIGHTING_BIT);
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1, 1, 1, 1);
            mc.getTextureManager()
                .bindTexture(ICON);
            Gui.func_146110_a(screenWidth / 2 - 8, offset - 2, 0, 0, 16, 16, 16, 16);

            offset += 18;
            for (String line : lines) {
                int x = (screenWidth - mc.fontRenderer.getStringWidth(line)) / 2;
                mc.fontRenderer.drawStringWithShadow(line, x, offset, 0xFFFFFF);
                offset += 10;
            }
        } finally {
            GL11.glPopAttrib();
        }
    }
}
