// MIT. Native framebuffer regression through the production renderer's Entity bridge.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

import com.github.tartaricacid.touhoulittlemaid.api.event.client.RenderMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderMaid;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_leash_render_smoke",
    name = "Maid leash render smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidLeashRenderSmoke {

    private static final int SIZE = 384;
    private int ticks;
    private int checks;
    private boolean done;
    private boolean cancelRender;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void rendering(RenderMaidEvent event) {
        if (this.cancelRender) event.setCanceled(true);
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
                "LeashRender-" + System.currentTimeMillis(),
                "Maid leash render regression",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, "native client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            verify(mc);
            System.out.println(
                "MAID_LEASH_RENDER_PASS checks=" + this.checks
                    + " productionBridge=true player=true knot=true interpolation=true invisibleBody=true cancel=true glState=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_LEASH_RENDER_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verify(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        require(MaidModelPacks.exists("geckolib:winefox"), "real bundled winefox model loaded");
        RenderManager.instance.cacheActiveRenderInfo(
            mc.theWorld,
            mc.getTextureManager(),
            mc.fontRenderer,
            mc.thePlayer,
            null,
            mc.gameSettings,
            0);
        EntityMaid maid = new EntityMaid(mc.theWorld);
        maid.setSkinId("geckolib:winefox");
        maid.onGround = true;
        maid.ticksExisted = 100;
        position(maid, 0, 0, 0);
        Render renderer = RenderManager.instance.getEntityRenderObject(maid);
        require(renderer instanceof RenderMaid, "entity registration selects production renderer");
        EntityOtherPlayerMP holder = new EntityOtherPlayerMP(
            mc.theWorld,
            new GameProfile(UUID.fromString("bfe9e0fc-4972-4443-9216-481507bb2274"), "LeashHolder"));
        position(holder, 3, 0, 0);
        EntityLeashKnot knot = new EntityLeashKnot(mc.theWorld, 3, 0, 0);
        position(knot, 3.5, 0.5, 0);
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        try {
            raster(mc, frame, renderer, maid, false, 0);
            Raster visible = raster(mc, frame, renderer, maid, false, 0);
            require(painted(visible.pixels) > 500, "actual bundled maid body renders through Entity bridge");
            maid.setLeashedToEntity(holder, false);
            require(maid.getLeashedToEntity() == holder, "native player leash state active");
            Raster player = raster(mc, frame, renderer, maid, false, 0);
            require(
                changedRight(visible.pixels, player.pixels) > 40,
                "player leash paints pixels beyond the maid body");
            sameState(visible.state, player.state, "player leash");
            image(mc, "visible-unbound.png", visible.pixels);
            image(mc, "visible-player-leash.png", player.pixels);

            maid.setInvisible(true);
            require(maid.isInvisibleToPlayer(mc.thePlayer), "native invisible body hook active");
            maid.clearLeashed(false, false);
            Raster empty = raster(mc, frame, renderer, maid, false, 0);
            require(painted(empty.pixels) == 0, "invisible unbound maid produces no colored geometry");
            for (boolean lighting : new boolean[] { false, true }) {
                maid.clearLeashed(false, false);
                Raster baseline = raster(mc, frame, renderer, maid, lighting, 0);
                maid.setLeashedToEntity(holder, false);
                Raster leashed = raster(mc, frame, renderer, maid, lighting, 0);
                require(painted(leashed.pixels) > 40, "invisible body keeps visible player leash lighting=" + lighting);
                sameState(baseline.state, leashed.state, "invisible player lighting=" + lighting);
                maid.setLeashedToEntity(knot, false);
                Raster tied = raster(mc, frame, renderer, maid, lighting, 0);
                require(painted(tied.pixels) > 40, "fence knot draws the native hanging-entity leash branch");
                require(!Arrays.equals(leashed.pixels, tied.pixels), "player and knot endpoints differ");
                sameState(baseline.state, tied.state, "knot lighting=" + lighting);
                if (!lighting) {
                    image(mc, "invisible-player-leash.png", leashed.pixels);
                    image(mc, "invisible-knot-leash.png", tied.pixels);
                }
            }
            maid.setLeashedToEntity(holder, false);
            holder.prevPosX = 2;
            holder.posX = 3;
            Raster before = raster(mc, frame, renderer, maid, false, 0);
            Raster interpolated = raster(mc, frame, renderer, maid, false, 0.5F);
            require(
                !Arrays.equals(before.pixels, interpolated.pixels),
                "partial tick interpolates moving leash holder");
            image(mc, "interpolated-player-leash.png", interpolated.pixels);
            this.cancelRender = true;
            try {
                require(
                    painted(raster(mc, frame, renderer, maid, false, 0).pixels) == 0,
                    "cancelled RenderMaidEvent suppresses the leash too");
            } finally {
                this.cancelRender = false;
            }
            maid.clearLeashed(false, false);
            require(
                painted(raster(mc, frame, renderer, maid, false, 0).pixels) == 0,
                "native unlink immediately removes the leash");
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

    private Raster raster(Minecraft mc, Framebuffer frame, Render renderer, EntityMaid maid, boolean lighting,
        float partialTicks) {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        frame.setFramebufferColor(0, 0, 0, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-1, 4, -1, 4, -10, 10);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        mc.entityRenderer.disableLightmap(0);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_CULL_FACE);
        if (lighting) GL11.glEnable(GL11.GL_LIGHTING);
        else GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glColor4f(0.13F, 0.24F, 0.35F, 0.46F);
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        // This invokes the same Entity overload as RenderManager's normal world rendering.
        renderer.doRender((Entity) maid, 0, 0, 0, 0, partialTicks);
        require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth, "modelview stack balanced");
        State state = new State(
            GL11.glIsEnabled(GL11.GL_TEXTURE_2D),
            GL11.glIsEnabled(GL11.GL_LIGHTING),
            GL11.glIsEnabled(GL11.GL_CULL_FACE),
            GL11.glIsEnabled(GL11.GL_BLEND),
            GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
            GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE),
            GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF),
            color());
        GL11.glFinish();
        ByteBuffer buffer = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        byte[] pixels = new byte[buffer.capacity()];
        buffer.get(pixels);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "production render has no GL error");
        return new Raster(pixels, state);
    }

    private void sameState(State expected, State actual, String context) {
        require(expected.texture == actual.texture, context + " texture enable state unchanged");
        require(expected.lighting == actual.lighting, context + " lighting enable state unchanged");
        require(expected.cull == actual.cull, context + " cull enable state unchanged");
        require(expected.blend == actual.blend, context + " blend enable state unchanged");
        require(expected.depthWrite == actual.depthWrite, context + " depth write unchanged");
        require(expected.activeTexture == actual.activeTexture, context + " active texture unchanged");
        require(expected.alphaReference == actual.alphaReference, context + " alpha threshold unchanged");
        require(Arrays.equals(expected.color, actual.color), context + " current color unchanged");
    }

    private static void position(Entity entity, double x, double y, double z) {
        entity.setPosition(x, y, z);
        entity.prevPosX = entity.lastTickPosX = x;
        entity.prevPosY = entity.lastTickPosY = y;
        entity.prevPosZ = entity.lastTickPosZ = z;
    }

    private static float[] color() {
        FloatBuffer buffer = BufferUtils.createFloatBuffer(4);
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, buffer);
        float[] result = new float[4];
        buffer.get(result);
        return result;
    }

    private static int painted(byte[] pixels) {
        int count = 0;
        for (int at = 0; at < pixels.length; at += 4)
            if ((pixels[at] & 255) > 2 || (pixels[at + 1] & 255) > 2 || (pixels[at + 2] & 255) > 2) ++count;
        return count;
    }

    private static int changedRight(byte[] left, byte[] right) {
        int count = 0;
        for (int y = 0; y < SIZE; ++y) for (int x = SIZE * 2 / 5; x < SIZE; ++x) {
            int at = (y * SIZE + x) * 4;
            if (left[at] != right[at] || left[at + 1] != right[at + 1] || left[at + 2] != right[at + 2]) ++count;
        }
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

    private record Raster(byte[] pixels, State state) {}

    private record State(boolean texture, boolean lighting, boolean cull, boolean blend, boolean depthWrite,
        int activeTexture, float alphaReference, float[] color) {}
}
