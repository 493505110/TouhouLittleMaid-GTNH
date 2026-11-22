package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidAssetLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidGeoModel;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.texture.ByteArrayTexture;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.texture.FilePackTexture;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * PORT: upstream {@code client/resource/CustomPackLoader} and
 * {@code GeckoModelLoader}, reduced to what the animation / model layer needs.
 *
 * <p>
 * Scans {@code <gameDir>/tlm_custom_pack} for folder and zip packs, reads each
 * {@code assets/<domain>/maid_model.json}, loads the Gecko geometry, merges
 * the animation list (the built-in clips fill the gaps) and uploads the
 * texture. The model selection GUI lists these entries next to the built-in
 * skins; GUI details such as pack paging and search remain a later
 * milestone.
 * </p>
 */
public final class MaidModelPacks {

    private static final String PACK_FOLDER = "tlm_custom_pack";
    private static final String PACK_FILE = "maid_model.json";
    private static final String MODEL_FOLDER = "models/entity/";
    private static final String TEXTURE_FOLDER = "textures/entity/";

    private static final Map<String, MaidModelEntry> ENTRIES = new LinkedHashMap<>();
    private static boolean loaded;

    private MaidModelPacks() {}

    public static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        registerBuiltins();
        for (String id : MaidSkins.builtinIds()) {
            MaidGeoModel.Builtin builtin = MaidGeoModel.builtin(id);
            MaidAssetLoader.load(builtin.model(), builtin.animation(), builtin.animationFiles());
        }
        File folder = new File(Minecraft.getMinecraft().mcDataDir, PACK_FOLDER);
        if (!folder.isDirectory()) {
            TouhouLittleMaid.LOGGER.info("No {} folder, using built-in maid models", PACK_FOLDER);
            return;
        }
        File[] children = folder.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                loadFolder(child);
            } else if (child.getName()
                .toLowerCase(java.util.Locale.ROOT)
                .endsWith(".zip")) {
                    loadZip(child);
                }
        }
    }

    public static MaidModelEntry get(String id) {
        if (ENTRIES.isEmpty()) {
            // Renderers may be reached before ClientProxy#init on some paths.
            registerBuiltins();
        }
        MaidModelEntry entry = ENTRIES.get(id);
        if (entry == null) {
            entry = ENTRIES.get(MaidSkins.DEFAULT);
        }
        return entry;
    }

    public static MaidModelEntry defaultEntry() {
        return get(MaidSkins.DEFAULT);
    }

    public static String getDisplayName(String id) {
        MaidModelEntry entry = get(id);
        String name = entry.name();
        if (name.startsWith("{") && name.endsWith("}")) {
            String key = name.substring(1, name.length() - 1);
            return StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : entry.id();
        }
        return name;
    }

    public static Collection<String> ids() {
        return ENTRIES.keySet();
    }

    public static boolean exists(String id) {
        return ENTRIES.containsKey(id);
    }

    private static void registerBuiltins() {
        for (String id : MaidSkins.builtinIds()) {
            MaidGeoModel.Builtin builtin = MaidGeoModel.builtin(id);
            String nameId = "winefox_blue".equals(id) ? MaidSkins.DEFAULT : id;
            ENTRIES.put(
                id,
                new MaidModelEntry(
                    id,
                    builtin.model(),
                    builtin.animation(),
                    "{model.geckolib." + nameId + ".name}",
                    MaidSkins.get(id),
                    -1,
                    builtin.entityScale()));
        }
    }

    private static void loadFolder(File root) {
        File assets = new File(root, "assets");
        File[] domains = assets.listFiles(File::isDirectory);
        if (domains == null) {
            return;
        }
        for (File domain : domains) {
            File json = new File(domain, PACK_FILE);
            if (!json.isFile()) {
                continue;
            }
            try (InputStream stream = new FileInputStream(json)) {
                loadPack(new FolderSource(root), stream, json.getName());
            } catch (Exception e) {
                TouhouLittleMaid.LOGGER.warn("Failed to load maid model pack {}", json, e);
            }
        }
    }

    private static void loadZip(File zipFile) {
        try (ZipFile zip = new ZipFile(zipFile)) {
            List<? extends ZipEntry> entries = java.util.Collections.list(zip.entries());
            for (ZipEntry entry : entries) {
                String path = entry.getName();
                if (!path.startsWith("assets/") || !path.endsWith("/" + PACK_FILE)) {
                    continue;
                }
                try (InputStream stream = zip.getInputStream(entry)) {
                    loadPack(new ZipSource(zip), stream, zipFile.getName() + ":" + path);
                } catch (Exception e) {
                    TouhouLittleMaid.LOGGER.warn("Failed to load maid model pack {}", path, e);
                }
            }
        } catch (IOException e) {
            TouhouLittleMaid.LOGGER.warn("Failed to open maid model pack {}", zipFile, e);
        }
    }

    private static void loadPack(PackSource source, InputStream jsonStream, String sourceName) throws IOException {
        JsonObject root = new JsonParser().parse(new InputStreamReader(jsonStream, StandardCharsets.UTF_8))
            .getAsJsonObject();
        JsonArray modelList = root.getAsJsonArray("model_list");
        if (modelList == null) {
            return;
        }
        for (JsonElement element : modelList) {
            if (!element.isJsonObject()) {
                continue;
            }
            try {
                loadModel(source, element.getAsJsonObject());
            } catch (Exception e) {
                TouhouLittleMaid.LOGGER.warn("Failed to load maid model in {}", sourceName, e);
            }
        }
    }

    private static void loadModel(PackSource source, JsonObject json) throws Exception {
        if (!json.has("is_gecko") || !json.get("is_gecko")
            .getAsBoolean()) {
            // PORT: legacy (non-Gecko / JS) models are out of scope.
            return;
        }
        String modelIdString = getString(json, "model_id");
        if (modelIdString == null) {
            return;
        }
        ResourceLocation modelId = new ResourceLocation(modelIdString);
        if (ENTRIES.containsKey(modelIdString)) {
            return;
        }
        ResourceLocation model = getLocation(
            json,
            "model",
            new ResourceLocation(modelId.getResourceDomain(), MODEL_FOLDER + modelId.getResourcePath() + ".json"));
        ResourceLocation texture = getLocation(
            json,
            "texture",
            new ResourceLocation(modelId.getResourceDomain(), TEXTURE_FOLDER + modelId.getResourcePath() + ".png"));
        String name = getString(json, "name");
        if (name == null || name.isEmpty()) {
            name = modelIdString;
        }
        float scale = json.has("render_entity_scale") ? json.get("render_entity_scale")
            .getAsFloat() : 1.0F;

        byte[] modelData = source.read(model);
        if (modelData == null) {
            TouhouLittleMaid.LOGGER.warn("Missing maid model {}", model);
            return;
        }
        MaidAssetLoader.registerGeo(modelId, new ByteArrayInputStream(modelData));

        List<InputStream> animations = new ArrayList<>();
        JsonArray animationList = json.has("animation") ? json.getAsJsonArray("animation") : null;
        if (animationList != null) {
            for (JsonElement animationElement : animationList) {
                ResourceLocation animation = new ResourceLocation(animationElement.getAsString());
                if (!animation.getResourcePath()
                    .endsWith(".json")) {
                    continue;
                }
                byte[] data = source.read(animation);
                if (data != null) {
                    animations.add(new ByteArrayInputStream(data));
                }
            }
        }
        MaidAssetLoader.registerMaidAnimations(modelId, animations);

        int textureId = source.texture(texture);
        ENTRIES.put(
            modelIdString,
            new MaidModelEntry(
                modelIdString,
                modelId,
                modelId,
                name,
                MaidSkins.get(MaidSkins.DEFAULT),
                textureId,
                scale));
    }

    private static String getString(JsonObject json, String key) {
        return json.has(key) && !json.get(key)
            .isJsonNull() ? json.get(key)
                .getAsString() : null;
    }

    private static ResourceLocation getLocation(JsonObject json, String key, ResourceLocation fallback) {
        String value = getString(json, key);
        return value == null ? fallback : new ResourceLocation(value);
    }

    private interface PackSource {

        byte[] read(ResourceLocation location) throws IOException;

        int texture(ResourceLocation location) throws IOException;
    }

    private static final class FolderSource implements PackSource {

        private final File root;

        private FolderSource(File root) {
            this.root = root;
        }

        private File file(ResourceLocation location) {
            return new File(this.root, "assets/" + location.getResourceDomain() + "/" + location.getResourcePath());
        }

        @Override
        public byte[] read(ResourceLocation location) throws IOException {
            File file = file(location);
            if (!file.isFile()) {
                return null;
            }
            try (InputStream stream = new FileInputStream(file)) {
                return stream.readAllBytes();
            }
        }

        @Override
        public int texture(ResourceLocation location) throws IOException {
            File file = file(location);
            if (!file.isFile()) {
                return -1;
            }
            FilePackTexture texture = new FilePackTexture(file);
            texture.loadTexture(
                Minecraft.getMinecraft()
                    .getResourceManager());
            return texture.getGlTextureId();
        }
    }

    private static final class ZipSource implements PackSource {

        private final ZipFile zip;

        private ZipSource(ZipFile zip) {
            this.zip = zip;
        }

        private ZipEntry entry(ResourceLocation location) {
            return this.zip.getEntry("assets/" + location.getResourceDomain() + "/" + location.getResourcePath());
        }

        @Override
        public byte[] read(ResourceLocation location) throws IOException {
            ZipEntry entry = entry(location);
            if (entry == null) {
                return null;
            }
            try (InputStream stream = this.zip.getInputStream(entry)) {
                return stream.readAllBytes();
            }
        }

        @Override
        public int texture(ResourceLocation location) throws IOException {
            byte[] data = read(location);
            if (data == null) {
                return -1;
            }
            ByteArrayTexture texture = new ByteArrayTexture(data, location.toString());
            texture.loadTexture(
                Minecraft.getMinecraft()
                    .getResourceManager());
            return texture.getGlTextureId();
        }
    }
}
