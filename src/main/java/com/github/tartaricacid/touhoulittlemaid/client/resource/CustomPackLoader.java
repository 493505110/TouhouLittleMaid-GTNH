package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * PORT: upstream {@code client/resource/CustomPackLoader}, reduced to what the
 * 1.7.10 renderer needs.
 *
 * <p>
 * Packs live in {@code <gameDir>/tlm_custom_pack/} as folders with
 * {@code assets/<domain>/maid_model.json}. Only Geckolib {@code .json}
 * animation files are loaded; the upstream {@code .js} scripts need a JS
 * engine that 1.7.10 does not provide.
 * </p>
 */
public final class CustomPackLoader {

    private static final String DIR_NAME = "tlm_custom_pack";
    private static final String JSON_FILE = "maid_model.json";
    private static final float SCALE_MIN = 0.2F;
    private static final float SCALE_MAX = 2.0F;

    private CustomPackLoader() {}

    public static void load() {
        File dir = new File(Minecraft.getMinecraft().mcDataDir, DIR_NAME);
        if (!dir.isDirectory()) {
            return;
        }
        File[] entries = dir.listFiles();
        if (entries == null) {
            return;
        }
        int count = 0;
        for (File entry : entries) {
            if (entry.isDirectory()) {
                count += loadFolder(entry);
            }
        }
        if (count > 0) {
            TouhouLittleMaid.LOGGER.info("Loaded {} custom maid model(s) from {}", count, DIR_NAME);
        }
    }

    private static int loadFolder(File root) {
        File assets = new File(root, "assets");
        File[] domains = assets.listFiles();
        if (domains == null) {
            return 0;
        }
        int count = 0;
        for (File domainDir : domains) {
            if (!domainDir.isDirectory()) {
                continue;
            }
            File json = new File(domainDir, JSON_FILE);
            if (!json.isFile()) {
                continue;
            }
            try (InputStreamReader reader = new InputStreamReader(new FileInputStream(json), StandardCharsets.UTF_8)) {
                JsonObject pack = new JsonParser().parse(reader)
                    .getAsJsonObject();
                count += parsePack(pack, root);
            } catch (Exception e) {
                TouhouLittleMaid.LOGGER.error("Failed to read model pack {}", json, e);
            }
        }
        return count;
    }

    private static int parsePack(JsonObject pack, File root) {
        JsonArray list = pack.getAsJsonArray("model_list");
        if (list == null) {
            return 0;
        }
        int count = 0;
        for (JsonElement element : list) {
            if (element.isJsonObject() && parseModel(element.getAsJsonObject(), root)) {
                ++count;
            }
        }
        return count;
    }

    private static boolean parseModel(JsonObject object, File root) {
        String id = string(object, "model_id");
        ResourceLocation model = location(string(object, "model"));
        ResourceLocation texture = location(string(object, "texture"));
        if (id.isEmpty() || model == null || texture == null) {
            return false;
        }
        File modelFile = resolve(root, model);
        File textureFile = resolve(root, texture);
        if (!modelFile.isFile() || !textureFile.isFile()) {
            TouhouLittleMaid.LOGGER.warn("Model pack entry {} is missing model/texture files", id);
            return false;
        }
        List<File> animations = new ArrayList<>();
        JsonArray animationArray = object.getAsJsonArray("animation");
        if (animationArray != null) {
            for (JsonElement element : animationArray) {
                if (!element.isJsonPrimitive()) {
                    continue;
                }
                ResourceLocation location = location(element.getAsString());
                if (location == null || !location.getResourcePath()
                    .endsWith(".json")) {
                    // .js animation scripts are not supported on 1.7.10.
                    continue;
                }
                File file = resolve(root, location);
                if (file.isFile()) {
                    animations.add(file);
                }
            }
        }
        float scale = object.has("render_entity_scale") ? object.get("render_entity_scale")
            .getAsFloat() : 1.0F;
        scale = Math.max(SCALE_MIN, Math.min(SCALE_MAX, scale));
        ResourceLocation virtualAnimation = new ResourceLocation(
            TouhouLittleMaid.MOD_ID,
            "animations/custom/" + Integer.toHexString(id.hashCode()) + ".json");
        MaidModels.register(
            new MaidModelInfo(id, model, virtualAnimation, texture, modelFile, textureFile, animations, scale));
        return true;
    }

    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element == null || !element.isJsonPrimitive() ? "" : element.getAsString();
    }

    private static ResourceLocation location(String value) {
        if (value == null || !value.contains(":")) {
            return null;
        }
        try {
            return new ResourceLocation(value);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static File resolve(File root, ResourceLocation location) {
        return new File(new File(new File(root, "assets"), location.getResourceDomain()), location.getResourcePath());
    }
}
