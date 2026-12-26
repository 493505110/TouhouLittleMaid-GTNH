// MIT. Pure JVM regression for the real Gecko maid action predicates and animation controller.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.AnimationManager;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.AnimationState;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.PlayState;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.Animation;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.ILoopType;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.controller.AnimationController;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.keyframe.event.EventKeyFrame;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.value.IValue;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExpressionEvaluator;

import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import sun.misc.Unsafe;

public final class GeckoActionAnimationSmoke {

    private static final ResourceLocation ANIMATIONS = new ResourceLocation("smoke", "actions");
    private static int checks;

    private GeckoActionAnimationSmoke() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || !"fishing".equals(args[0])) {
            instructions();
            loopInstructions();
            repeatedSwing();
            continuousSwing();
        }
        fishingHold();
        System.out.println("GECKO_ACTION_ANIMATION_SMOKE PASS checks=" + checks);
    }

    private static void loopInstructions() throws Exception {
        Fixture f = new Fixture(true);
        f.maid.hookActive = true;
        List<Integer> seen = new ArrayList<>();
        for (int tick : new int[] { 0, 3 }) {
            f.animatable.clips.get("hold_mainhand:fishing").customInstructionKeyframes
                .add(new EventKeyFrame<>(tick, new IValue[] { context -> {
                    seen.add(tick);
                    return 1;
                } }));
        }
        f.tick(0);
        f.tick(2);
        f.tick(6);
        check(seen.equals(List.of(0, 3, 0)), "loop flush and restart " + seen);
        f.tick(6);
        check(seen.equals(List.of(0, 3, 0)), "no duplicate on repeated loop tick " + seen);
    }

    private static void instructions() throws Exception {
        Fixture f = new Fixture(false);
        List<Integer> seen = new ArrayList<>();
        Animation clip = f.animatable.clips.get("swing_hand");
        for (int tick : new int[] { 0, 1, 2, 3 }) {
            clip.customInstructionKeyframes.add(new EventKeyFrame<>(tick, new IValue[] { context -> {
                seen.add(tick);
                return 1;
            } }));
        }
        f.maid.handleHealthUpdate((byte) 60);
        f.tick(0);
        f.maid.swingProgressInt = 1;
        f.tick(2);
        check(seen.equals(List.of(0)), "first instruction " + seen);
        f.controller.process(4, f.event, f.evaluator, List.of(), false, false, false);
        check(seen.equals(List.of(0)), "unscheduled render skips instructions " + seen);
        f.tick(4);
        f.tick(4);
        check(seen.equals(List.of(0, 1, 2)), "catch up once in order " + seen);
        f.tick(5);
        f.tick(6);
        check(seen.equals(List.of(0, 1, 2, 3)), "last scheduled instruction " + seen);
        f.maid.isSwingInProgress = false;
        f.tick(10);
        f.maid.handleHealthUpdate((byte) 60);
        f.maid.swingProgressInt = 0;
        f.tick(20);
        f.maid.swingProgressInt = 1;
        f.tick(22);
        check(seen.equals(List.of(0, 1, 2, 3, 0)), "replay resets cursor " + seen);
    }

    private static void repeatedSwing() throws Exception {
        Fixture f = new Fixture(false);
        f.maid.handleHealthUpdate((byte) 60);
        check(f.maid.swingProgressInt == -1 && f.maid.isSwingInProgress, "native main-hand status starts at -1");
        f.tick(0);
        f.maid.swingProgressInt = 1;
        f.tick(2);
        f.tick(6);
        check(f.controller.getAnimationState() == AnimationState.STOPPED, "first one-shot completes");
        f.maid.isSwingInProgress = false;
        f.tick(10);
        f.maid.handleHealthUpdate((byte) 60);
        f.maid.swingProgressInt = 0;
        f.tick(20);
        check(f.controller.getAnimationState() == AnimationState.TRANSITIONING, "repeated main-hand swing restarts");
        check(f.controller.tickOffset == 20, "repeated swing resets the controller clock");
        f.maid.swingProgressInt = 1;
        f.tick(22);
        check(f.controller.getAnimationState() == AnimationState.RUNNING, "repeated swing advances");
        f.tick(26);
        check(f.controller.getAnimationState() == AnimationState.STOPPED, "repeated one-shot completes");
        f.maid.handleHealthUpdate((byte) 61);
        f.tick(30);
        check(f.maid.getSwingingHand() == MaidInventory.OFF_HAND, "native offhand status selects offhand");
        check("swing_offhand".equals(f.controller.getCurrentAnimation().animationName), "offhand clip selected");
    }

    private static void continuousSwing() throws Exception {
        Fixture f = new Fixture(false);
        f.maid.handleHealthUpdate((byte) 60);
        f.tick(0);
        f.maid.swingProgressInt = 3;
        f.tick(2);
        check(f.controller.getAnimationState() == AnimationState.RUNNING, "initial swing runs before retrigger");
        f.maid.handleHealthUpdate((byte) 60);
        f.tick(3);
        check(
            f.controller.getAnimationState() == AnimationState.TRANSITIONING,
            "same-hand in-progress retrigger restarts");
        check(f.controller.tickOffset == 3, "continuous retrigger resets clock at native -1 counter");
        f.animatable.clips.remove("swing_hand");
        check(
            f.manager.predicateSwing(f.event) == PlayState.STOP,
            "missing swing clip stops safely without empty clip");
    }

    private static void fishingHold() throws Exception {
        Fixture f = new Fixture(true);
        f.maid.hookActive = true;
        f.tick(0);
        check(
            "hold_mainhand:fishing".equals(f.controller.getCurrentAnimation().animationName),
            "active hook outranks ordinary hold");
        f.maid.hookActive = false;
        f.tick(2);
        check(
            "hold_mainhand:empty".equals(f.controller.getCurrentAnimation().animationName),
            "retrieved hook returns to ordinary hold");
        f.maid.hookActive = true;
        f.maid.handleHealthUpdate((byte) 61);
        f.tick(4);
        check(
            "hold_mainhand:empty".equals(f.controller.getCurrentAnimation().animationName),
            "offhand swing suppresses special fishing hold");
        f.maid.isSwingInProgress = false;
        f.maid.usingItem = true;
        f.maid.usedHand = MaidInventory.OFF_HAND;
        f.tick(6);
        check(
            "hold_mainhand:empty".equals(f.controller.getCurrentAnimation().animationName),
            "offhand use suppresses special fishing hold");
        f.maid.usingItem = false;
        f.animatable.clips.remove("hold_mainhand:fishing");
        f.tick(8);
        check(
            "hold_mainhand:empty".equals(f.controller.getCurrentAnimation().animationName),
            "missing fishing clip falls back safely");
        f.maid.handleHealthUpdate((byte) 60);
        check(f.manager.predicateMainhandHold(f.event) == PlayState.STOP, "main-hand swing retains action priority");
    }

    private static void check(boolean value, String detail) {
        if (!value) throw new AssertionError(detail);
        checks++;
    }

    private static Animation clip(String name, double length) {
        return new Animation(
            name,
            length,
            ILoopType.EDefaultLoopTypes.PLAY_ONCE,
            new ReferenceArrayList<>(),
            new ReferenceArrayList<>(),
            new ReferenceArrayList<>(),
            new ReferenceArrayList<>());
    }

    private static final class Fixture {

        final ProbeMaid maid;
        final ProbeAnimatable animatable;
        final AnimationManager manager = new AnimationManager();
        final AnimationController<MaidAnimatable> controller;
        final AnimationEvent<MaidAnimatable> event;
        final ExpressionEvaluator<AnimationContext<?>> evaluator;
        boolean firstTick = true;

        Fixture(boolean hold) throws Exception {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            maid = (ProbeMaid) ((Unsafe) field.get(null)).allocateInstance(ProbeMaid.class);
            animatable = new ProbeAnimatable(maid);
            animatable.clips.put("swing_hand", clip("swing_hand", 4));
            animatable.clips.put("swing_offhand", clip("swing_offhand", 4));
            animatable.clips.put("hold_mainhand:fishing", clip("hold_mainhand:fishing", 4));
            animatable.clips.put("hold_mainhand:empty", clip("hold_mainhand:empty", 4));
            // Intentionally omit empty: restarting an action must not require a model-specific reset clip.
            ConditionManager.clear();
            ConditionManager.addTest(ANIMATIONS, "hold_mainhand:empty");
            controller = new AnimationController<>(
                animatable,
                hold ? "hold" : "swing",
                2,
                hold ? manager::predicateMainhandHold : manager::predicateSwing);
            event = new AnimationEvent<>(animatable, 0, 0, 0, false, List.of());
            event.setController(controller);
            evaluator = ExpressionEvaluator.evaluator(new AnimationContext<>(null, animatable, event, null));
        }

        void tick(int tick) {
            controller.isJustStarting = firstTick;
            controller.process(tick, event, evaluator, List.of(), false, false, true);
            firstTick = false;
        }
    }

    private static final class ProbeAnimatable extends MaidAnimatable {

        private final ProbeMaid maid;
        final Map<String, Animation> clips = new HashMap<>();

        ProbeAnimatable(ProbeMaid maid) {
            super(null);
            this.maid = maid;
        }

        @Override
        public EntityMaid getEntity() {
            return maid;
        }

        @Override
        public ResourceLocation getAnimationFileLocation() {
            return ANIMATIONS;
        }

        @Override
        public Animation getAnimation(String name) {
            return clips.get(name);
        }
    }

    private static final class ProbeMaid extends EntityMaid {

        boolean hookActive;
        boolean usingItem;
        int usedHand;

        private ProbeMaid() {
            super(null);
        }

        @Override
        public ItemStack getRenderedHandItem(int hand) {
            return null;
        }

        @Override
        public boolean isSleeping() {
            return false;
        }

        @Override
        public boolean isUsingItem() {
            return usingItem;
        }

        @Override
        public int getUsedItemHand() {
            return usedHand;
        }

        @Override
        public boolean isPickingUpSnowball() {
            return false;
        }

        @Override
        public boolean hasFishingHook() {
            return hookActive;
        }
    }
}
