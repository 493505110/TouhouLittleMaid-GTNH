package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidGeoModel;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModels;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.renderers.geo.GeoEntityRenderer;

/**
 * PORT: upstream {@code GeckoEntityMaidRenderer}. Rendering, bone transforms
 * and animation ticking are delegated to Geckolib-Unofficial; this class only
 * supplies the model provider and the upstream {@code render_entity_scale}.
 */
public class RenderMaid extends GeoEntityRenderer<EntityMaid> {

    public RenderMaid() {
        super(new MaidGeoModel());
    }

    /**
     * Geckolib's {@code GeoEntityRenderer.doRender} does not call
     * {@code preRenderCallback}, so upstream {@code render_entity_scale}
     * (winefox: 0.65) has to be applied in the render hook that runs right
     * before the model is drawn.
     */
    @Override
    public void renderEarly(GeoModel model, EntityMaid animatable, float ticks, float red, float green, float blue,
        float partialTicks) {
        float scale = MaidModels.get(animatable.getSkinId()).renderEntityScale;
        GL11.glScalef(scale, scale, scale);
    }
}
