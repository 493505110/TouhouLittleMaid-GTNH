package com.github.tartaricacid.touhoulittlemaid.model;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.google.common.hash.Hashing;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * PORT: upstream {@code entity/info/ServerCustomPackLoader} and
 * {@code ServerMaidModels}; load names and spawn IDs without client assets.
 */
public final class MaidModelSpawnCatalog {

    private static final String PACK_DIRECTORY = "tlm_custom_pack";
    private static final String MANIFEST = "maid_model.json";
    // Upstream ServerCustomPackLoader only visits ZIP directory entries matching assets/<domain>/.
    private static final Pattern ZIP_DOMAIN = Pattern.compile("^assets/([\\w.]+)/$");
    private static final Pattern MODEL_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9/._-]+");
    private static volatile Catalog catalog = new Catalog(List.of(), Map.of(), Map.of());

    private record Catalog(List<String> ids, Map<String, String> names, Map<String, String> english) {}

    public static String displayName(String id) {
        Catalog snapshot = catalog;
        String name = snapshot.names()
            .get(id);
        if (name == null || !name.startsWith("{") || !name.endsWith("}")) {
            return name;
        }
        String key = name.substring(1, name.length() - 1);
        String translated = snapshot.english()
            .get(key);
        return translated != null ? translated
            : StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : null;
    }

    private MaidModelSpawnCatalog() {}

    /** Reload server-local metadata without touching client model or texture classes. */
    public static void reload() {
        reload(Paths.get(PACK_DIRECTORY));
    }

    static synchronized void reload(Path directory) {
        Map<String, String> discovered = new LinkedHashMap<>();
        Map<String, String> english = new HashMap<>();
        try {
            Files.createDirectories(directory);
            File[] packs = directory.toFile()
                .listFiles();
            if (packs != null) {
                Arrays.sort(packs, Comparator.comparing(File::getName));
                for (File pack : packs) {
                    if (pack.isDirectory()) {
                        readFolderPack(pack, discovered, english);
                    } else if (pack.isFile() && pack.getName()
                        .endsWith(".zip")) {
                            readZipPack(pack, discovered, english);
                        }
                }
            }
        } catch (IOException | SecurityException e) {
            TouhouLittleMaid.LOGGER.warn("Failed to scan server maid model packs in {}", directory, e);
        }
        List<String> modelIds = List.copyOf(discovered.keySet());
        // Dedicated servers do not install the bundled client pack. Keep it out of the spawn pool.
        loadBundledNames(discovered, english);
        catalog = new Catalog(modelIds, Map.copyOf(discovered), Map.copyOf(english));
        TouhouLittleMaid.LOGGER
            .info("Loaded {} server-selectable maid model IDs from {}", modelIds.size(), directory.toAbsolutePath());
    }

    /** Returns {@code null} when the server has no selectable custom-pack models. */
    public static String randomModelId(Random random) {
        List<String> snapshot = catalog.ids();
        return snapshot.isEmpty() ? null : snapshot.get(random.nextInt(snapshot.size()));
    }

    static List<String> modelIds() {
        return catalog.ids();
    }

    private static void readFolderPack(File pack, Map<String, String> discovered, Map<String, String> english) {
        File assets = new File(pack, "assets");
        File[] domains = assets.listFiles(File::isDirectory);
        if (domains == null) {
            return;
        }
        Arrays.sort(domains, Comparator.comparing(File::getName));
        for (File domain : domains) {
            File[] languages = new File(domain, "lang").listFiles();
            if (languages != null) {
                for (File file : languages) {
                    if (file.isFile() && isEnglish(file.getName())) {
                        loadEnglish(file.getName(), () -> Files.newInputStream(file.toPath()), english);
                    }
                }
            }
            File manifest = new File(domain, MANIFEST);
            if (manifest.isFile()) {
                try (InputStream stream = Files.newInputStream(manifest.toPath())) {
                    readManifest(stream, manifest.toString(), discovered);
                } catch (IOException | RuntimeException e) {
                    TouhouLittleMaid.LOGGER.warn("Failed to read server maid model manifest {}", manifest, e);
                }
            }
        }
    }

    private static void readZipPack(File pack, Map<String, String> discovered, Map<String, String> english) {
        try (ZipFile zip = new ZipFile(pack)) {
            List<ZipEntry> entries = new ArrayList<>();
            Enumeration<? extends ZipEntry> enumeration = zip.entries();
            while (enumeration.hasMoreElements()) {
                entries.add(enumeration.nextElement());
            }
            entries.sort(Comparator.comparing(ZipEntry::getName));
            Set<String> domains = new LinkedHashSet<>();
            for (ZipEntry entry : entries) {
                String[] parts = entry.getName()
                    .split("/");
                if (parts.length == 4 && parts[0].equals("assets") && parts[2].equals("lang") && isEnglish(parts[3])) {
                    loadEnglish(parts[3], () -> zip.getInputStream(entry), english);
                }
                Matcher path = ZIP_DOMAIN.matcher(entry.getName());
                if (entry.isDirectory() && path.matches()) {
                    domains.add(path.group(1));
                }
            }
            for (String domain : domains) {
                ZipEntry manifest = zip.getEntry("assets/" + domain + "/" + MANIFEST);
                if (manifest == null || manifest.isDirectory()) {
                    continue;
                }
                try (InputStream stream = zip.getInputStream(manifest)) {
                    readManifest(stream, pack.getName() + "!" + manifest.getName(), discovered);
                } catch (IOException | RuntimeException e) {
                    TouhouLittleMaid.LOGGER
                        .warn("Failed to read server maid model manifest {} in {}", manifest.getName(), pack, e);
                }
            }
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.warn("Failed to open server maid model pack {}", pack, e);
        }
    }

    private static boolean isEnglish(String file) {
        return file.equalsIgnoreCase("en_us.json") || file.equalsIgnoreCase("en_us.lang");
    }

    private interface LanguageSource {

        InputStream open() throws IOException;
    }

    private static void loadEnglish(String file, LanguageSource source, Map<String, String> english) {
        try (InputStream input = source.open()) {
            english.putAll(PackLanguageReader.read(input, file.equalsIgnoreCase("en_us.json")));
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.warn("Cannot read model translations {}", file, e);
        }
    }

    private static void loadBundledNames(Map<String, String> names, Map<String, String> english) {
        for (String domain : List.of(
            "touhou_little_maid",
            "touhou_little_maid_old",
            "touhou_little_maid_seihou",
            "authors_and_credits",
            "geckolib",
            "minecraft_15th")) {
            String base = "/assets/touhou_little_maid/tlm_custom_pack/touhou_little_maid-1.0.0/assets/" + domain + "/";
            try (InputStream manifest = MaidModelSpawnCatalog.class.getResourceAsStream(base + MANIFEST);
                InputStream lang = MaidModelSpawnCatalog.class.getResourceAsStream(base + "lang/en_us.json")) {
                if (manifest != null) {
                    readManifest(manifest, base, names);
                }
                if (lang != null) {
                    PackLanguageReader.read(lang, true)
                        .forEach(english::putIfAbsent);
                }
            } catch (IOException | RuntimeException e) {
                TouhouLittleMaid.LOGGER.warn("Cannot load bundled model names for {}", domain, e);
            }
        }
    }

    private static void readManifest(InputStream stream, String source, Map<String, String> discovered)
        throws IOException {
        JsonElement rootElement = new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        if (rootElement == null || !rootElement.isJsonObject()) {
            TouhouLittleMaid.LOGGER.warn("Ignoring invalid maid model manifest {}", source);
            return;
        }

        JsonObject root = rootElement.getAsJsonObject();
        JsonElement packName = root.get("pack_name");
        JsonElement modelListElement = root.get("model_list");
        if (packName == null || !packName.isJsonPrimitive()
            || !packName.getAsJsonPrimitive()
                .isString()
            || modelListElement == null
            || !modelListElement.isJsonArray()
            || modelListElement.getAsJsonArray()
                .size() == 0) {
            throw new IllegalArgumentException("Expected non-empty pack_name and model_list in " + source);
        }

        // Upstream decorates and validates the full manifest before inserting any IDs into ServerMaidModels.
        List<ModelMetadata> models = new ArrayList<>();
        for (JsonElement element : modelListElement.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException("Expected a model object in " + source);
            }
            JsonObject descriptor = element.getAsJsonObject();
            JsonElement idElement = descriptor.get("model_id");
            if (idElement == null || !idElement.isJsonPrimitive()
                || !idElement.getAsJsonPrimitive()
                    .isString()) {
                throw new IllegalArgumentException("Expected a model_id in " + source);
            }
            String modelId = normalizeModelId(idElement.getAsString());

            JsonElement easterEgg = descriptor.get("easter_egg");
            boolean hasEasterEgg = easterEgg != null && !easterEgg.isJsonNull();
            if (hasEasterEgg && !easterEgg.isJsonObject()) {
                throw new IllegalArgumentException("Expected an easter_egg object in " + source);
            }

            List<String> extraTexturePaths = new ArrayList<>();
            JsonElement extraTextures = descriptor.get("extra_textures");
            if (extraTextures != null && !extraTextures.isJsonNull()) {
                if (!extraTextures.isJsonArray()) {
                    throw new IllegalArgumentException("Expected extra_textures array in " + source);
                }
                for (JsonElement texture : extraTextures.getAsJsonArray()) {
                    if (!texture.isJsonPrimitive() || !texture.getAsJsonPrimitive()
                        .isString()) {
                        throw new IllegalArgumentException("Expected extra texture IDs in " + source);
                    }
                    extraTexturePaths.add(new ResourceLocation(texture.getAsString()).getResourcePath());
                }
            }
            JsonElement label = descriptor.get("name");
            String name = label != null && label.isJsonPrimitive() ? label.getAsString()
                : "{model." + modelId.replace(':', '.') + ".name}";
            models.add(new ModelMetadata(modelId, name, extraTexturePaths, hasEasterEgg));
        }

        for (ModelMetadata model : models) {
            if (model.easterEgg()) {
                continue;
            }
            discovered.putIfAbsent(model.id(), model.name());
            for (String texturePath : model.extraTexturePaths()) {
                String variant = model.id() + "_"
                    + Hashing.md5()
                        .hashString(texturePath, StandardCharsets.UTF_8);
                discovered.putIfAbsent(normalizeModelId(variant), model.name());
            }
        }
    }

    private static String normalizeModelId(String id) {
        ResourceLocation location = new ResourceLocation(id);
        String normalized = location.getResourceDomain() + ":" + location.getResourcePath();
        if (!MODEL_ID.matcher(normalized)
            .matches()) {
            throw new IllegalArgumentException("Invalid maid model ID " + id);
        }
        return normalized;
    }

    private record ModelMetadata(String id, String name, List<String> extraTexturePaths, boolean easterEgg) {}
}
