package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;

// PORT: upstream client/renderer/entity/EntityDanmakuRenderer — draw the atlas frame with a 1.7.10 billboard.
public class RenderDanmaku extends Render {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/entity/danmaku.png");
    private static final double TILE_WIDTH = 32.0D / 416.0D;
    private static final double TILE_HEIGHT = 32.0D / 128.0D;

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        EntityDanmaku shot = (EntityDanmaku) entity;
        double size = shot.getDanmakuType()
            .getSize();
        double u = shot.getColor()
            .ordinal() * TILE_WIDTH;
        double v = shot.getDanmakuType()
            .ordinal() * TILE_HEIGHT;

        bindEntityTexture(shot);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_COLOR_BUFFER_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y + 0.1D, z);
            GL11.glRotatef(180.0F - renderManager.playerViewY, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-renderManager.playerViewX, 1.0F, 0.0F, 0.0F);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            Tessellator tessellator = Tessellator.instance;
            tessellator.startDrawingQuads();
            tessellator.setColorOpaque(255, 255, 255);
            tessellator.addVertexWithUV(-size, size, 0.0D, u, v);
            tessellator.addVertexWithUV(-size, -size, 0.0D, u, v + TILE_HEIGHT);
            tessellator.addVertexWithUV(size, -size, 0.0D, u + TILE_WIDTH, v + TILE_HEIGHT);
            tessellator.addVertexWithUV(size, size, 0.0D, u + TILE_WIDTH, v);
            tessellator.draw();
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
    }
}
