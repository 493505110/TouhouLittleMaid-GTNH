package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook;

// PORT: upstream client/renderer/entity/MaidFishingHookRenderer — vanilla particle atlas and GL11 fishing line.
public class MaidFishingHookRenderer extends Render {

    private static final ResourceLocation TEXTURE = new ResourceLocation("textures/particle/particles.png");

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        MaidFishingHook hook = (MaidFishingHook) entity;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glDisable(GL11.GL_LIGHTING);
        bindTexture(TEXTURE);
        GL11.glPushMatrix();
        GL11.glRotatef(-renderManager.playerViewY, 0, 1, 0);
        GL11.glRotatef(renderManager.playerViewX, 1, 0, 0);
        Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorOpaque_I(0xFFFFFF);
        tessellator.addVertexWithUV(-0.125, -0.125, 0, 0.0625, 0.1875);
        tessellator.addVertexWithUV(0.125, -0.125, 0, 0.125, 0.1875);
        tessellator.addVertexWithUV(0.125, 0.125, 0, 0.125, 0.125);
        tessellator.addVertexWithUV(-0.125, 0.125, 0, 0.0625, 0.125);
        tessellator.draw();
        GL11.glPopMatrix();
        EntityMaid maid = hook.getMaidOwner();
        if (maid != null) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            double dx = maid.prevPosX + (maid.posX - maid.prevPosX) * partialTicks - hook.posX;
            double dy = maid.prevPosY + (maid.posY - maid.prevPosY) * partialTicks
                + maid.getEyeHeight() * 0.7D
                - hook.posY;
            double dz = maid.prevPosZ + (maid.posZ - maid.prevPosZ) * partialTicks - hook.posZ;
            tessellator.startDrawing(GL11.GL_LINE_STRIP);
            tessellator.setColorOpaque_I(0x222222);
            for (int i = 0; i <= 16; i++) {
                double t = i / 16.0D;
                tessellator.addVertex(dx * t, dy * (t * t + t) * 0.5D, dz * t);
            }
            tessellator.draw();
        }
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
