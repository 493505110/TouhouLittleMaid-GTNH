package com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.variable;

public interface IValueEvaluator<TValue, TContext> {
    TValue eval(TContext ctx);
}
