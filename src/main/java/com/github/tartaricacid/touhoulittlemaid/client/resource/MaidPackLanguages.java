package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.model.PackLanguageReader;

// PORT: upstream client/resource/LanguageLoader.java — resolve external translations for model metadata.
final class MaidPackLanguages {

    private static final Pattern LANGUAGE_PATH = Pattern
        .compile("assets/[^/]+/lang/([a-z]{2}_[a-z]{2})\\.(json|lang)", Pattern.CASE_INSENSITIVE);
    private static final String ENGLISH = "en_us";
    private final Map<String, Map<String, String>> translations = new HashMap<>();

    void clear() {
        this.translations.clear();
    }

    boolean accepts(String path) {
        return LANGUAGE_PATH.matcher(path)
            .matches();
    }

    void load(String path, InputStream input) throws IOException {
        var matcher = LANGUAGE_PATH.matcher(path);
        if (!matcher.matches()) {
            return;
        }
        String language = matcher.group(1)
            .toLowerCase(Locale.ROOT);
        this.translations.computeIfAbsent(language, ignored -> new HashMap<>())
            .putAll(
                PackLanguageReader.read(
                    input,
                    matcher.group(2)
                        .equalsIgnoreCase("json")));
    }

    String translate(String text, String fallback) {
        if (!(text.startsWith("{") && text.endsWith("}"))) {
            return text;
        }
        String key = text.substring(1, text.length() - 1);
        var language = Minecraft.getMinecraft()
            .getLanguageManager()
            .getCurrentLanguage();
        String selected = language == null ? ENGLISH
            : language.getLanguageCode()
                .toLowerCase(Locale.ROOT);
        String value = this.translations.getOrDefault(selected, Map.of())
            .get(key);
        if (value == null) {
            value = this.translations.getOrDefault(ENGLISH, Map.of())
                .get(key);
        }
        return value != null ? value : StatCollector.canTranslate(key) ? StatCollector.translateToLocal(key) : fallback;
    }
}
