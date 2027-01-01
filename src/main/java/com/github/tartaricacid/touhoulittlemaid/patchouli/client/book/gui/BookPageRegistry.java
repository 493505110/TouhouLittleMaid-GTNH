package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.util.ResourceLocation;

import com.google.gson.JsonObject;

/** Client extension points for 1.7.10 book pages and template components. */
public final class BookPageRegistry {

    private static final Map<String, Renderer> PAGES = new ConcurrentHashMap<>();
    private static final Map<String, Renderer> COMPONENTS = new ConcurrentHashMap<>();

    private BookPageRegistry() {}

    public static void registerPage(ResourceLocation type, Renderer renderer) {
        PAGES.put(type.toString(), java.util.Objects.requireNonNull(renderer));
    }

    public static void registerComponent(ResourceLocation type, Renderer renderer) {
        COMPONENTS.put(type.toString(), java.util.Objects.requireNonNull(renderer));
    }

    static Renderer page(String id) {
        return PAGES.get(id);
    }

    static Renderer component(String id) {
        return COMPONENTS.get(id);
    }

    @FunctionalInterface
    public interface Renderer {

        void render(GuiBook book, JsonObject data, int x, int y);
    }
}
