package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import java.util.function.ToDoubleFunction;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.function.ContextFunction;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.util.StringPool;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.processor.IBone;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExecutionContext;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.Struct;

// PORT: upstream client/animation/gecko/molang/functions/BoneParamFunction and transform queries.
final class BoneTransformFunction extends ContextFunction<Object> {

    private final ToDoubleFunction<IBone> x;
    private final ToDoubleFunction<IBone> y;
    private final ToDoubleFunction<IBone> z;

    BoneTransformFunction(ToDoubleFunction<IBone> x, ToDoubleFunction<IBone> y, ToDoubleFunction<IBone> z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    protected Object eval(ExecutionContext<IContext<Object>> context, ArgumentCollection arguments) {
        IBone bone = context.entity()
            .geoInstance()
            .getAnimationProcessor()
            .getBone(arguments.getAsString(context, 0));
        return bone == null ? null : new BoneTransform(bone, this);
    }

    @Override
    public boolean validateArgumentSize(int size) {
        return size == 1;
    }

    private record BoneTransform(IBone bone, BoneTransformFunction transform) implements Struct {

        private static final int X = StringPool.computeIfAbsent("x");
        private static final int Y = StringPool.computeIfAbsent("y");
        private static final int Z = StringPool.computeIfAbsent("z");

        @Override
        public Object getProperty(int name) {
            if (name == X) {
                return transform.x.applyAsDouble(bone);
            }
            if (name == Y) {
                return transform.y.applyAsDouble(bone);
            }
            return name == Z ? transform.z.applyAsDouble(bone) : null;
        }

        @Override
        public void putProperty(int name, Object value) {}

        @Override
        public Struct copy() {
            return this;
        }
    }
}
