package com.github.tartaricacid.touhoulittlemaid.client.renderer.texture;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.IResourceManager;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * Texture uploaded from an in-memory image. Zip model packs cannot be handed
 * to {@link FilePackTexture}, which only reads a plain file.
 */
public class ByteArrayTexture extends AbstractTexture {

    private final byte[] data;
    private final String name;

    public ByteArrayTexture(byte[] data, String name) {
        this.data = data;
        this.name = name;
    }

    @Override
    public void loadTexture(IResourceManager resourceManager) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(this.data));
        if (image == null) {
            throw new IOException("Not a readable image: " + this.name);
        }
        try {
            TextureUtil.uploadTextureImageAllocate(getGlTextureId(), image, true, false);
        } catch (RuntimeException e) {
            TouhouLittleMaid.LOGGER.error("Failed to upload texture {}", this.name, e);
        }
    }
}
