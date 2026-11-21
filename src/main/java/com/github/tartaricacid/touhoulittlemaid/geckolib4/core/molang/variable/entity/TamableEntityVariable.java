package com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.variable.entity;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.variable.IValueEvaluator;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.variable.LambdaVariable;
import net.minecraft.entity.passive.EntityTameable;

public class TamableEntityVariable extends LambdaVariable<EntityTameable> {
    public TamableEntityVariable(IValueEvaluator<?, IContext<EntityTameable>> evaluator) {
        super(evaluator);
    }

    @Override
    protected boolean validateContext(IContext<?> context) {
        return context.entity() instanceof EntityTameable;
    }
}
