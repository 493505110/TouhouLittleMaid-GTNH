package com.github.tartaricacid.touhoulittlemaid.client.animation;

import net.minecraft.entity.item.EntityBoat;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModels;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.PlayState;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.builder.AnimationBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.event.predicate.AnimationEvent;

/**
 * PORT: upstream {@code client/animation/gecko/AnimationRegister} and the
 * matching predicates in {@code AnimationManager}.
 *
 * <p>
 * The 1.20 manager walks priority buckets and sets one main clip; parallel
 * controllers (swing, use, armor, ...) are evaluated independently by Geckolib
 * and overwrite the same bone channels. This class keeps that split: every
 * predicate below is a Geckolib {@code IAnimationPredicate}.
 * </p>
 *
 * <p>
 * States whose 1.20 trigger does not exist on 1.7.10 are not registered:
 * sleep ({@code Pose.SLEEPING}), swim ({@code isVisuallySwimming}), the Joy
 * furniture states (gomoku/bookshelf/computer/keyboard/picnic), beg,
 * game_win/game_lost and pick_up_snowball.
 * </p>
 */
public final class MaidGeckoAnimations {

    private static final float MIN_SPEED = 0.05F;

    private MaidGeckoAnimations() {}

    public static PlayState main(AnimationEvent<EntityMaid> event) {
        EntityMaid maid = event.getAnimatable();
        if (maid == null) {
            return PlayState.STOP;
        }
        if (playIf(event, "death", false, maid.deathTime > 0 || maid.isDead)) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "ladder_up", true, maid.isOnLadder() && verticalSpeed(maid) > 0)) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "ladder_stillness", true, maid.isOnLadder() && verticalSpeed(maid) == 0)) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "ladder_down", true, maid.isOnLadder() && verticalSpeed(maid) < 0)) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "boat", true, maid.ridingEntity instanceof EntityBoat)) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "chair", true, maid.ridingEntity != null)) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "sit", true, maid.isSitting())) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "swim_stand", true, maid.isInWater())) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "attacked", false, maid.hurtTime > 0)) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "jump", false, !maid.onGround && !maid.isInWater())) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "run", true, maid.onGround && maid.isSprinting())) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "walk", true, maid.onGround && event.getLimbSwingAmount() > MIN_SPEED)) {
            return PlayState.CONTINUE;
        }
        if (playIf(event, "idle", true, true)) {
            return PlayState.CONTINUE;
        }
        return PlayState.STOP;
    }

    /** PORT: upstream {@code predicateSwing}. */
    public static PlayState swing(AnimationEvent<EntityMaid> event) {
        EntityMaid maid = event.getAnimatable();
        if (maid != null && maid.isSwingInProgress && playIf(event, "swing_hand", false, true)) {
            return PlayState.CONTINUE;
        }
        return PlayState.STOP;
    }

    /**
     * PORT: upstream {@code predicateArmor(slot)}. The clip name is
     * {@code <slot>:default}; models that only ship a head overlay simply
     * return STOP for the other slots.
     *
     * <p>
     * Upstream {@code predicateUse} is not ported yet: 1.7.10 only exposes
     * {@code isUsingItem()} on {@code EntityPlayer}, so a non-player maid has
     * no item-in-use state to test.
     * </p>
     */
    public static PlayState armor(AnimationEvent<EntityMaid> event, int slot, String slotName) {
        EntityMaid maid = event.getAnimatable();
        if (maid == null) {
            return PlayState.STOP;
        }
        ItemStack stack = maid.getMaidInventory()
            .getStackInSlot(slot);
        if (stack != null && playIf(event, slotName + ":default", true, true)) {
            return PlayState.CONTINUE;
        }
        return PlayState.STOP;
    }

    /**
     * PORT: upstream's parallel controllers. These clips only touch hidden
     * parts: {@code parallel3} scales the fox mask to 0 and {@code parallel1}
     * scales the whole fox form to 0 unless health is below 20%.
     */
    public static PlayState parallel1(AnimationEvent<EntityMaid> event) {
        return loopIfPresent(event, "parallel1");
    }

    /** PORT: upstream {@code parallel2} (ear sway). */
    public static PlayState parallel2(AnimationEvent<EntityMaid> event) {
        return loopIfPresent(event, "parallel2");
    }

    /** Mask stays hidden unless a head armor item plays {@code head:default}. */
    public static PlayState parallel3(AnimationEvent<EntityMaid> event) {
        EntityMaid maid = event.getAnimatable();
        if (maid == null || maid.getMaidInventory()
            .getStackInSlot(MaidInventory.HEAD) != null) {
            return PlayState.STOP;
        }
        return loopIfPresent(event, "parallel3");
    }

    /** PORT: upstream {@code pre_parallel0} (blink + tail sway). */
    public static PlayState preParallel0(AnimationEvent<EntityMaid> event) {
        return loopIfPresent(event, "pre_parallel0");
    }

    /** PORT: upstream {@code pre_parallel1} (long hair + second head). */
    public static PlayState preParallel1(AnimationEvent<EntityMaid> event) {
        return loopIfPresent(event, "pre_parallel1");
    }

    private static PlayState loopIfPresent(AnimationEvent<EntityMaid> event, String name) {
        EntityMaid maid = event.getAnimatable();
        if (maid != null && MaidModels.getAnimation(maid.getSkinId(), name) != null) {
            event.getController()
                .setAnimation(new AnimationBuilder().addAnimation(name, true));
            return PlayState.CONTINUE;
        }
        return PlayState.STOP;
    }

    /** PORT: upstream {@code predicatePassengerAnimation}. */
    public static PlayState passenger(AnimationEvent<EntityMaid> event) {
        EntityMaid maid = event.getAnimatable();
        if (maid != null && maid.riddenByEntity != null && playIf(event, "passenger", true, true)) {
            return PlayState.CONTINUE;
        }
        return PlayState.STOP;
    }

    /**
     * Sets the clip when the condition passes and the model actually contains
     * it. Winefox lacks the ladder/boat clips, so a missing clip must behave
     * like an absent state rather than freezing the model.
     */
    private static boolean playIf(AnimationEvent<EntityMaid> event, String name, boolean loop, boolean condition) {
        EntityMaid maid = event.getAnimatable();
        if (!condition || maid == null || MaidModels.getAnimation(maid.getSkinId(), name) == null) {
            return false;
        }
        event.getController()
            .setAnimation(new AnimationBuilder().addAnimation(name, loop));
        return true;
    }

    /** Upstream uses {@code 20 * (y - yo)}; 1.7.10 exposes the same as prevPosY. */
    private static float verticalSpeed(EntityMaid maid) {
        return 20.0F * (float) (maid.posY - maid.prevPosY);
    }
}
