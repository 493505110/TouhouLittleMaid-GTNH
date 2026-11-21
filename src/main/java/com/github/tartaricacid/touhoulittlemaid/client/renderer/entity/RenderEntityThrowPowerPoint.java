package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.entity.Entity;

/**
 * PORT: upstream {@code EntityThrowPowerPoint} uses the item sprite through
 * {@code ThrowableItemProjectile}. 1.7.10 has no equivalent generic item
 * projectile renderer, so this reuses the small power point sprite.
 */
public class RenderEntityThrowPowerPoint extends RenderEntityPowerPoint {

    @Override
    public void doRender(Entity entity, double x, double y, double z, float yaw, float partialTicks) {
        renderQuad(0, x, y + 0.125D, z);
    }
}
