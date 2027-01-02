package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import com.github.tartaricacid.touhoulittlemaid.compat.immersivemelodies.client.ImmersiveMelodiesCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.binding.ContextBinding;

public final class CtrlBinding extends ContextBinding {

    public static final CtrlBinding INSTANCE = new CtrlBinding();

    private CtrlBinding() {
        livingEntityVar("im_pitch", ctx -> maid(ctx) == null ? 0F : ImmersiveMelodiesCompat.pitch(maid(ctx)));
        livingEntityVar("im_volume", ctx -> maid(ctx) == null ? 0F : ImmersiveMelodiesCompat.volume(maid(ctx)));
        livingEntityVar("im_current", ctx -> maid(ctx) == null ? 0F : ImmersiveMelodiesCompat.current(maid(ctx)));
        livingEntityVar("im_delta", ctx -> maid(ctx) == null ? 0L : ImmersiveMelodiesCompat.delta(maid(ctx)));
        livingEntityVar("im_time", ctx -> maid(ctx) == null ? 0L : ImmersiveMelodiesCompat.time(maid(ctx)));
    }

    private static EntityMaid maid(
        com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext<?> ctx) {
        return ctx.entity() instanceof EntityMaid entity ? entity : null;
    }
}
