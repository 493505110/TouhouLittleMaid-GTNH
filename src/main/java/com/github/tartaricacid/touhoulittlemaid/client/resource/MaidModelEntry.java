package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.util.List;

import net.minecraft.util.ResourceLocation;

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
    String soundPack) {

    public boolean hasCustomTexture() {
        return this.textureGlId > 0;
    }
}
