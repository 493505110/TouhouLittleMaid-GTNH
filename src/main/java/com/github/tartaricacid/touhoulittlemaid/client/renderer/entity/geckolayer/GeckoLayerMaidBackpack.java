package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer;

import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.MaidHurtOverlay;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/** MIT. PORT: upstream GeckoLayerMaidBackpack — built-in and extension Bedrock meshes share the locator. */
public final class GeckoLayerMaidBackpack {

    private GeckoLayerMaidBackpack() {}

    public static void render(EntityMaid maid) {
        if (!maid.isShowBackpack() || maid.isSleeping() || maid.isInvisible()) {
            return;
        }
        IMaidBackpack backpack = maid.getMaidBackpackType();
        ResourceLocation geometry = backpack.getBackpackModel();
        ResourceLocation texture = backpack.getBackpackTexture();
        if (geometry == null || texture == null) {
            return;
        }
        GeoModel model = StaticGeoModelLoader.get(geometry);
        if (model == null) {
            return;
        }
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.0F, 1.0F, 0.25F);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            // PORT: upstream GeckoLayerMaidBackpack uses the maid's hurt/death overlay too.
            int overlay = MaidHurtOverlay.begin(maid);
            try {
                StaticGeoModelRenderer.renderBedrock(model, texture);
            } finally {
                if (overlay >= 0) {
                    MaidHurtOverlay.end(overlay);
                }
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

}
