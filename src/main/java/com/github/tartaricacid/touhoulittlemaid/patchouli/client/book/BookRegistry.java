package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import cpw.mods.fml.common.Loader;

// PORT: Patchouli common/book/BookRegistry.java and BookFolderLoader.java.
// 1.7.10 cannot enumerate IResourceManager paths. Index only loaded mods and enabled resource packs;
// reads still go through IResourceManager so its ordinary pack precedence is authoritative.
public final class BookRegistry {

    public static final ResourceLocation DEFAULT_BOOK = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "memorizable_gensokyo");
    private static final Map<String, Source> SOURCES = new LinkedHashMap<>();
    private static final Map<ResourceLocation, BookInfo> BOOK_INFO = new LinkedHashMap<>();
    private static final BookInfo MISSING_BOOK = new BookInfo("", "", "0", false);
    private static IResourceManager indexedResources;

    private BookRegistry() {}

    public static void registerBook(ResourceLocation id) {
        PatchouliAPI.registerBook(id);
    }

    public static void reload() {
        indexedResources = null;
        SOURCES.clear();
        BOOK_INFO.clear();
    }

    public static BookContents load(IResourceManager resources, ResourceLocation id) throws IOException {
        return BookContents.load(resources, id);
    }

    /** Item names and tooltips need only book.json, not every category, entry and template. */
    public static BookInfo bookInfo(ResourceLocation id) {
        return bookInfo(
            Minecraft.getMinecraft()
                .getResourceManager(),
            id);
    }

    public static BookInfo bookInfo(IResourceManager resources, ResourceLocation id) {
        index(resources);
        return BOOK_INFO.computeIfAbsent(id, book -> {
            try {
                JsonObject metadata = read(resources, book, "book.json");
                return new BookInfo(
                    BookContents.text(metadata, "name"),
                    BookContents.text(metadata, "subtitle"),
                    metadata.has("version") ? BookContents.text(metadata, "version") : "0",
                    metadata.has("i18n") ? BookContents.bool(metadata, "i18n") : book.equals(DEFAULT_BOOK));
            } catch (IOException | RuntimeException failure) {
                TouhouLittleMaid.LOGGER.warn("Unable to read guide book item metadata {}", book, failure);
                return MISSING_BOOK;
            }
        });
    }

    public static String subtitle(JsonObject metadata) {
        return new BookInfo(
            "",
            BookContents.text(metadata, "subtitle"),
            metadata.has("version") ? BookContents.text(metadata, "version") : "0",
            BookContents.bool(metadata, "i18n")).localizedSubtitle();
    }

    public static Set<ResourceLocation> bookIds(IResourceManager resources) {
        index(resources);
        Set<ResourceLocation> result = new LinkedHashSet<>(PatchouliAPI.getBookIds());
        result.add(DEFAULT_BOOK);
        for (String path : SOURCES.keySet()) {
            int start = path.indexOf(":patchouli_books/");
            if (start < 0 || !path.endsWith("/book.json")) continue;
            String book = path.substring(start + ":patchouli_books/".length(), path.length() - "/book.json".length());
            if (!book.contains("/")) result.add(new ResourceLocation(path.substring(0, start), book));
        }
        return Set.copyOf(result);
    }

    public static List<String> paths(IResourceManager resources, ResourceLocation id, String prefix) {
        index(resources);
        String start = location(id, prefix).toString();
        List<String> result = new ArrayList<>();
        for (String path : SOURCES.keySet()) {
            if (path.startsWith(start) && path.endsWith(".json")) {
                result.add(path.substring(start.length(), path.length() - 5));
            }
        }
        result.sort(String::compareTo);
        return result;
    }

    public static JsonObject read(IResourceManager resources, ResourceLocation id, String path) throws IOException {
        ResourceLocation location = location(id, path);
        index(resources);
        Source source = SOURCES.get(location.toString());
        if (source != null && source.external()) return source.read();
        try (InputStream stream = resources.getResource(location)
            .getInputStream()) {
            return parse(stream);
        } catch (FileNotFoundException missing) {
            if (source != null) return source.read();
            throw missing;
        }
    }

    private static ResourceLocation location(ResourceLocation id, String path) {
        if (path.startsWith("/") || path.contains("..") || path.contains("\\") || path.contains(":")) {
            throw new IllegalArgumentException("Invalid book-relative path: " + path);
        }
        return new ResourceLocation(id.getResourceDomain(), "patchouli_books/" + id.getResourcePath() + "/" + path);
    }

    private static void index(IResourceManager resources) {
        if (indexedResources == resources) return;
        SOURCES.clear();
        BOOK_INFO.clear();
        Set<File> roots = new LinkedHashSet<>();
        for (var mod : Loader.instance()
            .getModList()) {
            if (mod.getSource() != null) roots.add(mod.getSource());
        }
        try {
            roots.add(
                new File(
                    BookRegistry.class.getProtectionDomain()
                        .getCodeSource()
                        .getLocation()
                        .toURI()));
        } catch (Exception ignored) {
            // Explicitly registered books still work with a classloader without a filesystem code source.
        }
        for (File source : roots) scan(source, false);
        Minecraft minecraft = Minecraft.getMinecraft();
        var repository = minecraft.getResourcePackRepository();
        for (var entry : repository.getRepositoryEntries()) {
            scan(new File(repository.getDirResourcepacks(), entry.getResourcePackName()), false);
        }
        var serverPack = repository.func_148530_e();
        if (serverPack != null) {
            scan(new File(new File(minecraft.mcDataDir, "server-resource-packs"), serverPack.getPackName()), false);
        }
        // Development resources can be a separate classpath directory from the Java output.
        for (String domain : resources.getResourceDomains()) {
            try {
                var urls = BookRegistry.class.getClassLoader()
                    .getResources("assets/" + domain + "/patchouli_books");
                while (urls.hasMoreElements()) {
                    var url = urls.nextElement();
                    if (url.getProtocol()
                        .equals("file")) {
                        Path folder = Path.of(url.toURI());
                        scanTree(folder, domain + ":patchouli_books/", false);
                    }
                }
            } catch (Exception error) {
                TouhouLittleMaid.LOGGER.warn("Failed to enumerate guide books in {}", domain, error);
            }
        }
        scanExternal(new File(minecraft.mcDataDir, "patchouli_books").toPath());
        scanExternal(new File(minecraft.mcDataDir, "config/patchouli_books").toPath());
        indexedResources = resources;
    }

    private static void scan(File source, boolean external) {
        if (source.isDirectory()) {
            for (String base : List.of("data", "assets")) {
                Path assets = source.toPath()
                    .resolve(base);
                if (!Files.isDirectory(assets)) continue;
                try (var domains = Files.list(assets)) {
                    domains.filter(Files::isDirectory)
                        .forEach(
                            domain -> scanTree(
                                domain.resolve("patchouli_books"),
                                domain.getFileName() + ":patchouli_books/",
                                external));
                } catch (IOException error) {
                    TouhouLittleMaid.LOGGER.warn("Failed to index guide book folder {}", assets, error);
                }
            }
        } else if (source.isFile() && (source.getName()
            .endsWith(".jar")
            || source.getName()
                .endsWith(".zip"))) {
                    try (ZipFile zip = new ZipFile(source)) {
                        var entries = zip.entries();
                        while (entries.hasMoreElements()) {
                            var entry = entries.nextElement();
                            String name = entry.getName();
                            if (entry.isDirectory() || !name.endsWith(".json")) continue;
                            String[] parts = name.split("/", 4);
                            if (parts.length != 4 || !(parts[0].equals("assets") || parts[0].equals("data"))
                                || !parts[2].equals("patchouli_books")) continue;
                            String key = parts[1] + ":patchouli_books/" + parts[3];
                            SOURCES.put(key, new Source(source.toPath(), name, external));
                        }
                    } catch (IOException error) {
                        TouhouLittleMaid.LOGGER.warn("Failed to index guide book archive {}", source, error);
                    }
                }
    }

    private static void scanExternal(Path root) {
        if (!Files.isDirectory(root)) return;
        try (var domains = Files.list(root)) {
            domains.filter(Files::isDirectory)
                .forEach(domain -> {
                    if (Files.isRegularFile(domain.resolve("book.json"))) {
                        // Original external-book convention: patchouli_books/<book>/book.json.
                        scanTree(domain, "patchouli:patchouli_books/" + domain.getFileName() + "/", true);
                    } else {
                        scanTree(domain, domain.getFileName() + ":patchouli_books/", true);
                    }
                });
        } catch (IOException error) {
            TouhouLittleMaid.LOGGER.warn("Failed to index external guide books {}", root, error);
        }
    }

    private static void scanTree(Path root, String prefix, boolean external) {
        if (!Files.isDirectory(root)) return;
        try (var files = Files.walk(root, 24)) {
            files.filter(Files::isRegularFile)
                .filter(
                    path -> path.toString()
                        .endsWith(".json"))
                .forEach(path -> {
                    String relative = root.relativize(path)
                        .toString()
                        .replace('\\', '/');
                    SOURCES.put(prefix + relative, new Source(path, "", external));
                });
        } catch (IOException error) {
            TouhouLittleMaid.LOGGER.warn("Failed to index guide book files {}", root, error);
        }
    }

    private static JsonObject parse(InputStream stream) {
        return new JsonParser().parse(new InputStreamReader(stream, StandardCharsets.UTF_8))
            .getAsJsonObject();
    }

    // PORT: Patchouli common/book/Book#getSubtitle and ItemModBook#getName.
    // Keep raw strings cached so a language switch cannot leave translated item names stale.
    public record BookInfo(String name, String subtitle, String version, boolean i18n) {

        public String localizedName() {
            return i18n ? StatCollector.translateToLocal(name) : name;
        }

        public String localizedSubtitle() {
            try {
                int edition = Integer.parseInt(version);
                if (edition == 0) return i18n ? StatCollector.translateToLocal(subtitle) : subtitle;
                return StatCollector.translateToLocalFormatted("gui.touhou_little_maid.guide.edition", edition);
            } catch (NumberFormatException development) {
                return StatCollector.translateToLocal("gui.touhou_little_maid.guide.dev_edition");
            }
        }
    }

    private record Source(Path source, String entry, boolean external) {

        JsonObject read() throws IOException {
            if (entry.isEmpty()) {
                try (InputStream stream = Files.newInputStream(source)) {
                    return parse(stream);
                }
            }
            try (ZipFile zip = new ZipFile(source.toFile())) {
                var file = zip.getEntry(entry);
                if (file == null) throw new FileNotFoundException(entry);
                try (InputStream stream = zip.getInputStream(file)) {
                    return parse(stream);
                }
            }
        }
    }
}
