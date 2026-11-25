package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.util.ArrayList;
import java.util.List;

import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.google.gson.JsonObject;

/** One installed chair manifest and its successfully loaded models. */
public record ChairModelPack(String name, String source, List<String> authors, List<String> description, String version,
    String date, MaidModelPack.Icon icon, List<ChairModelLoader.Info> models) {

    public static ChairModelPack fromManifest(JsonObject root, String source, MaidModelPack.Icon icon,
        List<ChairModelLoader.Info> models) {
        return new ChairModelPack(
            MaidModelPacks.textOr(root, "pack_name", source),
            source,
            MaidModelPacks.textList(root, "author"),
            MaidModelPacks.textList(root, "description"),
            MaidModelPacks.textOr(root, "version", ""),
            MaidModelPacks.textOr(root, "date", ""),
            icon,
            List.copyOf(models));
    }

    public String displayName() {
        return MaidModelPacks.translate(this.name, this.source);
    }

    public List<String> tooltip() {
        List<String> lines = new ArrayList<>();
        lines.add(displayName());
        if (!this.version.isEmpty() || !this.date.isEmpty()) {
            lines.add((this.version + " " + this.date).trim());
        }
        if (!this.authors.isEmpty()) {
            lines.add(String.join(", ", this.authors));
        }
        this.description.stream()
            .map(line -> MaidModelPacks.translate(line, ""))
            .filter(line -> !line.isEmpty())
            .forEach(lines::add);
        return lines;
    }
}
