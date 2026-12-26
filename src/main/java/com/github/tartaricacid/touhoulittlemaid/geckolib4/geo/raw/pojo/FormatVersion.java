package com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;

import java.lang.reflect.Type;

/** Simplified replacement for the upstream Maven-version based enum. */
public enum FormatVersion {
    LEGACY,
    NEW;

    public static FormatVersion forValue(String value) {
        if (value == null) {
            return LEGACY;
        }
        String trimmed = value.trim();
        // 1.10.0 is the legacy format; 1.12.0+ uses the new parser.
        String[] parts = trimmed.split("\\.", 3);
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            return major > 1 || major == 1 && minor >= 12 ? NEW : LEGACY;
        } catch (NumberFormatException ignored) {
            return LEGACY;
        }
    }

    public String toValue() {
        return this == LEGACY ? "1.10.0" : "1.12.0";
    }

    public static class Serializer implements JsonSerializer<FormatVersion>, JsonDeserializer<FormatVersion> {
        @Override
        public FormatVersion deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            return FormatVersion.forValue(json.getAsString());
        }

        @Override
        public JsonElement serialize(FormatVersion src, Type typeOfSrc, JsonSerializationContext context) {
            return new JsonPrimitive(src.toValue());
        }
    }
}
