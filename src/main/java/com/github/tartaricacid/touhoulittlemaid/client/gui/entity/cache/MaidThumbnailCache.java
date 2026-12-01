package com.github.tartaricacid.touhoulittlemaid.client.gui.entity.cache;

import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.util.MathHelper;

import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.chair.ChairModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityChair;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream client/gui/entity/cache/CacheScreen.java — bake visible icons into client GPU textures.
public final class MaidThumbnailCache {

    private static final int WIDTH = 20;
    private static final int HEIGHT = 30;

    private record Icon(int texture, int width, int height) {}

    private static final int PER_FRAME = 5;
    private static final int CAPACITY = 192;
    private static final Map<String, Icon> TEXTURES = new LinkedHashMap<>(16, 0.75F, true);
    private static int framebuffer;
    private static int depthBuffer;
    private static boolean unavailable;
    private static int targetWidth;
    private static int targetHeight;

    private MaidThumbnailCache() {}

    public static void prepare(List<MaidModelEntry> models, EntityMaid preview) {
        int remaining = PER_FRAME;
        for (MaidModelEntry entry : models) {
            String key = "maid:" + entry.id();
            if (TEXTURES.containsKey(key)) continue;
            if (!cache(key, WIDTH, HEIGHT, () -> renderMaid(entry, preview)) || --remaining == 0) return;
        }
    }

    public static void prepareChairs(List<ChairModelLoader.Info> models, EntityChair preview) {
        int remaining = PER_FRAME;
        for (ChairModelLoader.Info entry : models) {
            String key = "chair:" + entry.getModelId();
            if (TEXTURES.containsKey(key)) continue;
            if (!cache(key, 24, 24, () -> renderChair(entry, preview)) || --remaining == 0) return;
        }
    }

    private static boolean cache(String key, int width, int height, Runnable draw) {
        if (!GeneralConfig.enableModelIconCache || unavailable || !OpenGlHelper.isFramebufferEnabled()) return false;
        try {
            TEXTURES.put(key, new Icon(render(width, height, draw), width, height));
        } catch (RuntimeException failure) {
            clear();
            unavailable = true;
            TouhouLittleMaid.LOGGER.warn("Could not cache model thumbnails; using live previews", failure);
            return false;
        }
        if (TEXTURES.size() > CAPACITY) {
            var oldest = TEXTURES.values()
                .iterator();
            TextureUtil.deleteTexture(
                oldest.next()
                    .texture());
            oldest.remove();
        }
        return true;
    }

    public static boolean draw(String modelId, int x, int y) {
        return drawKey("maid:" + modelId, x, y);
    }

    public static boolean drawChair(String modelId, int x, int y) {
        return drawKey("chair:" + modelId, x, y);
    }

    private static boolean drawKey(String key, int x, int y) {
        if (!GeneralConfig.enableModelIconCache || !OpenGlHelper.isFramebufferEnabled()) return false;
        Icon icon = TEXTURES.get(key);
        if (icon == null) return false;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT | GL11.GL_TEXTURE_BIT);
        try {
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, icon.texture());
            GL11.glColor4f(1, 1, 1, 1);
            Tessellator quad = Tessellator.instance;
            quad.startDrawingQuads();
            quad.addVertexWithUV(x, y + icon.height(), 0, 0, 0);
            quad.addVertexWithUV(x + icon.width(), y + icon.height(), 0, 1, 0);
            quad.addVertexWithUV(x + icon.width(), y, 0, 1, 1);
            quad.addVertexWithUV(x, y, 0, 0, 1);
            quad.draw();
        } finally {
            GL11.glPopAttrib();
        }
        return true;
    }

    public static void clear() {
        TEXTURES.values()
            .forEach(icon -> TextureUtil.deleteTexture(icon.texture()));
        TEXTURES.clear();
        if (framebuffer != 0) {
            OpenGlHelper.func_153174_h(framebuffer);
            framebuffer = 0;
        }
        if (depthBuffer != 0) {
            OpenGlHelper.func_153184_g(depthBuffer);
            depthBuffer = 0;
        }
        unavailable = false;
        targetWidth = 0;
        targetHeight = 0;
    }

    private static int render(int width, int height, Runnable draw) {
        ContextCapabilities capabilities = GLContext.getCapabilities();
        // With GL 3 or ARB FBO, leave the read framebuffer alone. EXT only has a combined binding.
        int target = capabilities.OpenGL30 || capabilities.GL_ARB_framebuffer_object ? GL30.GL_DRAW_FRAMEBUFFER
            : OpenGlHelper.field_153198_e;
        int previousFramebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int previousRenderbuffer = GL11.glGetInteger(GL30.GL_RENDERBUFFER_BINDING);
        RenderManager renderer = RenderManager.instance;
        float viewYaw = renderer.playerViewY;
        float brightnessX = OpenGlHelper.lastBrightnessX;
        float brightnessY = OpenGlHelper.lastBrightnessY;
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        int texture = 0;
        boolean rendered = false;
        try {
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            texture = TextureUtil.glGenTextures();
            if (texture == 0) {
                throw new IllegalStateException("Could not allocate a maid thumbnail texture");
            }
            bindTarget(target, width * 4, height * 4);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexImage2D(
                GL11.GL_TEXTURE_2D,
                0,
                GL11.GL_RGBA8,
                width * 4,
                height * 4,
                0,
                GL11.GL_RGBA,
                GL11.GL_UNSIGNED_BYTE,
                (ByteBuffer) null);
            attachColor(target, texture);
            try {
                int status = OpenGlHelper.func_153167_i(target);
                if (status != OpenGlHelper.field_153202_i) {
                    throw new IllegalStateException("Maid thumbnail framebuffer status: " + status);
                }
                renderModel(width, height, draw);
            } finally {
                attachColor(target, 0);
            }
            rendered = true;
            return texture;
        } finally {
            renderer.playerViewY = viewYaw;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, brightnessX, brightnessY);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            OpenGlHelper.func_153171_g(target, previousFramebuffer);
            OpenGlHelper.func_153176_h(OpenGlHelper.field_153199_f, previousRenderbuffer);
            GL11.glPopAttrib();
            if (!rendered && texture != 0) {
                TextureUtil.deleteTexture(texture);
            }
        }
    }

    private static void bindTarget(int target, int pixelWidth, int pixelHeight) {
        if (framebuffer == 0) {
            framebuffer = OpenGlHelper.func_153165_e();
            depthBuffer = OpenGlHelper.func_153185_f();
            if (framebuffer == 0 || depthBuffer == 0)
                throw new IllegalStateException("Could not allocate the thumbnail framebuffer");
        }
        OpenGlHelper.func_153171_g(target, framebuffer);
        if (targetWidth != pixelWidth || targetHeight != pixelHeight) {
            OpenGlHelper.func_153176_h(OpenGlHelper.field_153199_f, depthBuffer);
            OpenGlHelper.func_153186_a(OpenGlHelper.field_153199_f, GL14.GL_DEPTH_COMPONENT24, pixelWidth, pixelHeight);
            OpenGlHelper.func_153190_b(target, OpenGlHelper.field_153201_h, OpenGlHelper.field_153199_f, depthBuffer);
            targetWidth = pixelWidth;
            targetHeight = pixelHeight;
        }
    }

    private static void attachColor(int target, int texture) {
        OpenGlHelper.func_153188_a(target, OpenGlHelper.field_153200_g, GL11.GL_TEXTURE_2D, texture, 0);
    }

    private static void renderModel(int width, int height, Runnable draw) {
        GL11.glViewport(0, 0, width * 4, height * 4);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        GL11.glClearDepth(1);
        GL11.glClearColor(0, 0, 0, 0);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(0, width, height, 0, 1000, 3000);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        GL11.glTranslatef(0, 0, -2000);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        draw.run();
    }

    private static void renderMaid(MaidModelEntry entry, EntityMaid preview) {
        preview.setSkinId(entry.id());
        GuiInventory.func_147046_a(
            WIDTH / 2,
            HEIGHT - 2,
            MathHelper.clamp_int(Math.round(12 * entry.itemScale()), 1, 24),
            -25,
            -20,
            preview);
    }

    private static void renderChair(ChairModelLoader.Info entry, EntityChair preview) {
        preview.applyModelData(entry.itemData());
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(12, 24, 50);
            GL11.glRotatef(-10, 1, 0, 0);
            GL11.glRotatef(30, 0, 1, 0);
            float scale = MathHelper.clamp_float(12 * entry.getRenderItemScale(), 1, 24);
            GL11.glScalef(scale, -scale, scale);
            RenderHelper.enableStandardItemLighting();
            Render renderer = RenderManager.instance.getEntityRenderObject(preview);
            if (renderer instanceof RenderEntityChair chairRenderer) chairRenderer.renderPreview(preview, 0);
            else if (renderer != null) renderer.doRender(preview, 0, 0, 0, 0, 0);
        } finally {
            GL11.glPopMatrix();
        }
    }

}
