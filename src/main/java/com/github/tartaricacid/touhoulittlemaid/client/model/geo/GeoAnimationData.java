package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.molang.MolangContext;
import com.github.tartaricacid.touhoulittlemaid.client.animation.molang.MolangExpression;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * Bedrock animation data for the 1.7.10 Gecko adapter.
 *
 * <p>
 * Only the subset needed by the static-model milestone is implemented:
 * numeric keyframes on rotation/position/scale channels, linear interpolation
 * (catmullrom keys are currently read as linear), and per-animation looping.
 * Molang expressions are skipped until the P1.3/P3 runtime needs them.
 * </p>
 */
public final class GeoAnimationData {

    public final Map<String, Animation> animations = new HashMap<>();

    private GeoAnimationData() {}

    public static GeoAnimationData load(IResourceManager resources, ResourceLocation location) {
        try {
            JsonElement root = new JsonParser().parse(
                new InputStreamReader(
                    resources.getResource(location)
                        .getInputStream(),
                    StandardCharsets.UTF_8));
            JsonObject animations = root.getAsJsonObject()
                .getAsJsonObject("animations");
            if (animations == null) {
                return null;
            }
            GeoAnimationData data = new GeoAnimationData();
            for (Map.Entry<String, JsonElement> entry : animations.entrySet()) {
                Animation animation = readAnimation(
                    entry.getKey(),
                    entry.getValue()
                        .getAsJsonObject());
                if (animation != null && !animation.bones.isEmpty()) {
                    data.animations.put(entry.getKey(), animation);
                }
            }
            TouhouLittleMaid.LOGGER.info("Loaded maid animations {} ({} clips)", location, data.animations.size());
            return data;
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.error("Failed to load maid animations {}", location, e);
            return null;
        }
    }

    public Animation get(String name) {
        return animations.get(name);
    }

    private static Animation readAnimation(String name, JsonObject json) {
        Animation animation = new Animation(name);
        JsonElement length = json.get("animation_length");
        if (length != null && length.isJsonPrimitive()) {
            animation.length = length.getAsFloat();
        }
        JsonElement loop = json.get("loop");
        if (loop != null && loop.isJsonPrimitive()) {
            if (loop.getAsJsonPrimitive()
                .isBoolean()) {
                animation.loop = loop.getAsBoolean();
            } else if (loop.getAsJsonPrimitive()
                .isString()) {
                    // Bedrock writes "hold_on_last_frame" for hold-once clips; the
                    // controller supplies the real loop mode when it registers the
                    // state, but keep a sane default here.
                    animation.loop = "true".equalsIgnoreCase(loop.getAsString());
                }
        }
        JsonObject bones = json.getAsJsonObject("bones");
        if (bones == null) {
            return animation;
        }
        for (Map.Entry<String, JsonElement> entry : bones.entrySet()) {
            JsonObject channels = entry.getValue()
                .getAsJsonObject();
            String boneName = entry.getKey();
            readChannel(channels, boneName, "rotation", animation.rotation);
            readChannel(channels, boneName, "position", animation.position);
            readChannel(channels, boneName, "scale", animation.scale);
            animation.bones.add(boneName);
        }
        animation.sortChannels();
        return animation;
    }

    private static void readChannel(JsonObject bone, String boneName, String channelKey, Map<String, Channel> out) {
        JsonElement channelJson = bone.get(channelKey);
        if (channelJson == null) {
            return;
        }
        // A bare array (or number) is a constant channel for the whole clip,
        // e.g. "rotation": [0, 0, 0]. Winefox has 535 of these; ignoring them
        // leaves bones at their bind pose.
        if (channelJson.isJsonArray() || channelJson.isJsonPrimitive()) {
            KeyValue value = readValue(channelJson);
            if (value != null) {
                out.put(boneName, Channel.constant(value));
            }
            return;
        }
        if (!channelJson.isJsonObject()) {
            return;
        }
        JsonObject keyframes = channelJson.getAsJsonObject();
        Channel channel = new Channel();
        for (Map.Entry<String, JsonElement> entry : keyframes.entrySet()) {
            float time;
            try {
                time = Float.parseFloat(entry.getKey());
            } catch (NumberFormatException e) {
                continue;
            }
            Keyframe keyframe = readKeyframe(time, entry.getValue());
            if (keyframe != null) {
                channel.keys.add(keyframe);
            }
        }
        if (!channel.keys.isEmpty()) {
            channel.keys.sort(Comparator.comparingDouble(k -> k.time));
            out.put(boneName, channel);
        }
    }

    /**
     * Parses one keyframe. Bedrock stores separate {@code pre}/{@code post}
     * values plus an optional {@code lerp_mode}; upstream
     * {@code JsonKeyFrameUtils} copies post into pre when only post exists.
     */
    private static Keyframe readKeyframe(float time, JsonElement element) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            JsonElement preJson = object.get("pre");
            JsonElement postJson = object.get("post");
            JsonElement easing = object.get("lerp_mode");
            if (easing == null) {
                easing = object.get("easing");
            }
            boolean catmullRom = easing != null && easing.isJsonPrimitive()
                && easing.getAsJsonPrimitive()
                    .isString()
                && "catmullrom".equalsIgnoreCase(easing.getAsString());
            if (preJson != null && postJson != null) {
                KeyValue pre = readValue(preJson);
                KeyValue post = readValue(postJson);
                return pre == null || post == null ? null : new Keyframe(time, pre, post, catmullRom);
            }
            if (preJson != null) {
                KeyValue pre = readValue(preJson);
                return pre == null ? null : new Keyframe(time, pre, pre, catmullRom);
            }
            if (postJson != null) {
                KeyValue post = readValue(postJson);
                return post == null ? null : new Keyframe(time, post, post, catmullRom);
            }
            // {"vector": ...} geckolib extension is not used by bundled models.
            return null;
        }
        KeyValue value = readValue(element);
        return value == null ? null : new Keyframe(time, value, value, false);
    }

    /**
     * A keyframe component is a plain vector/number or a Molang string that
     * applies to all three components.
     */
    private static KeyValue readValue(JsonElement element) {
        if (element.isJsonArray()) {
            return readVector(element);
        }
        if (element.isJsonPrimitive()) {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isNumber()) {
                float v = primitive.getAsFloat();
                return KeyValue.numeric(v, v, v);
            }
            if (primitive.isString()) {
                MolangExpression expression = MolangExpression.parse(primitive.getAsString());
                if (expression != null) {
                    return KeyValue.expression(expression, expression, expression);
                }
            }
        }
        return null;
    }

    private static KeyValue readVector(JsonElement element) {
        if (!element.isJsonArray() || element.getAsJsonArray()
            .size() < 3) {
            return null;
        }
        KeyValue value = new KeyValue();
        for (int i = 0; i < 3; i++) {
            JsonElement component = element.getAsJsonArray()
                .get(i);
            if (!component.isJsonPrimitive()) {
                return null;
            }
            JsonPrimitive primitive = component.getAsJsonPrimitive();
            if (primitive.isNumber()) {
                value.values[i] = primitive.getAsFloat();
            } else if (primitive.isString()) {
                MolangExpression expression = MolangExpression.parse(primitive.getAsString());
                if (expression == null) {
                    return null;
                }
                value.expressions[i] = expression;
            } else {
                return null;
            }
        }
        return value;
    }

    public static final class Animation {

        public final String name;
        public float length;
        public boolean loop;
        public final List<String> bones = new ArrayList<>();
        public final Map<String, Channel> rotation = new HashMap<>();
        public final Map<String, Channel> position = new HashMap<>();
        public final Map<String, Channel> scale = new HashMap<>();
        private float startTime;
        private float endTime;

        private Animation(String name) {
            this.name = name;
        }

        private void sortChannels() {
            float min = Float.MAX_VALUE;
            float max = Float.MIN_VALUE;
            min = includeMin(rotation, min);
            min = includeMin(position, min);
            min = includeMin(scale, min);
            max = includeMax(rotation, max);
            max = includeMax(position, max);
            max = includeMax(scale, max);
            if (min == Float.MAX_VALUE) {
                // Only constant channels: key the whole declared length.
                this.startTime = 0.0F;
                this.endTime = Math.max(0.0F, this.length);
            } else {
                this.startTime = min;
                this.endTime = max;
            }
        }

        private static float includeMin(Map<String, Channel> channels, float min) {
            float result = min;
            for (Channel channel : channels.values()) {
                if (!channel.isConstant()) {
                    result = Math.min(result, channel.firstTime());
                }
            }
            return result;
        }

        private static float includeMax(Map<String, Channel> channels, float max) {
            float result = max;
            for (Channel channel : channels.values()) {
                if (!channel.isConstant()) {
                    result = Math.max(result, channel.lastTime());
                }
            }
            return result;
        }

        /**
         * Bedrock clips may reserve a lead-in (winefox idle starts at 16.67 s);
         * loop only the keyed range so the maid is not frozen for 16 seconds.
         */
        public float sampleTime(float elapsedSeconds) {
            return sampleTime(elapsedSeconds, this.loop);
        }

        /**
         * The loop mode comes from the animation state registry (upstream
         * {@code AnimationRegister}), not from the clip file: winefox omits
         * {@code loop} on idle but the state machine plays it on repeat.
         */
        public float sampleTime(float elapsedSeconds, boolean loop) {
            float span = this.endTime - this.startTime;
            if (span <= 0.0F) {
                return this.startTime;
            }
            if (loop) {
                return this.startTime + (elapsedSeconds % span);
            }
            return this.startTime + Math.min(elapsedSeconds, span);
        }
    }

    public static final class Channel {

        public final List<Keyframe> keys = new ArrayList<>();
        private KeyValue constantValue;

        private static Channel constant(KeyValue value) {
            Channel channel = new Channel();
            channel.constantValue = value;
            return channel;
        }

        public boolean isConstant() {
            return constantValue != null;
        }

        public float firstTime() {
            return keys.get(0).time;
        }

        public float lastTime() {
            return keys.get(keys.size() - 1).time;
        }

        public float[] sample(float time, MolangContext context) {
            if (constantValue != null) {
                return constantValue.evaluate(context);
            }
            Keyframe first = keys.get(0);
            if (time <= first.time) {
                return first.evaluatePost(context);
            }
            Keyframe last = keys.get(keys.size() - 1);
            if (time >= last.time) {
                return last.evaluatePost(context);
            }
            for (int i = 0; i < keys.size() - 1; i++) {
                Keyframe a = keys.get(i);
                Keyframe b = keys.get(i + 1);
                if (time <= b.time) {
                    float span = b.time - a.time;
                    float t = span <= 0.0F ? 1.0F : (time - a.time) / span;
                    if (b.catmullRom) {
                        // Upstream EasingType.buildCatmullRomKeyFrame: left is
                        // two frames back, right is one frame ahead.
                        Keyframe left = keys.get(Math.max(0, i - 1));
                        Keyframe right = keys.get(Math.min(keys.size() - 1, i + 2));
                        return catmullRom(t, left, a, b, right, context);
                    }
                    return lerp(t, a, b, context);
                }
            }
            return last.evaluatePost(context);
        }

        private static float[] lerp(float t, Keyframe begin, Keyframe end, MolangContext context) {
            return new float[] { lerp(begin.component(0, context, true), end.component(0, context, false), t),
                lerp(begin.component(1, context, true), end.component(1, context, false), t),
                lerp(begin.component(2, context, true), end.component(2, context, false), t) };
        }

        private static float[] catmullRom(float t, Keyframe left, Keyframe begin, Keyframe end, Keyframe right,
            MolangContext context) {
            float[] out = new float[3];
            for (int i = 0; i < 3; i++) {
                out[i] = catmullRom(
                    t,
                    left.component(i, context, true),
                    begin.component(i, context, true),
                    end.component(i, context, false),
                    right.component(i, context, false));
            }
            return out;
        }

        /** PORT: upstream {@code MathUtil.catmullRom}. */
        private static float catmullRom(float t, float left, float begin, float end, float right) {
            double v0 = (end - left) * 0.5;
            double v1 = (right - begin) * 0.5;
            double t2 = (double) t * t;
            double t3 = t * t2;
            return (float) ((2.0 * begin - 2.0 * end + v0 + v1) * t3 + (-3.0 * begin + 3.0 * end - 2.0 * v0 - v1) * t2
                + v0 * t
                + begin);
        }

        private static float lerp(float a, float b, float t) {
            return a + (b - a) * t;
        }
    }

    public static final class Keyframe {

        public final float time;
        private final KeyValue pre;
        private final KeyValue post;
        private final boolean catmullRom;

        Keyframe(float time, KeyValue pre, KeyValue post, boolean catmullRom) {
            this.time = time;
            this.pre = pre;
            this.post = post;
            this.catmullRom = catmullRom;
        }

        float component(int index, MolangContext context, boolean usePost) {
            return (usePost ? post : pre).component(index, context);
        }

        float[] evaluatePost(MolangContext context) {
            return post.evaluate(context);
        }
    }

    /**
     * Three components, each either a constant or a Molang expression. A
     * component is evaluated lazily so {@code query.anim_time} sees the clip
     * time for this frame.
     */
    private static final class KeyValue {

        private final float[] values = new float[3];
        private final MolangExpression[] expressions = new MolangExpression[3];

        static KeyValue numeric(float x, float y, float z) {
            KeyValue value = new KeyValue();
            value.values[0] = x;
            value.values[1] = y;
            value.values[2] = z;
            return value;
        }

        static KeyValue expression(MolangExpression x, MolangExpression y, MolangExpression z) {
            KeyValue value = new KeyValue();
            value.expressions[0] = x;
            value.expressions[1] = y;
            value.expressions[2] = z;
            return value;
        }

        float component(int index, MolangContext context) {
            MolangExpression expression = expressions[index];
            return expression == null ? values[index] : expression.eval(context);
        }

        float[] evaluate(MolangContext context) {
            return new float[] { component(0, context), component(1, context), component(2, context) };
        }
    }
}
