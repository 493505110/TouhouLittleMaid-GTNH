package com.github.tartaricacid.touhoulittlemaid.client.animation.legacy;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;

// PORT: client/animation/inner/EntityBaseAnimation — poses Gecko bones directly.
public enum LegacyEntityAnimation implements LegacyAnimation {

    BOB,
    DIMENSION,
    DAY_NIGHT,
    GAME_CLOCK,
    SYSTEM_CLOCK,
    RANDOM_SELECT,
    RECIPROCATE,
    ROTATE_X_FAST('x', "High", 4.0F),
    ROTATE_X_NORMAL('x', "Normal", 1.0F),
    ROTATE_X_SLOW('x', "Low", 0.25F),
    ROTATE_Y_FAST('y', "High", 4.0F),
    ROTATE_Y_NORMAL('y', "Normal", 1.0F),
    ROTATE_Y_SLOW('y', "Low", 0.25F),
    ROTATE_Z_FAST('z', "High", 4.0F),
    ROTATE_Z_NORMAL('z', "Normal", 1.0F),
    ROTATE_Z_SLOW('z', "Low", 0.25F);

    private static final float CLOCK_STEP = (float) (Math.PI / 30.0D);

    private final char axis;
    private final String spinPrefix;
    private final float speed;

    LegacyEntityAnimation() {
        this('\0', "", 0.0F);
    }

    LegacyEntityAnimation(char axis, String speedName, float speed) {
        this.axis = axis;
        this.spinPrefix = axis + "Rotation" + speedName;
        this.speed = speed;
    }

    public static LegacyEntityAnimation fromResource(ResourceLocation id) {
        if (!TouhouLittleMaid.MOD_ID.equals(id.getResourceDomain())) {
            return null;
        }
        return switch (id.getResourcePath()) {
            case "animation/base/float/default.js" -> BOB;
            case "animation/base/dimension/default.js" -> DIMENSION;
            case "animation/base/time/day_night_hidden.js" -> DAY_NIGHT;
            case "animation/base/time/game_rotation.js" -> GAME_CLOCK;
            case "animation/base/time/system_rotation.js" -> SYSTEM_CLOCK;
            case "animation/base/random/select.js" -> RANDOM_SELECT;
            case "animation/base/rotation/reciprocate.js" -> RECIPROCATE;
            case "animation/base/rotation/x_high_speed.js" -> ROTATE_X_FAST;
            case "animation/base/rotation/x_normal_speed.js" -> ROTATE_X_NORMAL;
            case "animation/base/rotation/x_low_speed.js" -> ROTATE_X_SLOW;
            case "animation/base/rotation/y_high_speed.js" -> ROTATE_Y_FAST;
            case "animation/base/rotation/y_normal_speed.js" -> ROTATE_Y_NORMAL;
            case "animation/base/rotation/y_low_speed.js" -> ROTATE_Y_SLOW;
            case "animation/base/rotation/z_high_speed.js" -> ROTATE_Z_FAST;
            case "animation/base/rotation/z_normal_speed.js" -> ROTATE_Z_NORMAL;
            case "animation/base/rotation/z_low_speed.js" -> ROTATE_Z_SLOW;
            default -> null;
        };
    }

    @Override
    public void apply(EntityMaid maid, AnimatedGeoModel model, float age) {
        applyTo(maid, model, age);
    }

    public void applyTo(Entity entity, AnimatedGeoModel model, float age) {
        switch (this) {
            case BOB -> {
                float sine = (float) (0.8D * Math.sin(age * 0.1D));
                float cosine = (float) (0.8D * Math.cos(age * 0.1D));
                bob(model, "sinFloat", sine);
                bob(model, "cosFloat", cosine);
                bob(model, "_sinFloat", -sine);
                bob(model, "_cosFloat", -cosine);
            }
            case DIMENSION -> {
                setVisiblePair(model, "overWorld", entity.dimension == 0);
                setVisiblePair(model, "netherWorld", entity.dimension == -1);
                setVisiblePair(model, "endWorld", entity.dimension == 1);
            }
            case DAY_NIGHT -> {
                boolean night = dayTime(entity) >= 13000L;
                setHidden(model, "dayShow", night);
                setHidden(model, "nightShow", !night);
            }
            case GAME_CLOCK -> {
                long time = dayTime(entity);
                float hour = (float) Math.PI + (time / 1000L % 12L) * CLOCK_STEP * 5.0F;
                float minute = (time % 1000L / (50 / 3)) * CLOCK_STEP;
                clockHand(model, "gameHourRotation", hour);
                clockHand(model, "gameMinuteRotation", minute);
            }
            case SYSTEM_CLOCK -> {
                LocalTime time = LocalTime.now();
                clockHand(model, "systemHourRotation", time.getHour() % 12 * CLOCK_STEP * 5.0F);
                clockHand(model, "systemMinuteRotation", time.getMinute() * CLOCK_STEP);
                clockHand(model, "systemSecondRotation", time.getSecond() * CLOCK_STEP);
            }
            case RANDOM_SELECT -> selectVariant(entity, model);
            case RECIPROCATE -> {
                float angle = (float) (Math.cos(age * 0.3D) * 0.2D);
                rotate(model, "xReciprocate", 'x', angle);
                rotate(model, "yReciprocate", 'y', angle);
                rotate(model, "zReciprocate", 'z', angle);
            }
            default -> {
                float angle = (float) Math.toRadians((age * speed) % 360.0F);
                for (char suffix = 'A'; suffix <= 'E'; suffix++) {
                    rotate(model, spinPrefix + suffix, axis, angle);
                }
            }
        }
    }

    private static long dayTime(Entity entity) {
        return Math.floorMod(entity.worldObj.getWorldTime(), 24000L);
    }

    private static void selectVariant(Entity entity, AnimatedGeoModel model) {
        List<AnimatedGeoBone> variants = new ArrayList<>(5);
        for (int i = 1; i <= 5; i++) {
            AnimatedGeoBone variant = model.bones()
                .get("randomSelect" + i);
            if (variant != null) {
                variants.add(variant);
            }
        }
        if (!variants.isEmpty()) {
            long selected = Math.abs(
                entity.getUniqueID()
                    .getLeastSignificantBits() % variants.size());
            for (int i = 0; i < variants.size(); i++) {
                variants.get(i)
                    .setHidden(i != selected);
            }
        }
    }

    static void setVisiblePair(AnimatedGeoModel model, String prefix, boolean visible) {
        setHidden(model, prefix + "Show", !visible);
        setHidden(model, prefix + "Hidden", visible);
    }

    static void setHidden(AnimatedGeoModel model, String name, boolean hidden) {
        AnimatedGeoBone bone = model.bones()
            .get(name);
        if (bone != null) {
            bone.setHidden(hidden);
        }
    }

    private static void bob(AnimatedGeoModel model, String name, float offset) {
        AnimatedGeoBone bone = model.bones()
            .get(name);
        if (bone != null) {
            bone.setPositionY(bone.getInitialSnapshot().positionOffsetY - offset);
        }
    }

    private static void clockHand(AnimatedGeoModel model, String prefix, float angle) {
        rotate(model, prefix + "X", 'x', angle);
        rotate(model, prefix + "Y", 'y', angle);
        rotate(model, prefix + "Z", 'z', angle);
    }

    static void rotate(AnimatedGeoModel model, String name, char axis, float angle) {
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
