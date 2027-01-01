// MIT. PORT: upstream GeoReplacedEntityRenderer#renderLeash — reuse the native 1.7.10 rope geometry.
package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** Accesses the native rope renderer without changing RenderMaid's overloads or name-tag rules. */
final class MaidLeashRenderer extends RenderLiving {

    MaidLeashRenderer() {
        super(new ModelBase() {}, 0.0F);
    }

    void render(EntityMaid maid, double x, double y, double z, float yaw, float partialTicks) {
        if (maid.getLeashedToEntity() == null) {
            return;
        }
        // The native renderer unconditionally enables lighting, textures and culling on exit.
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT);
        try {
            func_110827_b(maid, x, y, z, yaw, partialTicks);
        } finally {
            GL11.glPopAttrib();
        }
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return null;
    }
}
