package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * Placeholder renderer for P1. Uses the vanilla biped model and Steve texture
 * until the Gecko model runtime is online.
 */
public class RenderMaid extends RenderLiving {

    private static final ResourceLocation PLACEHOLDER_TEXTURE = new ResourceLocation("textures/entity/steve.png");

    public RenderMaid() {
        // 1.7.10 RenderLiving has no RenderManager constructor argument.
        super(new ModelBiped(), 0.5F);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return PLACEHOLDER_TEXTURE;
    }

    /**
     * Visual feedback for P1: a sitting maid is lowered slightly so the
     * interaction is observably working before the real sit animation lands.
     */
    @Override
    protected void preRenderCallback(EntityLivingBase entity, float partialTick) {
        if (entity instanceof EntityMaid && ((EntityMaid) entity).isSitting()) {
            GL11.glTranslatef(0.0F, -0.35F, 0.0F);
        }
    }
}
