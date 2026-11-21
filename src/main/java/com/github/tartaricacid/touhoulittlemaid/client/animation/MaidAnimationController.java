package com.github.tartaricacid.touhoulittlemaid.client.animation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

import com.github.tartaricacid.touhoulittlemaid.client.animation.molang.MolangContext;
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
 * The main track picks the highest-priority state whose predicate passes and
 * whose clip exists. Overlay tracks (swing, armor, ...) are evaluated
 * independently and their keyed channels replace the main track's value for
 * the same bone, matching GeckoLib's non-parallel controller order. Every
 * track cross-fades over {@link #TRANSITION_SECONDS} when its clip changes.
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
    private final List<Overlay> overlays = new ArrayList<>();
    private final Track main = new Track();
    private GeoAnimationData animations;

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
     * Registers an overlay track. Overlays are applied in registration order,
     * later ones winning, after the main state has been sampled.
     */
    public void registerOverlay(String animationName, boolean loop, Predicate<EntityMaid> predicate) {
        overlays.add(new Overlay(animationName, loop, predicate));
    }

    /**
     * Selects the active states and advances the cross-fades. Must be called
     * once per frame before any sampling.
     */
    public void update(EntityMaid maid, float partialTicks) {
        float now = (maid.ticksExisted + partialTicks) / 20.0F;
        if (animations == null) {
            return;
        }
        State selected = select(maid);
        main.select(
            animations,
            selected == null ? null : selected.name,
            selected != null && selected.loop,
            now,
            maid,
            partialTicks);
        for (Overlay overlay : overlays) {
            boolean active = animations.get(overlay.animationName) != null && overlay.predicate.test(maid);
            overlay.track
                .select(animations, active ? overlay.animationName : null, overlay.loop, now, maid, partialTicks);
        }
    }

    /** Bedrock rotation in degrees (relative to the bind pose), or null. */
    public float[] rotation(String bone) {
        return sample(ROTATION, bone);
    }

    /** Bedrock position in 1/16 block units (offset from the pivot), or null. */
    public float[] position(String bone) {
        return sample(POSITION, bone);
    }

    /** Bedrock scale, or null. */
    public float[] scale(String bone) {
        return sample(SCALE, bone);
    }

    private State select(EntityMaid maid) {
        for (State state : states) {
            if (animations.get(state.name) != null && state.predicate.test(maid)) {
                return state;
            }
        }
        return null;
    }

    private float[] sample(int channel, String bone) {
        float[] result = main.sample(channel, bone);
        for (Overlay overlay : overlays) {
            float[] value = overlay.track.sample(channel, bone);
            if (value != null) {
                result = value;
            }
        }
        return result;
    }

    private static float[] sampleClip(GeoAnimationData.Animation clip, float time, MolangContext context, String bone,
        int channel) {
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
        return channelData == null ? null : channelData.sample(time, context);
    }

    /**
     * One independently playing clip with its own cross-fade. The main track
     * and every overlay share this logic.
     */
    private static final class Track {

        private GeoAnimationData.Animation clip;
        private String name;
        private boolean loop;
        private float start;
        private GeoAnimationData.Animation previousClip;
        private boolean previousLoop;
        private float previousStart;
        private float transitionStart;
        private float now;
        private float sampleTime;
        private float previousSampleTime;
        private final MolangContext context = new MolangContext();
        private final MolangContext previousContext = new MolangContext();

        void select(GeoAnimationData animations, String name, boolean loop, float now, EntityMaid maid,
            float partialTicks) {
            this.now = now;
            if (!Objects.equals(name, this.name)) {
                this.previousClip = this.clip;
                this.previousLoop = this.loop;
                this.previousStart = this.start;
                this.clip = name == null ? null : animations.get(name);
                this.name = name;
                this.loop = loop;
                this.start = now;
                this.transitionStart = now;
            }
            if (this.previousClip != null && now - this.transitionStart >= TRANSITION_SECONDS) {
                this.previousClip = null;
            }
            if (this.clip != null) {
                this.sampleTime = this.clip.sampleTime(now - this.start, this.loop);
                this.context.set(maid, partialTicks, this.sampleTime);
            }
            if (this.previousClip != null) {
                this.previousSampleTime = this.previousClip.sampleTime(now - this.previousStart, this.previousLoop);
                this.previousContext.set(maid, partialTicks, this.previousSampleTime);
            }
        }

        float[] sample(int channel, String bone) {
            if (this.clip == null) {
                return null;
            }
            float[] a = sampleClip(this.clip, this.sampleTime, this.context, bone, channel);
            if (this.previousClip == null) {
                return a;
            }
            float[] b = sampleClip(this.previousClip, this.previousSampleTime, this.previousContext, bone, channel);
            float alpha = transitionAlpha();
            if (alpha >= 1.0F || b == null) {
                return a;
            }
            if (a == null) {
                return b;
            }
            return new float[] { b[0] + (a[0] - b[0]) * alpha, b[1] + (a[1] - b[1]) * alpha,
                b[2] + (a[2] - b[2]) * alpha };
        }

        private float transitionAlpha() {
            float alpha = (this.now - this.transitionStart) / TRANSITION_SECONDS;
            return alpha >= 1.0F ? 1.0F : Math.max(0.0F, alpha);
        }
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

    private static final class Overlay {

        final String animationName;
        final boolean loop;
        final Predicate<EntityMaid> predicate;
        final Track track = new Track();

        Overlay(String animationName, boolean loop, Predicate<EntityMaid> predicate) {
            this.animationName = animationName;
            this.loop = loop;
            this.predicate = predicate;
        }
    }
}
