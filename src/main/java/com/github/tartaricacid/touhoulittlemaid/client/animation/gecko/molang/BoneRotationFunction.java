package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import net.minecraft.entity.Entity;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.function.ContextFunction;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.processor.IBone;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExecutionContext;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.binding.ObjectBinding;

public final class BoneRotationFunction extends ContextFunction<Entity> {

    @Override
    protected Object eval(ExecutionContext<IContext<Entity>> context, ArgumentCollection arguments) {
        String name = arguments.getAsString(context, 0);
        if (name == null || name.isEmpty()) {
            return ObjectBinding.EMPTY;
        }
        IBone bone = context.entity()
            .geoInstance()
            .getAnimationProcessor()
            .getBone(name);
        if (bone == null) {
            return ObjectBinding.EMPTY;
        }
        ObjectBinding binding = property -> {
            switch (property) {
                case "x":
                    return -Math.toDegrees(bone.getRotationX());
                case "y":
                    return -Math.toDegrees(bone.getRotationY());
                case "z":
                    return Math.toDegrees(bone.getRotationZ());
                default:
                    return null;
            }
        };
        return binding;
    }

    @Override
    public boolean validateArgumentSize(int size) {
        return size == 1;
    }
}
