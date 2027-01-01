package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

// PORT: upstream Forge entity type tags — read the same JSON shape from 1.7.10 resource-pack assets.
final class EntityAnimationTags {

    private static final Pattern DOMAIN = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*");
    private static final Map<ResourceLocation, List<String>> DEFINITIONS = new HashMap<>();
    private static final Map<ResourceLocation, Set<String>> TAGS = new HashMap<>();

    private EntityAnimationTags() {}

    static ResourceLocation tagId(String name) {
        ResourceLocation id = new ResourceLocation(name);
        if (DOMAIN.matcher(id.getResourceDomain())
            .matches()
            && PATH.matcher(id.getResourcePath())
                .matches()
            && !id.getResourceDomain()
                .contains("..")
            && !id.getResourcePath()
                .contains("..")) {
            return id;
        }
        return null;
    }

    static Set<String> members(ResourceLocation tag) {
        return TAGS.computeIfAbsent(tag, EntityAnimationTags::resolve);
    }

    static void clear() {
        DEFINITIONS.clear();
        TAGS.clear();
    }

    private static Set<String> resolve(ResourceLocation root) {
        Set<String> members = new HashSet<>();
        Set<ResourceLocation> visited = new HashSet<>();
        ArrayDeque<ResourceLocation> remaining = new ArrayDeque<>();
        remaining.add(root);
        while (!remaining.isEmpty()) {
            ResourceLocation tag = remaining.removeFirst();
            if (!visited.add(tag)) {
                continue;
            }
            for (String value : DEFINITIONS.computeIfAbsent(tag, EntityAnimationTags::load)) {
                if (value.startsWith("#")) {
                    ResourceLocation child = tagId(value.substring(1));
                    if (child != null) {
                        remaining.addLast(child);
                    }
                } else if (!value.isEmpty()) {
                    members.add(value);
                }
            }
        }
        return Set.copyOf(members);
    }

    private static List<String> load(ResourceLocation tag) {
        var resource = new ResourceLocation(
            tag.getResourceDomain(),
            "tags/entity_types/" + tag.getResourcePath() + ".json");
        List<String> definitions = new ArrayList<>();
        try {
            var packs = Minecraft.getMinecraft()
                .getResourceManager()
                .getAllResources(resource);
            for (var pack : packs) {
                try (var reader = new InputStreamReader(pack.getInputStream(), StandardCharsets.UTF_8)) {
                    var data = new JsonParser().parse(reader)
                        .getAsJsonObject();
                    if (!data.has("values") || !data.get("values")
                        .isJsonArray()) {
                        throw new JsonParseException("Expected a values array");
                    }
                    if (data.has("replace") && data.get("replace")
                        .isJsonPrimitive()
                        && data.get("replace")
                            .getAsBoolean()) {
                        definitions.clear();
                    }
                    for (JsonElement value : data.getAsJsonArray("values")) {
                        JsonElement id = value.isJsonObject() ? value.getAsJsonObject()
                            .get("id") : value;
                        if (id != null && id.isJsonPrimitive()
                            && id.getAsJsonPrimitive()
                                .isString()) {
                            definitions.add(id.getAsString());
                        }
                    }
                } catch (IOException | IllegalStateException | JsonParseException e) {
                    TouhouLittleMaid.LOGGER.warn("Unable to read animation entity tag {}", resource, e);
                }
            }
        } catch (FileNotFoundException ignored) {
            // The pack may reference an optional tag from a mod that is not installed.
        } catch (IOException e) {
            TouhouLittleMaid.LOGGER.warn("Unable to open animation entity tag {}", resource, e);
        }
        return List.copyOf(definitions);
    }
}
