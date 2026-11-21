package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

/** Small, bright pellet for the 1.7.10 danmaku projectile. */
public class RenderDanmaku extends Render {

    private static final double RADIUS = 0.11D;
    private static final double[] X = { RADIUS, 0, -RADIUS, 0 };
    private static final double[] Z = { 0, RADIUS, 0, -RADIUS };

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_CULL_FACE);
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawing(GL11.GL_TRIANGLES);
            for (int i = 0; i < X.length; i++) {
                int next = (i + 1) % X.length;
                tessellator.setColorOpaque(255, 221, 251);
                tessellator.addVertex(0.0D, RADIUS, 0.0D);
                tessellator.setColorOpaque(216, 78, 199);
                tessellator.addVertex(X[i], 0.0D, Z[i]);
                tessellator.addVertex(X[next], 0.0D, Z[next]);
                tessellator.setColorOpaque(255, 124, 216);
                tessellator.addVertex(0.0D, -RADIUS, 0.0D);
                tessellator.addVertex(X[i], 0.0D, Z[i]);
                tessellator.addVertex(X[next], 0.0D, Z[next]);
            }
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return null;
    }
}
