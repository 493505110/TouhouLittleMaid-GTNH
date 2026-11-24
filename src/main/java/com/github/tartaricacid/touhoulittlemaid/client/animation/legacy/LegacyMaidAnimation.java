package com.github.tartaricacid.touhoulittlemaid.client.animation.legacy;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;

// PORT: upstream client/animation/inner/SpecialAnimation and EntityBaseAnimation.
public enum LegacyMaidAnimation implements LegacyAnimation {

    HECATIA_DIMENSION,
    WAKASAGIHIME_SIT,
    BOB,
    ROTATE_Y_FAST,
    ROTATE_Z,
    RECIPROCATE;

    public static LegacyMaidAnimation fromResource(ResourceLocation id) {
        if (!TouhouLittleMaid.MOD_ID.equals(id.getResourceDomain())) {
            return null;
        }
        return switch (id.getResourcePath()) {
            case "animation/special/hecatia_dimension.js" -> HECATIA_DIMENSION;
            case "animation/special/wakasagihime_sit.js" -> WAKASAGIHIME_SIT;
            case "animation/base/float/default.js" -> BOB;
            case "animation/base/rotation/y_high_speed.js" -> ROTATE_Y_FAST;
            case "animation/base/rotation/z_normal_speed.js" -> ROTATE_Z;
            case "animation/base/rotation/reciprocate.js" -> RECIPROCATE;
            default -> null;
        };
    }

    @Override
    public void apply(EntityMaid maid, AnimatedGeoModel model, float age) {
        switch (this) {
            case HECATIA_DIMENSION -> applyHecatia(maid, model);
            case WAKASAGIHIME_SIT -> {
                if (maid.isSitting()) {
                    poseArm(model.leftArm(), 0.274F);
                    poseArm(model.rightArm(), -0.274F);
                }
            }
            case BOB -> {
                float sine = (float) (0.8D * Math.sin(age * 0.1D));
                float cosine = (float) (0.8D * Math.cos(age * 0.1D));
                bob(model, "sinFloat", sine);
                bob(model, "cosFloat", cosine);
                bob(model, "_sinFloat", -sine);
                bob(model, "_cosFloat", -cosine);
            }
            case ROTATE_Y_FAST -> spin(model, "yRotationHigh", 'y', age * 4.0F);
            case ROTATE_Z -> spin(model, "zRotationNormal", 'z', age);
            case RECIPROCATE -> {
                float angle = (float) (Math.cos(age * 0.3D) * 0.2D);
                rotate(model, "xReciprocate", 'x', angle);
                rotate(model, "yReciprocate", 'y', angle);
                rotate(model, "zReciprocate", 'z', angle);
            }
        }
    }

    private static void applyHecatia(EntityMaid maid, AnimatedGeoModel model) {
        boolean helmet = maid.getMaidInventory()
            .getStackInSlot(MaidInventory.HEAD) != null;
        boolean earth = maid.dimension == 0;
        boolean moon = maid.dimension == 1;
        boolean other = !earth && !moon;
        hecatiaSet(model, "earth", "Earth", earth, other, moon, helmet);
        hecatiaSet(model, "moon", "Moon", moon, earth, other, helmet);
        hecatiaSet(model, "other", "Other", other, moon, earth, helmet);
    }

    private static void hecatiaSet(AnimatedGeoModel model, String lower, String upper, boolean active, boolean left,
        boolean right, boolean helmet) {
        setHidden(model, lower + "Hair", !active);
        setHidden(model, "logo" + upper, !active);
        setHidden(model, lower + "Top", !active || helmet);
        setHidden(model, lower + "SideLeft", !left);
        setHidden(model, lower + "SideRight", !right);
    }

    private static void setHidden(AnimatedGeoModel model, String name, boolean hidden) {
        AnimatedGeoBone bone = model.bones()
            .get(name);
        if (bone != null) {
            bone.setHidden(hidden);
        }
    }

    private static void poseArm(AnimatedGeoBone arm, float roll) {
        if (arm != null) {
            arm.setRotationX(0.798F);
            arm.setRotationZ(roll);
        }
    }

    private static void bob(AnimatedGeoModel model, String name, float offset) {
        AnimatedGeoBone bone = model.bones()
            .get(name);
        if (bone != null) {
            bone.setPositionY(bone.getInitialSnapshot().positionOffsetY - offset);
        }
    }

    private static void spin(AnimatedGeoModel model, String prefix, char axis, float degrees) {
        float angle = (float) Math.toRadians(degrees % 360.0F);
        for (char suffix = 'A'; suffix <= 'E'; suffix++) {
            rotate(model, prefix + suffix, axis, angle);
        }
    }

    private static void rotate(AnimatedGeoModel model, String name, char axis, float angle) {
        AnimatedGeoBone bone = model.bones()
            .get(name);
        if (bone == null) {
            return;
        }
        // The legacy ModelRenderer uses inverted X/Y rotations relative to Gecko's transforms.
        switch (axis) {
            case 'x' -> bone.setRotationX(-angle);
            case 'y' -> bone.setRotationY(-angle);
            case 'z' -> bone.setRotationZ(angle);
        }
    }
}
