package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import com.eliotlash.molang.MolangParser;
import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.texture.FilePackTexture;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.builder.Animation;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.file.AnimationFile;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.file.AnimationFileLoader;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.file.GeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.molang.MolangRegistrar;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.resource.GeckoLibCache;

/**
 * PORT: upstream {@code client/resource/models/MaidModels}. The port keeps a
 * single model table: it starts with the five built-in winefox skins and then
 * merges {@code tlm_custom_pack/} entries loaded by {@link CustomPackLoader}.
 *
 * <p>
 * Geckolib 3 only caches resources found under {@code geo/} and
 * {@code animations/}; custom packs keep their own files, so models and merged
 * animation files are loaded through Geckolib's file APIs and memoised here.
 * </p>
 */
public final class MaidModels {

    public static final String DEFAULT = "winefox";

    private static final Map<String, MaidModelInfo> MODELS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, MaidModelInfo> BY_MODEL = new LinkedHashMap<>();
    private static final Map<ResourceLocation, MaidModelInfo> BY_ANIMATION = new LinkedHashMap<>();
    private static final Map<ResourceLocation, GeoModel> LOADED_MODELS = new LinkedHashMap<>();
    private static final Map<ResourceLocation, AnimationFile> LOADED_ANIMATIONS = new LinkedHashMap<>();

    private static boolean initialized;

    private MaidModels() {}

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        registerBuiltin();
        CustomPackLoader.load();
    }

    private static void registerBuiltin() {
        ResourceLocation model = new ResourceLocation(TouhouLittleMaid.MOD_ID, "geo/entity/winefox.json");
        ResourceLocation animation = new ResourceLocation(
            TouhouLittleMaid.MOD_ID,
            "animations/entity/winefox.animation.json");
        register(new MaidModelInfo("winefox", model, animation, skin("winefox"), null, null, null, 0.65F));
        register(variant("winefox_blue", model, animation));
        register(variant("winefox_matured", model, animation));
        register(variant("winefox_jk", model, animation));
        register(variant("winefox_hanfu", model, animation));
    }

    private static MaidModelInfo variant(String id, ResourceLocation model, ResourceLocation animation) {
        return new MaidModelInfo(id, model, animation, skin(id), null, null, null, 0.65F);
    }

    private static ResourceLocation skin(String id) {
        return new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/entity/" + id + ".png");
    }

    public static void register(MaidModelInfo info) {
        MODELS.put(info.id, info);
        BY_MODEL.put(info.model, info);
        BY_ANIMATION.put(info.animation, info);
        if (info.textureFile != null && info.textureFile.isFile()) {
            Minecraft.getMinecraft()
                .getTextureManager()
                .loadTexture(info.texture, new FilePackTexture(info.textureFile));
        }
    }

    public static MaidModelInfo get(String id) {
        MaidModelInfo info = MODELS.get(id);
        return info == null ? MODELS.get(DEFAULT) : info;
    }

    public static boolean exists(String id) {
        return MODELS.containsKey(id);
    }

    public static List<String> ids() {
        return new ArrayList<>(MODELS.keySet());
    }

    /** Custom model lazily loaded from the pack file, or null for built-ins. */
    public static GeoModel loadModel(ResourceLocation location) {
        MaidModelInfo info = BY_MODEL.get(location);
        if (info == null || info.modelFile == null) {
            return null;
        }
        GeoModel model = LOADED_MODELS.get(location);
        if (model == null) {
            model = GeoModelLoader.getInstance()
                .loadModelFromFile(info.modelFile, location);
            LOADED_MODELS.put(location, model);
        }
        return model;
    }

    /** Custom animation lookup; built-ins fall through to Geckolib's cache. */
    public static Animation getAnimation(String modelId, String name) {
        MaidModelInfo info = MODELS.get(modelId);
        if (info == null) {
            return null;
        }
        if (info.animationFiles.isEmpty()) {
            AnimationFile cached = GeckoLibCache.getInstance()
                .getAnimations()
                .get(info.animation);
            return cached == null ? null : cached.getAnimation(name);
        }
        AnimationFile file = LOADED_ANIMATIONS.get(info.animation);
        if (file == null) {
            file = loadAnimations(info);
            LOADED_ANIMATIONS.put(info.animation, file);
        }
        return file.getAnimation(name);
    }

    private static AnimationFile loadAnimations(MaidModelInfo info) {
        MolangParser parser = MolangRegistrar.getParser();
        AnimationFile merged = new AnimationFile();
        for (File animationFile : info.animationFiles) {
            AnimationFile loaded = AnimationFileLoader.getInstance()
                .loadAllAnimations(parser, animationFile, info.animation);
            if (loaded == null) {
                continue;
            }
            for (Animation animation : loaded.getAllAnimations()) {
                if (animation != null && animation.animationName != null) {
                    merged.putAnimation(animation.animationName, animation);
                }
            }
        }
        return merged;
    }
}
