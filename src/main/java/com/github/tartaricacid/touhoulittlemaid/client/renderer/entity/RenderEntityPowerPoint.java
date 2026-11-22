package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityPowerPoint;

/**
 * PORT: upstream {@code EntityPowerPointRenderer}. Draws a camera-facing
 * sprite from the 4x3 power point sheet.
 */
public class RenderEntityPowerPoint extends Render {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/entity/power_point.png");

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityPowerPoint)) {
            return;
        }
        renderQuad(((EntityPowerPoint) entity).getIcon(), x, y + 0.1D, z);
    }

    private void renderQuad(int icon, double x, double y, double z) {
        int remainder = icon % 4;
        int quotient = icon / 4;
        double u1 = remainder * 16 / 64.0D;
        double u2 = (remainder * 16 + 16) / 64.0D;
        double v1 = quotient * 16 / 64.0D;
        double v2 = (quotient * 16 + 16) / 64.0D;

        bindTexture(TEXTURE);
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glRotatef(180.0F - this.renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(-this.renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
        GL11.glScalef(0.3F, 0.3F, 0.3F);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorRGBA_F(1.0F, 1.0F, 1.0F, 1.0F);
        tessellator.addVertexWithUV(-1.0D, -0.25D, 0.0D, u1, v2);
        tessellator.addVertexWithUV(1.0D, -0.25D, 0.0D, u2, v2);
        tessellator.addVertexWithUV(1.0D, 1.75D, 0.0D, u2, v1);
        tessellator.addVertexWithUV(-1.0D, 1.75D, 0.0D, u1, v1);
        tessellator.draw();

        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glPopMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
