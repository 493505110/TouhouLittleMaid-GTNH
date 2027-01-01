package com.github.tartaricacid.touhoulittlemaid.geckolib4.compat;

import net.minecraft.util.MathHelper;

/**
 * PORT: 1.7.10 stand-in for the 1.20 {@code Mth} math helper. Kept out of
 * {@code net.minecraft.*}; see {@link Direction}.
 */
public final class Mth {

    public static final float PI = (float) Math.PI;
    public static final float DEG_TO_RAD = (float) (Math.PI / 180.0D);
    public static final float RAD_TO_DEG = (float) (180.0D / Math.PI);

    private Mth() {}

    public static float lerp(float delta, float start, float end) {
        return start + delta * (end - start);
    }

    public static double lerp(double delta, double start, double end) {
        return start + delta * (end - start);
    }

    public static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static float wrapDegrees(float value) {
        return MathHelper.wrapAngleTo180_float(value);
    }

    public static float sqrt(float value) {
        return (float) Math.sqrt(value);
    }

    public static int floor(double value) {
        return MathHelper.floor_double(value);
    }

    public static int ceil(float value) {
        return MathHelper.ceiling_float_int(value);
    }

    public static int abs(int value) {
        return Math.abs(value);
    }

    public static float abs(float value) {
        return Math.abs(value);
    }

    public static double abs(double value) {
        return Math.abs(value);
    }

    public static float sin(float value) {
        return MathHelper.sin(value);
    }

    public static float cos(float value) {
        return MathHelper.cos(value);
    }
}
