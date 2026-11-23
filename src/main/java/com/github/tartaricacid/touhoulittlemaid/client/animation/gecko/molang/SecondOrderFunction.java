package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import net.minecraft.entity.Entity;

import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang.functions.physics.IPhysics;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang.functions.physics.SecondOrder;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.function.ContextFunction;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExecutionContext;

public final class SecondOrderFunction extends ContextFunction<Entity> {

    @Override
    protected Object eval(ExecutionContext<IContext<Entity>> context, ArgumentCollection arguments) {
        String key = arguments.getAsString(context, 0);
        if (key == null || key.trim()
            .isEmpty()) {
            return 0.0F;
        }
        float input = arguments.getAsFloat(context, 1);
        float frequency = arguments.size() >= 3 ? arguments.getAsFloat(context, 2) : 1.0F;
        float coefficient = arguments.size() >= 4 ? arguments.getAsFloat(context, 3) : 1.0F;
        float response = arguments.size() >= 5 ? arguments.getAsFloat(context, 4) : 1.0F;
        PhysicsManager manager = context.entity()
            .geoInstance()
            .getPhysicsManager();
        IPhysics value = manager.get(key);
        if (value == null) {
            manager.put(key, new SecondOrder(input, frequency, coefficient, response));
            return input;
        }
        value.setArgs(input, frequency, coefficient, response);
        return value.getValue();
    }

    @Override
    public boolean validateArgumentSize(int size) {
        return size >= 2;
    }
}
