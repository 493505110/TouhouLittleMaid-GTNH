package com.github.tartaricacid.touhoulittlemaid.client.animation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.github.tartaricacid.touhoulittlemaid.client.model.geo.GeoAnimationData;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * Lightweight animation state machine for the 1.7.10 Bedrock adapter.
 *
 * <p>
 * PORT: upstream {@code client/animation/gecko/AnimationManager.java} and
 * {@code AnimationRegister}. Upstream evaluates the states through GeckoLib
 * animation controllers; this class keeps the same priority/predicate model
 * and samples the clips directly with {@link GeoAnimationData}.
 * </p>
 *
 * <p>
 * Each frame the highest-priority state whose predicate passes and whose clip
 * exists in the model's animation file becomes the current clip. Switching
 * clips cross-fades from the previous clip over {@link #TRANSITION_SECONDS}.
 * </p>
 */
public final class MaidAnimationController {

    /**
     * Upstream GeckoLib defaults to a 0-tick transition, which snaps between
     * poses. 0.2 s keeps walk/run/sit switches readable without lag.
     */
    private static final float TRANSITION_SECONDS = 0.2F;

    private static final int ROTATION = 0;
    private static final int POSITION = 1;
    private static final int SCALE = 2;

    private final List<State> states = new ArrayList<>();
    private GeoAnimationData animations;

    private State current;
    private GeoAnimationData.Animation currentClip;
    private float currentStart;
    private State previous;
    private GeoAnimationData.Animation previousClip;
    private float previousStart;
    private float transitionStart;
    private float now;

    public void setAnimations(GeoAnimationData animations) {
        this.animations = animations;
    }

    /**
     * Registers one animation state. {@code priority} follows upstream
     * {@code Priority}: 0 is highest, 4 is lowest.
     */
    public void register(String animationName, int priority, boolean loop, Predicate<EntityMaid> predicate) {
        states.add(new State(animationName, priority, loop, predicate));
        // Stable sort: states with the same priority keep registration order,
        // matching upstream AnimationManager's per-priority lists.
        states.sort((a, b) -> Integer.compare(a.priority, b.priority));
    }

    /**
     * Selects the active state and advances the cross-fade. Must be called
     * once per frame before any sampling.
     */
    public void update(EntityMaid maid, float partialTicks) {
        this.now = (maid.ticksExisted + partialTicks) / 20.0F;
        if (animations == null) {
            return;
        }
        State selected = select(maid);
        if (selected != current) {
            previous = current;
            previousClip = currentClip;
            previousStart = currentStart;
            current = selected;
            currentClip = selected == null ? null : animations.get(selected.name);
            currentStart = now;
            transitionStart = now;
        } else if (previous != null && now - transitionStart >= TRANSITION_SECONDS) {
            previous = null;
            previousClip = null;
        }
    }

    /** Bedrock rotation in degrees (relative to the bind pose), or null. */
    public float[] rotation(String bone) {
        return sample(bone, ROTATION);
    }

    /** Bedrock position in 1/16 block units (offset from the pivot), or null. */
    public float[] position(String bone) {
        return sample(bone, POSITION);
    }

    /** Bedrock scale, or null. */
    public float[] scale(String bone) {
        return sample(bone, SCALE);
    }

    private State select(EntityMaid maid) {
        for (State state : states) {
            if (animations.get(state.name) != null && state.predicate.test(maid)) {
                return state;
            }
        }
        return null;
    }

    private float[] sample(String bone, int channel) {
        if (currentClip == null) {
            return null;
        }
        float currentTime = currentClip.sampleTime(now - currentStart, current.loop);
        float[] a = sampleClip(currentClip, currentTime, bone, channel);
        if (previousClip == null) {
            return a;
        }
        float previousTime = previousClip.sampleTime(now - previousStart, previous.loop);
        float[] b = sampleClip(previousClip, previousTime, bone, channel);
        float alpha = transitionAlpha();
        if (alpha >= 1.0F || b == null) {
            return a;
        }
        if (a == null) {
            return b;
        }
        return new float[] { b[0] + (a[0] - b[0]) * alpha, b[1] + (a[1] - b[1]) * alpha, b[2] + (a[2] - b[2]) * alpha };
    }

    private static float[] sampleClip(GeoAnimationData.Animation clip, float time, String bone, int channel) {
        Map<String, GeoAnimationData.Channel> channels;
        switch (channel) {
            case POSITION:
                channels = clip.position;
                break;
            case SCALE:
                channels = clip.scale;
                break;
            default:
                channels = clip.rotation;
        }
        GeoAnimationData.Channel channelData = channels.get(bone);
        return channelData == null ? null : channelData.sample(time);
    }

    private float transitionAlpha() {
        if (previousClip == null) {
            return 1.0F;
        }
        float alpha = (now - transitionStart) / TRANSITION_SECONDS;
        return alpha >= 1.0F ? 1.0F : Math.max(0.0F, alpha);
    }

    private static final class State {

        final String name;
        final int priority;
        final boolean loop;
        final Predicate<EntityMaid> predicate;

        State(String name, int priority, boolean loop, Predicate<EntityMaid> predicate) {
            this.name = name;
            this.priority = priority;
            this.loop = loop;
            this.predicate = predicate;
        }
    }
}
