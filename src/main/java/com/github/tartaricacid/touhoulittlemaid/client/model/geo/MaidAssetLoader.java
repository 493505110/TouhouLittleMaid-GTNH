package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionManager;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.LegacyGeoConverter;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.MolangParser;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.file.AnimationFile;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.Bone;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.Converter;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.FormatVersion;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.MinecraftGeometry;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.RawGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.tree.RawGeometryTree;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.GeoBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.util.json.JsonAnimationUtils;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Loads model-pack geometry and shared animations into the 4.x cache.
 *
 * <p>
 * PORT: upstream {@code GeckoModelLoader} merges the built-in
 * {@code animation/maid.animation.json} (and the TAC / ISS / IM additive
 * files) into every model pack's animation file, so a model only has to ship
 * the clips that differ. The same merge happens here before the file is put
 * into {@link GeckoLibCache}.
 * </p>
 */
public final class MaidAssetLoader {

    private static final ResourceLocation[] DEFAULT_ANIMATIONS = {
        new ResourceLocation(TouhouLittleMaid.MOD_ID, "animation/maid.animation.json"),
        new ResourceLocation(TouhouLittleMaid.MOD_ID, "animation/tac.animation.json"),
        new ResourceLocation(TouhouLittleMaid.MOD_ID, "animation/iss.animation.json"),
        new ResourceLocation(TouhouLittleMaid.MOD_ID, "animation/im.animation.json") };

    private static final Map<ResourceLocation, AnimationFile> DEFAULT_FILES = new HashMap<>();
    private static final Set<ResourceLocation> MODELS = new HashSet<>();
    private static final Set<ResourceLocation> ANIMATIONS = new HashSet<>();
    private static final Map<String, String> LEGACY_MAID_BONES = Map.of(
        "head",
        "Head",
        "hat",
        "Hat",
        "body",
        "Body",
        "armLeft",
        "LeftArm",
        "armRight",
        "RightArm",
        "legLeft",
        "LeftLeg",
        "legRight",
        "RightLeg",
        "backpackPositioningBone",
        "BackpackLocator");

    private MaidAssetLoader() {}

    /** PORT: upstream GeckoModelLoader#reload; invalidate only assets owned by this loader. */
    public static void clear() {
        GeckoLibCache cache = GeckoLibCache.getInstance();
        MODELS.forEach(cache.getGeoModels()::remove);
        ANIMATIONS.forEach(cache.getAnimations()::remove);
        ANIMATIONS.forEach(ConditionManager::remove);
        MODELS.clear();
        ANIMATIONS.clear();
        DEFAULT_FILES.clear();
    }

    public static void load(ResourceLocation modelId, ResourceLocation animationId) {
        load(modelId, animationId, List.of(animationId));
    }

    public static void load(ResourceLocation modelId, ResourceLocation animationId,
        List<ResourceLocation> animationFiles) {
        GeckoLibCache cache = GeckoLibCache.getInstance();
        if (cache.getGeoModels()
            .containsKey(modelId)
            && cache.getAnimations()
                .containsKey(animationId)) {
            return;
        }
        try {
            if (!cache.getGeoModels()
                .containsKey(modelId)) {
                loadModel(cache, modelId);
            }
            loadDefaultAnimations();
            AnimationFile animationFile = new AnimationFile();
            for (ResourceLocation file : animationFiles) {
                parseAnimationFile(file).animations()
                    .forEach(animationFile::putAnimation);
            }
            mergeDefaultAnimations(animationFile);
            for (String name : animationFile.animations()
                .keySet()) {
                // PORT: upstream GeckoModelLoader#registerMaidAnimations feeds
                // every clip name through ConditionManager so swing$<item>,
                // head$<item>, vehicle$<entity> ... clips are addressable.
                ConditionManager.addTest(animationId, name);
            }
            cache.getAnimations()
                .put(animationId, animationFile);
            ANIMATIONS.add(animationId);
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.error("Failed to load maid assets {} / {}", modelId, animationId, e);
        }
    }

    private static void loadModel(GeckoLibCache cache, ResourceLocation modelId) throws Exception {
        try (InputStream stream = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(modelId)
            .getInputStream()) {
            registerGeo(modelId, stream);
        }
    }

    /**
     * PORT: upstream {@code GeckoModelLoader#registerGeo}, exposed for the
     * custom pack loader which reads models from disk / zip streams.
     */
    public static void registerGeo(ResourceLocation modelId, InputStream stream) throws Exception {
        registerGeo(modelId, stream, false);
    }

    public static void registerGeo(ResourceLocation modelId, InputStream stream, boolean legacyMaid) throws Exception {
        registerGeo(modelId, stream, legacyMaid, Map.of());
    }

    public static void registerGeo(ResourceLocation modelId, InputStream stream, boolean legacyMaid,
        Map<String, String> extraAliases) throws Exception {
        RawGeoModel raw = legacyMaid
            ? Converter.fromJsonString(
                LegacyGeoConverter.convertIfLegacy(new String(stream.readAllBytes(), StandardCharsets.UTF_8)))
            : Converter.fromInputStream(stream);
        if (raw == null || raw.getFormatVersion() != FormatVersion.NEW) {
            throw new IOException("Unsupported geometry format for " + modelId);
        }
        if (legacyMaid) {
            normalizeLegacyMaidBones(raw.getMinecraftGeometry()[0], extraAliases);
        }
        RawGeometryTree tree = RawGeometryTree.parseHierarchy(raw);
        GeoModel model = GeoBuilder.getGeoBuilder()
            .constructGeoModel(tree);
        GeckoLibCache.getInstance()
            .getGeoModels()
            .put(modelId, model);
        MODELS.add(modelId);
    }

    // PORT: upstream client/model/bedrock/BedrockModel and animation/inner/MaidBaseAnimation.
    // Legacy maid packs can use the existing Gecko clips with their standard bones mapped.
    private static void normalizeLegacyMaidBones(MinecraftGeometry geometry, Map<String, String> extraAliases) {
        // Legacy packs can repeat a name, such as Kisume's body. Keep the
        // last definition so there is only one parent for each name.
        Map<String, Bone> bones = new LinkedHashMap<>();
        for (Bone bone : geometry.getBones()) {
            bones.put(bone.getName(), bone);
        }
        Map<String, String> aliases = new HashMap<>(LEGACY_MAID_BONES);
        aliases.putAll(extraAliases);
        aliases.values()
            .removeAll(bones.keySet());
        for (Bone bone : bones.values()) {
            bone.setName(aliases.getOrDefault(bone.getName(), bone.getName()));
            bone.setParent(aliases.getOrDefault(bone.getParent(), bone.getParent()));
        }
        // PORT: upstream LayerMaidBackpack uses backpackPositioningBone or a default
        // torso placement even when the legacy model has no explicit locator.
        // Represent that default as a real child bone, so sitting and torso motion
        // move the backpack, back item and banner together instead of drawing at the feet.
        if (bones.values()
            .stream()
            .noneMatch(bone -> "BackpackLocator".equals(bone.getName()))) {
            Bone head = bones.values()
                .stream()
                .filter(bone -> "Head".equals(bone.getName()))
                .findFirst()
                .orElse(null);
            Bone body = bones.values()
                .stream()
                .filter(bone -> "Body".equals(bone.getName()))
                .findFirst()
                .orElse(null);
            if (head != null && body != null) {
                Bone locator = new Bone();
                locator.setName("BackpackLocator");
                locator.setParent("Body");
                locator.setPivot(new double[] { head.getPivot()[0], head.getPivot()[1] - 3, 0 });
                bones.put("BackpackLocator", locator);
            }
        }
        geometry.setBones(
            bones.values()
                .toArray(Bone[]::new));
    }

    /**
     * PORT: upstream {@code GeckoModelLoader#registerMaidAnimations}. Loads
     * every animation stream, fills the gaps from the built-in files, feeds all
     * clip names to {@code ConditionManager} and stores the result under
     * {@code id} (the model id for custom packs).
     */
    public static void registerMaidAnimations(ResourceLocation id, java.util.List<InputStream> animationStreams)
        throws Exception {
        loadDefaultAnimations();
        AnimationFile animationFile = new AnimationFile();
        for (InputStream stream : animationStreams) {
            AnimationFile parsed = parseAnimationStream(stream);
            parsed.animations()
                .forEach(animationFile::putAnimation);
        }
        mergeDefaultAnimations(animationFile);
        for (String name : animationFile.animations()
            .keySet()) {
            ConditionManager.addTest(id, name);
        }
        GeckoLibCache.getInstance()
            .getAnimations()
            .put(id, animationFile);
        ANIMATIONS.add(id);
    }

    private static AnimationFile parseAnimationFile(ResourceLocation animationId) throws Exception {
        try (InputStream stream = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(animationId)
            .getInputStream()) {
            return parseAnimationStream(stream);
        }
    }

    public static AnimationFile parseAnimationStream(InputStream stream) {
        AnimationFile animationFile = new AnimationFile();
        MolangParser parser = GeckoLibCache.getInstance().parser;
        JsonObject json = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
            .getAsJsonObject();
        for (Map.Entry<String, JsonElement> entry : JsonAnimationUtils.getAnimations(json)) {
            String name = entry.getKey();
            animationFile.putAnimation(
                name,
                JsonAnimationUtils.deserializeJsonToAnimation(JsonAnimationUtils.getAnimation(json, name), parser));
        }
        return animationFile;
    }

    private static void loadDefaultAnimations() {
        if (!DEFAULT_FILES.isEmpty()) {
            return;
        }
        for (ResourceLocation id : DEFAULT_ANIMATIONS) {
            try {
                DEFAULT_FILES.put(id, parseAnimationFile(id));
            } catch (Exception e) {
                TouhouLittleMaid.LOGGER.warn("Failed to load default maid animation {}", id, e);
            }
        }
    }

    private static void mergeDefaultAnimations(AnimationFile target) {
        for (ResourceLocation id : DEFAULT_ANIMATIONS) {
            AnimationFile defaults = DEFAULT_FILES.get(id);
            if (defaults == null) {
                continue;
            }
            defaults.animations()
                .forEach((name, animation) -> {
                    if (!target.animations()
                        .containsKey(name)) {
                        target.putAnimation(name, animation);
                    }
                });
        }
    }
}
