package com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.builtin.query;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.function.ContextFunction;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExecutionContext;

import net.minecraft.entity.Entity;

/** PORT: upstream geckolib3 query/PositionDelta for the 1.7.10 entity fields. */
public final class PositionDelta extends ContextFunction<Entity> {

    @Override
    protected Object eval(ExecutionContext<IContext<Entity>> context, ArgumentCollection arguments) {
        int axis = arguments.getAsInt(context, 0);
        float partial = context.entity()
            .animationEvent()
            .getPartialTick();
        Entity entity = context.entity()
            .entity();
        switch (axis) {
            case 0:
                return interpolate(entity.prevPosX, entity.posX, partial) - entity.prevPosX;
            case 1:
                return interpolate(entity.prevPosY, entity.posY, partial) - entity.prevPosY;
            case 2:
                return interpolate(entity.prevPosZ, entity.posZ, partial) - entity.prevPosZ;
            default:
                return null;
        }
    }

    @Override
    public boolean validateArgumentSize(int size) {
        return size == 1;
    }

    private static double interpolate(double previous, double current, float partial) {
        return previous + partial * (current - previous);
    }
}
