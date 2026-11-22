package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

// PORT: Patchouli client/book/BookContents.java — the 1.7.10 resource manager resolves
// named resources but cannot list folders. book.json lists the bundled categories and entries.
public record BookContents(String name, String landingText, List<Category> categories, List<Entry> entries) {

    private static final String ROOT = "patchouli_books/memorizable_gensokyo/";

    public static BookContents load(IResourceManager resources) throws IOException {
        JsonObject book = read(resources, "book.json");
        List<Category> categories = new ArrayList<>();
        for (JsonElement id : book.getAsJsonArray("categories")) {
            String name = id.getAsString();
            JsonObject data = read(resources, "en_us/categories/" + name + ".json");
            categories.add(
                new Category(
                    name,
                    text(data, "name"),
                    text(data, "description"),
                    text(data, "icon"),
                    number(data, "sortnum")));
        }
        categories.sort(Comparator.comparingInt(Category::order));
        List<Entry> entries = new ArrayList<>();
        for (JsonElement id : book.getAsJsonArray("entries")) {
            String name = id.getAsString();
            JsonObject data = read(resources, "en_us/entries/" + name + ".json");
            List<JsonObject> pages = new ArrayList<>();
            for (JsonElement page : data.getAsJsonArray("pages")) {
                pages.add(page.getAsJsonObject());
            }
            String category = text(data, "category");
            entries.add(
                new Entry(
                    name,
                    category.substring(category.indexOf(':') + 1),
                    text(data, "name"),
                    text(data, "icon"),
                    number(data, "sortnum"),
                    List.copyOf(pages)));
        }
        entries.sort(Comparator.comparingInt(Entry::order));
        return new BookContents(
            text(book, "name"),
            text(book, "landing_text"),
            List.copyOf(categories),
            List.copyOf(entries));
    }

    private static JsonObject read(IResourceManager resources, String path) throws IOException {
        ResourceLocation location = new ResourceLocation(TouhouLittleMaid.MOD_ID, ROOT + path);
        try (var reader = new InputStreamReader(
            resources.getResource(location)
                .getInputStream(),
            StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader)
                .getAsJsonObject();
        }
    }

    public static String text(JsonObject object, String key) {
        return object.has(key) ? object.get(key)
            .getAsString() : "";
    }

    public static List<String> strings(JsonObject object, String key) {
        JsonArray array = object.getAsJsonArray(key);
        List<String> strings = new ArrayList<>();
        if (array != null) {
            for (JsonElement value : array) {
                strings.add(value.getAsString());
            }
        }
        return strings;
    }

    private static int number(JsonObject object, String key) {
        return object.has(key) ? object.get(key)
            .getAsInt() : 0;
    }

    public record Category(String id, String name, String description, String icon, int order) {}

    public record Entry(String id, String category, String name, String icon, int order, List<JsonObject> pages) {

        public int pageForAnchor(String anchor) {
            for (int i = 0; i < pages.size(); i++) {
                if (anchor.equals(text(pages.get(i), "anchor"))) {
                    return i;
                }
            }
            return 0;
        }
    }
}
