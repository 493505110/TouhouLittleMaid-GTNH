// MIT. Native model matrices and framebuffer regression through the registered production Entity renderer.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelEntry;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_rotation_smoke",
    name = "Maid base rotation smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidRotationSmoke {

    private static final int SIZE = 384;
    private int ticks;
    private int checks;
    private boolean done;
    private EntityMaid probeMaid;
    private float[] capturedMatrix;
    private int captures;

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
                "MaidRotation-" + System.currentTimeMillis(),
                "Maid base rotation regression",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, "native client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            verify(mc);
            System.out.println(
                "MAID_ROTATION_PASS checks=" + this.checks
                    + " models=legacy/gecko productionBridge=true death=initial/partial/full"
                    + " names=Dinnerbone/formattedGrumm/deathPriority/caseSensitive matricesRestored=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_ROTATION_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verify(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native FBO supported");
        RenderManager.instance.cacheActiveRenderInfo(
            mc.theWorld,
            mc.getTextureManager(),
            mc.fontRenderer,
            mc.thePlayer,
            null,
            mc.gameSettings,
            0);
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        try {
            for (String id : new String[] { "geckolib:winefox", "touhou_little_maid:hakurei_reimu" }) {
                require(MaidModelPacks.exists(id), "actual bundled model loaded " + id);
                MaidModelEntry entry = MaidModelPacks.get(id);
                require(entry.legacyModel() == id.startsWith("touhou_little_maid:"), "distinct model pipelines " + id);
                EntityMaid maid = new EntityMaid(mc.theWorld);
                maid.setSkinId(id);
                maid.onGround = true;
                maid.ticksExisted = 100;
                maid.prevRotationYaw = maid.rotationYaw = 0;
                Render renderer = RenderManager.instance.getEntityRenderObject(maid);
                require(renderer instanceof RenderMaid, "registration selects production renderer " + id);
                this.probeMaid = maid;
                ((RenderMaid) renderer).addLayer((rendered, partialTicks) -> {
                    if (rendered == maid && rendered == this.probeMaid) {
                        this.capturedMatrix = matrix();
                        ++this.captures;
                    }
                });
                this.captures = 0;
                this.capturedMatrix = null;
                byte[] alive = raster(mc, frame, renderer, maid, 0);
                checkMatrix(expected(entry, 180, 0, 0), id + " standing");
                require(painted(alive) > 500, "bundled body paints native framebuffer " + id);

                maid.deathTime = 1;
                raster(mc, frame, renderer, maid, 0);
                checkMatrix(expected(entry, 180, 0, 0), id + " first death tick starts upright");
                maid.deathTime = 6;
                raster(mc, frame, renderer, maid, 0);
                checkMatrix(expected(entry, 180, 56.920998F, 0), id + " early death roll");
                raster(mc, frame, renderer, maid, 0.5F);
                checkMatrix(expected(entry, 180, 59.699246F, 0), id + " death partial tick");
                maid.deathTime = 19;
                byte[] dead = raster(mc, frame, renderer, maid, 0.5F);
                checkMatrix(expected(entry, 180, 90, 0), id + " death roll caps at 90 degrees");
                require(painted(dead) > 500 && !Arrays.equals(alive, dead), "death body draws a different pose " + id);

                maid.deathTime = 0;
                maid.setCustomNameTag("Dinnerbone");
                byte[] upsideDown = raster(mc, frame, renderer, maid, 0);
                checkMatrix(expected(entry, 180, 180, maid.height + 0.1F), id + " Dinnerbone translation and roll");
                require(
                    painted(upsideDown) > 500 && !Arrays.equals(alive, upsideDown),
                    "named body draws upside down " + id);
                maid.setCustomNameTag("\u00a7aGrumm");
                raster(mc, frame, renderer, maid, 0);
                checkMatrix(expected(entry, 180, 180, maid.height + 0.1F), id + " name formatting is ignored");
                maid.deathTime = 19;
                raster(mc, frame, renderer, maid, 0);
                checkMatrix(expected(entry, 180, 90, 0), id + " death takes priority over name inversion");
                maid.deathTime = 0;
                maid.setCustomNameTag("dinnerbone");
                raster(mc, frame, renderer, maid, 0);
                checkMatrix(expected(entry, 180, 0, 0), id + " ordinary names remain upright");

                maid.setCustomNameTag("");
                maid.prevRotationYaw = 170;
                maid.rotationYaw = -170;
                raster(mc, frame, renderer, maid, 0.5F);
                checkMatrix(expected(entry, 0, 0, 0), id + " body yaw wraps and interpolates once");
                String prefix = entry.legacyModel() ? "legacy-" : "gecko-";
                image(mc, prefix + "alive.png", alive);
                image(mc, prefix + "death.png", dead);
                image(mc, prefix + "upside-down.png", upsideDown);
                System.out.println("MAID_ROTATION_MODEL_PASS id=" + id + " captures=" + this.captures);
                this.probeMaid = null;
            }
        } finally {
            this.probeMaid = null;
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

    private static float[] expected(MaidModelEntry entry, float yaw, float roll, float lift) {
        return new Matrix4f().rotateY((float) Math.toRadians(yaw))
            .translate(0, lift, 0)
            .rotateZ((float) Math.toRadians(roll))
            .scale(entry.entityScale())
            .get(new float[16]);
    }

    private void checkMatrix(float[] expected, String context) {
        require(this.capturedMatrix != null, "extension layer observes production model matrix " + context);
        for (int at = 0; at < 16; ++at) require(
            Math.abs(expected[at] - this.capturedMatrix[at]) < 0.0001F,
            context + " matrix[" + at + "] expected=" + expected[at] + " actual=" + this.capturedMatrix[at]);
    }

    private byte[] raster(Minecraft mc, Framebuffer frame, Render renderer, EntityMaid maid, float partialTicks) {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        frame.setFramebufferColor(0, 0, 0, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-3, 3, -1, 5, -10, 10);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        mc.entityRenderer.disableLightmap(0);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        int previousCaptures = this.captures;
        this.capturedMatrix = null;
        // Same Entity overload used by normal world rendering, including the production bridge.
        renderer.doRender((Entity) maid, 0, 0, 0, 0, partialTicks);
        require(this.captures == previousCaptures + 1, "one production model pass reaches the matrix probe");
        require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth, "production matrix stack balances");
        float[] restored = matrix();
        for (int at = 0; at < 16; ++at)
            require(Math.abs(restored[at] - (at % 5 == 0 ? 1 : 0)) < 0.00001F, "caller model matrix restored " + at);
        GL11.glFinish();
        ByteBuffer pixels = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        byte[] result = new byte[pixels.capacity()];
        pixels.get(result);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "native render has no GL error");
        return result;
    }

    private static float[] matrix() {
        FloatBuffer buffer = BufferUtils.createFloatBuffer(16);
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, buffer);
        float[] values = new float[16];
        buffer.get(values);
        return values;
    }

    private static int painted(byte[] pixels) {
        int count = 0;
        for (int at = 0; at < pixels.length; at += 4)
            if ((pixels[at] & 255) > 2 || (pixels[at + 1] & 255) > 2 || (pixels[at + 2] & 255) > 2) ++count;
        return count;
    }

    private static void image(Minecraft mc, String name, byte[] pixels) throws Exception {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; ++y) for (int x = 0; x < SIZE; ++x) {
            int at = (y * SIZE + x) * 4;
            image.setRGB(
                x,
                SIZE - 1 - y,
                0xff000000 | (pixels[at] & 255) << 16 | (pixels[at + 1] & 255) << 8 | pixels[at + 2] & 255);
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
}
