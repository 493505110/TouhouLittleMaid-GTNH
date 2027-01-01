package com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.builtin.query;

import net.minecraft.entity.Entity;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.function.ContextFunction;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExecutionContext;

// PORT: upstream geckolib3/core/molang/builtin/query/Position — use prevPos and pos in 1.7.10.
public final class Position extends ContextFunction<Entity> {

    @Override
    protected boolean validateContext(IContext<?> context) {
        return context.entity() instanceof Entity;
    }

    @Override
    protected Object eval(ExecutionContext<IContext<Entity>> context, ArgumentCollection arguments) {
        int axis = arguments.getAsInt(context, 0);
        float partial = context.entity().animationEvent().getPartialTick();
        Entity entity = context.entity().entity();
        return switch (axis) {
            case 0 -> interpolate(entity.prevPosX, entity.posX, partial);
            case 1 -> interpolate(entity.prevPosY, entity.posY, partial);
            case 2 -> interpolate(entity.prevPosZ, entity.posZ, partial);
            default -> null;
        };
    }

    @Override
    public boolean validateArgumentSize(int size) {
        return size == 1;
    }

    private static double interpolate(double previous, double current, float partial) {
        return previous + partial * (current - previous);
    }
}
