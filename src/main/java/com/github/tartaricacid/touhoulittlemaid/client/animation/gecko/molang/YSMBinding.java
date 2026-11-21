package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import net.minecraft.entity.EntityLivingBase;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.binding.ContextBinding;

/** Minimal YSM bindings for the 1.7.10 port (winefox only). */
public class YSMBinding extends ContextBinding {

    public static final YSMBinding INSTANCE = new YSMBinding();

    private YSMBinding() {
        var("head_yaw", ctx -> ctx.data().netHeadYaw);
        var("head_pitch", ctx -> ctx.data().headPitch);
        livingEntityVar(
            "has_mainhand",
            ctx -> ctx.entity()
                .getHeldItem() != null ? 1.0D : 0.0D);
        livingEntityVar(
            "has_offhand",
            ctx -> ctx.entity() instanceof EntityMaid maid && maid.getItemInHand(MaidInventory.OFF_HAND) != null ? 1.0D
                : 0.0D);
        livingEntityVar("is_close_eyes", ctx -> isCloseEyes(ctx.entity()) ? 1.0D : 0.0D);
    }

    private static boolean isCloseEyes(EntityLivingBase entity) {
        long phase = Math.abs(
            entity.getUniqueID()
                .getLeastSignificantBits())
            % 10;
        double remainder = (entity.ticksExisted + phase) % 90;
        return remainder > 85.0D && remainder < 90.0D;
    }
}
