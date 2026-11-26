package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.util.List;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.client.animation.legacy.LegacyAnimation;

/**
 * One selectable maid model: a built-in skin or an entry from a
 * {@code tlm_custom_pack} model pack.
 *
 * <p>
 * PORT: upstream {@code MaidModelInfo}. Custom pack textures live outside the
 * resource pack system on 1.7.10, so they are uploaded directly and referenced
 * by GL texture id; built-in skins still use a {@link ResourceLocation}.
 * </p>
 */
public record MaidModelEntry(String id, ResourceLocation model, ResourceLocation animation, String name,
    ResourceLocation texture, int textureGlId, float entityScale, float itemScale, List<String> description,
    String soundPack, List<LegacyAnimation> legacyAnimations, boolean showBackpack, boolean showCustomHead,
    boolean easterEgg, boolean legacyModel) {

    public MaidModelEntry(String id, ResourceLocation model, ResourceLocation animation, String name,
        ResourceLocation texture, int textureGlId, float entityScale, float itemScale, List<String> description,
        String soundPack, List<LegacyAnimation> legacyAnimations, boolean showBackpack) {
        this(
            id,
            model,
            animation,
            name,
            texture,
            textureGlId,
            entityScale,
            itemScale,
            description,
            soundPack,
            legacyAnimations,
            showBackpack,
            true,
            false,
            false);
    }

    public MaidModelEntry(String id, ResourceLocation model, ResourceLocation animation, String name,
        ResourceLocation texture, int textureGlId, float entityScale, float itemScale, List<String> description,
        String soundPack) {
        this(
            id,
            model,
            animation,
            name,
            texture,
            textureGlId,
            entityScale,
            itemScale,
            description,
            soundPack,
            List.of(),
            true);
    }

    public boolean hasCustomTexture() {
        return this.textureGlId > 0;
    }
}
