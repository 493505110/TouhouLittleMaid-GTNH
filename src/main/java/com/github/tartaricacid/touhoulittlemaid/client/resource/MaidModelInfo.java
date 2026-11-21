package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.ResourceLocation;

/**
 * One entry of {@code maid_model.json}'s {@code model_list}.
 *
 * <p>
 * Built-in models resolve through the Geckolib resource cache; custom pack
 * entries point at files under {@code tlm_custom_pack/} and are loaded with
 * Geckolib's file-based loaders.
 * </p>
 */
public final class MaidModelInfo {

    public final String id;
    public final ResourceLocation model;
    public final ResourceLocation animation;
    public final ResourceLocation texture;
    public final File modelFile;
    public final File textureFile;
    public final List<File> animationFiles;
    public final float renderEntityScale;

    public MaidModelInfo(String id, ResourceLocation model, ResourceLocation animation, ResourceLocation texture,
        File modelFile, File textureFile, List<File> animationFiles, float renderEntityScale) {
        this.id = id;
        this.model = model;
        this.animation = animation;
        this.texture = texture;
        this.modelFile = modelFile;
        this.textureFile = textureFile;
        this.animationFiles = animationFiles == null ? new ArrayList<>() : animationFiles;
        this.renderEntityScale = renderEntityScale;
    }
}
