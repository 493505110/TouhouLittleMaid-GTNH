package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

import java.util.Arrays;
import java.util.List;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;

/** Resource locations for the 4.x Geckolib runtime. */
public final class MaidGeoModel {

    public static final ResourceLocation MODEL = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "geo/entity/winefox.json");
    public static final ResourceLocation ANIMATION = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "animations/entity/winefox.animation.json");

    private MaidGeoModel() {}

    // PORT: upstream tlm_custom_pack/.../assets/geckolib/maid_model.json.
    // Only winefox_blue shares winefox's geometry; the other outfits have
    // their own UV layouts, bone trees and animation overrides.
    public static Builtin builtin(String id) {
        return switch (id) {
            case "winefox_blue" -> builtin(id, "winefox", 0.65F, "winefox", "foxmaid.tac", "winefox_blue");
            case "winefox_matured" -> builtin(id, id, 0.7F, "winefox_matured.main", "winefox_matured.condition");
            case "winefox_jk" -> builtin(id, id, 0.65F, "winefox_jk.main", "winefox_jk.condition", "winefox_jk.tac");
            case "winefox_hanfu" -> builtin(id, id, 0.65F, "winefox_hanfu");
            default -> builtin(MaidSkins.DEFAULT, "winefox", 0.65F, "winefox", "foxmaid.tac");
        };
    }

    private static Builtin builtin(String id, String model, float scale, String... animations) {
        return new Builtin(
            new ResourceLocation(TouhouLittleMaid.MOD_ID, "geo/entity/" + model + ".json"),
            new ResourceLocation(TouhouLittleMaid.MOD_ID, "animations/entity/" + id + ".animation.json"),
            scale,
            Arrays.stream(animations)
                .map(
                    name -> new ResourceLocation(
                        TouhouLittleMaid.MOD_ID,
                        "animations/entity/" + name + ".animation.json"))
                .toList());
    }

    public record Builtin(ResourceLocation model, ResourceLocation animation, float entityScale,
        List<ResourceLocation> animationFiles) {}

    public static ResourceLocation model(EntityMaid maid) {
        return builtin(maid.getSkinId()).model();
    }

    public static ResourceLocation animation(EntityMaid maid) {
        return builtin(maid.getSkinId()).animation();
    }

    public static ResourceLocation texture(EntityMaid maid) {
        return MaidSkins.get(maid.getSkinId());
    }
}
