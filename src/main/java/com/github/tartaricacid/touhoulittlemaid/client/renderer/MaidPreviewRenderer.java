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

    // PORT: the built-in outfits hide these helper meshes in pre_parallel0/1;
    // the matured outfit also hides UmbrellaArm in parallel4 outside rain.
    // Static statues/garage kits do not run those animation controllers.
    private static final Set<String> MATURED_HIDDEN_BONES = hiddenBones(
        "ysmGlowRightSwordLight2",
        "Expression_7",
        "heart",
        "ysmGlowZZZ",
        "UmbrellaArm",
        "chair2");
    private static final Set<String> JK_HIDDEN_BONES = hiddenBones("background");

    private MaidPreviewRenderer() {}

    private static Set<String> hiddenBones(String... extra) {
        Set<String> bones = new HashSet<>(HIDDEN_BONES);
        Collections.addAll(bones, extra);
        return Collections.unmodifiableSet(bones);
    }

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
            // Texture variants reuse the base model key, including namespaced pack entries.
            Set<String> hiddenBones = switch (entry.model()
                .toString()) {
                case "touhou_little_maid:geo/entity/winefox_matured.json", "geckolib:winefox_matured" -> MATURED_HIDDEN_BONES;
                case "touhou_little_maid:geo/entity/winefox_jk.json", "geckolib:winefox_jk" -> JK_HIDDEN_BONES;
                default -> HIDDEN_BONES;
            };
            StaticGeoModelRenderer.renderBound(model, hiddenBones);
        } finally {
            GL11.glPopMatrix();
        }
    }
}
