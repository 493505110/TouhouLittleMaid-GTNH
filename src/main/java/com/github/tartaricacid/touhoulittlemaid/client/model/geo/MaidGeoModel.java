package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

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

    public static ResourceLocation model(EntityMaid maid) {
        return MODEL;
    }

    public static ResourceLocation animation(EntityMaid maid) {
        return ANIMATION;
    }

    public static ResourceLocation texture(EntityMaid maid) {
        return MaidSkins.get(maid.getSkinId());
    }
}
