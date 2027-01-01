package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.binding.ContextBinding;

public final class CtrlBinding extends ContextBinding {

    public static final CtrlBinding INSTANCE = new CtrlBinding();

    private CtrlBinding() {
        livingEntityVar("im_pitch", ctx -> 0.0F);
        livingEntityVar("im_volume", ctx -> 0.0F);
        livingEntityVar("im_current", ctx -> 0.0F);
        livingEntityVar("im_delta", ctx -> 0L);
        livingEntityVar("im_time", ctx -> 0L);
    }
}
