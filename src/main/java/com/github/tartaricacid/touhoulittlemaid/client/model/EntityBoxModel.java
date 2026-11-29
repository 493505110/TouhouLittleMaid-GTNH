package com.github.tartaricacid.touhoulittlemaid.client.model;

import java.util.Collections;
import java.util.Set;

import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBox;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

// PORT: upstream client/model/EntityBoxModel.java — immutable geometry with pivot-local GL11 transforms.
public final class EntityBoxModel {

    private static final ResourceLocation MODEL = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "models/bedrock/entity/cake_box.json");
    private static final Set<String> HIDDEN_LID = Collections.singleton("top");
    private static final float OPEN_ANGLE = (float) Math.toDegrees(0.023998277F * 60);

    public void render(EntityBox box, float partialTicks) {
        GeoModel geometry = StaticGeoModelLoader.get(MODEL);
        if (geometry == null) {
            return;
        }
        float angle = OPEN_ANGLE * box.getCollapseProgress(partialTicks);
        StaticGeoModelRenderer.renderBound(
            geometry,
            box.getStage() == EntityBox.CLOSED ? Collections.emptySet() : HIDDEN_LID,
            bone -> rotateSide(bone, angle));
    }

    private static void rotateSide(GeoBone bone, float angle) {
        // BedrockGeoBuilder changes the upstream X/Y rotation signs for its Y-up coordinate system.
        switch (bone.name()) {
            case "x1" -> GL11.glRotatef(-angle, 1, 0, 0);
            case "x2" -> GL11.glRotatef(angle, 1, 0, 0);
            case "z1" -> GL11.glRotatef(angle, 0, 0, 1);
            case "z2" -> GL11.glRotatef(-angle, 0, 0, 1);
            default -> {}
        }
    }
}
