package com.github.tartaricacid.touhoulittlemaid.client.animation;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * Animation states ported from upstream {@code AnimationRegister}.
 *
 * <p>
 * States are evaluated highest priority first by
 * {@link MaidAnimationController}. If the loaded model does not contain a
 * clip with the state name, the state is skipped, so a subset model such as
 * winefox still works (it has no {@code ladder_*} or {@code swim} clips).
 * </p>
 *
 * <p>
 * PORT: upstream {@code client/animation/gecko/AnimationRegister.java}.
 * 1.20 {@code Pose.SLEEPING} / {@code isVisuallySwimming()} / Joy entities do
 * not exist here yet, so those states are not registered.
 * </p>
 */
public final class MaidAnimationStates {

    public static final int HIGHEST = 0;
    public static final int HIGH = 1;
    public static final int NORMAL = 2;
    public static final int LOW = 3;
    public static final int LOWEST = 4;

    private static final float MIN_SPEED = 0.05F;

    private MaidAnimationStates() {}

    public static void register(MaidAnimationController controller) {
        controller.register("death", HIGHEST, false, maid -> maid.deathTime > 0 || maid.isDead);
        controller.register("ladder_up", HIGHEST, true, maid -> maid.isOnLadder() && verticalSpeed(maid) > 0);
        controller.register("ladder_stillness", HIGHEST, true, maid -> maid.isOnLadder() && verticalSpeed(maid) == 0);
        controller.register("ladder_down", HIGHEST, true, maid -> maid.isOnLadder() && verticalSpeed(maid) < 0);

        controller.register("chair", HIGH, true, maid -> maid.ridingEntity != null);
        controller.register("sit", HIGH, true, EntityMaid::isSitting);

        controller.register("swim_stand", NORMAL, true, EntityMaid::isInWater);
        controller.register("attacked", NORMAL, false, maid -> maid.hurtTime > 0);
        controller.register("jump", NORMAL, false, maid -> !maid.onGround && !maid.isInWater());

        controller.register("run", LOW, true, maid -> maid.onGround && maid.isSprinting());
        controller.register("walk", LOW, true, maid -> maid.onGround && maid.limbSwingAmount > MIN_SPEED);

        controller.register("idle", LOWEST, true, maid -> true);

        // Overlay tracks: applied on top of the main state, in registration
        // order. PORT: upstream predicateSwing / predicateArmor.
        controller.registerOverlay("swing_hand", false, maid -> maid.isSwingInProgress);
        controller.registerOverlay(
            "head:default",
            true,
            maid -> maid.getMaidInventory()
                .getStackInSlot(MaidInventory.HEAD) != null);
    }

    /** Upstream uses {@code 20 * (y - yo)}; 1.7.10 exposes the same as prevPosY. */
    private static float verticalSpeed(EntityMaid maid) {
        return 20.0F * (float) (maid.posY - maid.prevPosY);
    }
}
