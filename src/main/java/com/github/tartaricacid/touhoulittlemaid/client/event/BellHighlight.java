package com.github.tartaricacid.touhoulittlemaid.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

// MIT. PORT: 1.7.10 lacks GLOWING. Draw camera-facing corners even when the normal model is occluded.
public final class BellHighlight {

    @SubscribeEvent
    public void render(RenderWorldLastEvent event) {
        var world = Minecraft.getMinecraft().theWorld;
        if (world == null) return;
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof EntityMaid maid && maid.isBellHighlighted() && maid.isEntityAlive()) {
                draw(maid, event.partialTicks);
            }
        }
    }

    private static void draw(EntityMaid maid, float frame) {
        double x = maid.lastTickPosX + (maid.posX - maid.lastTickPosX) * frame - RenderManager.renderPosX;
        double y = maid.lastTickPosY + (maid.posY - maid.lastTickPosY) * frame - RenderManager.renderPosY;
        double z = maid.lastTickPosZ + (maid.posZ - maid.lastTickPosZ) * frame - RenderManager.renderPosZ;
        double halfHeight = maid.height * 0.5D;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glTranslated(x, y + halfHeight, z);
            GL11.glRotatef(-RenderManager.instance.playerViewY, 0, 1, 0);
            GL11.glRotatef(RenderManager.instance.playerViewX, 1, 0, 0);
            double w = maid.width * 0.5D + 0.14D;
            double h = halfHeight + 0.08D;
            GL11.glColor3f(0.25F, 0.15F, 0.03F);
            corners(w, h, 4);
            GL11.glColor3f(1, 0.93F, 0.48F);
            corners(w, h, 2);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private static void corners(double w, double h, float width) {
        GL11.glLineWidth(width);
        GL11.glBegin(GL11.GL_LINES);
        for (int i = -1; i <= 1; i += 2) {
            for (int j = -1; j <= 1; j += 2) {
                GL11.glVertex3d(i * (w - 0.18D), j * h, 0);
                GL11.glVertex3d(i * w, j * h, 0);
                GL11.glVertex3d(i * w, j * h, 0);
                GL11.glVertex3d(i * w, j * (h - 0.18D), 0);
            }
        }
        GL11.glEnd();
    }
}
