package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundEventAccessorComposite;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundRegistry;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.IMetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.sound.PlaySoundEvent17;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.sound.MaidOpusCodec;
import com.github.tartaricacid.touhoulittlemaid.client.sound.data.MaidOpusSoundEvent;
import com.github.tartaricacid.touhoulittlemaid.model.MaidSoundPacks;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import cpw.mods.fml.common.ObfuscationReflectionHelper;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// PORT: upstream client/sound/CustomSoundLoader.java — delegate OGG decoding and playback to 1.7.10's sound engine.
@SideOnly(Side.CLIENT)
public final class MaidSoundResourcePack implements IResourcePack {

    private static final MaidSoundResourcePack INSTANCE = new MaidSoundResourcePack();
    private static final ResourceLocation SOUNDS = new ResourceLocation(TouhouLittleMaid.MOD_ID, "sounds.json");
    private static final Pattern MANIFEST = Pattern.compile("assets/([a-z0-9_.-]+)/maid_sound\\.json");
    private static final Pattern VOICE = Pattern.compile("(mode|ai|environment|other)/([a-z_]+)\\d*\\.ogg");
    private static final long STREAM_THRESHOLD = 64 * 1024;
    private static final List<String> EVENTS = List.of(
        "mode.idle",
        "mode.attack",
        "mode.range_attack",
        "mode.danmaku_attack",
        "mode.farm",
        "mode.feed",
        "mode.shears",
        "mode.milk",
        "mode.torch",
        "mode.feed_animal",
        "mode.extinguishing",
        "mode.snow",
        "mode.break",
        "mode.furnace",
        "mode.brewing",
        "ai.find_target",
        "ai.hurt",
        "ai.hurt_fire",
        "ai.hurt_player",
        "ai.tamed",
        "ai.item_get",
        "ai.death",
        "ai.game_win",
        "ai.game_lost",
        "environment.cold",
        "environment.hot",
        "environment.rain",
        "environment.snow",
        "environment.morning",
        "environment.night",
        "other.credit");

    private volatile Map<ResourceLocation, Asset> assets = Map.of();
    private volatile Map<ResourceLocation, ResourceLocation> opusAliases = Map.of();
    private volatile Map<String, Info> packs = Map.of();
    private volatile Map<String, Map<String, Integer>> counts = Map.of();
    private volatile MaidPackLanguages languages = new MaidPackLanguages();
    private volatile byte[] sounds = "{}".getBytes(StandardCharsets.UTF_8);
    private volatile long revision;

    private MaidSoundResourcePack() {}

    public static void install() {
        MaidOpusCodec.install();
        List<IResourcePack> defaults = ObfuscationReflectionHelper
            .getPrivateValue(Minecraft.class, Minecraft.getMinecraft(), "defaultResourcePacks", "field_110449_ao");
        if (!defaults.contains(INSTANCE)) {
            defaults.add(INSTANCE);
            MinecraftForge.EVENT_BUS.register(INSTANCE);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onPlaySound(PlaySoundEvent17 event) {
        if (event.result == null) {
            return;
        }
        ResourceLocation location = event.result.getPositionedSoundLocation();
        if (!TouhouLittleMaid.MOD_ID.equals(location.getResourceDomain()) || !location.getResourcePath()
            .startsWith("maid.")) {
            return;
        }
        SoundHandler handler = Minecraft.getMinecraft()
            .getSoundHandler();
        SoundEventAccessorComposite sound = handler.getSound(location);
        if (sound == null) {
            // Match upstream's missing-buffer silence without 1.7.10's repeated unknown-event warnings.
            event.result = null;
        } else if (!opusAliases.isEmpty() && !(sound instanceof MaidOpusSoundEvent)) {
            SoundRegistry registry = ObfuscationReflectionHelper
                .getPrivateValue(SoundHandler.class, handler, "sndRegistry", "field_147697_e");
            registry.registerSound(new MaidOpusSoundEvent(sound, opusAliases));
        }
    }

    public static Info info(String id) {
        return INSTANCE.packs.get(id);
    }

    public static List<String> events() {
        return EVENTS;
    }

    public static int soundCount(String id, String event) {
        return INSTANCE.counts.getOrDefault(id, Map.of())
            .getOrDefault(event, 0);
    }

    public static long revision() {
        return INSTANCE.revision;
    }

    public static String translate(String text, String fallback) {
        return INSTANCE.languages.translate(text, fallback);
    }

    private void reload() {
        Map<ResourceLocation, Asset> loadedAssets = new LinkedHashMap<>();
        Map<ResourceLocation, ResourceLocation> loadedOpusAliases = new LinkedHashMap<>();
        Map<String, Info> loadedPacks = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> loadedCounts = new LinkedHashMap<>();
        MaidPackLanguages loadedLanguages = new MaidPackLanguages();
        JsonObject definitions = new JsonObject();
        loadBuiltins(loadedPacks, loadedCounts, definitions);
        Path directory = MaidModelPacks.packDirectory();
        if (Files.isDirectory(directory)) {
            try (var children = Files.list(directory)) {
                for (Path child : children.sorted()
                    .toList()) {
                    try {
                        loadSource(
                            child,
                            loadedAssets,
                            loadedPacks,
                            loadedCounts,
                            loadedLanguages,
                            definitions,
                            loadedOpusAliases);
                    } catch (IOException | RuntimeException error) {
                        TouhouLittleMaid.LOGGER.warn("Failed to read maid sound source {}", child, error);
                    }
                }
            } catch (IOException error) {
                TouhouLittleMaid.LOGGER.warn("Failed to list maid sound packs in {}", directory, error);
            }
        }
        discardUnusedIcons(loadedPacks);
        assets = Map.copyOf(loadedAssets);
        opusAliases = Map.copyOf(loadedOpusAliases);
        packs = Map.copyOf(loadedPacks);
        counts = Map.copyOf(loadedCounts);
        languages = loadedLanguages;
        sounds = definitions.toString()
            .getBytes(StandardCharsets.UTF_8);
        MaidSoundPacks.replaceExternal(loadedPacks.keySet());
        revision++;
    }

    private void discardUnusedIcons(Map<String, Info> loadedPacks) {
        TextureManager manager = Minecraft.getMinecraft()
            .getTextureManager();
        if (manager == null || packs.isEmpty()) {
            return;
        }
        Set<ResourceLocation> active = new HashSet<>();
        loadedPacks.values()
            .forEach(info -> {
                if (info.icon() != null) {
                    active.add(info.icon());
                }
            });
        for (Info info : packs.values()) {
            ResourceLocation icon = info.icon();
            if (icon != null && !active.contains(icon) && manager.getTexture(icon) instanceof SimpleTexture) {
                manager.deleteTexture(icon);
                // 1.7.10 deletes the GL name but leaves its cache entry; remove only unused voice-file textures.
                Map<ResourceLocation, ITextureObject> textures = ObfuscationReflectionHelper
                    .getPrivateValue(TextureManager.class, manager, "mapTextureObjects", "field_110585_a");
                textures.remove(icon);
            }
        }
    }

    private static void loadSource(Path source, Map<ResourceLocation, Asset> assets, Map<String, Info> packs,
        Map<String, Map<String, Integer>> counts, MaidPackLanguages languages, JsonObject definitions,
        Map<ResourceLocation, ResourceLocation> opusAliases) throws IOException {
        Map<String, Asset> files = new LinkedHashMap<>();
        if (Files.isDirectory(source.resolve("assets"))) {
            try (var paths = Files.walk(source.resolve("assets"))) {
                paths.filter(Files::isRegularFile)
                    .sorted()
                    .forEach(path -> {
                        String name = source.relativize(path)
                            .toString()
                            .replace('\\', '/');
                        files.put(name, new Asset(path, null));
                    });
            }
        } else if (Files.isRegularFile(source) && source.getFileName()
            .toString()
            .toLowerCase(Locale.ROOT)
            .endsWith(".zip")) {
                try (ZipFile zip = new ZipFile(source.toFile())) {
                    zip.stream()
                        .filter(entry -> !entry.isDirectory())
                        .sorted(Comparator.comparing(ZipEntry::getName))
                        .forEach(entry -> files.put(entry.getName(), new Asset(source, entry.getName())));
                }
            } else {
                return;
            }
        boolean loaded = false;
        for (var entry : files.entrySet()) {
            Matcher manifest = MANIFEST.matcher(entry.getKey());
            if (!manifest.matches() || !MaidSoundPacks.isValidId(manifest.group(1))) {
                continue;
            }
            String id = manifest.group(1);
            try (InputStream input = entry.getValue()
                .open()) {
                byte[] metadata = input.readAllBytes();
                if (isLegacyBundledManifest(source, entry.getKey(), files.keySet(), metadata)) {
                    continue;
                }
                JsonObject json = new JsonParser().parse(new String(metadata, StandardCharsets.UTF_8))
                    .getAsJsonObject();
                Info info = readInfo(json, files);
                registerSounds(id, files, definitions, counts, assets, opusAliases);
                for (var file : files.entrySet()) {
                    String name = file.getKey();
                    int separator = name.indexOf('/', "assets/".length());
                    if (name.startsWith("assets/") && separator > "assets/".length()
                        && !name.contains("\\")
                        && !List.of(name.split("/"))
                            .contains("..")) {
                        assets.put(
                            new ResourceLocation(name.substring(7, separator), name.substring(separator + 1)),
                            file.getValue());
                    }
                }
                packs.put(id, info);
                loaded = true;
            } catch (IOException | RuntimeException error) {
                TouhouLittleMaid.LOGGER.warn("Failed to load maid sound pack {} in {}", id, source, error);
            }
        }
        if (loaded) {
            for (var file : files.entrySet()) {
                if (languages.accepts(file.getKey())) {
                    try (InputStream input = file.getValue()
                        .open()) {
                        languages.load(file.getKey(), input);
                    } catch (IOException | RuntimeException error) {
                        TouhouLittleMaid.LOGGER.warn("Failed to read voice pack language {}", file.getKey(), error);
                    }
                }
            }
        }
    }

    private static boolean isLegacyBundledManifest(Path source, String manifest, Collection<String> files,
        byte[] metadata) throws IOException {
        String namespace = "assets/" + TouhouLittleMaid.MOD_ID + "/";
        if (!Files.isDirectory(source) || !BundledMaidModelPack.NAME.equals(
            source.getFileName()
                .toString())
            || !(namespace + "maid_sound.json").equals(manifest)
            || files.stream()
                .anyMatch(name -> name.startsWith(namespace + "sounds/maid/") && name.endsWith(".ogg"))) {
            return false;
        }
        // Older installers copied this manifest without its audio. Ignore only that exact generated remnant;
        // user-provided replacements, including packs using the built-in namespace, remain valid overrides.
        String bundled = "/assets/" + TouhouLittleMaid.MOD_ID
            + "/tlm_custom_pack/"
            + BundledMaidModelPack.NAME
            + "/"
            + manifest;
        try (InputStream input = MaidSoundResourcePack.class.getResourceAsStream(bundled)) {
            return input != null && Arrays.equals(metadata, input.readAllBytes());
        }
    }

    private static Map<String, List<String>> emptyEvents() {
        Map<String, List<String>> events = new HashMap<>();
        EVENTS.forEach(event -> events.put(event, new ArrayList<>()));
        return events;
    }

    private static void loadBuiltins(Map<String, Info> packs, Map<String, Map<String, Integer>> counts,
        JsonObject definitions) {
        String root = "/assets/" + TouhouLittleMaid.MOD_ID + "/";
        try (InputStream input = MaidSoundResourcePack.class.getResourceAsStream(root + "sounds.json")) {
            if (input == null) {
                throw new FileNotFoundException(root + "sounds.json");
            }
            JsonObject original = new JsonParser().parse(new InputStreamReader(input, StandardCharsets.UTF_8))
                .getAsJsonObject();
            for (String id : List.of(MaidSoundPacks.PECO, MaidSoundPacks.TOUHOU)) {
                try (InputStream metadata = MaidSoundResourcePack.class
                    .getResourceAsStream(root + "sound_packs/" + id + "/maid_sound.json")) {
                    if (metadata == null) {
                        throw new FileNotFoundException("Missing built-in voice metadata " + id);
                    }
                    packs.put(
                        id,
                        readInfo(
                            new JsonParser().parse(new InputStreamReader(metadata, StandardCharsets.UTF_8))
                                .getAsJsonObject(),
                            Map.of()));
                }
                Map<String, List<String>> events = emptyEvents();
                Map<String, JsonElement> samples = new HashMap<>();
                for (String event : EVENTS) {
                    JsonObject definition = original.getAsJsonObject("maid." + id + "." + event);
                    if (definition == null) {
                        continue;
                    }
                    String[] parts = event.split("\\.", 2);
                    Pattern ownFile = Pattern
                        .compile(Pattern.quote("maid/" + id + "/" + parts[0] + "/" + parts[1]) + "\\d*");
                    for (JsonElement sound : definition.getAsJsonArray("sounds")) {
                        String name = sound.isJsonPrimitive() ? sound.getAsString()
                            : sound.getAsJsonObject()
                                .get("name")
                                .getAsString();
                        ResourceLocation location = new ResourceLocation(name);
                        if (TouhouLittleMaid.MOD_ID.equals(location.getResourceDomain())
                            && ownFile.matcher(location.getResourcePath())
                                .matches()) {
                            events.get(event)
                                .add(name);
                            samples.put(name, sound);
                        }
                    }
                }
                registerDefinitions(id, events, definitions, counts, samples);
            }
        } catch (IOException | RuntimeException error) {
            TouhouLittleMaid.LOGGER.error("Failed to load built-in voice catalog", error);
        }
    }

    private static Info readInfo(JsonObject json, Map<String, Asset> files) throws IOException {
        if (!json.has("pack_name") || !json.get("pack_name")
            .isJsonPrimitive()
            || !json.get("pack_name")
                .getAsJsonPrimitive()
                .isString()) {
            throw new IOException("Missing string pack_name");
        }
        List<String> authors = new ArrayList<>();
        if (json.has("author") && json.get("author")
            .isJsonArray()) {
            for (JsonElement author : json.getAsJsonArray("author")) {
                authors.add(author.getAsString());
            }
        }
        String iconName = MaidModelPacks.textOr(json, "icon", "");
        ResourceLocation icon = iconName.isEmpty() ? null : new ResourceLocation(iconName);
        int frames = 1;
        if (icon != null) {
            String path = "assets/" + icon.getResourceDomain() + "/" + icon.getResourcePath();
            Asset asset = files.get(path);
            try (InputStream input = asset == null ? MaidSoundResourcePack.class.getResourceAsStream("/" + path)
                : asset.open()) {
                BufferedImage image = input == null ? null : ImageIO.read(input);
                if (image == null) {
                    icon = null;
                } else if (image.getHeight() > image.getWidth() && image.getHeight() % image.getWidth() == 0) {
                    frames = image.getHeight() / image.getWidth();
                }
            } catch (IOException | RuntimeException error) {
                TouhouLittleMaid.LOGGER.warn("Failed to load voice pack icon {}", iconName, error);
                icon = null;
            }
        }
        int delay = json.has("icon_delay") && !json.get("icon_delay")
            .isJsonNull() ? Math.max(
                1,
                json.get("icon_delay")
                    .getAsInt())
                : 2;
        return new Info(
            json.get("pack_name")
                .getAsString(),
            List.copyOf(authors),
            MaidModelPacks.textOr(json, "description", ""),
            icon,
            MaidModelPacks.textOr(json, "version", ""),
            MaidModelPacks.textOr(json, "date", ""),
            MaidModelPacks.textOr(json, "url", ""),
            frames,
            delay);
    }

    private static void registerSounds(String id, Map<String, Asset> files, JsonObject definitions,
        Map<String, Map<String, Integer>> counts, Map<ResourceLocation, Asset> assets,
        Map<ResourceLocation, ResourceLocation> opusAliases) throws IOException {
        Map<String, List<String>> events = emptyEvents();
        Map<String, JsonElement> samples = new HashMap<>();
        String prefix = "assets/" + id + "/sounds/maid/";
        // A later pack can replace the same namespace with Vorbis, so discard its earlier Opus aliases too.
        for (ResourceLocation original : opusAliases.keySet()
            .stream()
            .filter(location -> id.equals(location.getResourceDomain()))
            .toList()) {
            assets.remove(opusAliases.remove(original));
        }
        for (var entry : files.entrySet()) {
            String file = entry.getKey();
            if (!file.startsWith(prefix)) {
                continue;
            }
            Matcher voice = VOICE.matcher(file.substring(prefix.length()));
            if (voice.matches()) {
                List<String> sounds = events.get(voice.group(1) + "." + voice.group(2));
                if (sounds != null) {
                    String name = id + ":" + file.substring(("assets/" + id + "/sounds/").length(), file.length() - 4);
                    Asset asset = entry.getValue();
                    try (InputStream input = asset.open()) {
                        if (MaidOpusCodec.isOpus(input)) {
                            ResourceLocation original = new ResourceLocation(
                                id,
                                file.substring(("assets/" + id + "/").length()));
                            ResourceLocation alias = new ResourceLocation(
                                id,
                                original.getResourcePath() + "." + MaidOpusCodec.EXTENSION);
                            opusAliases.put(original, alias);
                            assets.put(alias, new Asset(null, null, original));
                        }
                    } catch (IOException | RuntimeException error) {
                        TouhouLittleMaid.LOGGER.warn("Failed to read maid voice {}", file, error);
                        continue;
                    }
                    sounds.add(name);
                    if (asset.size() > STREAM_THRESHOLD) {
                        JsonObject sample = new JsonObject();
                        sample.addProperty("name", name);
                        sample.addProperty("stream", true);
                        samples.put(name, sample);
                    }
                }
            }
        }
        registerDefinitions(id, events, definitions, counts, samples);
    }

    private static void registerDefinitions(String id, Map<String, List<String>> events, JsonObject definitions,
        Map<String, Map<String, Integer>> counts, Map<String, JsonElement> samples) {
        for (String target : List.of("range_attack", "danmaku_attack")) {
            events.get("mode." + target)
                .addAll(events.get("mode.attack"));
        }
        for (String target : List.of(
            "farm",
            "feed",
            "shears",
            "milk",
            "torch",
            "feed_animal",
            "extinguishing",
            "snow",
            "break",
            "furnace",
            "brewing")) {
            events.get("mode." + target)
                .addAll(events.get("mode.idle"));
        }
        events.get("ai.hurt_fire")
            .addAll(events.get("ai.hurt"));
        // PORT: Keep dedicated player-hit voices exclusive, but let packs such as PECO use normal hurt sounds.
        List<String> playerHurt = events.get("ai.hurt_player");
        if (playerHurt.isEmpty()) {
            playerHurt.addAll(events.get("ai.hurt"));
        }
        Map<String, Integer> amounts = new LinkedHashMap<>();
        for (String event : EVENTS) {
            amounts.put(
                event,
                events.get(event)
                    .size());
            JsonArray pool = new JsonArray();
            events.get(event)
                .forEach(sound -> pool.add(samples.getOrDefault(sound, new JsonPrimitive(sound))));
            if (pool.size() == 0) {
                // The native engine warns on an empty event; the bundled silent clip preserves upstream silence.
                pool.add(new JsonPrimitive(TouhouLittleMaid.MOD_ID + ":maid/empty"));
            }
            JsonObject definition = new JsonObject();
            definition.addProperty("category", "neutral");
            definition.addProperty("replace", true);
            definition.add("sounds", pool);
            definitions.add("maid." + id + "." + event, definition);
        }
        counts.put(id, Map.copyOf(amounts));
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        if (SOUNDS.equals(location)) {
            return new ByteArrayInputStream(sounds);
        }
        Asset asset = assets.get(location);
        if (asset == null) {
            throw new FileNotFoundException(location.toString());
        }
        return asset.open();
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        return SOUNDS.equals(location) || assets.containsKey(location);
    }

    @Override
    public Set<String> getResourceDomains() {
        reload();
        Set<String> domains = new TreeSet<>();
        domains.add(TouhouLittleMaid.MOD_ID);
        assets.keySet()
            .forEach(location -> domains.add(location.getResourceDomain()));
        return domains;
    }

    @Override
    public IMetadataSection getPackMetadata(IMetadataSerializer serializer, String name) {
        return null;
    }

    @Override
    public BufferedImage getPackImage() {
        return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
    }

    @Override
    public String getPackName() {
        return "Touhou Little Maid custom voices";
    }

    public record Info(String name, List<String> authors, String description, ResourceLocation icon, String version,
        String date, String url, int iconFrames, int iconDelay) {

        public int frame(long tick) {
            return (int) ((tick / iconDelay) % iconFrames);
        }
    }

    private record Asset(Path path, String entry, ResourceLocation original) {

        private Asset(Path path, String entry) {
            this(path, entry, null);
        }

        private long size() throws IOException {
            if (entry == null) {
                return Files.size(path);
            }
            try (ZipFile zip = new ZipFile(path.toFile())) {
                ZipEntry file = zip.getEntry(entry);
                return file == null ? 0 : file.getSize();
            }
        }

        private InputStream open() throws IOException {
            // 1.7.10 SoundHandler probes resources without closing their streams. Defer all file handles until read.
            return new InputStream() {

                private InputStream input;
                private boolean closed;

                private InputStream input() throws IOException {
                    if (closed) {
                        throw new IOException("Resource stream is closed");
                    }
                    if (input == null) {
                        input = Asset.this.openStream();
                    }
                    return input;
                }

                @Override
                public int read() throws IOException {
                    return input().read();
                }

                @Override
                public int read(byte[] bytes, int offset, int length) throws IOException {
                    return input().read(bytes, offset, length);
                }

                @Override
                public int available() throws IOException {
                    return input().available();
                }

                @Override
                public void close() throws IOException {
                    closed = true;
                    if (input != null) {
                        input.close();
                    }
                }
            };
        }

        private InputStream openStream() throws IOException {
            if (original != null) {
                // Resolve the original through the complete resource stack, preserving ordinary resource-pack
                // overrides.
                return Minecraft.getMinecraft()
                    .getResourceManager()
                    .getResource(original)
                    .getInputStream();
            }
            if (entry == null) {
                return Files.newInputStream(path);
            }
            ZipFile zip = new ZipFile(path.toFile());
            ZipEntry file = zip.getEntry(entry);
            if (file == null) {
                zip.close();
                throw new FileNotFoundException(entry);
            }
            try {
                return new FilterInputStream(zip.getInputStream(file)) {

                    @Override
                    public void close() throws IOException {
                        try {
                            super.close();
                        } finally {
                            zip.close();
                        }
                    }
                };
            } catch (IOException error) {
                zip.close();
                throw error;
            }
        }
    }
}
