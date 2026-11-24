package com.github.tartaricacid.touhoulittlemaid.client.model.chair;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyChairAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * PORT: minimal replacement for upstream {@code ChairModels} +
 * {@code CustomPackLoader}. Reads the bundled {@code maid_chair.json}
 * manifest and loads chair geometry and built-in legacy actions on demand.
 */
public final class ChairModelLoader {

    public static final String DEFAULT_MODEL_ID = "touhou_little_maid:cushion";

    private static final Map<String, Info> INFOS = new LinkedHashMap<>();
    private static boolean loaded;

    private ChairModelLoader() {}

    public static final class Info {

        private final String modelId;
        private final ResourceLocation model;
        private final ResourceLocation texture;
        private final float mountedHeight;
        private final float renderScale;
        private final float renderItemScale;
        private final boolean canRide;
        private final boolean noGravity;
        private final List<LegacyChairAnimation> animations;
        private GeoModel poseSource;
        private AnimatedGeoModel pose;

        private Info(String modelId, ResourceLocation model, ResourceLocation texture, float mountedHeight,
            float renderScale, float renderItemScale, boolean canRide, boolean noGravity,
            List<LegacyChairAnimation> animations) {
            this.modelId = modelId;
            this.model = model;
            this.texture = texture;
            this.mountedHeight = mountedHeight;
            this.renderScale = renderScale;
            this.renderItemScale = renderItemScale;
            this.canRide = canRide;
            this.noGravity = noGravity;
            this.animations = animations;
        }

        public String getModelId() {
            return this.modelId;
        }

        public ResourceLocation getTexture() {
            return this.texture;
        }

        public float getMountedHeight() {
            return this.mountedHeight;
        }

        public float getRenderScale() {
            return this.renderScale;
        }

        public float getRenderItemScale() {
            return this.renderItemScale;
        }

        public boolean isCanRide() {
            return this.canRide;
        }

        public boolean isNoGravity() {
            return this.noGravity;
        }

        public AnimatedGeoModel poseFor(EntityChair chair, GeoModel geometry, float partialTicks) {
            if (this.animations.isEmpty()) {
                return null;
            }
            if (this.poseSource != geometry) {
                this.poseSource = geometry;
                this.pose = new AnimatedGeoModel(geometry);
            }
            // Each built-in action sets its pose from the chair state and the rest pose every frame.
            for (LegacyChairAnimation animation : this.animations) {
                animation.apply(chair, this.pose, partialTicks);
            }
            return this.pose;
        }
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        ResourceLocation manifest = new ResourceLocation(TouhouLittleMaid.MOD_ID, "maid_chair.json");
        try (InputStream stream = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(manifest)
            .getInputStream()) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
                .getAsJsonObject();
            JsonArray list = root.getAsJsonArray("model_list");
            for (JsonElement element : list) {
                JsonObject modelEntry = element.getAsJsonObject();
                String modelId = modelEntry.get("model_id")
                    .getAsString();
                if (!modelId.contains(":")) {
                    modelId = TouhouLittleMaid.MOD_ID + ":" + modelId;
                }
                String namespace = modelId.substring(0, modelId.indexOf(':'));
                String path = modelId.substring(modelId.indexOf(':') + 1);
                ResourceLocation model = modelEntry.has("model") ? new ResourceLocation(
                    modelEntry.get("model")
                        .getAsString())
                    : new ResourceLocation(namespace, "models/entity/" + path + ".json");
                ResourceLocation texture = modelEntry.has("texture") ? new ResourceLocation(
                    modelEntry.get("texture")
                        .getAsString())
                    : new ResourceLocation(namespace, "textures/entity/" + path + ".png");
                float mounted = modelEntry.has("mounted_height") ? modelEntry.get("mounted_height")
                    .getAsFloat() : 0.0F;
                mounted = (mounted - 3.0F) * 0.0625F;
                float renderScale = modelEntry.has("render_entity_scale") ? modelEntry.get("render_entity_scale")
                    .getAsFloat() : 1.0F;
                renderScale = Math.max(0.2F, Math.min(2.0F, renderScale));
                float renderItemScale = modelEntry.has("render_item_scale") ? modelEntry.get("render_item_scale")
                    .getAsFloat() : 1.0F;
                boolean canRide = !modelEntry.has("tameable_can_ride") || modelEntry.get("tameable_can_ride")
                    .getAsBoolean();
                boolean noGravity = modelEntry.has("no_gravity") && modelEntry.get("no_gravity")
                    .getAsBoolean();
                INFOS.put(
                    modelId,
                    new Info(
                        modelId,
                        model,
                        texture,
                        mounted,
                        renderScale,
                        renderItemScale,
                        canRide,
                        noGravity,
                        readAnimations(modelEntry)));
            }
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.error("Failed to load chair model manifest {}", manifest, e);
        }
        if (!INFOS.containsKey(DEFAULT_MODEL_ID)) {
            INFOS.put(
                DEFAULT_MODEL_ID,
                new Info(
                    DEFAULT_MODEL_ID,
                    new ResourceLocation(TouhouLittleMaid.MOD_ID, "models/entity/cushion.json"),
                    new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/entity/cushion.png"),
                    0.0F,
                    1.0F,
                    1.0F,
                    true,
                    false,
                    List.of()));
        }
    }

    private static List<LegacyChairAnimation> readAnimations(JsonObject entry) {
        List<LegacyChairAnimation> actions = new ArrayList<>();
        if (entry.has("animation")) {
            for (JsonElement value : entry.getAsJsonArray("animation")) {
                LegacyChairAnimation action = LegacyChairAnimation
                    .fromResource(new ResourceLocation(value.getAsString()));
                if (action != null) {
                    actions.add(action);
                }
            }
        }
        return List.copyOf(actions);
    }

    public static Info getInfo(String modelId) {
        ensureLoaded();
        Info info = INFOS.get(modelId);
        return info == null ? INFOS.get(DEFAULT_MODEL_ID) : info;
    }

    public static GeoModel getModel(String modelId) {
        return StaticGeoModelLoader.get(getInfo(modelId).model);
    }

    public static ResourceLocation getTexture(String modelId) {
        return getInfo(modelId).texture;
    }

    public static Map<String, Info> getAllInfos() {
        ensureLoaded();
        return new HashMap<>(INFOS);
    }
}
