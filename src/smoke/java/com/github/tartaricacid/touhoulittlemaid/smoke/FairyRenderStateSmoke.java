// MIT. Native framebuffer regression for fairy body visibility and hurt/death overlays.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.client.resources.Language;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityFairy;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityTombstone;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.geo.render.built.GeoModel;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_fairy_render_state_smoke",
    name = "Fairy render state smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class FairyRenderStateSmoke {

    private static final int SIZE = 320;
    private int ticks;
    private int checks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "FairyRender-" + System.currentTimeMillis(),
                "Fairy render state regression",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, "native client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            verify(mc);
            System.out.println(
                "FAIRY_RENDER_STATE_PASS checks=" + this.checks
                    + " realAppearances=4 visibility=true hurt/death/recovery=true alphaCutout=true glState=true tombstoneLanguages=2");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("FAIRY_RENDER_STATE_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verify(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        RenderManager.instance.cacheActiveRenderInfo(
            mc.theWorld,
            mc.getTextureManager(),
            mc.fontRenderer,
            mc.thePlayer,
            null,
            mc.gameSettings,
            0);
        EntityFairy fairy = new EntityFairy(mc.theWorld);
        require(
            RenderManager.instance.getEntityRenderObject(fairy) instanceof RenderEntityFairy,
            "normal fairy registration selects production renderer");
        RenderEntityFairy renderer = (RenderEntityFairy) RenderManager.instance.getEntityRenderObject(fairy);
        renderer.setRenderManager(RenderManager.instance);
        fairy.onGround = true;
        fairy.setFairyType(0);
        LocalVisibleFairy local = new LocalVisibleFairy(mc.theWorld);
        local.onGround = true;
        local.setFairyType(0);
        local.setInvisible(true);
        boolean oldNewModel = GeneralConfig.useNewMaidFairyModel;
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        try {
            for (int appearance = 0; appearance < 4; ++appearance) {
                GeneralConfig.useNewMaidFairyModel = appearance >= 2;
                boolean baby = (appearance & 1) != 0;
                fairy.setBabyFairy(baby);
                local.setBabyFairy(baby);
                fairy.setInvisible(false);
                fairy.hurtTime = 0;
                fairy.deathTime = 0;
                String prefix = new String[] { "legacy-adult", "legacy-baby", "new-adult", "new-baby" }[appearance];
                byte[] normal = raster(mc, frame, renderer, fairy);
                require(painted(normal) > 300, prefix + " real model and texture visible");
                fairy.hurtTime = 10;
                byte[] hurt = raster(mc, frame, renderer, fairy);
                require(redness(hurt) > redness(normal) + 10, prefix + " hurt mixes red into actual pixels");
                require(keepsPainted(normal, hurt), prefix + " red overlay keeps the visible source texels");
                fairy.hurtTime = 0;
                fairy.deathTime = 1;
                require(Arrays.equals(hurt, raster(mc, frame, renderer, fairy)), prefix + " death equals hurt overlay");
                fairy.deathTime = 0;
                require(
                    Arrays.equals(normal, raster(mc, frame, renderer, fairy)),
                    prefix + " recovery restores original pixels");
                fairy.setInvisible(true);
                require(fairy.isInvisibleToPlayer(mc.thePlayer), prefix + " native full invisibility hook");
                require(painted(raster(mc, frame, renderer, fairy)) == 0, prefix + " invisible body is absent");
                fairy.hurtTime = 10;
                require(
                    painted(raster(mc, frame, renderer, fairy)) == 0,
                    prefix + " hurt cannot reveal invisible body");
                fairy.hurtTime = 0;
                fairy.deathTime = 1;
                require(
                    painted(raster(mc, frame, renderer, fairy)) == 0,
                    prefix + " death cannot reveal invisible body");
                local.hurtTime = 0;
                local.deathTime = 0;
                byte[] translucent = raster(mc, frame, renderer, local);
                require(painted(translucent) > 100, prefix + " locally visible body still draws");
                require(
                    brightness(translucent) < brightness(normal) * 0.85,
                    prefix + " locally visible body is translucent");
                local.hurtTime = 10;
                byte[] translucentHurt = raster(mc, frame, renderer, local);
                require(redness(translucentHurt) > redness(translucent), prefix + " translucent hurt still adds red");
                local.hurtTime = 0;
                local.deathTime = 1;
                require(
                    Arrays.equals(translucentHurt, raster(mc, frame, renderer, local)),
                    prefix + " translucent death equals hurt overlay");
                image(mc, prefix + "-normal.png", normal);
                image(mc, prefix + "-hurt.png", hurt);
                image(mc, prefix + "-local-invisible-hurt.png", translucentHurt);
            }
            verifyExactAlpha(mc, frame, renderer);
            tombstonePreviews(mc, frame);
        } finally {
            GeneralConfig.useNewMaidFairyModel = oldNewModel;
            frame.deleteFramebuffer();
            mc.getFramebuffer()
                .bindFramebuffer(true);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(matrixMode);
            GL11.glPopAttrib();
        }
    }

    @SuppressWarnings("unchecked")
    private void verifyExactAlpha(Minecraft mc, Framebuffer frame, RenderEntityFairy renderer) throws Exception {
        GeneralConfig.useNewMaidFairyModel = false;
        ResourceLocation modelId = resource("models/bedrock/entity/maid_fairy.json");
        ResourceLocation textureId = resource("textures/bedrock/entity/maid_fairy/maid_fairy_0.png");
        GeoModel original = StaticGeoModelLoader.get(modelId);
        ITextureObject originalTexture = mc.getTextureManager()
            .getTexture(textureId);
        require(
            original != null && originalTexture != null,
            "production legacy resources loaded before isolated alpha fixture");
        Field field = StaticGeoModelLoader.class.getDeclaredField("CACHE");
        field.setAccessible(true);
        Map<ResourceLocation, GeoModel> cache = (Map<ResourceLocation, GeoModel>) field.get(null);
        GeoModel plane = StaticGeoModelLoader.readModel("""
            {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.fairy_alpha",
            "texture_width":16,"texture_height":16},"bones":[{"name":"SmokeBody","pivot":[0,0,0],"cubes":[{
            "origin":[-8,0,0],"size":[16,16,0.1],"uv":{"south":{"uv":[0,0],"uv_size":[16,16]}}}]}]}]}
            """.getBytes(StandardCharsets.UTF_8));
        BufferedImage source = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; ++y) for (int x = 0; x < 16; ++x)
            source.setRGB(x, y, x >= 6 && x < 10 && y >= 6 && y < 10 ? 0x0000ffff : 0xff00ffff);
        DynamicTexture fixtureTexture = new DynamicTexture(source);
        try {
            cache.put(modelId, plane);
            require(
                mc.getTextureManager()
                    .loadTexture(textureId, fixtureTexture),
                "native alpha fixture texture registered");
            EntityFairy fairy = new EntityFairy(mc.theWorld);
            fairy.onGround = true;
            byte[] normal = raster(mc, frame, renderer, fairy);
            fairy.hurtTime = 10;
            byte[] hurt = raster(mc, frame, renderer, fairy);
            int sample = cyanSample(normal);
            int hole = interiorHole(normal);
            require(sample >= 0, "fixture has an interior cyan sample");
            require(hole >= 0, "fixture has a transparent hole surrounded by cyan on all four sides");
            require(Math.abs(channel(hurt, sample, 0) - 77) <= 2, "exact upstream overlay red weight 77/255");
            require(Math.abs(channel(hurt, sample, 1) - 178) <= 2, "exact upstream overlay source weight 178/255");
            require(sameMask(normal, hurt), "isolated plane keeps cutout holes");
            require(isBlack(hurt, hole), "center transparent texels remain absent when hurt");
            LocalVisibleFairy local = new LocalVisibleFairy(mc.theWorld);
            local.onGround = true;
            local.setInvisible(true);
            local.hurtTime = 10;
            byte[] alpha = raster(mc, frame, renderer, local);
            require(Math.abs(channel(alpha, sample, 0) - 12) <= 2, "red overlay retains 0.15 body alpha");
            require(Math.abs(channel(alpha, sample, 1) - 27) <= 2, "source texture retains 0.15 body alpha");
            require(isBlack(alpha, hole), "local visible body retains texture cutout hole");
            image(mc, "alpha-plane-normal.png", normal);
            image(mc, "alpha-plane-hurt.png", hurt);
            image(mc, "alpha-plane-local-invisible-hurt.png", alpha);
        } finally {
            cache.put(modelId, original);
            mc.getTextureManager()
                .loadTexture(textureId, originalTexture);
            fixtureTexture.deleteGlTexture();
        }
    }

    private byte[] raster(Minecraft mc, Framebuffer frame, RenderEntityFairy renderer, EntityFairy fairy) {
        prepare(mc, frame);
        int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        float[] constant = environmentColor();
        renderer.doRender(fairy, 0, 0, 0, 0, 0);
        require(GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) == active, "active texture restored");
        require(
            GL11.glGetTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE) == GL11.GL_MODULATE,
            "texture environment mode restored");
        require(Arrays.equals(constant, environmentColor()), "texture environment constant restored");
        require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth, "modelview stack balanced");
        require(
            !GL11.glIsEnabled(GL11.GL_BLEND) && GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
            "blend and depth write restored");
        require(GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF) == 0.25F, "alpha test threshold restored");
        return readPixels();
    }

    private static void prepare(Minecraft mc, Framebuffer frame) {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        frame.setFramebufferColor(0, 0, 0, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-1, 1, -0.5, 1.5, -8, 8);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        mc.entityRenderer.disableLightmap(0);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
        FloatBuffer constant = BufferUtils.createFloatBuffer(4);
        constant.put(new float[] { 0.13F, 0.24F, 0.35F, 0.46F })
            .flip();
        GL11.glTexEnv(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_COLOR, constant);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.25F);
    }

    private void tombstonePreviews(Minecraft mc, Framebuffer frame) throws Exception {
        Language original = mc.getLanguageManager()
            .getCurrentLanguage();
        boolean unicode = mc.fontRenderer.getUnicodeFlag();
        float viewX = RenderManager.instance.playerViewX;
        float viewY = RenderManager.instance.playerViewY;
        RenderEntityTombstone renderer = new RenderEntityTombstone();
        renderer.setRenderManager(RenderManager.instance);
        EntityTombstone tombstone = new EntityTombstone(mc.theWorld);
        tombstone.setPosition(mc.thePlayer.posX, mc.thePlayer.posY, mc.thePlayer.posZ);
        try {
            for (String languageId : new String[] { "zh_CN", "en_US" }) {
                for (Language language : mc.getLanguageManager()
                    .getLanguages())
                    if (language.getLanguageCode()
                        .equals(languageId)) {
                            mc.getLanguageManager()
                                .setCurrentLanguage(language);
                            mc.getLanguageManager()
                                .onResourceManagerReload(mc.getResourceManager());
                        }
                mc.fontRenderer.setUnicodeFlag(
                    mc.getLanguageManager()
                        .isCurrentLocaleUnicode() || mc.gameSettings.forceUnicodeFont);
                tombstone.setMaidName("");
                byte[] blank = tombstoneRaster(mc, frame, renderer, tombstone);
                tombstone.setMaidName(languageId.equals("zh_CN") ? "博丽灵梦" : "Hakurei Reimu");
                byte[] actual = tombstoneRaster(mc, frame, renderer, tombstone);
                int changed = 0;
                for (int y = 185; y < 250; ++y) for (int x = 0; x < SIZE; ++x) {
                    int at = (y * SIZE + x) * 4;
                    if (channel(blank, at, 0) != channel(actual, at, 0)
                        || channel(blank, at, 1) != channel(actual, at, 1)
                        || channel(blank, at, 2) != channel(actual, at, 2)) ++changed;
                }
                require(changed > 40, "production tombstone label is visible above the model: " + languageId);
                image(mc, "tombstone-" + languageId + ".png", actual);
            }
        } finally {
            mc.getLanguageManager()
                .setCurrentLanguage(original);
            mc.getLanguageManager()
                .onResourceManagerReload(mc.getResourceManager());
            mc.fontRenderer.setUnicodeFlag(unicode);
            RenderManager.instance.playerViewX = viewX;
            RenderManager.instance.playerViewY = viewY;
        }
    }

    private byte[] tombstoneRaster(Minecraft mc, Framebuffer frame, RenderEntityTombstone renderer,
        EntityTombstone tombstone) {
        prepare(mc, frame);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-1.35, 1.35, -0.15, 2.55, -8, 8);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        RenderManager.instance.playerViewX = 0;
        // The identity FBO view looks toward -Z; native labels must face this camera to survive culling.
        RenderManager.instance.playerViewY = 180;
        renderer.doRender(tombstone, 0, 0, 0, 0, 0);
        return readPixels();
    }

    private byte[] readPixels() {
        GL11.glFinish();
        ByteBuffer pixels = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        byte[] bytes = new byte[pixels.capacity()];
        pixels.get(bytes);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "native framebuffer has no GL error");
        return bytes;
    }

    private static float[] environmentColor() {
        FloatBuffer buffer = BufferUtils.createFloatBuffer(4);
        GL11.glGetTexEnv(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_COLOR, buffer);
        float[] result = new float[4];
        buffer.get(result);
        return result;
    }

    private static int channel(byte[] pixels, int at, int component) {
        return pixels[at + component] & 255;
    }

    private static boolean isBlack(byte[] pixels, int at) {
        return channel(pixels, at, 0) <= 2 && channel(pixels, at, 1) <= 2 && channel(pixels, at, 2) <= 2;
    }

    private static boolean isCyan(byte[] pixels, int at) {
        return channel(pixels, at, 0) <= 2 && channel(pixels, at, 1) >= 250 && channel(pixels, at, 2) >= 250;
    }

    private static int cyanSample(byte[] pixels) {
        for (int y = 1; y < SIZE - 1; ++y) for (int x = 1; x < SIZE - 1; ++x) {
            boolean interior = true;
            for (int dy = -1; dy <= 1; ++dy)
                for (int dx = -1; dx <= 1; ++dx) interior &= isCyan(pixels, ((y + dy) * SIZE + x + dx) * 4);
            if (interior) return (y * SIZE + x) * 4;
        }
        return -1;
    }

    private static int interiorHole(byte[] pixels) {
        int minX = SIZE;
        int minY = SIZE;
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < SIZE; ++y) for (int x = 0; x < SIZE; ++x) if (isCyan(pixels, (y * SIZE + x) * 4)) {
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }
        for (int y = minY + 1; y < maxY; ++y) for (int x = minX + 1; x < maxX; ++x) {
            int at = (y * SIZE + x) * 4;
            if (!isBlack(pixels, at)) continue;
            boolean left = false;
            boolean right = false;
            boolean below = false;
            boolean above = false;
            for (int sx = minX; sx < x; ++sx) left |= isCyan(pixels, (y * SIZE + sx) * 4);
            for (int sx = x + 1; sx <= maxX; ++sx) right |= isCyan(pixels, (y * SIZE + sx) * 4);
            for (int sy = minY; sy < y; ++sy) below |= isCyan(pixels, (sy * SIZE + x) * 4);
            for (int sy = y + 1; sy <= maxY; ++sy) above |= isCyan(pixels, (sy * SIZE + x) * 4);
            if (left && right && below && above) return at;
        }
        return -1;
    }

    private static long painted(byte[] pixels) {
        long count = 0;
        for (int at = 0; at < pixels.length; at += 4) if (!isBlack(pixels, at)) ++count;
        return count;
    }

    private static boolean sameMask(byte[] left, byte[] right) {
        for (int at = 0; at < left.length; at += 4) if (isBlack(left, at) != isBlack(right, at)) return false;
        return true;
    }

    private static boolean keepsPainted(byte[] source, byte[] result) {
        // Real textures contain opaque black pixels, which correctly become red when hurt.
        for (int at = 0; at < source.length; at += 4) if (!isBlack(source, at) && isBlack(result, at)) return false;
        return true;
    }

    private static double brightness(byte[] pixels) {
        double result = 0;
        for (int at = 0; at < pixels.length; at += 4)
            result += channel(pixels, at, 0) + channel(pixels, at, 1) + channel(pixels, at, 2);
        return result;
    }

    private static double redness(byte[] pixels) {
        double sum = 0;
        long count = 0;
        for (int at = 0; at < pixels.length; at += 4) if (!isBlack(pixels, at)) {
            ++count;
            sum += channel(pixels, at, 0) - (channel(pixels, at, 1) + channel(pixels, at, 2)) / 2.0;
        }
        return sum / count;
    }

    private static ResourceLocation resource(String path) {
        return new ResourceLocation(TouhouLittleMaid.MOD_ID, path);
    }

    private static void image(Minecraft mc, String name, byte[] pixels) throws Exception {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; ++y) for (int x = 0; x < SIZE; ++x) {
            int at = (y * SIZE + x) * 4;
            image.setRGB(
                x,
                SIZE - 1 - y,
                0xff000000 | channel(pixels, at, 0) << 16 | channel(pixels, at, 1) << 8 | channel(pixels, at, 2));
        }
        Path file = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(name);
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++this.checks;
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                result + "\n",
                StandardCharsets.UTF_8);
        } catch (Exception failure) {
            throw new RuntimeException(failure);
        } finally {
            mc.shutdown();
        }
    }

    private static final class LocalVisibleFairy extends EntityFairy {

        private LocalVisibleFairy(World world) {
            super(world);
        }

        @Override
        public boolean isInvisibleToPlayer(EntityPlayer player) {
            return false;
        }
    }
}
