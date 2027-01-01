package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderXPOrb;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

// PORT: upstream ReplaceExperienceOrbRenderer — render the original 4x4 sprite sheet without the vanilla green tint.
public final class RenderPointExperienceOrb extends RenderXPOrb {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/entity/point_item.png");

    @Override
    public void doRender(EntityXPOrb orb, double x, double y, double z, float yaw, float partialTicks) {
        if (orb.getClass() != EntityXPOrb.class) {
            super.doRender(orb, x, y, z, yaw, partialTicks);
            return;
        }
        bindTexture(TEXTURE);
        int icon = orb.getTextureByXP();
        double u = (icon % 4) / 4.0D;
        double v = (icon / 4) / 4.0D;
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glTranslated(x, y + 0.1D, z);
            GL11.glRotatef(180.0F - this.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-this.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
            GL11.glScalef(0.3F, 0.3F, 0.3F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            tessellator.setColorRGBA_I(0xFFFFFF, 128);
            tessellator.addVertexWithUV(-0.5D, -0.25D, 0.0D, u, v + 0.25D);
            tessellator.addVertexWithUV(0.5D, -0.25D, 0.0D, u + 0.25D, v + 0.25D);
            tessellator.addVertexWithUV(0.5D, 0.75D, 0.0D, u + 0.25D, v);
            tessellator.addVertexWithUV(-0.5D, 0.75D, 0.0D, u, v);
            tessellator.draw();
        } finally {
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }
}
