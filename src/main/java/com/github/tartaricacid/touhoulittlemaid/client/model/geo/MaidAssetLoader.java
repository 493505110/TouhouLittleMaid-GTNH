package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition.ConditionManager;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.MolangParser;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.file.AnimationFile;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.Converter;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.FormatVersion;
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
 * Loads the bundled maid models/animations into the 4.x cache.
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

    private MaidAssetLoader() {}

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
        RawGeoModel raw = Converter.fromInputStream(stream);
        if (raw.getFormatVersion() != FormatVersion.NEW) {
            return;
        }
        RawGeometryTree tree = RawGeometryTree.parseHierarchy(raw);
        GeoModel model = GeoBuilder.getGeoBuilder()
            .constructGeoModel(tree);
        GeckoLibCache.getInstance()
            .getGeoModels()
            .put(modelId, model);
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
    }

    private static AnimationFile parseAnimationFile(ResourceLocation animationId) throws Exception {
        try (InputStream stream = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(animationId)
            .getInputStream()) {
            return parseAnimationStream(stream);
        }
    }

    private static AnimationFile parseAnimationStream(InputStream stream) throws Exception {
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
