package com.github.tartaricacid.touhoulittlemaid.client.renderer;

import net.minecraft.client.Minecraft;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;

// PORT: upstream statue/garage-kit renderers -- use the selected model pack's static geometry and texture.
public final class MaidPreviewRenderer {

    private MaidPreviewRenderer() {}

    public static void render(String id) {
        MaidModelEntry entry = MaidModelPacks.get(id);
        GeoModel model = GeckoLibCache.getInstance()
            .getGeoModels()
            .get(entry.model());
        if (model == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            float scale = entry.entityScale();
            GL11.glScalef(scale, scale, scale);
            if (entry.hasCustomTexture()) {
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, entry.textureGlId());
            } else {
                Minecraft.getMinecraft()
                    .getTextureManager()
                    .bindTexture(entry.texture());
            }
            StaticGeoModelRenderer.renderBound(model, java.util.Collections.emptySet());
        } finally {
            GL11.glPopMatrix();
        }
    }
}
