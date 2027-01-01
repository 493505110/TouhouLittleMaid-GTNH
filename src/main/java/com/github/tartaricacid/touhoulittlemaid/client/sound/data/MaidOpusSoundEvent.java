package com.github.tartaricacid.touhoulittlemaid.client.sound.data;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundEventAccessorComposite;
import net.minecraft.client.audio.SoundPoolEntry;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.sound.MaidOpusCodec;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** Keeps the native random pool and its properties, changing only known maid Opus resources' codec extension. */
@SideOnly(Side.CLIENT)
public final class MaidOpusSoundEvent extends SoundEventAccessorComposite {

    private final SoundEventAccessorComposite original;
    private final Map<ResourceLocation, ResourceLocation> aliases;
    private final Map<ResourceLocation, Boolean> resolvedTypes = new HashMap<>();
    private final Predicate<ResourceLocation> opusTest;

    public MaidOpusSoundEvent(SoundEventAccessorComposite original, Map<ResourceLocation, ResourceLocation> aliases) {
        this(original, aliases, MaidOpusSoundEvent::isOpusResource);
    }

    public MaidOpusSoundEvent(SoundEventAccessorComposite original, Map<ResourceLocation, ResourceLocation> aliases,
        Predicate<ResourceLocation> opusTest) {
        super(original.getSoundEventLocation(), 1, 1, original.getSoundCategory());
        this.original = original;
        this.aliases = aliases;
        this.opusTest = opusTest;
    }

    @Override
    public int func_148721_a() {
        return original.func_148721_a();
    }

    @Override
    public SoundPoolEntry func_148720_g() {
        SoundPoolEntry selected = original.func_148720_g();
        ResourceLocation resource = selected.getSoundPoolEntryLocation();
        ResourceLocation alias = aliases.get(resource);
        return alias == null || !resolvedTypes.computeIfAbsent(resource, opusTest::test) ? selected
            : new SoundPoolEntry(alias, selected.getPitch(), selected.getVolume(), selected.func_148648_d());
    }

    private static boolean isOpusResource(ResourceLocation resource) {
        try (InputStream input = Minecraft.getMinecraft()
            .getResourceManager()
            .getResource(resource)
            .getInputStream()) {
            return MaidOpusCodec.isOpus(input);
        } catch (IOException | RuntimeException error) {
            TouhouLittleMaid.LOGGER.warn("Failed to inspect resolved maid voice {}", resource, error);
            return false;
        }
    }
}
