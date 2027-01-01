package com.github.tartaricacid.touhoulittlemaid.client.model.bedrock;

import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * PORT: the chair model pack still ships {@code format_version 1.10.0} files
 * ({@code "geometry.model": {...}}), while the vendored GeckoLib 4 parser only
 * reads {@code "minecraft:geometry": [...]}. This converts the legacy layout
 * on the fly; cube and bone fields are otherwise identical.
 */
public final class LegacyGeoConverter {

    private LegacyGeoConverter() {}

    public static String convertIfLegacy(String json) {
        JsonObject root;
        try {
            root = new JsonParser().parse(json)
                .getAsJsonObject();
        } catch (Exception e) {
            return json;
        }
        if (root.has("minecraft:geometry")) {
            return json;
        }
        String geometryKey = null;
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            if (entry.getKey()
                .startsWith("geometry.")) {
                geometryKey = entry.getKey();
                break;
            }
        }
        if (geometryKey == null) {
            return json;
        }
        JsonObject legacy = root.getAsJsonObject(geometryKey);
        JsonObject description = new JsonObject();
        description.addProperty("identifier", geometryKey);
        copyInt(legacy, description, "texturewidth", "texture_width");
        copyInt(legacy, description, "texture_width", "texture_width");
        copyInt(legacy, description, "textureheight", "texture_height");
        copyInt(legacy, description, "texture_height", "texture_height");
        copyInt(legacy, description, "visible_bounds_width", "visible_bounds_width");
        copyInt(legacy, description, "visible_bounds_height", "visible_bounds_height");
        if (legacy.has("visible_bounds_offset")) {
            description.add("visible_bounds_offset", legacy.get("visible_bounds_offset"));
        }

        JsonObject geometry = new JsonObject();
        geometry.add("description", description);
        if (legacy.has("bones")) {
            geometry.add("bones", legacy.get("bones"));
        }
        JsonArray array = new JsonArray();
        array.add(geometry);

        JsonObject out = new JsonObject();
        out.addProperty("format_version", "1.12.0");
        out.add("minecraft:geometry", array);
        return out.toString();
    }

    private static void copyInt(JsonObject from, JsonObject to, String sourceKey, String targetKey) {
        if (from.has(sourceKey) && !to.has(targetKey)) {
            JsonElement value = from.get(sourceKey);
            if (value.isJsonPrimitive()) {
                to.add(targetKey, value);
            }
        }
    }
}
