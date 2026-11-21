package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko;

import java.util.function.BiPredicate;

import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.ILoopType;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;

/**
 * PORT: upstream {@code client/animation/gecko/AnimationRegister}.
 *
 * <p>
 * Registers the named maid states and their priorities. 1.20 predicates use
 * {@code getPose()} / {@code isVisuallySwimming()}; 1.7.10 has neither, so
 * {@code sleep} is not registered and {@code swim} approximates visual
 * swimming with "in water and sprinting".
 * </p>
 */
public final class AnimationRegister {

    private static final double MIN_SPEED = 0.05;
    /** 1.7.10's {@code Type#getTypeName()} for the joy blocks. */
    private static final String JOY_GOMOKU = "Gomoku";
    private static final String JOY_BOOKSHELF = "BookShelf";
    private static final String JOY_COMPUTER = "Computer";
    private static final String JOY_KEYBOARD = "Keyboard";
    private static final String JOY_PICNIC = "OnHomeMeal";

    private static boolean registered;

    private AnimationRegister() {}

    public static void registerAnimationState() {
        if (registered) {
            return;
        }
        registered = true;

        register(
            "death",
            ILoopType.EDefaultLoopTypes.PLAY_ONCE,
            Priority.HIGHEST,
            (maid, event) -> maid.deathTime > 0 || maid.isDead);

        // PORT: upstream registers a HIGHEST "sleep" state for Pose.SLEEPING.
        // 1.7.10 maids do not sleep in beds; the state is absent.
        // PORT: upstream isVisuallySwimming(); approximated by sprinting in
        // water, which is what vanilla 1.7.10 shows for swimming players.
        register("swim", Priority.HIGHEST, (maid, event) -> maid.isInWater() && maid.isSprinting());

        register("ladder_up", Priority.HIGHEST, (maid, event) -> maid.isOnLadder() && maid.motionY > 0.001D);
        register(
            "ladder_stillness",
            Priority.HIGHEST,
            (maid, event) -> maid.isOnLadder() && Math.abs(maid.motionY) <= 0.001D);
        register("ladder_down", Priority.HIGHEST, (maid, event) -> maid.isOnLadder() && maid.motionY < -0.001D);

        register("gomoku", Priority.HIGH, (maid, event) -> sitInJoy(maid, JOY_GOMOKU));
        register("bookshelf", Priority.HIGH, (maid, event) -> sitInJoy(maid, JOY_BOOKSHELF));
        register("computer", Priority.HIGH, (maid, event) -> sitInJoy(maid, JOY_COMPUTER));
        register("keyboard", Priority.HIGH, (maid, event) -> sitInJoy(maid, JOY_KEYBOARD));
        register("picnic", Priority.HIGH, (maid, event) -> sitInJoy(maid, JOY_PICNIC));

        register(
            "boat",
            Priority.HIGH,
            (maid, event) -> maid.ridingEntity instanceof net.minecraft.entity.item.EntityBoat);
        register("chair", Priority.HIGH, (maid, event) -> maid.ridingEntity != null);
        register("sit", Priority.HIGH, (maid, event) -> maid.isSitting());

        register("swim_stand", Priority.NORMAL, (maid, event) -> maid.isInWater());
        register(
            "attacked",
            ILoopType.EDefaultLoopTypes.PLAY_ONCE,
            Priority.NORMAL,
            (maid, event) -> maid.hurtTime > 0);
        register("jump", Priority.NORMAL, (maid, event) -> !maid.onGround && !maid.isInWater());

        register("run", Priority.LOW, (maid, event) -> maid.onGround && maid.isSprinting());
        register("walk", Priority.LOW, (maid, event) -> maid.onGround && maid.limbSwingAmount > MIN_SPEED);

        register("idle", Priority.LOWEST, (maid, event) -> true);
    }

    private static boolean sitInJoy(EntityMaid maid, String joyType) {
        return maid.ridingEntity instanceof EntitySit && joyType.equals(((EntitySit) maid.ridingEntity).getJoyType());
    }

    private static void register(String animationName, ILoopType loopType, int priority,
        BiPredicate<EntityMaid, AnimationEvent<MaidAnimatable>> predicate) {
        AnimationManager.getInstance()
            .register(new AnimationState(animationName, loopType, priority, predicate));
    }

    private static void register(String animationName, int priority,
        BiPredicate<EntityMaid, AnimationEvent<MaidAnimatable>> predicate) {
        register(animationName, ILoopType.EDefaultLoopTypes.LOOP, priority, predicate);
    }
}
