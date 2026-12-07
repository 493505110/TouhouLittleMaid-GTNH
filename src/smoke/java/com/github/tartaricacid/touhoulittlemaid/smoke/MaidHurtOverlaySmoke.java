// MIT. Native framebuffer regression for the production maid hurt/death overlay.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_hurt_overlay_smoke",
    name = "Maid hurt overlay smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidHurtOverlaySmoke {

    private static final int SIZE = 256;
    private static final String MODEL = "hurt_overlay_smoke:maid";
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
                "HurtOverlay-" + System.currentTimeMillis(),
                "Hurt overlay regression",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, "native client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            writeFixture();
            mc.refreshResources();
            verify(mc);
            System.out.println(
                "MAID_HURT_OVERLAY_PASS checks=" + this.checks
                    + " hurt/death/recovery=true transparentHoles=true localInvisibleAlpha=true hiddenEquipment=true backpack=true glState=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_HURT_OVERLAY_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verify(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        require(MaidModelPacks.exists(MODEL), "production loader loaded alpha-cutout fixture");
        RenderManager.instance.cacheActiveRenderInfo(
            mc.theWorld,
            mc.getTextureManager(),
            mc.fontRenderer,
            mc.thePlayer,
            null,
            mc.gameSettings,
            0);
        RenderMaid renderer = new RenderMaid();
        renderer.setRenderManager(RenderManager.instance);
        Method draw = RenderMaid.class.getDeclaredMethod(
            "renderAppearance",
            EntityMaid.class,
            double.class,
            double.class,
            double.class,
            float.class,
            boolean.class);
        draw.setAccessible(true);
        EntityMaid maid = new EntityMaid(mc.theWorld);
        maid.setSkinId(MODEL);
        maid.onGround = true;
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        try {
            byte[] normal = raster(mc, frame, renderer, draw, maid);
            require(painted(normal) > 1000, "normal fixture contains textured geometry");
            maid.hurtTime = 10;
            byte[] hurt = raster(mc, frame, renderer, draw, maid);
            int sample = (90 * SIZE + 90) * 4;
            require(
                channel(normal, sample, 0) <= 2 && channel(normal, sample, 1) >= 250
                    && channel(normal, sample, 2) >= 250,
                "normal source texture is cyan");
            require(
                channel(hurt, sample, 0) > 50 && channel(hurt, sample, 1) < 210 && channel(hurt, sample, 2) < 210,
                "hurt overlay adds red and reduces cyan in actual framebuffer");
            require(sameMask(normal, hurt), "hurt overlay preserves texture alpha holes and silhouette");
            int center = (SIZE / 2 * SIZE + SIZE / 2) * 4;
            require(isBlack(hurt, center), "transparent center remains a hole when hurt");
            maid.hurtTime = 0;
            maid.deathTime = 1;
            byte[] death = raster(mc, frame, renderer, draw, maid);
            require(Arrays.equals(hurt, death), "death uses the same red overlay as hurt");
            maid.deathTime = 0;
            require(
                Arrays.equals(normal, raster(mc, frame, renderer, draw, maid)),
                "cleared hurt/death restores exact original pixels");
            image(mc, "normal.png", normal);
            image(mc, "hurt.png", hurt);
            image(mc, "death.png", death);

            EntityMaid local = new LocalVisibleMaid(mc.theWorld);
            local.setSkinId(MODEL);
            local.setInvisible(true);
            local.onGround = true;
            local.hurtTime = 10;
            require(!local.isInvisibleToPlayer(mc.thePlayer), "local invisibility hook active");
            byte[] translucent = raster(mc, frame, renderer, draw, local);
            require(
                channel(translucent, sample, 0) > 5 && channel(translucent, sample, 0) < 20,
                "hurt red preserves local-visible invisible body's 0.15 alpha");
            require(
                channel(translucent, sample, 1) > 20 && channel(translucent, sample, 1) < 35,
                "local-visible invisible source color remains translucent");
            require(isBlack(translucent, center), "invisible hurt body preserves transparent texture hole");
            image(mc, "local-invisible-hurt.png", translucent);

            maid.setInvisible(true);
            maid.hurtTime = 10;
            require(painted(raster(mc, frame, renderer, draw, maid)) == 0, "fully invisible hurt body stays hidden");
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
            byte[] hurtEquipment = raster(mc, frame, renderer, draw, maid);
            maid.hurtTime = 0;
            byte[] equipment = raster(mc, frame, renderer, draw, maid);
            require(painted(equipment) > 10, "production renderer draws held equipment on hidden body");
            require(Arrays.equals(hurtEquipment, equipment), "hurt body does not tint separately drawn held equipment");

            EntityMaid backpack = new EntityMaid(mc.theWorld);
            backpack.setSkinId("hurt_overlay_smoke:backpack");
            backpack.setMaidBackpackId("small_backpack");
            backpack.setShowBackpack(true);
            byte[] normalBackpack = raster(mc, frame, renderer, draw, backpack);
            require(painted(normalBackpack) > 100, "production small backpack renders on isolated locator");
            backpack.hurtTime = 10;
            byte[] hurtBackpack = raster(mc, frame, renderer, draw, backpack);
            require(sameMask(normalBackpack, hurtBackpack), "hurt backpack preserves geometry and texture alpha");
            require(
                redness(hurtBackpack) > redness(normalBackpack) + 20,
                "functional backpack also receives red overlay");
            backpack.hurtTime = 0;
            backpack.deathTime = 1;
            require(
                Arrays.equals(hurtBackpack, raster(mc, frame, renderer, draw, backpack)),
                "backpack death and hurt overlays agree");
            image(mc, "backpack-normal.png", normalBackpack);
            image(mc, "backpack-hurt.png", hurtBackpack);
        } finally {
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

    private byte[] raster(Minecraft mc, Framebuffer frame, RenderMaid renderer, Method draw, EntityMaid maid)
        throws Exception {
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
        int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        int matrixDepth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        float[] colorBefore = environmentColor();
        require(
            (Boolean) draw.invoke(renderer, maid, 0.0, 0.0, 0.0, 0.0F, true),
            "production renderer accepted fixture");
        require(GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) == activeTexture, "active texture restored");
        require(
            GL11.glGetTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE) == GL11.GL_MODULATE,
            "texture environment mode restored");
        require(Arrays.equals(colorBefore, environmentColor()), "texture environment constant restored");
        require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == matrixDepth, "modelview matrix stack balanced");
        require(
            !GL11.glIsEnabled(GL11.GL_BLEND) && GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
            "blending and depth-write state restored");
        GL11.glFinish();
        ByteBuffer pixels = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        byte[] bytes = new byte[pixels.capacity()];
        pixels.get(bytes);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "native raster has no GL error");
        return bytes;
    }

    private static float[] environmentColor() {
        FloatBuffer value = BufferUtils.createFloatBuffer(4);
        GL11.glGetTexEnv(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_COLOR, value);
        float[] result = new float[4];
        value.get(result);
        return result;
    }

    private static int channel(byte[] pixels, int at, int component) {
        return pixels[at + component] & 255;
    }

    private static boolean isBlack(byte[] pixels, int at) {
        return channel(pixels, at, 0) <= 2 && channel(pixels, at, 1) <= 2 && channel(pixels, at, 2) <= 2;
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

    private static double redness(byte[] pixels) {
        long count = 0;
        double sum = 0;
        for (int at = 0; at < pixels.length; at += 4) {
            if (isBlack(pixels, at)) continue;
            ++count;
            sum += channel(pixels, at, 0) - (channel(pixels, at, 1) + channel(pixels, at, 2)) / 2.0;
        }
        return sum / count;
    }

    private static void image(Minecraft mc, String name, byte[] pixels) throws Exception {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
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

    private static void writeFixture() throws Exception {
        Path root = MaidModelPacks.packDirectory()
            .resolve("hurt-overlay-smoke/assets/hurt_overlay_smoke");
        Files.createDirectories(root.resolve("models/entity"));
        Files.createDirectories(root.resolve("textures/entity"));
        Files.createDirectories(root.resolve("animations"));
        Files.writeString(root.resolve("maid_model.json"), """
            {"pack_name":"Hurt overlay fixture","model_list":[{"model_id":"hurt_overlay_smoke:maid","is_gecko":true,
            "animation":["hurt_overlay_smoke:animations/shape.json"],"render_entity_scale":1,"show_backpack":false},
            {"model_id":"hurt_overlay_smoke:backpack","is_gecko":true,
            "animation":["hurt_overlay_smoke:animations/shape.json"],"render_entity_scale":1,"show_backpack":true}]}
            """);
        Files.writeString(root.resolve("models/entity/maid.json"), """
            {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.hurt_overlay",
            "texture_width":16,"texture_height":16},"bones":[{"name":"SmokeBody","pivot":[0,0,0],"cubes":[{
            "origin":[-8,0,0],"size":[16,16,0.1],"uv":{"south":{"uv":[0,0],"uv_size":[16,16]}}}]},
            {"name":"RightHandLocator","pivot":[12,8,0]}]}]}
            """);
        Files.writeString(root.resolve("models/entity/backpack.json"), """
            {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.hurt_backpack",
            "texture_width":16,"texture_height":16},"bones":[{"name":"BackpackLocator","pivot":[0,0,0]}]}]}
            """);
        Files.writeString(root.resolve("animations/shape.json"), """
            {"format_version":"1.8.0","animations":{"idle":{"loop":true,"bones":{}},
            "hold_mainhand:empty":{"loop":true,"bones":{}},"hold_offhand:empty":{"loop":true,"bones":{}}}}
            """);
        BufferedImage texture = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
            texture.setRGB(x, y, x >= 6 && x < 10 && y >= 6 && y < 10 ? 0x0000ffff : 0xff00ffff);
        ImageIO.write(
            texture,
            "png",
            root.resolve("textures/entity/maid.png")
                .toFile());
        ImageIO.write(
            texture,
            "png",
            root.resolve("textures/entity/backpack.png")
                .toFile());
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++this.checks;
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
            mc.loadWorld(null);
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

    private static final class LocalVisibleMaid extends EntityMaid {

        private LocalVisibleMaid(World world) {
            super(world);
        }

        @Override
        public boolean isInvisibleToPlayer(EntityPlayer player) {
            return false;
        }
    }
}
