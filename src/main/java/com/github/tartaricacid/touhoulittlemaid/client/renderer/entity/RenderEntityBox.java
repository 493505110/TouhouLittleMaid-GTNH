package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBox;

// PORT: upstream client/renderer/entity/EntityBoxRender.java — render a crate using the 1.7.10 block atlas.
public class RenderEntityBox extends Render {

    private static final int[] CLAY_COLORS = { 1, 2, 3, 4, 5, 6, 10, 14 };

    private final RenderBlocks blocks = new RenderBlocks();

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        if (!(entity instanceof EntityBox box)) {
            return;
        }
        int color = CLAY_COLORS[box.getColorIndex()];
        int stage = box.getStage();
        bindEntityTexture(box);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            panel(0, 0.09D, 0, 1.6F, 0.18F, 1.6F, color);
            if (stage == EntityBox.COLLAPSED) {
                panel(0, 0.12D, 0, 2.3F, 0.10F, 2.3F, color);
            } else {
                panel(0, 0.71D, -0.74D, 1.6F, 1.24F, 0.12F, color);
                panel(0, 0.71D, 0.74D, 1.6F, 1.24F, 0.12F, color);
                panel(-0.74D, 0.71D, 0, 0.12F, 1.24F, 1.36F, color);
                panel(0.74D, 0.71D, 0, 0.12F, 1.24F, 1.36F, color);
                if (stage == EntityBox.CLOSED) {
                    panel(0, 1.44D, 0, 1.68F, 0.22F, 1.68F, color);
                }
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private void panel(double x, double y, double z, float width, float height, float depth, int color) {
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, z);
            GL11.glScalef(width, height, depth);
            this.blocks.renderBlockAsItem(Blocks.stained_hardened_clay, color, 1.0F);
        } finally {
            GL11.glPopMatrix();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TextureMap.locationBlocksTexture;
    }
}
