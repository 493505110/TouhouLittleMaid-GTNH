package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.renderer.entity.Render;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

/**
 * PORT: upstream {@code EntitySit} has no renderer of its own (the seated
 * entity supplies the visible model). 1.7.10 requires a registered renderer
 * for every mod entity, so this one draws nothing.
 */
public class RenderEntitySit extends Render {

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {}

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return null;
    }
}
