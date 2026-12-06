package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.patchouli.api.PatchouliAPI;
import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui.BookPageMappings;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

// PORT: Patchouli client/book/BookContents.java and BookContentsBuilder.java — 1.7.10 resource packs.
public record BookContents(String name, String landingText, List<Category> categories, List<Entry> entries,
    ResourceLocation id, JsonObject metadata) {

    public BookContents(String name, String landingText, List<Category> categories, List<Entry> entries) {
        this(name, landingText, categories, entries, BookRegistry.DEFAULT_BOOK, new JsonObject());
    }

    public static BookContents load(IResourceManager resources) throws IOException {
        return load(resources, BookRegistry.DEFAULT_BOOK);
    }

    public static BookContents load(IResourceManager resources, ResourceLocation id) throws IOException {
        JsonObject book = read(resources, id, "book.json");
        var language = Minecraft.getMinecraft()
            .getLanguageManager()
            .getCurrentLanguage();
        String locale = language == null ? "en_us"
            : language.getLanguageCode()
                .toLowerCase(Locale.ROOT);
        Set<String> categoryIds = identifiers(resources, id, book, "categories", locale);
        List<Category> categories = new ArrayList<>();
        for (String categoryId : categoryIds) {
            JsonObject data = localized(resources, id, locale, "categories/" + categoryId + ".json");
            categories.add(
                new Category(
                    categoryId,
                    text(data, "name"),
                    text(data, "description"),
                    text(data, "icon"),
                    number(data, "sortnum"),
                    localId(text(data, "parent")),
                    data));
        }
        categories.sort(
            Comparator.comparingInt(Category::order)
                .thenComparing(Category::id));
        List<Entry> entries = new ArrayList<>();
        for (String entryId : identifiers(resources, id, book, "entries", locale)) {
            JsonObject data = localized(resources, id, locale, "entries/" + entryId + ".json");
            List<JsonObject> pages = new ArrayList<>();
            JsonArray array = data.getAsJsonArray("pages");
            if (array != null) {
                for (JsonElement page : array) pages.add(page.getAsJsonObject());
            }
            entries.add(
                new Entry(
                    entryId,
                    localId(text(data, "category")),
                    text(data, "name"),
                    text(data, "icon"),
                    number(data, "sortnum"),
                    List.copyOf(pages),
                    data));
        }
        entries.sort(
            Comparator.comparing((Entry e) -> !bool(e.data(), "priority"))
                .thenComparingInt(Entry::order)
                .thenComparing(Entry::id));
        validateCategories(categories);
        return new BookContents(
            text(book, "name"),
            text(book, "landing_text"),
            List.copyOf(categories),
            List.copyOf(entries),
            id,
            book);
    }

    private static Set<String> identifiers(IResourceManager resources, ResourceLocation id, JsonObject book,
        String type, String locale) throws IOException {
        Set<String> result = new LinkedHashSet<>(strings(book, type));
        result.addAll(BookRegistry.paths(resources, id, "en_us/" + type + "/"));
        if (!locale.equals("en_us")) result.addAll(BookRegistry.paths(resources, id, locale + "/" + type + "/"));
        return result;
    }

    private static JsonObject localized(IResourceManager resources, ResourceLocation id, String locale, String path)
        throws IOException {
        if (!locale.equals("en_us")) {
            try {
                return read(resources, id, locale + "/" + path);
            } catch (java.io.FileNotFoundException ignored) {
                // A missing translated file falls back as a whole, as it does upstream.
            }
        }
        return read(resources, id, "en_us/" + path);
    }

    private static void validateCategories(List<Category> categories) throws IOException {
        for (Category category : categories) {
            Set<String> visited = new LinkedHashSet<>();
            Category current = category;
            while (current != null && !current.parent()
                .isEmpty()) {
                if (!visited.add(current.id())) throw new IOException("Cyclic book category: " + category.id());
                String parent = current.parent();
                current = categories.stream()
                    .filter(
                        c -> c.id()
                            .equals(parent))
                    .findFirst()
                    .orElse(null);
                if (current == null) throw new IOException("Missing parent category: " + parent);
            }
        }
    }

    public static JsonObject read(IResourceManager resources, ResourceLocation id, String path) throws IOException {
        return BookRegistry.read(resources, id, path);
    }

    /** Explicit mappings precede page outputs. Locked entries and hidden pages cannot be followed. */
    public PatchouliAPI.RecipeMapping recipeMapping(ItemStack stack) {
        if (stack == null || stack.getItem() == null) return null;
        PatchouliAPI.RecipeMapping explicit = PatchouliAPI.getRecipeMapping(id, stack);
        if (explicit != null) {
            String target = localId(
                explicit.entry()
                    .toString());
            if (entries.stream()
                .anyMatch(
                    entry -> entry.id()
                        .equals(target) && BookProgress.unlocked(this, entry))) {
                return explicit;
            }
        }
        String name = Item.itemRegistry.getNameForObject(stack.getItem());
        for (Entry entry : entries) {
            if (!BookProgress.unlocked(this, entry)) continue;
            JsonElement value = entry.data()
                .get("extra_recipe_mappings");
            if (value == null || !value.isJsonObject()) continue;
            for (var mapping : value.getAsJsonObject()
                .entrySet()) {
                String key = mapping.getKey();
                if (key.equals(name) || key.equals(name + ":" + stack.getItemDamage())
                    || key.equals(name + "@" + stack.getItemDamage())
                    || key.equals(name + ":*")
                    || key.equals(name + "@*")) {
                    return new PatchouliAPI.RecipeMapping(
                        new ResourceLocation(id.getResourceDomain(), entry.id()),
                        Math.max(
                            0,
                            mapping.getValue()
                                .getAsInt()));
                }
            }
        }
        for (Entry entry : entries) {
            if (!BookProgress.unlocked(this, entry)) continue;
            List<JsonObject> pages = BookProgress.visiblePages(this, entry);
            for (int page = 0; page < pages.size(); page++) {
                if (BookPageMappings.matches(pages.get(page), stack)) {
                    return new PatchouliAPI.RecipeMapping(
                        new ResourceLocation(id.getResourceDomain(), entry.id()),
                        page);
                }
            }
        }
        return null;
    }

    public static String localId(String value) {
        return value.substring(value.indexOf(':') + 1);
    }

    public static String text(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element == null || element.isJsonNull() ? "" : element.getAsString();
    }

    public static List<String> strings(JsonObject object, String key) {
        List<String> strings = new ArrayList<>();
        JsonElement element = object.get(key);
        if (element != null && element.isJsonArray()) {
            for (JsonElement value : element.getAsJsonArray()) strings.add(value.getAsString());
        }
        return strings;
    }

    public static int number(JsonObject object, String key) {
        return object.has(key) ? object.get(key)
            .getAsInt() : 0;
    }

    public static boolean bool(JsonObject object, String key) {
        return object.has(key) && object.get(key)
            .getAsBoolean();
    }

    public record Category(String id, String name, String description, String icon, int order, String parent,
        JsonObject data) {

        public Category(String id, String name, String description, String icon, int order) {
            this(id, name, description, icon, order, "", new JsonObject());
        }
    }

    public record Entry(String id, String category, String name, String icon, int order, List<JsonObject> pages,
        JsonObject data) {

        public Entry(String id, String category, String name, String icon, int order, List<JsonObject> pages) {
            this(id, category, name, icon, order, pages, new JsonObject());
        }

        public int pageForAnchor(String anchor) {
            List<JsonObject> shown = BookProgress.visiblePages(this);
            for (int i = 0; i < shown.size(); i++) {
                if (anchor.equals(text(shown.get(i), "anchor"))) return i;
            }
            return 0;
        }
    }
}
