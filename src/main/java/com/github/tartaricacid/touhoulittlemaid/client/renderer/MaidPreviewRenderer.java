package com.github.tartaricacid.touhoulittlemaid.client.renderer;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;

// PORT: upstream statue/garage-kit renderers -- use the selected model pack's static geometry and texture.
public final class MaidPreviewRenderer {

    /**
     * PORT: upstream hides the mask and the four-legged fox form through
     * {@code MaidRenderState.GARAGE_KIT}; the static preview renderer needs an
     * explicit skip set.
     */
    private static final Set<String> HIDDEN_BONES = Collections
        .unmodifiableSet(new HashSet<>(Arrays.asList("Mask", "FOX")));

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
            StaticGeoModelRenderer.renderBound(model, HIDDEN_BONES);
        } finally {
            GL11.glPopMatrix();
        }
    }
}
