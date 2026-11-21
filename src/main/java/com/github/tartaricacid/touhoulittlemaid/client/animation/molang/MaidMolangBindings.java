package com.github.tartaricacid.touhoulittlemaid.client.animation.molang;

import net.minecraft.util.MathHelper;

import com.eliotlash.mclib.math.GeckoVariable;
import com.eliotlash.molang.MolangParser;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.molang.MolangRegistrar;

/**
 * PORT: upstream {@code client/animation/gecko/molang/YSMBinding} plus the
 * extra query variables winefox uses.
 *
 * <p>
 * Geckolib 3 registers {@code query.health / max_health / ground_speed /
 * anim_time / ...} itself, but not {@code query.vertical_speed} or the
 * {@code ysm.*} namespace. They are registered once and then written every
 * frame from {@code MaidGeoModel.setMolangQueries}.
 * </p>
 */
public final class MaidMolangBindings {

    private static final String VERTICAL_SPEED = "query.vertical_speed";
    private static final String HEAD_YAW = "ysm.head_yaw";
    private static final String HEAD_PITCH = "ysm.head_pitch";
    private static final String HAS_MAINHAND = "ysm.has_mainhand";
    private static final String HAS_OFFHAND = "ysm.has_offhand";
    private static final String IS_CLOSE_EYES = "ysm.is_close_eyes";

    private MaidMolangBindings() {}

    public static void init() {
        MolangParser parser = MolangRegistrar.getParser();
        register(parser, VERTICAL_SPEED);
        register(parser, HEAD_YAW);
        register(parser, HEAD_PITCH);
        register(parser, HAS_MAINHAND);
        register(parser, HAS_OFFHAND);
        register(parser, IS_CLOSE_EYES);
    }

    public static void update(MolangParser parser, EntityMaid maid, double animTime) {
        parser.setValue(VERTICAL_SPEED, (maid.posY - maid.prevPosY) * 20.0D);
        parser.setValue(HEAD_YAW, MathHelper.wrapAngleTo180_float(maid.rotationYawHead - maid.renderYawOffset));
        parser.setValue(HEAD_PITCH, maid.rotationPitch);
        parser.setValue(HAS_MAINHAND, maid.getHeldItem() != null ? 1.0D : 0.0D);
        // 1.7.10 has no offhand slot on the entity; the port keeps the value 0.
        parser.setValue(HAS_OFFHAND, 0.0D);
        parser.setValue(IS_CLOSE_EYES, isCloseEyes(maid) ? 1.0D : 0.0D);
    }

    /** Upstream {@code getEyeCloseState}: a blink window every 90 ticks. */
    private static boolean isCloseEyes(EntityMaid maid) {
        long phase = Math.abs(
            maid.getUniqueID()
                .getLeastSignificantBits())
            % 10;
        double remainder = (maid.ticksExisted + phase) % 90;
        return remainder > 85.0D && remainder < 90.0D;
    }

    private static void register(MolangParser parser, String name) {
        parser.register(new GeckoVariable(name, 0.0D));
    }
}
