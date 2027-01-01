package com.github.tartaricacid.touhoulittlemaid.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

/** Reads upstream JSON and legacy model pack translations. */
public final class PackLanguageReader {

    private PackLanguageReader() {}

    public static Map<String, String> read(InputStream input, boolean json) throws IOException {
        Map<String, String> entries = new HashMap<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            if (json) {
                JsonElement root = new JsonParser().parse(reader);
                if (root.isJsonObject()) {
                    root.getAsJsonObject()
                        .entrySet()
                        .forEach(entry -> {
                            JsonElement value = entry.getValue();
                            if (value.isJsonPrimitive() && value.getAsJsonPrimitive()
                                .isString()) {
                                entries.put(entry.getKey(), value.getAsString());
                            }
                        });
                }
            } else {
                String line;
                while ((line = reader.readLine()) != null) {
                    int separator = line.indexOf('=');
                    if (separator > 0 && !line.startsWith("#")) {
                        entries.put(line.substring(0, separator), line.substring(separator + 1));
                    }
                }
            }
        }
        return entries;
    }
}
