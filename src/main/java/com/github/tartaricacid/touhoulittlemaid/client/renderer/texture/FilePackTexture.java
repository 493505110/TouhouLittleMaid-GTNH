package com.github.tartaricacid.touhoulittlemaid.client.renderer.texture;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import javax.imageio.ImageIO;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResourceManager;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code client/renderer/texture/FilePackTexture}. 1.7.10's
 * texture manager only reads resource-pack locations, so custom model pack
 * textures are uploaded from a plain file.
 */
public class FilePackTexture extends AbstractTexture {

    private final File file;

    public FilePackTexture(File file) {
        this.file = file;
    }

    @Override
    public void loadTexture(IResourceManager resourceManager) throws IOException {
        BufferedImage image = ImageIO.read(this.file);
        if (image == null) {
            throw new IOException("Not a readable image: " + this.file);
        }
        try {
            // PORT: upstream FilePackTexture uploads with blur=false and clamp=false.
            TextureUtil.uploadTextureImageAllocate(getGlTextureId(), image, false, false);
        } catch (RuntimeException e) {
            TouhouLittleMaid.LOGGER.error("Failed to upload texture {}", this.file, e);
        }
    }
}
