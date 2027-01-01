package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.IMetadataSerializer;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ObfuscationReflectionHelper;

// PORT: upstream client/init/InitSpecialItemRender — supply 1.7.10 item-atlas textures.
public final class VanillaAppearancePack implements IResourcePack {

    private static final VanillaAppearancePack INSTANCE = new VanillaAppearancePack();
    private static final String TEXTURES = "/assets/touhou_little_maid/textures/items/";

    private VanillaAppearancePack() {}

    public static void install() {
        List<IResourcePack> defaults = ObfuscationReflectionHelper
            .getPrivateValue(Minecraft.class, Minecraft.getMinecraft(), "defaultResourcePacks", "field_110449_ao");
        if (!defaults.contains(INSTANCE)) {
            defaults.add(INSTANCE);
        }
    }

    private static String replacement(ResourceLocation location) {
        if (!"minecraft".equals(location.getResourceDomain())) {
            return null;
        }
        return switch (location.getResourcePath()) {
            case "textures/items/experience_bottle.png" -> GeneralConfig.replaceXpBottleTexture
                ? TEXTURES + "point_item.png"
                : null;
            case "textures/items/totem_of_undying.png" -> GeneralConfig.replaceTotemTexture
                && Loader.isModLoaded("etfuturum") ? TEXTURES + "life_point.png" : null;
            default -> null;
        };
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        String replacement = replacement(location);
        InputStream stream = replacement == null ? null : VanillaAppearancePack.class.getResourceAsStream(replacement);
        if (stream == null) {
            throw new FileNotFoundException(location.toString());
        }
        return stream;
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        return replacement(location) != null;
    }

    @Override
    public Set<String> getResourceDomains() {
        return Set.of("minecraft");
    }

    @Override
    public IMetadataSection getPackMetadata(IMetadataSerializer serializer, String section) {
        return null;
    }

    @Override
    public BufferedImage getPackImage() {
        return null;
    }

    @Override
    public String getPackName() {
        return "Touhou Little Maid vanilla appearance";
    }
}
