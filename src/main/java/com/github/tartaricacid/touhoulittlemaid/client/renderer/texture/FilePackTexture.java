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

    // Keep each transfer below the legacy 4,194,304-pixel staging buffer, including 2048-square skins.
    static void upload(int id, BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int rows = Math.max(1, 1048576 / width);
        if (height <= rows) {
            TextureUtil.uploadTextureImageAllocate(id, image, false, false);
            return;
        }
        TextureUtil.allocateTexture(id, width, height);
        for (int y = 0; y < height; y += rows) {
            BufferedImage section = image.getSubimage(0, y, width, Math.min(rows, height - y));
            TextureUtil.uploadTextureImageSub(id, section, 0, y, false, false);
        }
    }

    @Override
    public void loadTexture(IResourceManager resourceManager) throws IOException {
        BufferedImage image = ImageIO.read(this.file);
        if (image == null) {
            throw new IOException("Not a readable image: " + this.file);
        }
        try {
            // PORT: upstream FilePackTexture uploads with blur=false and clamp=false.
            upload(getGlTextureId(), image);
        } catch (RuntimeException e) {
            TouhouLittleMaid.LOGGER.error("Failed to upload texture {}", this.file, e);
        }
    }
}
