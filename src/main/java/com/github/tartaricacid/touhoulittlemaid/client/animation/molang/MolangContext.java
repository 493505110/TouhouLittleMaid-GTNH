package com.github.tartaricacid.touhoulittlemaid.client.animation.molang;

import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * Variable and function bindings for {@link MolangExpression}.
 *
 * <p>
 * PORT: subset of upstream {@code geckolib3.core.molang.builtin.QueryBinding}
 * and {@code client/animation/gecko/molang/YSMBinding}. Only the variables
 * winefox actually uses are implemented; unknown names evaluate to 0 instead
 * of failing, matching GeckoLib's leniency.
 * </p>
 */
public final class MolangContext {

    private EntityMaid maid;
    private float partialTicks;
    private float animTime;

    public void set(EntityMaid maid, float partialTicks, float animTime) {
        this.maid = maid;
        this.partialTicks = partialTicks;
        this.animTime = animTime;
    }

    public double variable(String name) {
        if (maid == null) {
            return 0.0;
        }
        switch (name) {
            case "query.anim_time":
                return animTime;
            case "query.life_time":
                return (maid.ticksExisted + partialTicks) / 20.0;
            case "query.vertical_speed":
                return (maid.posY - maid.prevPosY) * 20.0;
            case "query.ground_speed": {
                double dx = (maid.posX - maid.prevPosX) * 20.0;
                double dz = (maid.posZ - maid.prevPosZ) * 20.0;
                return Math.sqrt(dx * dx + dz * dz);
            }
            case "query.health":
                return maid.getHealth();
            case "query.max_health":
                return maid.getMaxHealth();
            case "query.hurt_time":
                return maid.hurtTime;
            case "query.is_on_ground":
                return maid.onGround ? 1.0 : 0.0;
            case "query.is_in_water":
                return maid.isInWater() ? 1.0 : 0.0;
            case "query.is_sprinting":
                return maid.isSprinting() ? 1.0 : 0.0;
            case "query.is_riding":
                return maid.ridingEntity != null ? 1.0 : 0.0;
            case "query.body_x_rotation":
                return interpolate(maid.prevRotationPitch, maid.rotationPitch);
            case "query.body_y_rotation":
                return MathHelper.wrapAngleTo180_float(interpolate(maid.prevRenderYawOffset, maid.renderYawOffset));
            case "ysm.head_pitch":
                return interpolate(maid.prevRotationPitch, maid.rotationPitch);
            case "ysm.head_yaw":
                return MathHelper.wrapAngleTo180_float(
                    interpolate(maid.prevRotationYawHead, maid.rotationYawHead)
                        - interpolate(maid.prevRenderYawOffset, maid.renderYawOffset));
            case "ysm.has_mainhand":
                return maid.getHeldItem() != null ? 1.0 : 0.0;
            // 1.7.10 has no offhand slot in this port yet.
            case "ysm.has_offhand":
                return 0.0;
            case "ysm.is_close_eyes":
                return isCloseEyes() ? 1.0 : 0.0;
            case "math.pi":
                return Math.PI;
            case "math.e":
                return Math.E;
            default:
                return 0.0;
        }
    }

    public double call(String name, double[] args) {
        switch (name) {
            case "math.sin":
                return Math.sin(Math.toRadians(args[0]));
            case "math.cos":
                return Math.cos(Math.toRadians(args[0]));
            case "math.tan":
                return Math.tan(Math.toRadians(args[0]));
            case "math.asin":
                return Math.toDegrees(Math.asin(args[0]));
            case "math.acos":
                return Math.toDegrees(Math.acos(args[0]));
            case "math.atan":
                return Math.toDegrees(Math.atan(args[0]));
            case "math.atan2":
                return Math.toDegrees(Math.atan2(args[0], args[1]));
            case "math.abs":
                return Math.abs(args[0]);
            case "math.exp":
                return Math.exp(args[0]);
            case "math.ln":
                return Math.log(args[0]);
            case "math.sqrt":
                return Math.sqrt(args[0]);
            case "math.pow":
                return Math.pow(args[0], args[1]);
            case "math.mod":
                return args[0] % args[1];
            case "math.clamp":
                return Math.max(args[1], Math.min(args[2], args[0]));
            case "math.min":
                return Math.min(args[0], args[1]);
            case "math.max":
                return Math.max(args[0], args[1]);
            case "math.floor":
                return Math.floor(args[0]);
            case "math.ceil":
                return Math.ceil(args[0]);
            case "math.round":
                return Math.round(args[0]);
            case "math.trunc":
                return (long) args[0];
            case "math.lerp":
                return args[0] + (args[1] - args[0]) * args[2];
            default:
                return 0.0;
        }
    }

    /** Upstream {@code getEyeCloseState}: a blink window every 90 ticks. */
    private boolean isCloseEyes() {
        long phase = Math.abs(
            maid.getUniqueID()
                .getLeastSignificantBits())
            % 10;
        double remainder = (maid.ticksExisted + phase) % 90;
        return remainder > 85.0 && remainder < 90.0;
    }

    private float interpolate(float previous, float current) {
        return previous + partialTicks * (current - previous);
    }
}
