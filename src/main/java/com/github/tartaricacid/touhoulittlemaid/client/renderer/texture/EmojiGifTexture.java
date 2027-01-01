package com.github.tartaricacid.touhoulittlemaid.client.renderer.texture;

import java.awt.AlphaComposite;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

import net.minecraft.client.renderer.texture.DynamicTexture;

import org.lwjgl.opengl.GL11;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

// PORT: upstream GifTexture — compose GIF frames with ImageIO and upload them through 1.7.10 DynamicTexture.
public final class EmojiGifTexture implements AutoCloseable {

    private final DynamicTexture texture;
    private final int[][] frames;
    private final int[] frameEndTimes;
    private final long started = System.nanoTime();
    private int activeFrame = -1;

    private EmojiGifTexture(int width, int height, int[][] frames, int[] frameEndTimes) {
        this.texture = new DynamicTexture(width, height);
        this.frames = frames;
        this.frameEndTimes = frameEndTimes;
    }

    public static EmojiGifTexture read(InputStream input) throws IOException {
        var readers = ImageIO.getImageReadersByFormatName("gif");
        if (!readers.hasNext()) {
            throw new IOException("No GIF reader");
        }
        var reader = readers.next();
        try (var stream = new MemoryCacheImageInputStream(input)) {
            reader.setInput(stream);
            Node logicalScreen = reader.getStreamMetadata()
                .getAsTree("javax_imageio_gif_stream_1.0");
            NamedNodeMap size = childAttributes(logicalScreen, "LogicalScreenDescriptor");
            int width = integer(size, "logicalScreenWidth");
            int height = integer(size, "logicalScreenHeight");
            int count = reader.getNumImages(true);
            if (width < 1 || height < 1
                || width > 1024
                || height > 1024
                || count < 1
                || count > 2048
                || (long) width * height * count > 16_777_216) {
                throw new IOException("GIF exceeds the emoji texture budget");
            }
            var canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            int[][] frames = new int[count][];
            int[] endTimes = new int[count];
            int time = 0;
            for (int index = 0; index < count; index++) {
                Node metadata = reader.getImageMetadata(index)
                    .getAsTree("javax_imageio_gif_image_1.0");
                NamedNodeMap descriptor = childAttributes(metadata, "ImageDescriptor");
                NamedNodeMap control = childAttributes(metadata, "GraphicControlExtension");
                int x = integer(descriptor, "imageLeftPosition");
                int y = integer(descriptor, "imageTopPosition");
                int frameWidth = integer(descriptor, "imageWidth");
                int frameHeight = integer(descriptor, "imageHeight");
                if (x + frameWidth > width || y + frameHeight > height) {
                    throw new IOException("GIF frame is outside its logical screen");
                }
                String disposal = control == null ? ""
                    : control.getNamedItem("disposalMethod")
                        .getNodeValue();
                int[] previous = "restoreToPrevious".equals(disposal)
                    ? canvas.getRGB(0, 0, width, height, null, 0, width)
                    : null;
                var graphics = canvas.createGraphics();
                try {
                    graphics.drawImage(reader.read(index), x, y, null);
                    frames[index] = canvas.getRGB(0, 0, width, height, null, 0, width);
                    if ("restoreToBackgroundColor".equals(disposal)) {
                        graphics.setComposite(AlphaComposite.Clear);
                        graphics.fillRect(x, y, frameWidth, frameHeight);
                    } else if (previous != null) {
                        canvas.setRGB(0, 0, width, height, previous, 0, width);
                    }
                } finally {
                    graphics.dispose();
                }
                time += control == null ? 100 : Math.max(50, integer(control, "delayTime") * 10);
                endTimes[index] = time;
            }
            return new EmojiGifTexture(width, height, frames, endTimes);
        } finally {
            reader.dispose();
        }
    }

    private static NamedNodeMap childAttributes(Node node, String name) {
        for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (name.equals(child.getNodeName())) {
                return child.getAttributes();
            }
        }
        return null;
    }

    private static int integer(NamedNodeMap attributes, String attribute) {
        return Integer.parseInt(
            attributes.getNamedItem(attribute)
                .getNodeValue());
    }

    public void bind() {
        long millis = (System.nanoTime() - this.started) / 1_000_000;
        int elapsed = (int) (millis % this.frameEndTimes[this.frameEndTimes.length - 1]);
        int index = Arrays.binarySearch(this.frameEndTimes, elapsed + 1);
        if (index < 0) {
            index = -index - 1;
        }
        if (index != this.activeFrame) {
            int[] frame = this.frames[index];
            System.arraycopy(frame, 0, this.texture.getTextureData(), 0, frame.length);
            this.texture.updateDynamicTexture();
            this.activeFrame = index;
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.texture.getGlTextureId());
    }

    @Override
    public void close() {
        this.texture.deleteGlTexture();
    }
}
