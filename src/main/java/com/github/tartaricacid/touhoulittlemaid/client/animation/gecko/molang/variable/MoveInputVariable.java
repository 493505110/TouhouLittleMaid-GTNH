package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang.variable;

import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;

// PORT: upstream client/animation/gecko/molang/variable/MoveInputVariable — use 1.7.10 position and yaw fields.
public final class MoveInputVariable {

    private MoveInputVariable() {}

    public static double getVertical(IContext<Entity> context) {
        double angle = relativeMoveAngle(context);
        return Double.isNaN(angle) ? 0 : Math.cos(angle);
    }

    public static double getHorizontal(IContext<Entity> context) {
        double angle = relativeMoveAngle(context);
        return Double.isNaN(angle) ? 0 : Math.sin(angle);
    }

    private static double relativeMoveAngle(IContext<Entity> context) {
        Entity entity = context.entity();
        float partial = context.animationEvent()
            .getPartialTick();
        double x = partial * (entity.posX - entity.prevPosX);
        double z = partial * (entity.posZ - entity.prevPosZ);
        if (x * x + z * z < 1.0E-8) {
            return Double.NaN;
        }
        float yaw = entity.prevRotationYaw
            + partial * MathHelper.wrapAngleTo180_float(entity.rotationYaw - entity.prevRotationYaw);
        return Math.atan2(z, x) - Math.toRadians(90 + yaw);
    }
}
