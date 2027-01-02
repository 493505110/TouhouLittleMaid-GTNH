package com.github.tartaricacid.touhoulittlemaid.client.animation.legacy;

import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.joml.Quaternionf;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.mojang.blaze3d.vertex.PoseStack;

// PORT: upstream MaidBaseAnimation and MaidExtraAnimation. Legacy rotations have inverted X/Y axes in Gecko.
public enum LegacyMaidPose implements LegacyAnimation {

    HEAD,
    HEAD_EXTRA,
    HEAD_MUSIC,
    LEGS,
    LEGS_EXTRA,
    LEGS_VERTICAL,
    ARMS,
    ARMS_EXTRA,
    ARM_SWING,
    ARM_VERTICAL,
    SIT,
    SIT_NO_LEG,
    PLAYER_HEAD,
    PLAYER_ARMS,
    PLAYER_SIT;

    public static final ResourceLocation DEFAULT = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "animation/maid.default.js");

    public static LegacyMaidPose fromResource(ResourceLocation id) {
        if (!TouhouLittleMaid.MOD_ID.equals(id.getResourceDomain())) {
            return null;
        }
        return switch (id.getResourcePath()) {
            case "animation/maid/default/head/default.js" -> HEAD;
            case "animation/maid/default/head/extra.js" -> HEAD_EXTRA;
            // The portable audio predicate always returns false in upstream 1.20.
            case "animation/maid/default/head/music_shake.js" -> HEAD_MUSIC;
            case "animation/maid/default/leg/default.js" -> LEGS;
            case "animation/maid/default/leg/extra.js" -> LEGS_EXTRA;
            case "animation/maid/default/leg/vertical.js" -> LEGS_VERTICAL;
            case "animation/maid/default/arm/default.js" -> ARMS;
            case "animation/maid/default/arm/extra.js" -> ARMS_EXTRA;
            case "animation/maid/default/arm/swing.js" -> ARM_SWING;
            case "animation/maid/default/arm/vertical.js" -> ARM_VERTICAL;
            case "animation/maid/default/sit/default.js" -> SIT;
            case "animation/maid/default/sit/no_leg.js" -> SIT_NO_LEG;
            case "animation/maid/player/arm/default.js" -> PLAYER_ARMS;
            case "animation/maid/player/sit/default.js" -> PLAYER_SIT;
            default -> null;
        };
    }

    @Override
    public void apply(EntityMaid maid, AnimatedGeoModel model, float age) {
        apply(maid, model, age, 0.0F, new PoseStack());
    }

    @Override
    public void apply(EntityMaid maid, AnimatedGeoModel model, float age, float partialTicks, PoseStack transform) {
        float limb = (float) Math.cos(maid.limbSwing * 0.67D) * maid.limbSwingAmount;
        switch (this) {
            case HEAD, HEAD_EXTRA -> look(maid, model, partialTicks, this == HEAD_EXTRA);
            case HEAD_MUSIC -> {}
            case LEGS -> {
                boolean farming = "touhou_little_maid:farm".equals(maid.getTaskId()) && maid.swingProgressInt > 0;
                if (farming) {
                    transform.translate(0.0D, 0.0713625D, -0.35876875D);
                    transform.mulPose(new Quaternionf().rotationX((float) Math.PI / 8.0F));
                }
                float bend = farming ? 0.3927F : 0.0F;
                walkLeg(
                    model.bones()
                        .get("LeftLeg"),
                    bend - limb * 0.3F);
                walkLeg(
                    model.bones()
                        .get("RightLeg"),
                    bend + limb * 0.3F);
            }
            case LEGS_EXTRA -> {
                poseExtraLeg(
                    model.bones()
                        .get("legLeftExtraA"),
                    -limb * 0.3F);
                poseExtraLeg(
                    model.bones()
                        .get("legRightExtraA"),
                    limb * 0.3F);
            }
            case LEGS_VERTICAL -> {
                mirrorBone(
                    model.bones()
                        .get("legLeftVertical"),
                    model.bones()
                        .get("LeftLeg"));
                mirrorBone(
                    model.bones()
                        .get("legRightVertical"),
                    model.bones()
                        .get("RightLeg"));
            }
            case ARMS, ARMS_EXTRA -> poseArms(maid, model, limb, age, partialTicks, this == ARMS_EXTRA);
            case ARM_SWING -> {
                if (maid.isSwingInProgress && maid.getHeldItem() != null) {
                    rotateXY(model.leftArm(), 1.396F, -0.785F);
                    rotateXY(model.rightArm(), 1.396F, 0.174F);
                }
            }
            case ARM_VERTICAL -> {
                mirrorBone(
                    model.bones()
                        .get("armLeftVertical"),
                    model.leftArm());
                mirrorBone(
                    model.bones()
                        .get("armRightVertical"),
                    model.rightArm());
            }
            case SIT, SIT_NO_LEG -> sit(maid, model, transform, this == SIT);
            case PLAYER_HEAD -> {
                look(maid, model, partialTicks, false);
                AnimatedGeoBone head = model.head();
                if (head != null) {
                    head.setRotationZ(maid.isBegging() ? 0.139F : head.getInitialSnapshot().rotationValueZ);
                }
            }
            case PLAYER_ARMS -> {
                // PORT: upstream PlayerMaidAnimation. The player arms have their own idle roll.
                float roll = (float) Math.cos(age * 0.05D) * 0.025F - 0.05F;
                float swing = maid.getSwingProgress(partialTicks);
                poseArm(maid, model.leftArm(), MaidInventory.OFF_HAND, limb * 0.7F, roll, swing, false);
                poseArm(maid, model.rightArm(), MaidInventory.MAIN_HAND, -limb * 0.7F, -roll, swing, false);
            }
            case PLAYER_SIT -> {
                if (maid.ridingEntity == null || maid.isSleeping()) {
                    sit(maid, model, transform, true);
                } else {
                    rotateXY(
                        model.bones()
                            .get("LeftLeg"),
                        1.4F,
                        0.4F);
                    rotateXY(
                        model.bones()
                            .get("RightLeg"),
                        1.4F,
                        -0.4F);
                    transform.translate(0.0D, 0.3D, 0.0D);
                }
            }
        }
    }

    private static void look(EntityMaid maid, AnimatedGeoModel model, float partialTicks, boolean extra) {
        float body = interpolate(maid.prevRotationYaw, maid.rotationYaw, partialTicks);
        float head = interpolate(maid.prevRotationYawHead, maid.rotationYawHead, partialTicks);
        float pitch = !extra && maid.isSleeping() ? 15.0F
            : interpolate(maid.prevRotationPitch, maid.rotationPitch, partialTicks);
        float yaw = MathHelper.clamp_float(MathHelper.wrapAngleTo180_float(head - body), -85.0F, 85.0F);
        float pitchRadians = (float) Math.toRadians(-pitch);
        float yawRadians = (float) Math.toRadians(-yaw);
        if (extra) {
            for (char suffix = 'A'; suffix <= 'C'; suffix++) {
                rotateXY(
                    model.bones()
                        .get("headExtra" + suffix),
                    pitchRadians,
                    yawRadians);
            }
            return;
        }
        rotateXY(model.head(), pitchRadians, yawRadians);
        if (model.hat() != null) {
            model.hat()
                .setHidden(maid.isSleeping());
        }
    }

    private static float interpolate(float from, float to, float partialTicks) {
        return from + MathHelper.wrapAngleTo180_float(to - from) * partialTicks;
    }

    private static void walkLeg(AnimatedGeoBone bone, float pitch) {
        if (bone != null) {
            bone.setRotationX(pitch);
            bone.setRotationY(bone.getInitialSnapshot().rotationValueY);
            bone.setRotationZ(bone.getInitialSnapshot().rotationValueZ);
        }
    }

    private static void poseExtraLeg(AnimatedGeoBone bone, float pitch) {
        if (bone != null) {
            rotateXY(bone, pitch, 0.0F);
            bone.setRotationZ(0.0F);
        }
    }

    private static void poseArms(EntityMaid maid, AnimatedGeoModel model, float limb, float age, float partialTicks,
        boolean extra) {
        float sway = (float) Math.cos(age * 0.05D) * 0.05F;
        float swing = maid.getSwingProgress(partialTicks);
        AnimatedGeoBone left = extra ? model.bones()
            .get("armLeftExtraA") : model.leftArm();
        AnimatedGeoBone right = extra ? model.bones()
            .get("armRightExtraA") : model.rightArm();
        float roll = extra ? sway - 0.4F : sway;
        poseArm(maid, left, MaidInventory.OFF_HAND, limb * 0.7F, roll, swing, extra);
        poseArm(maid, right, MaidInventory.MAIN_HAND, -limb * 0.7F, -roll, swing, extra);
    }

    private static void poseArm(EntityMaid maid, AnimatedGeoBone bone, int hand, float pitch, float roll, float swing,
        boolean extra) {
        if (bone == null) {
            return;
        }
        var rest = bone.getInitialSnapshot();
        float yaw = extra ? 0.0F : rest.rotationValueY;
        if (swing > 0.0F && maid.getSwingingHand() == hand) {
            double swingAngle = (1.0D - Math.pow(1.0D - swing, 4.0D)) * Math.PI;
            pitch += (float) (Math.sin(swingAngle) * 1.2D - Math.sin(swing * Math.PI) * 0.525D);
            roll -= (float) Math.sin(swing * Math.PI) * 0.4F;
        }
        if (maid.isUsingItem() && maid.getUsedItemHand() == hand) {
            pitch = rest.rotationValueX + (float) Math.toRadians(80.0D);
            yaw = rest.rotationValueY + (float) Math.toRadians(hand == MaidInventory.OFF_HAND ? -25.0D : 20.0D);
        }
        rotateXY(bone, pitch, yaw);
        bone.setRotationZ(extra ? roll : rest.rotationValueZ + roll);
    }

    private static void sit(EntityMaid maid, AnimatedGeoModel model, PoseStack transform, boolean poseLegs) {
        if (model.head() != null) {
            model.head()
                .setPositionY(0.0F);
        }
        if (maid.isSleeping() || maid.ridingEntity == null && !maid.isSitting()) {
            return;
        }
        if (maid.ridingEntity == null) {
            rotateXZ(model.leftArm(), 0.798F, 0.274F);
            rotateXZ(model.rightArm(), 0.798F, -0.274F);
        }
        if (poseLegs || maid.ridingEntity != null) {
            rotateXZ(
                model.bones()
                    .get("LeftLeg"),
                1.134F,
                -0.262F);
            rotateXZ(
                model.bones()
                    .get("RightLeg"),
                1.134F,
                0.262F);
            transform.translate(0.0D, 0.3D, 0.0D);
        }
    }

    private static void mirrorBone(AnimatedGeoBone mirror, AnimatedGeoBone source) {
        if (mirror != null && source != null) {
            rotateXZ(mirror, -source.getRotationX(), -source.getRotationZ());
        }
    }

    private static void rotateXY(AnimatedGeoBone bone, float pitch, float yaw) {
        if (bone != null) {
            bone.setRotationX(pitch);
            bone.setRotationY(yaw);
        }
    }

    private static void rotateXZ(AnimatedGeoBone bone, float pitch, float roll) {
        if (bone != null) {
            bone.setRotationX(pitch);
            bone.setRotationZ(roll);
        }
    }
}
