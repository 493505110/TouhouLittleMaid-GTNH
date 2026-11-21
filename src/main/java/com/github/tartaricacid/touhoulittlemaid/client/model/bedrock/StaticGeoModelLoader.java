package com.github.tartaricacid.touhoulittlemaid.client.model.bedrock;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.Converter;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.pojo.RawGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.raw.tree.RawGeometryTree;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.GeoBuilder;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

/**
 * PORT: upstream {@code BedrockModelLoader} loads block models through the
 * external {@code simplebedrockmodel} library. The 1.7.10 port reuses the
 * vendored GeckoLib 4 geometry parser, which understands the same
 * {@code format_version 1.12.0} files.
 *
 * <p>
 * Models live at {@code assets/touhou_little_maid/models/bedrock/block/<name>.json}
 * and textures at {@code assets/touhou_little_maid/textures/bedrock/block/<name>.png}.
 * </p>
 */
public final class StaticGeoModelLoader {

    private static final Map<ResourceLocation, GeoModel> CACHE = new HashMap<>();

    private StaticGeoModelLoader() {}

    public static ResourceLocation modelLocation(String name) {
        return new ResourceLocation(TouhouLittleMaid.MOD_ID, "models/bedrock/block/" + name + ".json");
    }

    public static ResourceLocation texture(String name) {
        return new ResourceLocation(TouhouLittleMaid.MOD_ID, "textures/bedrock/block/" + name + ".png");
    }

    public static GeoModel get(String name) {
        return get(modelLocation(name));
    }

    public static GeoModel get(ResourceLocation id) {
        GeoModel cached = CACHE.get(id);
        if (cached != null) {
            return cached;
        }
        try (InputStream stream = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(id)
            .getInputStream()) {
            byte[] bytes = readAll(stream);
            String json = new String(bytes, StandardCharsets.UTF_8);
            String converted = LegacyGeoConverter.convertIfLegacy(json);
            RawGeoModel raw = Converter
                .fromInputStream(new ByteArrayInputStream(converted.getBytes(StandardCharsets.UTF_8)));
            RawGeometryTree tree = RawGeometryTree.parseHierarchy(raw);
            GeoModel model = GeoBuilder.getGeoBuilder()
                .constructGeoModel(tree);
            CACHE.put(id, model);
            return model;
        } catch (Exception e) {
            TouhouLittleMaid.LOGGER.error("Failed to load static geo model {}", id, e);
            return null;
        }
    }

    public static void clearCache() {
        CACHE.clear();
    }

    private static byte[] readAll(InputStream stream) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int len;
        while ((len = stream.read(buffer)) != -1) {
            out.write(buffer, 0, len);
        }
        return out.toByteArray();
    }
}
