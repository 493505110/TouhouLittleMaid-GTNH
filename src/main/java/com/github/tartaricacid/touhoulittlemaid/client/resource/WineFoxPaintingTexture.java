package com.github.tartaricacid.touhoulittlemaid.client.resource;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

// PORT: upstream textures/painting/wine_fox.png — 1.7.10 RenderPainting uses 256 logical atlas pixels.
public final class WineFoxPaintingTexture implements IResourceManagerReloadListener {

    public static final WineFoxPaintingTexture INSTANCE = new WineFoxPaintingTexture();
    private static final ResourceLocation VANILLA = new ResourceLocation(
        "textures/painting/paintings_kristoffer_zetterstrand.png");
    private static final ResourceLocation ART = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "textures/painting/wine_fox.png");
    private static final ResourceLocation ATLAS = new ResourceLocation(
        TouhouLittleMaid.MOD_ID,
        "dynamic/wine_fox_painting");
    private DynamicTexture texture;
    private int atlasSize;

    private WineFoxPaintingTexture() {}

    public ResourceLocation getTexture() {
        return this.texture == null ? VANILLA : ATLAS;
    }

    @Override
    public void onResourceManagerReload(IResourceManager manager) {
        try {
            BufferedImage backing = read(manager, VANILLA);
            BufferedImage art = read(manager, ART);
            int scale = Math.max(1, Math.max((art.getWidth() + 31) / 32, (art.getHeight() + 47) / 48));
            scale = Math.max(scale, Math.max((backing.getWidth() + 255) / 256, (backing.getHeight() + 255) / 256));
            int size = 256 * scale;
            BufferedImage atlas = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = atlas.createGraphics();
            try {
                // Retain the active pack's vanilla backing and edges; no Minecraft artwork is bundled.
                graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                graphics.drawImage(backing, 0, 0, size, size, null);
                graphics.drawImage(art, 0, 0, 32 * scale, 48 * scale, null);
            } finally {
                graphics.dispose();
            }
            if (this.texture == null || this.atlasSize != size) {
                if (this.texture != null) {
                    this.texture.deleteGlTexture();
                }
                this.texture = new DynamicTexture(atlas);
                this.atlasSize = size;
                Minecraft.getMinecraft()
                    .getTextureManager()
                    .loadTexture(ATLAS, this.texture);
            } else {
                atlas.getRGB(0, 0, size, size, this.texture.getTextureData(), 0, size);
                this.texture.updateDynamicTexture();
            }
        } catch (IOException error) {
            TouhouLittleMaid.LOGGER.warn("Could not reload the wine fox painting texture", error);
        }
    }

    private static BufferedImage read(IResourceManager manager, ResourceLocation location) throws IOException {
        try (InputStream stream = manager.getResource(location)
            .getInputStream()) {
            BufferedImage image = ImageIO.read(stream);
            if (image == null) {
                throw new IOException("Invalid painting image: " + location);
            }
            return image;
        }
    }
}
