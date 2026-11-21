package com.github.tartaricacid.touhoulittlemaid.model;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * Built-in winefox skins. Upstream loads these from the model pack; the port
 * ships a small fixed set until the pack loader lands.
 */
public final class MaidSkins {

    private static final Map<String, ResourceLocation> SKINS = new LinkedHashMap<>();

    static {
        register("winefox");
        register("winefox_blue");
        register("winefox_matured");
        register("winefox_jk");
        register("winefox_hanfu");
    }

    public static final String DEFAULT = "winefox";

    private MaidSkins() {}

    private static void register(String id) {
        SKINS.put(id, new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/entity/" + id + ".png"));
    }

    public static ResourceLocation get(String id) {
        ResourceLocation location = SKINS.get(id);
        return location == null ? SKINS.get(DEFAULT) : location;
    }

    public static Iterable<String> ids() {
        return SKINS.keySet();
    }

    /** Built-in skin ids only; model pack entries live in MaidModelPacks. */
    public static java.util.Set<String> builtinIds() {
        return java.util.Collections.unmodifiableSet(SKINS.keySet());
    }

    public static java.util.List<String> getAll() {
        return new java.util.ArrayList<>(SKINS.keySet());
    }

    public static boolean exists(String id) {
        return id != null && SKINS.containsKey(id);
    }
}
