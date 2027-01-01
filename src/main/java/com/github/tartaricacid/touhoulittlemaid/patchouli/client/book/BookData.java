package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

// PORT: Patchouli client/base/PersistentData.java — keep reading state local to the player and world/server.
public final class BookData {

    private static Path loadedPath;
    private static JsonObject root = new JsonObject();

    private BookData() {}

    private static JsonObject book(ResourceLocation id) {
        Minecraft mc = Minecraft.getMinecraft();
        String owner = mc.thePlayer == null ? "menu"
            : mc.thePlayer.getUniqueID()
                .toString();
        String world = mc.isSingleplayer() && mc.getIntegratedServer() != null ? "local:" + mc.getIntegratedServer()
            .getFolderName() : mc.func_147104_D() == null ? "unknown" : mc.func_147104_D().serverIP;
        String scope = java.util.UUID.nameUUIDFromBytes((owner + ":" + world).getBytes(StandardCharsets.UTF_8))
            .toString();
        Path path = mc.mcDataDir.toPath()
            .resolve("config/tlm-patchouli/" + scope + ".json");
        if (!path.equals(loadedPath)) {
            root = new JsonObject();
            loadedPath = path;
            if (Files.isRegularFile(path)) {
                try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    root = new JsonParser().parse(reader)
                        .getAsJsonObject();
                } catch (IOException | RuntimeException failure) {
                    TouhouLittleMaid.LOGGER.warn("Unable to read local book data {}", path, failure);
                }
            }
        }
        if (!root.has(id.toString()) || !root.get(id.toString())
            .isJsonObject()) {
            root.add(id.toString(), new JsonObject());
        }
        return root.getAsJsonObject(id.toString());
    }

    public static String lastEntry(ResourceLocation id) {
        return BookContents.text(book(id), "entry");
    }

    public static int lastPage(ResourceLocation id) {
        JsonObject data = book(id);
        return data.has("page") ? Math.max(
            0,
            data.get("page")
                .getAsInt())
            : 0;
    }

    public static void remember(ResourceLocation id, String entry, int page) {
        JsonObject data = book(id);
        data.addProperty("entry", entry == null ? "" : entry);
        data.addProperty("page", Math.max(0, page));
        save();
    }

    public static Set<String> values(ResourceLocation id, String key) {
        Set<String> values = new LinkedHashSet<>();
        JsonElement value = book(id).get(key);
        if (value != null && value.isJsonArray()) {
            for (JsonElement element : value.getAsJsonArray()) {
                if (element.isJsonPrimitive()) values.add(element.getAsString());
            }
        }
        return values;
    }

    public static boolean contains(ResourceLocation id, String key, String value) {
        return values(id, key).contains(value);
    }

    public static void set(ResourceLocation id, String key, String value, boolean present) {
        if (key.equals("bookmarks")) {
            if (present) addBookmark(id, value, bookmarkPage(id, value));
            else {
                List<Bookmark> marks = new ArrayList<>(bookmarks(id));
                marks.removeIf(
                    mark -> mark.entry()
                        .equals(value));
                saveBookmarks(id, marks);
            }
            return;
        }
        Set<String> values = values(id, key);
        boolean changed = present ? values.add(value) : values.remove(value);
        if (changed) {
            JsonArray array = new JsonArray();
            for (String element : values) array.add(new com.google.gson.JsonPrimitive(element));
            book(id).add(key, array);
            save();
        }
    }

    public static void visit(ResourceLocation id, String entry) {
        Set<String> order = values(id, "read");
        order.remove(entry);
        order.add(entry);
        JsonArray array = new JsonArray();
        for (String value : order) array.add(new com.google.gson.JsonPrimitive(value));
        book(id).add("read", array);
        List<String> recent = new ArrayList<>(values(id, "history"));
        recent.remove(entry);
        recent.add(0, entry);
        JsonArray history = new JsonArray();
        for (String value : recent.subList(0, Math.min(13, recent.size())))
            history.add(new com.google.gson.JsonPrimitive(value));
        book(id).add("history", history);
        save();
    }

    public static void bookmark(ResourceLocation id, String entry, int page) {
        if (bookmarks(id).stream()
            .anyMatch(
                mark -> mark.entry()
                    .equals(entry) && mark.page() == page))
            removeBookmark(id, entry, page);
        else addBookmark(id, entry, page);
    }

    public record Bookmark(String entry, int page) {}

    public static List<Bookmark> bookmarks(ResourceLocation id) {
        JsonObject data = book(id);
        List<Bookmark> result = new ArrayList<>();
        if (data.has("bookmark_spreads") && data.get("bookmark_spreads")
            .isJsonArray()) {
            for (JsonElement element : data.getAsJsonArray("bookmark_spreads")) {
                if (!element.isJsonObject()) continue;
                JsonObject mark = element.getAsJsonObject();
                String entry = BookContents.text(mark, "entry");
                if (!entry.isEmpty()) result.add(
                    new Bookmark(
                        entry,
                        mark.has("page") ? Math.max(
                            0,
                            mark.get("page")
                                .getAsInt())
                            : 0));
            }
        } else for (String entry : values(id, "bookmarks")) result.add(new Bookmark(entry, bookmarkPage(id, entry)));
        return List.copyOf(result);
    }

    public static void addBookmark(ResourceLocation id, String entry, int page) {
        List<Bookmark> marks = new ArrayList<>(bookmarks(id));
        Bookmark mark = new Bookmark(entry, Math.max(0, page));
        if (marks.size() >= 10 || marks.contains(mark)) return;
        marks.add(mark);
        saveBookmarks(id, marks);
        JsonObject data = book(id);
        if (!data.has("bookmark_pages")) data.add("bookmark_pages", new JsonObject());
        data.getAsJsonObject("bookmark_pages")
            .addProperty(entry, Math.max(0, page));
        save();
    }

    public static void removeBookmark(ResourceLocation id, String entry, int page) {
        List<Bookmark> marks = new ArrayList<>(bookmarks(id));
        marks.removeIf(
            mark -> mark.entry()
                .equals(entry) && mark.page() == page);
        saveBookmarks(id, marks);
    }

    private static void saveBookmarks(ResourceLocation id, List<Bookmark> marks) {
        JsonArray spreads = new JsonArray();
        JsonArray legacy = new JsonArray();
        Set<String> entries = new LinkedHashSet<>();
        for (Bookmark mark : marks) {
            JsonObject value = new JsonObject();
            value.addProperty("entry", mark.entry());
            value.addProperty("page", mark.page());
            spreads.add(value);
            entries.add(mark.entry());
        }
        for (String entry : entries) legacy.add(new com.google.gson.JsonPrimitive(entry));
        book(id).add("bookmarks", legacy);
        book(id).add("bookmark_spreads", spreads);
        save();
    }

    public static int guiScale(ResourceLocation id) {
        book(id);
        return root.has("book_gui_scale") ? Math.max(
            0,
            root.get("book_gui_scale")
                .getAsInt())
            : 0;
    }

    public static void setGuiScale(ResourceLocation id, int scale) {
        book(id);
        root.addProperty("book_gui_scale", Math.max(0, scale));
        save();
    }

    public static int bookmarkPage(ResourceLocation id, String entry) {
        JsonObject data = book(id);
        if (!data.has("bookmark_pages") || !data.getAsJsonObject("bookmark_pages")
            .has(entry)) return 0;
        return Math.max(
            0,
            data.getAsJsonObject("bookmark_pages")
                .get(entry)
                .getAsInt());
    }

    private static void save() {
        if (loadedPath == null) return;
        try {
            Files.createDirectories(loadedPath.getParent());
            Path temp = loadedPath.resolveSibling(loadedPath.getFileName() + ".tmp");
            Files.writeString(
                temp,
                new GsonBuilder().setPrettyPrinting()
                    .create()
                    .toJson(root),
                StandardCharsets.UTF_8);
            Files.move(temp, loadedPath, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException failure) {
            TouhouLittleMaid.LOGGER.warn("Unable to save local book data {}", loadedPath, failure);
        }
    }
}
