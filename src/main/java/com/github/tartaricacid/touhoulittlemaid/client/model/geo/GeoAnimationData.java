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
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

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
            readChannel(channels, "rotation", animation.rotation);
            readChannel(channels, "position", animation.position);
            readChannel(channels, "scale", animation.scale);
            animation.bones.add(entry.getKey());
        }
        animation.sortChannels();
        return animation;
    }

    private static void readChannel(JsonObject channels, String key, Map<String, Channel> out) {
        JsonElement channelJson = channels.get(key);
        if (channelJson == null) {
            return;
        }
        // A bare array (or number) is a constant channel for the whole clip,
        // e.g. "rotation": [0, 0, 0]. Winefox has 535 of these; ignoring them
        // leaves bones at their bind pose.
        if (channelJson.isJsonArray() || channelJson.isJsonPrimitive()) {
            float[] value = readValue(channelJson);
            if (value != null) {
                out.put(key, Channel.constant(value));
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
            float[] value = readValue(entry.getValue());
            if (value != null) {
                channel.keys.add(new Keyframe(time, value));
            }
        }
        if (!channel.keys.isEmpty()) {
            channel.keys.sort(Comparator.comparingDouble(k -> k.time));
            out.put(key, channel);
        }
    }

    /**
     * A keyframe value is either a plain vector/number or a Bezier-like object
     * with {@code pre}/{@code post} values. The post value is used; the
     * spline handles are not evaluated yet.
     */
    private static float[] readValue(JsonElement element) {
        if (element.isJsonArray()) {
            return readVector(element);
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive()
            .isNumber()) {
            float v = element.getAsFloat();
            return new float[] { v, v, v };
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            JsonElement post = object.get("post");
            if (post != null) {
                return readValue(post);
            }
            JsonElement pre = object.get("pre");
            if (pre != null) {
                return readValue(pre);
            }
        }
        return null;
    }

    private static float[] readVector(JsonElement element) {
        if (!element.isJsonArray() || element.getAsJsonArray()
            .size() < 3) {
            return null;
        }
        float[] value = new float[3];
        for (int i = 0; i < 3; i++) {
            JsonElement component = element.getAsJsonArray()
                .get(i);
            if (!component.isJsonPrimitive() || !component.getAsJsonPrimitive()
                .isNumber()) {
                // Molang expression: skip this keyframe for now.
                return null;
            }
            value[i] = component.getAsFloat();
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
        private float[] constantValue;

        private static Channel constant(float[] value) {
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

        public float[] sample(float time) {
            if (constantValue != null) {
                return constantValue;
            }
            Keyframe first = keys.get(0);
            if (time <= first.time) {
                return first.value;
            }
            Keyframe last = keys.get(keys.size() - 1);
            if (time >= last.time) {
                return last.value;
            }
            for (int i = 0; i < keys.size() - 1; i++) {
                Keyframe a = keys.get(i);
                Keyframe b = keys.get(i + 1);
                if (time <= b.time) {
                    float span = b.time - a.time;
                    float t = span <= 0.0F ? 1.0F : (time - a.time) / span;
                    return new float[] { lerp(a.value[0], b.value[0], t), lerp(a.value[1], b.value[1], t),
                        lerp(a.value[2], b.value[2], t) };
                }
            }
            return last.value;
        }

        private static float lerp(float a, float b, float t) {
            return a + (b - a) * t;
        }
    }

    public static final class Keyframe {

        public final float time;
        public final float[] value;

        Keyframe(float time, float[] value) {
            this.time = time;
            this.value = value;
        }
    }
}
