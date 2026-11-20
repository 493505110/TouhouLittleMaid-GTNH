package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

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
}
