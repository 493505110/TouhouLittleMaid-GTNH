package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.util.List;

/** PORT: upstream CustomModelPack — metadata and selectable Gecko models from one descriptor. */
public record MaidModelPack(String name, String source, List<String> authors, List<String> description, String version,
    String date, Icon icon, List<MaidModelEntry> models) {

    public String displayName() {
        return MaidModelPacks.translate(name, source);
    }

    /** Icons can contain equally sized frames stacked vertically. */
    public record Icon(int textureId, int frames, int delay) {}
}
