package com.github.tartaricacid.touhoulittlemaid.client.model.geo;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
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

/** Loads the bundled winefox model/animation into the 4.x cache. */
public final class MaidAssetLoader {

    private MaidAssetLoader() {}

    public static void load(ResourceLocation modelId, ResourceLocation animationId) {
        GeckoLibCache cache = GeckoLibCache.getInstance();
        if (cache.getGeoModels()
            .containsKey(modelId)
            && cache.getAnimations()
                .containsKey(animationId)) {
            return;
        }
        try {
            loadModel(cache, modelId);
            loadAnimations(cache, animationId);
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.error("Failed to load maid assets {} / {}", modelId, animationId, e);
        }
    }

    private static void loadModel(GeckoLibCache cache, ResourceLocation modelId) throws Exception {
        try (InputStream stream = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(modelId)
            .getInputStream()) {
            RawGeoModel raw = Converter.fromInputStream(stream);
            if (raw.getFormatVersion() != FormatVersion.NEW) {
                return;
            }
            RawGeometryTree tree = RawGeometryTree.parseHierarchy(raw);
            GeoModel model = GeoBuilder.getGeoBuilder()
                .constructGeoModel(tree);
            cache.getGeoModels()
                .put(modelId, model);
        }
    }

    private static void loadAnimations(GeckoLibCache cache, ResourceLocation animationId) throws Exception {
        AnimationFile animationFile = new AnimationFile();
        MolangParser parser = cache.parser;
        try (InputStream stream = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(animationId)
            .getInputStream()) {
            JsonObject json = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
                .getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : JsonAnimationUtils.getAnimations(json)) {
                String name = entry.getKey();
                animationFile.putAnimation(
                    name,
                    JsonAnimationUtils.deserializeJsonToAnimation(JsonAnimationUtils.getAnimation(json, name), parser));
            }
        }
        cache.getAnimations()
            .put(animationId, animationFile);
    }
}
