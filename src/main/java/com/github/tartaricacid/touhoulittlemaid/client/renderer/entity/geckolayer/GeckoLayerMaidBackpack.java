package com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer;

import java.util.Map;

import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/** PORT: upstream GeckoLayerMaidBackpack — draw the original Bedrock meshes at the locator. */
public final class GeckoLayerMaidBackpack {

    private static final Map<String, BackpackModel> MODELS = Map.of(
        "small_backpack",
        new BackpackModel("small_backpack"),
        "middle_backpack",
        new BackpackModel("middle_backpack"),
        "big_backpack",
        new BackpackModel("big_backpack"),
        "crafting_table_backpack",
        new BackpackModel("crafting_table_backpack"),
        "ender_chest_backpack",
        new BackpackModel("end_chest_backpack", "ender_chest_backpack"),
        "furnace_backpack",
        new BackpackModel("furnace_backpack"),
        "tank_backpack",
        new BackpackModel("tank_backpack"));

    private GeckoLayerMaidBackpack() {}

    public static void render(EntityMaid maid) {
        if (!maid.isShowBackpack() || maid.isSleeping() || maid.isInvisible()) {
            return;
        }
        BackpackModel backpack = MODELS.get(
            maid.getMaidBackpackType()
                .getId());
        if (backpack == null) {
            return;
        }
        GeoModel model = StaticGeoModelLoader.get(backpack.geometry());
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.0F, 1.0F, 0.25F);
            GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
            StaticGeoModelRenderer.renderBedrock(model, backpack.texture());
        } finally {
            GL11.glPopMatrix();
        }
    }

    private record BackpackModel(ResourceLocation geometry, ResourceLocation texture) {

        private BackpackModel(String name) {
            this(name, name);
        }

        private BackpackModel(String geometry, String texture) {
            this(
                new ResourceLocation(TouhouLittleMaid.MOD_ID, "models/bedrock/entity/backpack/" + geometry + ".json"),
                new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/bedrock/entity/backpack/" + texture + ".png"));
        }
    }
}
