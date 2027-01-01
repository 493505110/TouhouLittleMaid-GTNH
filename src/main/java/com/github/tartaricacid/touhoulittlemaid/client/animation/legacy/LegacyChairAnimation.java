package com.github.tartaricacid.touhoulittlemaid.client.animation.legacy;

import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.mojang.blaze3d.vertex.PoseStack;

// PORT: client/animation/inner/ChairBaseAnimation — 1.7.10 keeps one rider per entity.
@FunctionalInterface
public interface LegacyChairAnimation {

    void apply(EntityChair chair, AnimatedGeoModel model, float partialTicks, PoseStack transform);

    static LegacyChairAnimation fromResource(ResourceLocation id) {
        LegacyEntityAnimation common = LegacyEntityAnimation.fromResource(id);
        if (common != null) {
            return (chair, model, partialTicks, transform) -> common
                .applyTo(chair, model, chair.ticksExisted + partialTicks);
        }
        LegacyFestivalAnimation festival = LegacyFestivalAnimation.fromResource(id);
        if (festival != null) {
            return (chair, model, partialTicks, transform) -> festival.applyTo(model);
        }
        if (!TouhouLittleMaid.MOD_ID.equals(id.getResourceDomain())) {
            return null;
        }
        return switch (id.getResourcePath()) {
            case "animation/chair/passenger/hidden.js" -> (chair, model, partialTicks,
                transform) -> LegacyEntityAnimation.setVisiblePair(model, "passenger", chair.riddenByEntity != null);
            case "animation/chair/passenger/rotation.js" -> LegacyChairAnimation::rotatePassenger;
            default -> null;
        };
    }

    private static void rotatePassenger(EntityChair chair, AnimatedGeoModel model, float partialTicks,
        PoseStack transform) {
        Entity rider = chair.riddenByEntity;
        float yaw = rider == null ? 0.0F : yaw(rider, partialTicks);
        float pitch = rider == null ? 0.0F
            : rider.prevRotationPitch + (rider.rotationPitch - rider.prevRotationPitch) * partialTicks;
        LegacyEntityAnimation
            .rotate(model, "passengerRotationYaw", 'y', (float) Math.toRadians(yaw - yaw(chair, partialTicks)));
        LegacyEntityAnimation.rotate(model, "passengerRotationPitch", 'x', (float) Math.toRadians(pitch));
    }

    private static float yaw(Entity entity, float partialTicks) {
        return entity.prevRotationYaw
            + MathHelper.wrapAngleTo180_float(entity.rotationYaw - entity.prevRotationYaw) * partialTicks;
    }
}
