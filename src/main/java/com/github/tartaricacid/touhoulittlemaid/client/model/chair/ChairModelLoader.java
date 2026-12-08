package com.github.tartaricacid.touhoulittlemaid.client.model.chair;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyChairAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyScriptAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidAssetLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.texture.ByteArrayTexture;
import com.github.tartaricacid.touhoulittlemaid.client.resource.ChairModelPack;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.snapshot.BoneSnapshot;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.file.AnimationFile;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;
import com.google.common.hash.Hashing;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;

import cpw.mods.fml.common.ObfuscationReflectionHelper;

/**
 * PORT: upstream {@code ChairModels} and chair entries in {@code CustomPackLoader}.
 */
public final class ChairModelLoader {

    public static final String DEFAULT_MODEL_ID = "touhou_little_maid:cushion";
    public static final String MANIFEST = "maid_chair.json";

    private static final Map<String, Info> INFOS = new LinkedHashMap<>();
    private static final List<ChairModelPack> PACKS = new ArrayList<>();
    // PORT: upstream client/resource/models/DefaultPackConstant.CHAIR_SORT.
    private static final List<String> PACK_ORDER = List.of("touhou_little_maid", "geckolib", "next_update_model");
    // Metadata only: absent packs have no registered geometry or selectable model entry.
    private static final Info MISSING_MODEL = new Info(
        DEFAULT_MODEL_ID,
        new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/items/chair_show.png"),
        0.0F,
        1.0F,
        1.0F,
        true,
        false,
        List.of(),
        null,
        false,
        "{model.touhou_little_maid.cushion.name}",
        List.of());

    private ChairModelLoader() {}

    /** Release custom textures and Gecko entries before rescanning the manifests after F3+T. */
    public static void clear() {
        TextureManager manager = Minecraft.getMinecraft()
            .getTextureManager();
        Map<ResourceLocation, ITextureObject> textures = ObfuscationReflectionHelper
            .getPrivateValue(TextureManager.class, manager, "mapTextureObjects", "field_110585_a");
        for (Info info : INFOS.values()) {
            if (info.packGeometry == null) continue;
            manager.deleteTexture(info.texture);
            // 1.7.10 deleteTexture leaves the object cached, including its old ZIP bytes.
            textures.remove(info.texture);
            if (info.gecko) {
                GeckoLibCache.getInstance()
                    .getGeoModels()
                    .remove(info.texture);
                GeckoLibCache.getInstance()
                    .getAnimations()
                    .remove(info.texture);
            }
        }
        INFOS.clear();
        PACKS.clear();
    }

    public static final class Info {

        private final String modelId;
        private final String name;
        private final List<String> description;
        private final ResourceLocation texture;
        private final float mountedHeight;
        private final float renderScale;
        private final float renderItemScale;
        private final boolean canRide;
        private final boolean noGravity;
        private final List<LegacyChairAnimation> animations;
        private final GeoModel packGeometry;
        private final boolean gecko;
        private GeoModel poseSource;
        private AnimatedGeoModel pose;

        private Info(String modelId, ResourceLocation texture, float mountedHeight, float renderScale,
            float renderItemScale, boolean canRide, boolean noGravity, List<LegacyChairAnimation> animations,
            GeoModel packGeometry, boolean gecko, String name, List<String> description) {
            this.modelId = modelId;
            this.name = name;
            this.description = description;
            this.texture = texture;
            this.mountedHeight = mountedHeight;
            this.renderScale = renderScale;
            this.renderItemScale = renderItemScale;
            this.canRide = canRide;
            this.noGravity = noGravity;
            this.animations = animations;
            this.packGeometry = packGeometry;
            this.gecko = gecko;
        }

        public String getModelId() {
            return this.modelId;
        }

        public String displayName() {
            String fallback = this.modelId.substring(this.modelId.indexOf(':') + 1)
                .replace('_', ' ');
            return MaidModelPacks.translate(this.name, fallback);
        }

        public List<String> description() {
            return this.description;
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

        public ItemChair.Data itemData() {
            return new ItemChair.Data(this.modelId, this.mountedHeight, this.canRide, this.noGravity);
        }

        public AnimatedGeoModel poseFor(EntityChair chair, GeoModel geometry, float partialTicks) {
            return poseFor(chair, geometry, partialTicks, new PoseStack());
        }

        public AnimatedGeoModel poseFor(EntityChair chair, GeoModel geometry, float partialTicks, PoseStack transform) {
            if (this.gecko) {
                return chair.getAnimatable(this.texture)
                    .pose(partialTicks);
            }
            if (this.animations.isEmpty()) {
                return null;
            }
            if (this.poseSource != geometry) {
                this.poseSource = geometry;
                this.pose = new AnimatedGeoModel(geometry);
            }
            for (AnimatedGeoBone bone : this.pose.bones()
                .values()) {
                BoneSnapshot rest = bone.getInitialSnapshot();
                bone.setRotationX(rest.rotationValueX);
                bone.setRotationY(rest.rotationValueY);
                bone.setRotationZ(rest.rotationValueZ);
                bone.setPositionX(rest.positionOffsetX);
                bone.setPositionY(rest.positionOffsetY);
                bone.setPositionZ(rest.positionOffsetZ);
                bone.setHidden(rest.hidden, rest.childrenHidden);
            }
            for (LegacyChairAnimation animation : this.animations) {
                animation.apply(chair, this.pose, partialTicks, transform);
            }
            return this.pose;
        }
    }

    private static void ensureLoaded() {
        MaidModelPacks.load();
    }

    @FunctionalInterface
    public interface PackReader {

        byte[] read(ResourceLocation location) throws IOException;
    }

    public static List<Info> loadPack(JsonObject root, String domain, PackReader reader) {
        int first = INFOS.size();
        JsonArray models = root.getAsJsonArray("model_list");
        if (models == null) {
            return List.of();
        }
        for (JsonElement element : models) {
            try {
                JsonObject entry = element.getAsJsonObject();
                ResourceLocation id = modelId(domain, entry);
                if (!INFOS.containsKey(id.toString())) {
                    loadPackModel(reader, id, entry);
                }
            } catch (IOException | RuntimeException e) {
                TouhouLittleMaid.LOGGER.warn("Failed to load chair model in {}", domain, e);
            }
        }
        return INFOS.values()
            .stream()
            .skip(first)
            .toList();
    }

    public static void addPack(ChairModelPack pack) {
        PACKS.add(pack);
    }

    public static List<ChairModelPack> packs() {
        ensureLoaded();
        return PACKS.stream()
            .sorted(
                Comparator.comparingInt(ChairModelLoader::packOrder)
                    .thenComparing(ChairModelLoader::packDomain)
                    .thenComparing(ChairModelPack::source))
            .toList();
    }

    private static String packDomain(ChairModelPack pack) {
        return pack.source()
            .substring(
                pack.source()
                    .lastIndexOf('/') + 1);
    }

    private static int packOrder(ChairModelPack pack) {
        int index = PACK_ORDER.indexOf(packDomain(pack));
        return index < 0 ? PACK_ORDER.size() : index;
    }

    private static void loadPackModel(PackReader reader, ResourceLocation id, JsonObject entry) throws IOException {
        ResourceLocation model = modelPath(id, entry);
        GeoModel geometry = StaticGeoModelLoader.readModel(readResource(reader, model));
        AnimationFile gecko = flag(entry, "is_gecko", false) ? readGeckoAnimations(reader, entry) : null;
        List<LegacyChairAnimation> animations = gecko == null ? readAnimations(entry, reader) : List.of();
        registerModel(reader, id, entry, geometry, gecko, texturePath(id, entry), animations);
        if (entry.has("extra_textures")) {
            for (JsonElement value : entry.getAsJsonArray("extra_textures")) {
                ResourceLocation texture = new ResourceLocation(value.getAsString());
                String variant = id.getResourcePath() + "_"
                    + Hashing.md5()
                        .hashString(texture.getResourcePath(), StandardCharsets.UTF_8);
                ResourceLocation variantId = new ResourceLocation(id.getResourceDomain(), variant);
                try {
                    registerModel(reader, variantId, entry, geometry, gecko, texture, animations);
                } catch (IOException | RuntimeException e) {
                    TouhouLittleMaid.LOGGER.warn("Failed to load chair texture variant {}", texture, e);
                }
            }
        }
    }

    private static void registerModel(PackReader reader, ResourceLocation id, JsonObject entry, GeoModel geometry,
        AnimationFile gecko, ResourceLocation texture, List<LegacyChairAnimation> animations) throws IOException {
        if (INFOS.containsKey(id.toString())) {
            return;
        }
        byte[] bytes = readResource(reader, texture);
        ResourceLocation cacheId = new ResourceLocation(
            TouhouLittleMaid.MOD_ID,
            "custom_chair/" + id.getResourceDomain() + "/" + id.getResourcePath());
        Info info = readInfo(id, entry, cacheId, animations, geometry, gecko != null);
        if (!Minecraft.getMinecraft()
            .getTextureManager()
            .loadTexture(cacheId, new ByteArrayTexture(bytes, texture.toString()))) {
            throw new IOException("Unreadable chair texture " + texture);
        }
        if (gecko != null) {
            GeckoLibCache.getInstance()
                .getGeoModels()
                .put(cacheId, geometry);
            GeckoLibCache.getInstance()
                .getAnimations()
                .put(cacheId, gecko);
        }
        INFOS.put(id.toString(), info);
    }

    private static AnimationFile readGeckoAnimations(PackReader reader, JsonObject entry) throws IOException {
        AnimationFile result = new AnimationFile();
        if (entry.has("animation")) {
            for (JsonElement value : entry.getAsJsonArray("animation")) {
                ResourceLocation id = new ResourceLocation(value.getAsString());
                if (id.getResourcePath()
                    .endsWith(".json")) {
                    byte[] bytes = reader.read(id);
                    if (bytes != null) {
                        MaidAssetLoader.parseAnimationStream(new ByteArrayInputStream(bytes))
                            .animations()
                            .forEach(result::putAnimation);
                    }
                }
            }
        }
        return result;
    }

    private static byte[] readResource(PackReader reader, ResourceLocation location) throws IOException {
        byte[] bytes = reader.read(location);
        if (bytes == null) {
            throw new IOException("Missing chair resource " + location);
        }
        return bytes;
    }

    private static ResourceLocation modelId(String domain, JsonObject entry) {
        String id = entry.get("model_id")
            .getAsString();
        return new ResourceLocation(id.contains(":") ? id : domain + ":" + id);
    }

    private static ResourceLocation modelPath(ResourceLocation id, JsonObject entry) {
        return entry.has("model") ? new ResourceLocation(
            entry.get("model")
                .getAsString())
            : new ResourceLocation(id.getResourceDomain(), "models/entity/" + id.getResourcePath() + ".json");
    }

    private static ResourceLocation texturePath(ResourceLocation id, JsonObject entry) {
        return entry.has("texture") ? new ResourceLocation(
            entry.get("texture")
                .getAsString())
            : new ResourceLocation(id.getResourceDomain(), "textures/entity/" + id.getResourcePath() + ".png");
    }

    private static Info readInfo(ResourceLocation id, JsonObject entry, ResourceLocation texture,
        List<LegacyChairAnimation> animations, GeoModel geometry, boolean gecko) {
        ResourceLocation original = modelId(id.getResourceDomain(), entry);
        return new Info(
            id.toString(),
            texture,
            (number(entry, "mounted_height", 0) - 3.0F) * 0.0625F,
            Math.max(0.2F, Math.min(2.0F, number(entry, "render_entity_scale", 1))),
            number(entry, "render_item_scale", 1),
            flag(entry, "tameable_can_ride", true),
            flag(entry, "no_gravity", false),
            animations,
            geometry,
            gecko,
            MaidModelPacks.textOr(
                entry,
                "name",
                "{model." + original.getResourceDomain() + "." + original.getResourcePath() + ".name}"),
            MaidModelPacks.textList(entry, "description"));
    }

    private static float number(JsonObject entry, String field, float fallback) {
        float value = entry.has(field) ? entry.get(field)
            .getAsFloat() : fallback;
        return Float.isFinite(value) ? value : fallback;
    }

    private static boolean flag(JsonObject entry, String field, boolean fallback) {
        return entry.has(field) ? entry.get(field)
            .getAsBoolean() : fallback;
    }

    private static List<LegacyChairAnimation> readAnimations(JsonObject entry, PackReader reader) {
        List<LegacyChairAnimation> actions = new ArrayList<>();
        if (entry.has("animation")) {
            for (JsonElement value : entry.getAsJsonArray("animation")) {
                ResourceLocation id = new ResourceLocation(value.getAsString());
                try {
                    LegacyChairAnimation action = LegacyChairAnimation.fromResource(id);
                    if (action == null && reader != null
                        && id.getResourcePath()
                            .endsWith(".js")) {
                        byte[] bytes = reader.read(id);
                        if (bytes != null) {
                            action = LegacyScriptAnimation.loadChair(id, new String(bytes, StandardCharsets.UTF_8));
                        }
                    }
                    if (action != null) {
                        actions.add(action);
                    }
                } catch (IOException | RuntimeException e) {
                    TouhouLittleMaid.LOGGER.warn("Failed to load chair animation {}", id, e);
                }
            }
        }
        return List.copyOf(actions);
    }

    /** Exact metadata lookup for item names; missing models must keep the ordinary item name. */
    public static String getDisplayName(String modelId) {
        ensureLoaded();
        Info info = INFOS.get(modelId);
        return info == null ? "" : info.displayName();
    }

    public static Info getInfo(String modelId) {
        ensureLoaded();
        Info info = INFOS.get(modelId);
        return info == null ? INFOS.getOrDefault(DEFAULT_MODEL_ID, MISSING_MODEL) : info;
    }

    public static GeoModel getModel(String modelId) {
        return getInfo(modelId).packGeometry;
    }

    public static ResourceLocation getTexture(String modelId) {
        return getInfo(modelId).texture;
    }

    public static Map<String, Info> getAllInfos() {
        ensureLoaded();
        return new LinkedHashMap<>(INFOS);
    }

    public static List<ItemChair.Data> getCustomItems() {
        ensureLoaded();
        return INFOS.values()
            .stream()
            .map(Info::itemData)
            .toList();
    }
}
