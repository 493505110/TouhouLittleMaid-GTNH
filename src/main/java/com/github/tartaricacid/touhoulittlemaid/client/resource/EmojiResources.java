package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.AbstractResourcePack;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.texture.EmojiGifTexture;

import cpw.mods.fml.common.ObfuscationReflectionHelper;

// PORT: upstream EmojiReloadListener — enumerate 1.7.10 file/folder packs and load via the resource manager.
public final class EmojiResources implements IResourceManagerReloadListener {

    private static final String PATH = "textures/chat_bubble/maid_emoji/";
    private static final Pattern SIZE_SUFFIX = Pattern.compile("-(\\d{1,9})x(\\d{1,9})\\.(?:png|gif)$");
    private static final Pattern IMAGE = Pattern
        .compile("assets/([a-z0-9_.-]+)/(" + PATH + "[a-z0-9_./-]+\\.(?:png|gif))");
    private static final int DEFAULT_SIZE = 24;
    private static final List<Emoji> BUILT_INS = builtIns();
    public static final EmojiResources INSTANCE = new EmojiResources();

    private final Map<ResourceLocation, Optional<EmojiGifTexture>> gifs = new HashMap<>();
    private List<Emoji> emojis = BUILT_INS;

    private EmojiResources() {}

    public Emoji get(String seed) {
        try {
            return this.emojis.get(Math.floorMod(Integer.parseInt(seed), this.emojis.size()));
        } catch (NumberFormatException e) {
            return BUILT_INS.getFirst();
        }
    }

    public void bind(Emoji emoji) {
        ResourceLocation id = emoji.location;
        if (id.getResourcePath()
            .endsWith(".gif")) {
            var gif = this.gifs.computeIfAbsent(id, EmojiResources::readGif);
            if (gif.isPresent()) {
                gif.get()
                    .bind();
                return;
            }
            id = BUILT_INS.getFirst().location;
        }
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(id);
    }

    @Override
    public void onResourceManagerReload(IResourceManager manager) {
        this.gifs.values()
            .forEach(gif -> gif.ifPresent(EmojiGifTexture::close));
        this.gifs.clear();
        Minecraft minecraft = Minecraft.getMinecraft();
        List<IResourcePack> defaults = ObfuscationReflectionHelper
            .getPrivateValue(Minecraft.class, minecraft, "defaultResourcePacks", "field_110449_ao");
        var packs = new ArrayList<>(defaults);
        ResourcePackRepository repository = minecraft.getResourcePackRepository();
        for (var entry : repository.getRepositoryEntries()) {
            packs.add(entry.getResourcePack());
        }
        IResourcePack serverPack = repository.func_148530_e();
        if (serverPack != null) {
            packs.add(serverPack);
        }
        Set<String> entries = new TreeSet<>();
        for (IResourcePack pack : packs) {
            if (pack instanceof AbstractResourcePack filePack) {
                File file = ObfuscationReflectionHelper
                    .getPrivateValue(AbstractResourcePack.class, filePack, "resourcePackFile", "field_110597_b");
                collect(file.toPath(), filePack.getResourceDomains(), entries);
            }
        }
        var discovered = new LinkedHashMap<ResourceLocation, Emoji>();
        for (Emoji emoji : BUILT_INS) {
            discovered.put(emoji.location, emoji);
        }
        for (String entry : entries) {
            var matcher = IMAGE.matcher(entry);
            if (matcher.matches() && !entry.contains("..")) {
                var location = new ResourceLocation(matcher.group(1), matcher.group(2));
                discovered.putIfAbsent(location, Emoji.parse(location));
            }
        }
        this.emojis = List.copyOf(discovered.values());
    }

    private static void collect(Path file, Set<String> domains, Set<String> entries) {
        try {
            if (Files.isDirectory(file)) {
                for (String domain : domains) {
                    Path directory = file.resolve("assets")
                        .resolve(domain)
                        .resolve(PATH);
                    if (Files.isDirectory(directory)) {
                        try (var paths = Files.walk(directory)) {
                            paths.filter(Files::isRegularFile)
                                .map(file::relativize)
                                .map(Path::toString)
                                .map(path -> path.replace(File.separatorChar, '/'))
                                .forEach(entries::add);
                        }
                    }
                }
            } else if (Files.isRegularFile(file)) {
                try (var archive = new ZipFile(file.toFile())) {
                    archive.stream()
                        .filter(entry -> !entry.isDirectory())
                        .map(ZipEntry::getName)
                        .filter(
                            name -> IMAGE.matcher(name)
                                .matches())
                        .forEach(entries::add);
                }
            }
        } catch (IOException | UncheckedIOException e) {
            TouhouLittleMaid.LOGGER.warn("Unable to list emoji images from {}", file, e);
        }
    }

    private static List<Emoji> builtIns() {
        var images = new ArrayList<Emoji>(20);
        for (int index = 1; index <= 20; index++) {
            String file = index == 20 ? "emoji_20-24x24.png" : String.format(Locale.ROOT, "emoji_%02d.png", index);
            images.add(Emoji.parse(new ResourceLocation(TouhouLittleMaid.MOD_ID, PATH + file)));
        }
        return List.copyOf(images);
    }

    private static Optional<EmojiGifTexture> readGif(ResourceLocation location) {
        try (var stream = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(location)
            .getInputStream()) {
            return Optional.of(EmojiGifTexture.read(stream));
        } catch (IOException | RuntimeException e) {
            TouhouLittleMaid.LOGGER.warn("Unable to load emoji GIF {}", location, e);
            return Optional.empty();
        }
    }

    public record Emoji(ResourceLocation location, int width, int height) {

        private static Emoji parse(ResourceLocation location) {
            var suffix = SIZE_SUFFIX.matcher(location.getResourcePath());
            if (suffix.find()) {
                int width = Math.clamp(Integer.parseInt(suffix.group(1)), 8, 256);
                int height = Math.clamp(Integer.parseInt(suffix.group(2)), 8, 256);
                return new Emoji(location, width, height);
            }
            return new Emoji(location, DEFAULT_SIZE, DEFAULT_SIZE);
        }
    }
}
