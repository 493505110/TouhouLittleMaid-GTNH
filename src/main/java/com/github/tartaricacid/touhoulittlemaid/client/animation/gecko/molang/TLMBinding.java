package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.binding.ContextBinding;

public final class TLMBinding extends ContextBinding {

    public static final TLMBinding INSTANCE = new TLMBinding();

    private TLMBinding() {
        maidEntityVar(
            "is_begging",
            ctx -> ctx.entity()
                .isBegging());
        maidEntityVar(
            "is_sitting",
            ctx -> ctx.entity()
                .isSitting());
        maidEntityVar(
            "has_backpack",
            ctx -> ctx.entity()
                .getAvailableBackpackIndex() > MaidInventory.EQUIPMENT_SLOTS);
    }
}
