package com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.variable.entity;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.variable.IValueEvaluator;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.variable.LambdaVariable;
import net.minecraft.entity.EntityLivingBase;

public class LivingEntityVariable extends LambdaVariable<EntityLivingBase> {
    public LivingEntityVariable(IValueEvaluator<?, IContext<EntityLivingBase>> evaluator) {
        super(evaluator);
    }

    @Override
    protected boolean validateContext(IContext<?> context) {
        return context.entity() instanceof EntityLivingBase;
    }
}
