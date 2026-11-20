package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.GeoMaidModel;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * P1.2 renderer: upstream {@code winefox} Bedrock model converted to 1.7.10
 * {@link net.minecraft.client.model.ModelRenderer} bones. Animation lands in
 * P1.3.
 */
public class RenderMaid extends RenderLiving {

    private static final ResourceLocation TEXTURE = new ResourceLocation(
        com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid.MOD_ID,
        "textures/entity/winefox.png");

    public RenderMaid() {
        // 1.7.10 RenderLiving has no RenderManager constructor argument.
        super(new GeoMaidModel(), 0.5F);
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return TEXTURE;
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
