package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyArmorAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyEntityAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyFestivalAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyMaidAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyMaidPose;
import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyScriptAnimation;
import com.github.tartaricacid.touhoulittlemaid.client.gui.entity.cache.MaidThumbnailCache;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidAssetLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.geo.MaidGeoModel;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.texture.ByteArrayTexture;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.texture.FilePackTexture;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.file.AnimationFile;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.resource.GeckoLibCache;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSkins;
import com.google.common.hash.Hashing;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * PORT: upstream {@code client/resource/CustomPackLoader} and
 * {@code GeckoModelLoader}, reduced to what the animation / model layer needs.
 *
 * <p>
 * Installs the bundled upstream packs, then scans {@code <gameDir>/tlm_custom_pack}
 * for folder and zip packs. It reads each {@code assets/<domain>/maid_model.json},
 * loads the Gecko geometry, merges the animation list (the built-in clips fill
 * the gaps) and uploads the texture. Descriptors also provide model groups,
 * metadata and icons for the chooser.
 * </p>
 */
public final class MaidModelPacks {

    private static final String PACK_FOLDER = "tlm_custom_pack";
    private static final String PACK_FILE = "maid_model.json";
    private static final String MODEL_FOLDER = "models/entity/";
    private static final String TEXTURE_FOLDER = "textures/entity/";
    private static final ResourceLocation EASTER_EGG_MODEL = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "models/bedrock/entity/easter_egg_model.json");
    private static final ResourceLocation EASTER_EGG_TEXTURE = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/bedrock/entity/easter_egg_model.png");

    private static final Map<String, MaidModelEntry> ENTRIES = new LinkedHashMap<>();
    private static final Map<String, MaidModelEntry> NORMAL_EGGS = new LinkedHashMap<>();
    private static final Map<String, MaidModelEntry> HASHED_EGGS = new LinkedHashMap<>();
    private static final List<MaidModelPack> PACKS = new ArrayList<>();
    private static final MaidPackLanguages LANGUAGES = new MaidPackLanguages();
    private static final Set<Integer> TEXTURES = new HashSet<>();
    private static boolean loaded;
    private static long revision;

    private MaidModelPacks() {}

    /** PORT: upstream ReloadResourceEvent; called on the client thread after the resource manager reloads. */
    public static void reload() {
        MaidThumbnailCache.clear();
        TEXTURES.forEach(TextureUtil::deleteTexture);
        TEXTURES.clear();
        ENTRIES.clear();
        NORMAL_EGGS.clear();
        HASHED_EGGS.clear();
        PACKS.clear();
        LANGUAGES.clear();
        ChairModelLoader.clear();
        MaidAssetLoader.clear();
        StaticGeoModelLoader.clearCache();
        loaded = false;
        try {
            load();
        } finally {
            // Existing entities and open browsers must drop animation queues and metadata from the previous load.
            revision++;
        }
    }

    public static long revision() {
        return revision;
    }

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
        PlayerMaidModels.load();
        loadEasterEggPlaceholder();
        BundledMaidModelPack.install(packDirectory());
        File folder = packDirectory().toFile();
        if (!folder.isDirectory()) {
            TouhouLittleMaid.LOGGER.info("No {} folder, using built-in maid models", PACK_FOLDER);
            return;
        }
        File[] children = folder.listFiles();
        if (children == null) {
            return;
        }
        Arrays.sort(children, Comparator.comparing(File::getName));
        File bundledPack = folder.toPath()
            .resolve(BundledMaidModelPack.NAME)
            .toFile();
        if (bundledPack.isDirectory()) {
            loadFolder(bundledPack);
        }
        for (File child : children) {
            if (child.getName()
                .equals(BundledMaidModelPack.NAME)) {
                continue;
            }
            if (child.isDirectory()) {
                loadFolder(child);
            } else if (child.getName()
                .toLowerCase(java.util.Locale.ROOT)
                .endsWith(".zip")) {
                    loadZip(child);
                }
        }
    }

    public static Path packDirectory() {
        return Minecraft.getMinecraft().mcDataDir.toPath()
            .resolve(PACK_FOLDER);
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

    // PORT: upstream SpecialMaidRenderEvent resolves a hashed tag before a plain name.
    public static MaidModelEntry findEasterEgg(String name) {
        if (name.isBlank()) {
            return null;
        }
        if (!HASHED_EGGS.isEmpty()) {
            String hash = Hashing.sha1()
                .hashString(name, StandardCharsets.UTF_8)
                .toString();
            MaidModelEntry entry = HASHED_EGGS.get(hash);
            if (entry != null) {
                return entry;
            }
        }
        return NORMAL_EGGS.get(name);
    }

    public static String getDisplayName(String id) {
        MaidModelEntry entry = get(id);
        return translate(entry.name(), entry.id());
    }

    public static String translate(String text, String fallback) {
        return LANGUAGES.translate(text, fallback);
    }

    public static List<MaidModelPack> packs() {
        registerBuiltins();
        return List.copyOf(PACKS);
    }

    public static Collection<String> ids() {
        if (ENTRIES.isEmpty()) {
            registerBuiltins();
        }
        return List.copyOf(ENTRIES.keySet());
    }

    public static boolean exists(String id) {
        return ENTRIES.containsKey(id);
    }

    private static void registerBuiltins() {
        if (!PACKS.isEmpty()) {
            return;
        }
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
                    builtin.entityScale(),
                    1.0F,
                    List.of(),
                    ""));
        }
        PACKS.add(
            new MaidModelPack(
                "{gui.touhou_little_maid.skin.built_in}",
                TouhouLittleMaid.MOD_ID,
                List.of(),
                List.of(),
                "",
                "",
                null,
                List.copyOf(ENTRIES.values())));
    }

    private static void loadEasterEggPlaceholder() {
        try (InputStream stream = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(EASTER_EGG_MODEL)
            .getInputStream()) {
            MaidAssetLoader.registerGeo(EASTER_EGG_MODEL, stream, true);
            GeckoLibCache.getInstance()
                .getAnimations()
                .put(EASTER_EGG_MODEL, new AnimationFile());
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.error("Failed to load the maid model easter egg placeholder", e);
        }
    }

    private static void loadFolder(File root) {
        File assets = new File(root, "assets");
        File[] domains = assets.listFiles(File::isDirectory);
        if (domains == null) {
            return;
        }
        Arrays.sort(domains, Comparator.comparing(File::getName));
        FolderSource source = new FolderSource(root);
        for (File domain : domains) {
            loadFolderLanguages(domain);
            loadFolderManifest(source, root, domain, PACK_FILE);
            loadFolderManifest(source, root, domain, ChairModelLoader.MANIFEST);
        }
    }

    private static void loadFolderManifest(FolderSource source, File root, File domain, String manifest) {
        File json = new File(domain, manifest);
        if (!json.isFile()) {
            return;
        }
        try (InputStream stream = new FileInputStream(json)) {
            loadManifest(source, stream, root.getName(), domain.getName(), manifest);
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.warn("Failed to load model pack {}", json, e);
        }
    }

    private static void loadManifest(PackSource source, InputStream stream, String pack, String domain, String manifest)
        throws IOException {
        if (ChairModelLoader.MANIFEST.equals(manifest)) {
            JsonObject root = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
                .getAsJsonObject();
            List<ChairModelLoader.Info> models = ChairModelLoader.loadPack(root, domain, source::read);
            if (!models.isEmpty()) {
                String name = pack + "/" + domain;
                ChairModelLoader.addPack(ChairModelPack.fromManifest(root, name, loadIcon(source, root, name), models));
            }
        } else {
            loadPack(source, stream, pack + "/" + domain);
        }
    }

    private static void loadFolderLanguages(File domain) {
        File[] files = new File(domain, "lang").listFiles(File::isFile);
        if (files == null) {
            return;
        }
        Arrays.sort(files, Comparator.comparing(File::getName));
        for (File file : files) {
            String path = "assets/" + domain.getName() + "/lang/" + file.getName();
            if (LANGUAGES.accepts(path)) {
                try (InputStream stream = new FileInputStream(file)) {
                    LANGUAGES.load(path, stream);
                } catch (IOException | RuntimeException e) {
                    TouhouLittleMaid.LOGGER.warn("Failed to read maid model pack language {}", file, e);
                }
            }
        }
    }

    private static void loadZip(File zipFile) {
        try (ZipFile zip = new ZipFile(zipFile)) {
            List<? extends ZipEntry> entries = java.util.Collections.list(zip.entries());
            entries.sort(Comparator.comparing(ZipEntry::getName));
            ZipSource source = new ZipSource(zip);
            for (ZipEntry entry : entries) {
                String path = entry.getName();
                if (!entry.isDirectory() && LANGUAGES.accepts(path)) {
                    try (InputStream stream = zip.getInputStream(entry)) {
                        LANGUAGES.load(path, stream);
                    } catch (IOException | RuntimeException e) {
                        TouhouLittleMaid.LOGGER
                            .warn("Failed to read maid model pack language {} in {}", path, zipFile, e);
                    }
                    continue;
                }
                if (entry.isDirectory() || !path.startsWith("assets/")) {
                    continue;
                }
                int separator = path.lastIndexOf('/');
                if (separator < "assets/".length()) {
                    continue;
                }
                String manifest = path.substring(separator + 1);
                if (!PACK_FILE.equals(manifest) && !ChairModelLoader.MANIFEST.equals(manifest)) {
                    continue;
                }
                if (ChairModelLoader.MANIFEST.equals(manifest) && path.indexOf('/', "assets/".length()) != separator) {
                    continue;
                }
                try (InputStream stream = zip.getInputStream(entry)) {
                    loadManifest(
                        source,
                        stream,
                        zipFile.getName(),
                        path.substring("assets/".length(), separator),
                        manifest);
                } catch (Exception e) {
                    TouhouLittleMaid.LOGGER.warn("Failed to load model pack {} in {}", path, zipFile, e);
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
        List<MaidModelEntry> models = new ArrayList<>();
        for (JsonElement element : modelList) {
            if (!element.isJsonObject()) {
                continue;
            }
            try {
                JsonObject descriptor = element.getAsJsonObject();
                EasterEgg egg = readEasterEgg(descriptor);
                MaidModelEntry model = loadModel(source, descriptor);
                if (model != null) {
                    addModel(model, egg, models);
                    loadVariants(source, descriptor, model, egg, models);
                }
            } catch (Exception e) {
                TouhouLittleMaid.LOGGER.warn("Failed to load maid model in {}", sourceName, e);
            }
        }
        if (!models.isEmpty()) {
            PACKS.add(
                new MaidModelPack(
                    textOr(root, "pack_name", sourceName),
                    sourceName,
                    textList(root, "author"),
                    textList(root, "description"),
                    textOr(root, "version", ""),
                    textOr(root, "date", ""),
                    loadIcon(source, root, sourceName),
                    List.copyOf(models)));
        }
    }

    private static void loadVariants(PackSource source, JsonObject json, MaidModelEntry model, EasterEgg egg,
        List<MaidModelEntry> models) {
        JsonElement alternatives = json.get("extra_textures");
        if (alternatives == null || !alternatives.isJsonArray()) {
            return;
        }
        for (JsonElement element : alternatives.getAsJsonArray()) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive()
                .isString()) {
                continue;
            }
            String texture = element.getAsString();
            try {
                ResourceLocation location = new ResourceLocation(texture);
                // PORT: upstream CustomModelPack#decorate — keep IDs stable across the two versions.
                String id = model.id() + "_"
                    + Hashing.md5()
                        .hashString(location.getResourcePath(), StandardCharsets.UTF_8);
                if (ENTRIES.containsKey(id)) {
                    continue;
                }
                int textureId = source.texture(location);
                if (textureId > 0) {
                    MaidModelEntry variant = new MaidModelEntry(
                        id,
                        model.model(),
                        model.animation(),
                        model.name(),
                        model.texture(),
                        textureId,
                        model.entityScale(),
                        model.itemScale(),
                        model.description(),
                        model.soundPack(),
                        model.legacyAnimations(),
                        model.showBackpack(),
                        model.showCustomHead(),
                        false,
                        model.legacyModel());
                    addModel(variant, egg, models);
                }
            } catch (IOException | RuntimeException e) {
                TouhouLittleMaid.LOGGER.warn("Failed to load maid texture variant {}", texture, e);
            }
        }
    }

    private static MaidModelEntry loadModel(PackSource source, JsonObject json) throws Exception {
        boolean legacyMaid = !json.has("is_gecko") || !json.get("is_gecko")
            .getAsBoolean();
        String modelIdString = getString(json, "model_id");
        if (modelIdString == null) {
            return null;
        }
        ResourceLocation modelId = new ResourceLocation(modelIdString);
        if (ENTRIES.containsKey(modelIdString)) {
            return null;
        }
        ResourceLocation model = getLocation(
            json,
            "model",
            new ResourceLocation(modelId.getResourceDomain(), MODEL_FOLDER + modelId.getResourcePath() + ".json"));
        ResourceLocation texture = getLocation(
            json,
            "texture",
            new ResourceLocation(modelId.getResourceDomain(), TEXTURE_FOLDER + modelId.getResourcePath() + ".png"));
        String name = textOr(
            json,
            "name",
            "{model." + modelId.getResourceDomain() + "." + modelId.getResourcePath() + ".name}");
        float scale = readScale(json, "render_entity_scale");
        float itemScale = readScale(json, "render_item_scale");
        boolean showBackpack = !json.has("show_backpack") || json.get("show_backpack")
            .getAsBoolean();
        boolean showCustomHead = !json.has("show_custom_head") || json.get("show_custom_head")
            .getAsBoolean();

        byte[] modelData = source.read(model);
        if (modelData == null) {
            TouhouLittleMaid.LOGGER.warn("Missing maid model {}", model);
            return null;
        }
        MaidAssetLoader.registerGeo(modelId, new ByteArrayInputStream(modelData), legacyMaid);

        List<InputStream> animations = new ArrayList<>();
        List<LegacyAnimation> legacyAnimations = new ArrayList<>();
        JsonArray animationList = json.has("animation") ? json.getAsJsonArray("animation") : null;
        if (legacyMaid && (animationList == null || animationList.size() == 0)) {
            legacyAnimations.addAll(LegacyMaidAnimation.DEFAULT_ACTIONS);
        }
        if (animationList != null) {
            for (JsonElement animationElement : animationList) {
                ResourceLocation animation = new ResourceLocation(animationElement.getAsString());
                if (!animation.getResourcePath()
                    .endsWith(".json")) {
                    if (legacyMaid && animation.getResourcePath()
                        .endsWith(".js")) {
                        if (LegacyMaidPose.DEFAULT.equals(animation)) {
                            legacyAnimations.addAll(LegacyMaidAnimation.DEFAULT_ACTIONS);
                        } else {
                            LegacyAnimation action = loadLegacyAnimation(source, animation);
                            if (action != null) {
                                legacyAnimations.add(action);
                            }
                        }
                    }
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
        return new MaidModelEntry(
            modelIdString,
            modelId,
            modelId,
            name,
            MaidSkins.get(MaidSkins.DEFAULT),
            textureId,
            scale,
            itemScale,
            textList(json, "description"),
            textOr(json, "use_sound_pack_id", ""),
            List.copyOf(legacyAnimations),
            showBackpack,
            showCustomHead,
            false,
            legacyMaid);
    }

    private static EasterEgg readEasterEgg(JsonObject model) {
        JsonElement element = model.get("easter_egg");
        if (element == null || !element.isJsonObject()) {
            return null;
        }
        JsonObject egg = element.getAsJsonObject();
        String tag = getString(egg, "tag");
        JsonElement encrypt = egg.get("encrypt");
        boolean hashed = encrypt != null && encrypt.isJsonPrimitive() && encrypt.getAsBoolean();
        return tag == null || tag.isBlank() ? null : new EasterEgg(tag, hashed);
    }

    private static void addModel(MaidModelEntry model, EasterEgg egg, List<MaidModelEntry> models) {
        if (egg != null) {
            (egg.hashed() ? HASHED_EGGS : NORMAL_EGGS).put(egg.tag(), model);
            // Keep the pack row and metadata, but give previews the same neutral model upstream uses.
            model = new MaidModelEntry(
                model.id(),
                EASTER_EGG_MODEL,
                EASTER_EGG_MODEL,
                egg.hashed() ? "{gui.touhou_little_maid.model_gui.easter_egg.encrypt}"
                    : "{gui.touhou_little_maid.model_gui.easter_egg.normal}",
                EASTER_EGG_TEXTURE,
                -1,
                1.0F,
                model.itemScale(),
                model.description(),
                "",
                List.of(),
                false,
                false,
                true,
                false);
        }
        ENTRIES.put(model.id(), model);
        models.add(model);
    }

    private record EasterEgg(String tag, boolean hashed) {}

    private static LegacyAnimation loadLegacyAnimation(PackSource pack, ResourceLocation id) {
        LegacyAnimation builtin = LegacyEntityAnimation.fromResource(id);
        if (builtin != null) {
            return builtin;
        }
        builtin = LegacyFestivalAnimation.fromResource(id);
        if (builtin != null) {
            return builtin;
        }
        builtin = LegacyMaidAnimation.fromResource(id);
        if (builtin != null) {
            return builtin;
        }
        builtin = LegacyArmorAnimation.fromResource(id);
        if (builtin != null) {
            return builtin;
        }
        LegacyMaidPose pose = LegacyMaidPose.fromResource(id);
        if (pose != null) {
            return pose;
        }
        LegacyAnimation task = LegacyMaidAnimation.taskAction(id);
        if (task != null) {
            return task;
        }
        if (id.getResourcePath()
            .contains("..")
            || id.getResourcePath()
                .contains("\\")
            || id.getResourceDomain()
                .contains("/")
            || id.getResourceDomain()
                .contains("\\")
            || id.getResourceDomain()
                .contains("..")) {
            return null;
        }
        try {
            byte[] contents = pack.read(id);
            return contents == null ? null
                : LegacyScriptAnimation.load(id, new String(contents, StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException failure) {
            TouhouLittleMaid.LOGGER.warn("Failed to load legacy maid animation {}", id, failure);
            return null;
        }
    }

    private static MaidModelPack.Icon loadIcon(PackSource source, JsonObject root, String sourceName) {
        try {
            ResourceLocation location = getLocation(root, "icon", null);
            if (location == null) {
                return null;
            }
            byte[] bytes = source.read(location);
            if (bytes == null) {
                return null;
            }
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null) {
                return null;
            }
            int delay = root.has("icon_delay") ? Math.max(
                1,
                root.get("icon_delay")
                    .getAsInt())
                : 2;
            int frames = image.getHeight() % image.getWidth() == 0 ? image.getHeight() / image.getWidth() : 1;
            int id = TextureUtil.glGenTextures();
            try {
                TextureUtil.uploadTextureImageAllocate(id, image, false, true);
            } catch (RuntimeException failure) {
                TextureUtil.deleteTexture(id);
                throw failure;
            }
            TEXTURES.add(id);
            return new MaidModelPack.Icon(id, frames, delay);
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.warn("Failed to load model pack icon from {}", sourceName, e);
            return null;
        }
    }

    private static float readScale(JsonObject json, String key) {
        JsonElement value = json.get(key);
        if (value == null || !value.isJsonPrimitive()
            || !value.getAsJsonPrimitive()
                .isNumber()) {
            return 1.0F;
        }
        float scale = value.getAsFloat();
        if (!Float.isFinite(scale)) {
            return 1.0F;
        }
        // PORT: upstream MaidModelInfo#decorate limits entity scale, but leaves item scale independent.
        if ("render_entity_scale".equals(key)) {
            return Math.max(0.2F, Math.min(2.0F, scale));
        }
        return scale > 0.0F ? scale : 1.0F;
    }

    public static String textOr(JsonObject json, String key, String fallback) {
        JsonElement element = json.get(key);
        if (element != null && element.isJsonPrimitive()
            && element.getAsJsonPrimitive()
                .isString()) {
            String value = element.getAsString();
            return value.isEmpty() ? fallback : value;
        }
        return fallback;
    }

    public static List<String> textList(JsonObject json, String key) {
        JsonElement element = json.get(key);
        if (element == null) {
            return List.of();
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive()
            .isString()) {
            return List.of(element.getAsString());
        }
        List<String> list = new ArrayList<>();
        if (element.isJsonArray()) {
            for (JsonElement line : element.getAsJsonArray()) {
                if (line.isJsonPrimitive() && line.getAsJsonPrimitive()
                    .isString()) {
                    list.add(line.getAsString());
                }
            }
        }
        return List.copyOf(list);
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

        private final Path assets;

        private FolderSource(File root) {
            this.assets = root.toPath()
                .toAbsolutePath()
                .normalize()
                .resolve("assets");
        }

        private File file(ResourceLocation location) {
            Path domain = this.assets.resolve(location.getResourceDomain())
                .normalize();
            Path path = domain.resolve(location.getResourcePath())
                .normalize();
            return domain.startsWith(this.assets) && path.startsWith(domain) ? path.toFile() : null;
        }

        @Override
        public byte[] read(ResourceLocation location) throws IOException {
            File file = file(location);
            if (file == null || !file.isFile()) {
                return null;
            }
            try (InputStream stream = new FileInputStream(file)) {
                return stream.readAllBytes();
            }
        }

        @Override
        public int texture(ResourceLocation location) throws IOException {
            File file = file(location);
            if (file == null || !file.isFile()) {
                return -1;
            }
            FilePackTexture texture = new FilePackTexture(file);
            texture.loadTexture(
                Minecraft.getMinecraft()
                    .getResourceManager());
            int id = texture.getGlTextureId();
            TEXTURES.add(id);
            return id;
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
            int id = texture.getGlTextureId();
            TEXTURES.add(id);
            return id;
        }
    }
}
