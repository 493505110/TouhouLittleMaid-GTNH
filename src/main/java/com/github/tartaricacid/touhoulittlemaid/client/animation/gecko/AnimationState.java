package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko;

import java.util.function.BiPredicate;

import com.github.tartaricacid.touhoulittlemaid.client.animation.MaidAnimatable;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.builder.ILoopType;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.event.predicate.AnimationEvent;

/**
 * PORT: upstream {@code client/animation/gecko/AnimationState}. The 1.20
 * version keys on {@code IMaid}; 1.7.10 has no such interface, so the entity
 * type is welded in.
 */
public class AnimationState {

    private final String animationName;
    private final ILoopType loopType;
    private final int priority;
    private final BiPredicate<EntityMaid, AnimationEvent<MaidAnimatable>> predicate;

    public AnimationState(String animationName, ILoopType loopType, int priority,
        BiPredicate<EntityMaid, AnimationEvent<MaidAnimatable>> predicate) {
        this.animationName = animationName;
        this.loopType = loopType;
        this.priority = Math.max(Priority.HIGHEST, Math.min(priority, Priority.LOWEST));
        this.predicate = predicate;
    }

    public BiPredicate<EntityMaid, AnimationEvent<MaidAnimatable>> getPredicate() {
        return predicate;
    }

    public String getAnimationName() {
        return animationName;
    }

    public ILoopType getLoopType() {
        return loopType;
    }

    public int getPriority() {
        return priority;
    }
}
