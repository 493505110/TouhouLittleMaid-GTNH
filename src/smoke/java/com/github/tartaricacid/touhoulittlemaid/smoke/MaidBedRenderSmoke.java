// MIT. Real packaged bed textures, registered TESR, and native RenderGlobal frustum filtering.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.culling.Frustrum;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.EmptyChunk;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.util.ForgeDirection;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

import com.github.tartaricacid.touhoulittlemaid.block.BlockMaidBed;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityAltarRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityMaidBedRenderer;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntitySit;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityAltar;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityBookshelf;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityComputer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityKeyboard;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityPicnicMat;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityStatue;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_bed_render_smoke",
    name = "Maid bed render smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBedRenderSmoke {

    private static final int SIZE = 384;
    private static final int Y = 80;
    private static final String MODE = System.getProperty("tlm.bed.render.mode", "all");
    private static final String[] COLORS = { "white", "black", "yellow", "blue", "green", "purple", "pink" };
    private static final int[] COLOR_IDS = { 0, 15, 4, 11, 13, 10, 6 };
    private static final int[] DX = { 0, 0, -1, 1 };
    private static final int[] DZ = { -1, 1, 0, 0 };
    private int ticks;
    private int checks;
    private int appearances;
    private int edgeCases;
    private int worldRenderFrames;
    private int bedX;
    private int bedZ;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void rendered(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (!this.done && event.phase == TickEvent.Phase.END && mc.theWorld != null && mc.thePlayer != null)
            ++this.worldRenderFrames;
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
                "BedRender-" + System.currentTimeMillis(),
                "Maid bed render regression",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, "native client bootstrap timeout");
            if (mc.theWorld == null || mc.thePlayer == null) return;
            int chunkX = MathHelper.floor_double(mc.thePlayer.posX) >> 4;
            int chunkZ = MathHelper.floor_double(mc.thePlayer.posZ) >> 4;
            Chunk chunk = mc.theWorld.getChunkFromChunkCoords(chunkX, chunkZ);
            // Client chunkExists/blockExists also accept the EmptyChunk placeholder, whose writes are discarded.
            if (chunk instanceof EmptyChunk || !chunk.isChunkLoaded) return;
            // RenderGlobal enables the real lightmap. Let normal world frames initialize it before FBO assertions.
            if (this.worldRenderFrames < 20) return;
            this.bedX = (chunkX << 4) + 8;
            this.bedZ = (chunkZ << 4) + 8;
            System.out.println(
                "MAID_BED_RENDER_CLIENT_CHUNK_READY x=" + chunkX
                    + " z="
                    + chunkZ
                    + " head="
                    + this.bedX
                    + ","
                    + Y
                    + ","
                    + this.bedZ
                    + " worldRenderFrames="
                    + this.worldRenderFrames);
            verify(mc);
            System.out.println(
                "MAID_BED_RENDER_PASS mode=" + MODE
                    + " checks="
                    + this.checks
                    + " appearances="
                    + this.appearances
                    + " nativeFrustumCases="
                    + this.edgeCases
                    + " blueBackgroundContribution=true incomingBlendIndependent=true depthOcclusion=true glState=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_BED_RENDER_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verifyAltarPose() throws Exception {
        var translate = TileEntityAltarRenderer.class.getDeclaredMethod("translatePose", int.class);
        translate.setAccessible(true);
        var renderer = new TileEntityAltarRenderer();
        int mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        try {
            for (ForgeDirection facing : List
                .of(ForgeDirection.NORTH, ForgeDirection.SOUTH, ForgeDirection.WEST, ForgeDirection.EAST)) {
                GL11.glLoadIdentity();
                translate.invoke(renderer, facing.ordinal());
                FloatBuffer matrix = BufferUtils.createFloatBuffer(16);
                GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, matrix);
                // The model center projects onto the same point for every altar orientation.
                float x = matrix.get(12) + 0.5F * matrix.get(0) - 3.5F * matrix.get(8);
                float z = matrix.get(14) + 0.5F * matrix.get(2) - 3.5F * matrix.get(10);
                require(
                    Math.abs(x - 0.5F) < 0.001F && Math.abs(z - 0.5F) < 0.001F && matrix.get(13) == -1.5F,
                    "altar rotation " + facing);
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glMatrixMode(mode);
        }
    }

    private void verify(Minecraft mc) throws Exception {
        verifyAltarPose();
        require("all".equals(MODE) || "appearance".equals(MODE), "supported bed render mode: " + MODE);
        boolean angelica = Loader.isModLoaded("angelica");
        System.out.println(
            "MAID_BED_RENDER_MODE mode=" + MODE
                + " nativeFrustum="
                + "all".equals(MODE)
                + " angelica="
                + angelica
                + " renderGlobal="
                + mc.renderGlobal.getClass()
                    .getName());
        require(
            !"all".equals(MODE) || !angelica,
            "all mode requires -PwithAngelica=false for the native RenderGlobal tile list; use appearance for Angelica");
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        int mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        int oldFramebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int oldDrawBuffer = GL11.glGetInteger(GL11.GL_DRAW_BUFFER);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        List<TileEntity> oldTiles = mc.renderGlobal.tileEntities;
        EntityLivingBase oldView = mc.renderViewEntity;
        int oldPass = MinecraftForgeClient.getRenderPass();
        EntityOtherPlayerMP camera = new EntityOtherPlayerMP(
            mc.theWorld,
            new GameProfile(UUID.fromString("4ad95023-05e1-4c84-a498-7f3856d361eb"), "BedCamera"));
        camera.setPosition(this.bedX, Y, this.bedZ);
        camera.prevPosX = camera.lastTickPosX = this.bedX;
        camera.prevPosY = camera.lastTickPosY = Y;
        camera.prevPosZ = camera.lastTickPosZ = this.bedZ;
        try {
            mc.renderViewEntity = camera;
            TileEntityRendererDispatcher.instance
                .cacheActiveRenderInfo(mc.theWorld, mc.getTextureManager(), mc.fontRenderer, camera, 0);
            RenderManager.instance.cacheActiveRenderInfo(
                mc.theWorld,
                mc.getTextureManager(),
                mc.fontRenderer,
                camera,
                null,
                mc.gameSettings,
                0);
            ForgeHooksClient.setRenderPass(0);
            for (int color = 0; color < COLORS.length; ++color) {
                require(
                    StaticGeoModelLoader.get("maid_bed/" + COLORS[color]) != null,
                    "packaged " + COLORS[color] + " model loads");
                for (int facing = 0; facing < 4; ++facing) {
                    TileEntityMaidBed bed = place(mc, COLOR_IDS[color], facing);
                    TileEntitySpecialRenderer renderer = TileEntityRendererDispatcher.instance.getSpecialRenderer(bed);
                    require(
                        renderer instanceof TileEntityMaidBedRenderer,
                        "normal registration selects the production bed renderer");
                    byte[] black = raster(mc, frame, bed, false, false, false);
                    byte[] white = raster(mc, frame, bed, true, false, false);
                    require(painted(black) > 200, COLORS[color] + " facing=" + facing + " renders real geometry");
                    int translucent = translucentPixels(black, white);
                    require(
                        COLOR_IDS[color] == 11 ? translucent > 8 : translucent == 0,
                        COLORS[color] + " facing="
                            + facing
                            + " expected background contribution, pixels="
                            + translucent);
                    byte[] wrongBlend = raster(mc, frame, bed, false, true, false);
                    require(
                        Arrays.equals(black, wrongBlend),
                        COLORS[color] + " facing=" + facing + " independent of incoming additive blend");
                    if (COLOR_IDS[color] == 11 && facing == 0) {
                        image(mc, "blue-black-background.png", black);
                        image(mc, "blue-white-background.png", white);
                        byte[] occluded = raster(mc, frame, bed, false, false, true);
                        require(
                            magentaLeft(occluded) == SIZE / 2 * SIZE,
                            "foreground opaque quad occludes the entire left half");
                        require(paintedRight(occluded) > 50, "unoccluded right half still contains the actual bed");
                        image(mc, "blue-foreground-occlusion.png", occluded);
                    }
                    if (COLOR_IDS[color] == 6 && facing == 0) image(mc, "pink-cutout.png", black);
                    if ("all".equals(MODE)) edge(mc, frame, bed, facing, camera, COLOR_IDS[color] == 11 && facing < 2);
                    if (COLOR_IDS[color] == 6) {
                        sleep(mc, frame, bed, facing, "geckolib:winefox");
                        sleep(mc, frame, bed, facing, "touhou_little_maid:hakurei_reimu");
                    }
                    ++this.appearances;
                }
            }
            require(
                this.appearances == 28 && this.edgeCases == ("all".equals(MODE) ? 28 : 0),
                "seven colors and four facings complete in mode=" + MODE);
        } finally {
            mc.renderGlobal.tileEntities = oldTiles;
            mc.renderViewEntity = oldView;
            ForgeHooksClient.setRenderPass(oldPass);
            clearBed(mc);
            frame.deleteFramebuffer();
            // glPopAttrib restores draw/read buffers, but not the FBO they belong to.
            // At client tick end GL_BACK belongs to the window, not Minecraft's color attachment.
            OpenGlHelper.func_153171_g(OpenGlHelper.field_153198_e, oldFramebuffer);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(mode);
            GL11.glPopAttrib();
        }
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "no GL error restoring bed test attributes");
        require(GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING) == oldFramebuffer, "original framebuffer restored");
        require(GL11.glGetInteger(GL11.GL_DRAW_BUFFER) == oldDrawBuffer, "original draw buffer restored");
    }

    private TileEntityMaidBed place(Minecraft mc, int color, int facing) {
        clearBed(mc);
        // Flags 2 avoid intermediate neighbor validation while constructing the real paired blocks.
        int footX = this.bedX - DX[facing];
        int footZ = this.bedZ - DZ[facing];
        require(mc.theWorld.setBlock(footX, Y, footZ, ModBlocks.MAID_BED, facing, 2), "foot placement reports success");
        require(
            mc.theWorld.setBlock(this.bedX, Y, this.bedZ, ModBlocks.MAID_BED, facing | 8, 2),
            "head placement reports success");
        require(
            mc.theWorld.getBlock(footX, Y, footZ) == ModBlocks.MAID_BED
                && mc.theWorld.getBlockMetadata(footX, Y, footZ) == facing,
            "foot survives in the received client chunk");
        require(
            mc.theWorld.getBlock(this.bedX, Y, this.bedZ) == ModBlocks.MAID_BED
                && mc.theWorld.getBlockMetadata(this.bedX, Y, this.bedZ) == (facing | 8),
            "head survives with native tile metadata");
        TileEntity tile = mc.theWorld.getTileEntity(this.bedX, Y, this.bedZ);
        require(tile instanceof TileEntityMaidBed, "native world placement creates the registered head tile");
        TileEntityMaidBed bed = (TileEntityMaidBed) tile;
        bed.setColor(color);
        require(bed.getBlockMetadata() == (facing | 8) && bed.getColor() == color, "actual color and facing active");
        return bed;
    }

    // Derive the camera from block coordinates independently of the sleeping and bed renderers.
    private static float viewYaw(int facing) {
        return (float) Math.toDegrees(Math.atan2(-DX[facing], DZ[facing]));
    }

    private void sleep(Minecraft mc, Framebuffer frame, TileEntityMaidBed bed, int facing, String skin)
        throws Exception {
        EntitySit seat = new EntitySit(
            mc.theWorld,
            bedX + 0.5,
            Y + 0.82,
            bedZ + 0.5,
            EntitySit.MAID_BED,
            bedX,
            Y,
            bedZ);
        seat.rotationYaw = BlockMaidBed.sleepYaw(facing);
        EntityMaid maid = new EntityMaid(mc.theWorld);
        maid.setSkinId(skin);
        maid.mountEntity(seat);
        seat.updateRiderPosition();
        require(maid.isSleeping() && skin.equals(maid.getModelId()), "mounted sleeper " + skin);
        // Advance through the transition so the captured frame includes the model's sleep clip.
        var renderer = RenderManager.instance.getEntityRenderObject(maid);
        for (maid.ticksExisted = 100; maid.ticksExisted < 120; ++maid.ticksExisted) {
            renderer.doRender(maid, 0, maid.posY - Y, 0, 0, 0);
        }
        begin(mc, frame, false);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-0.8, 1.8, facing == 0 ? -1.3 : -0.6, facing == 0 ? 1.3 : 2, -10, 10);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        GL11.glRotatef(facing == 0 ? 85 : 25, 1, 0, 0);
        GL11.glRotatef(viewYaw(facing) - 90, 0, 1, 0);
        TileEntityRendererDispatcher.instance.renderTileEntityAt(bed, -0.5, 0, -0.5, 0);
        byte[] empty = pixels();
        renderer.doRender(maid, 0, maid.posY - Y, 0, 0, 0);
        byte[] occupied = pixels();
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "no GL errors rendering " + skin);
        image(mc, "sleep-" + skin.split(":")[1] + "-" + facing + ".png", occupied);
        // In this view the pillow is on the left. A seated maid leaves the foot half empty.
        int head = 0;
        int foot = 0;
        for (int at = 0; at < occupied.length; at += 4) {
            if (empty[at] == occupied[at] && empty[at + 1] == occupied[at + 1] && empty[at + 2] == occupied[at + 2])
                continue;
            int x = at / 4 % SIZE;
            if (x < SIZE * 2 / 5) ++head;
            if (x > SIZE * 3 / 5) ++foot;
        }
        require(head > 500 && foot > 500, skin + " sleeping facing=" + facing + " head=" + head + " foot=" + foot);
    }

    private void clearBed(Minecraft mc) {
        for (int dx = -1; dx <= 1; ++dx) for (int dz = -1; dz <= 1; ++dz)
            if (mc.theWorld.getBlock(this.bedX + dx, Y, this.bedZ + dz) == ModBlocks.MAID_BED)
                mc.theWorld.setBlock(this.bedX + dx, Y, this.bedZ + dz, Blocks.air, 0, 2);
    }

    private byte[] raster(Minecraft mc, Framebuffer frame, TileEntityMaidBed bed, boolean white, boolean additive,
        boolean occluder) {
        begin(mc, frame, white);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-2.5, 3.5, -2, 3, -10, 10);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        if (occluder) {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glColor4f(1, 0, 1, 1);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex3d(-2.5, -2, 8);
            GL11.glVertex3d(0.5, -2, 8);
            GL11.glVertex3d(0.5, 3, 8);
            GL11.glVertex3d(-2.5, 3, 8);
            GL11.glEnd();
        }
        GL11.glRotatef(20, 1, 0, 0);
        GL11.glRotatef(-35, 0, 1, 0);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        mc.getTextureManager()
            .bindTexture(new ResourceLocation("textures/gui/icons.png"));
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        if (additive) {
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE);
            GL11.glEnable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
        } else {
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_DST_COLOR, GL11.GL_ZERO);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
        }
        GL11.glAlphaFunc(GL11.GL_GEQUAL, 0.33F);
        GL11.glColor4f(0.13F, 0.24F, 0.35F, 0.46F);
        State before = state();
        TileEntityRendererDispatcher.instance.renderTileEntityAt(bed, 0, 0, 0, 0);
        sameState(before, state());
        return pixels();
    }

    private void edge(Minecraft mc, Framebuffer frame, TileEntityMaidBed bed, int facing, EntityLivingBase camera,
        boolean screenshot) throws Exception {
        edgeView(mc, frame, facing);
        TileEntityRendererDispatcher.instance.renderTileEntityAt(bed, 0, 0, 0, 0);
        byte[] direct = pixels();
        if (painted(direct) <= 20) image(mc, "failed-edge-direct-" + bed.getColor() + "-" + facing + ".png", direct);
        require(painted(direct) > 20, "edge projection independently shows actual bed geometry facing=" + facing);
        mc.renderGlobal.tileEntities = new ArrayList<>();
        byte[] empty = null;
        Frustrum frustum = null;
        // Also drains the native two-frame startup guard before the recorded baseline.
        for (int warm = 0; warm < 3; ++warm) {
            frustum = edgeView(mc, frame, facing);
            mc.renderGlobal.renderEntities(camera, frustum, 0);
            empty = pixels();
        }
        AxisAlignedBB collision = ModBlocks.MAID_BED
            .getCollisionBoundingBoxFromPool(mc.theWorld, this.bedX, Y, this.bedZ);
        require(
            !frustum.isBoundingBoxInFrustum(collision),
            "native frustum rejects the old head-only collision box facing=" + facing);
        require(
            frustum.isBoundingBoxInFrustum(bed.getRenderBoundingBox()),
            "production render box survives the native edge frustum");
        TileEntityPicnicMat mat = new TileEntityPicnicMat();
        mat.setCenterPos(bedX, Y, bedZ);
        for (TileEntity tile : List.of(
            new TileEntityAltar(),
            new TileEntityStatue(),
            mat,
            new TileEntityComputer(),
            new TileEntityKeyboard(),
            new TileEntityBookshelf())) {
            tile.xCoord = bedX;
            tile.yCoord = Y;
            tile.zCoord = bedZ;
            require(
                frustum.isBoundingBoxInFrustum(tile.getRenderBoundingBox()),
                "edge " + tile.getClass()
                    .getSimpleName());
        }
        edgeView(mc, frame, facing);
        mc.entityRenderer.enableLightmap(0);
        TileEntityRendererDispatcher.instance.renderTileEntity(bed, 0);
        mc.entityRenderer.disableLightmap(0);
        byte[] lit = pixels();
        int brightness = mc.theWorld.getLightBrightnessForSkyBlocks(this.bedX, Y, this.bedZ, 0);
        System.out.println(
            "MAID_BED_RENDER_EDGE color=" + bed.getColor()
                + " facing="
                + facing
                + " direct="
                + painted(direct)
                + " lit="
                + painted(lit)
                + " light="
                + brightness
                + " camera="
                + TileEntityRendererDispatcher.staticPlayerX
                + ","
                + TileEntityRendererDispatcher.staticPlayerY
                + ","
                + TileEntityRendererDispatcher.staticPlayerZ
                + " pass="
                + MinecraftForgeClient.getRenderPass());
        if (painted(lit) <= 20) image(mc, "failed-edge-lightmap-" + bed.getColor() + "-" + facing + ".png", lit);
        require(painted(lit) > 20, "native dispatcher and real initialized lightmap draw the edge projection");
        mc.renderGlobal.tileEntities = new ArrayList<>(List.of(bed));
        frustum = edgeView(mc, frame, facing);
        mc.renderGlobal.renderEntities(camera, frustum, 0);
        byte[] actual = pixels();
        if (changed(empty, actual) <= 20) {
            image(mc, "failed-edge-empty-" + bed.getColor() + "-" + facing + ".png", empty);
            image(mc, "failed-edge-global-" + bed.getColor() + "-" + facing + ".png", actual);
        }
        require(
            changed(empty, actual) > 20,
            "native RenderGlobal still draws visible bed geometry beyond the head box facing=" + facing);
        if (screenshot) image(mc, "blue-native-edge-facing-" + facing + ".png", actual);
        ++this.edgeCases;
    }

    private Frustrum edgeView(Minecraft mc, Framebuffer frame, int facing) {
        begin(mc, frame, false);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        // A side view of the negative-Z part; the head collision box's Z=0..1 is outside.
        GL11.glOrtho(-1.3, -0.1, -0.1, 1.25, -5, 5);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        GL11.glRotatef(90, 0, 1, 0);
        // Undo the bed's facing while retaining the same actual world-space head tile.
        GL11.glTranslatef(0.5F, 0, 0.5F);
        GL11.glRotatef(viewYaw(facing), 0, 1, 0);
        GL11.glTranslatef(-0.5F, 0, -0.5F);
        Frustrum frustum = new Frustrum();
        frustum.setPosition(this.bedX, Y, this.bedZ);
        return frustum;
    }

    private static void begin(Minecraft mc, Framebuffer frame, boolean white) {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        frame.setFramebufferColor(white ? 1 : 0, white ? 1 : 0, white ? 1 : 0, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        mc.entityRenderer.disableLightmap(0);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL13.GL_MULTISAMPLE);
        GL11.glColor4f(1, 1, 1, 1);
    }

    private byte[] pixels() {
        GL11.glFinish();
        ByteBuffer buffer = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        byte[] result = new byte[buffer.capacity()];
        buffer.get(result);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "native production render has no GL error");
        return result;
    }

    private static State state() {
        FloatBuffer color = BufferUtils.createFloatBuffer(4);
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, color);
        float[] rgba = new float[4];
        color.get(rgba);
        return new State(
            GL11.glIsEnabled(GL11.GL_TEXTURE_2D),
            GL11.glIsEnabled(GL11.GL_LIGHTING),
            GL11.glIsEnabled(GL11.GL_CULL_FACE),
            GL11.glIsEnabled(GL11.GL_BLEND),
            GL11.glIsEnabled(GL11.GL_ALPHA_TEST),
            GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
            GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
            GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE),
            GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D),
            GL11.glGetInteger(GL11.GL_BLEND_SRC),
            GL11.glGetInteger(GL11.GL_BLEND_DST),
            GL11.glGetInteger(GL11.GL_ALPHA_TEST_FUNC),
            GL11.glGetFloat(GL11.GL_ALPHA_TEST_REF),
            GL11.glGetInteger(GL11.GL_MATRIX_MODE),
            GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH),
            rgba);
    }

    private void sameState(State before, State after) {
        require(
            before.texture == after.texture && before.lighting == after.lighting && before.cull == after.cull,
            "registered TESR restores texture, lighting and culling enables");
        require(
            before.blend == after.blend && before.blendSrc == after.blendSrc && before.blendDst == after.blendDst,
            "registered TESR restores blend enable and both blend factors");
        require(
            before.alpha == after.alpha && before.alphaFunc == after.alphaFunc
                && before.alphaReference == after.alphaReference,
            "registered TESR restores alpha enable, function and threshold");
        require(
            before.depth == after.depth && before.depthWrite == after.depthWrite,
            "registered TESR preserves depth test and write mask");
        require(
            before.activeTexture == after.activeTexture && before.boundTexture == after.boundTexture,
            "registered TESR restores active unit and bound texture");
        require(
            before.mode == after.mode && before.stack == after.stack,
            "registered TESR balances the modelview stack and matrix mode");
        require(Arrays.equals(before.color, after.color), "registered TESR restores current color");
    }

    private static int translucentPixels(byte[] black, byte[] white) {
        int count = 0;
        for (int at = 0; at < black.length; at += 4) {
            int dr = (white[at] & 255) - (black[at] & 255);
            int dg = (white[at + 1] & 255) - (black[at + 1] & 255);
            int db = (white[at + 2] & 255) - (black[at + 2] & 255);
            if (dr > 5 && dr < 250 && Math.abs(dr - dg) <= 2 && Math.abs(dr - db) <= 2) ++count;
        }
        return count;
    }

    private static int changed(byte[] before, byte[] after) {
        int count = 0;
        for (int at = 0; at < before.length; at += 4)
            if (before[at] != after[at] || before[at + 1] != after[at + 1] || before[at + 2] != after[at + 2]) ++count;
        return count;
    }

    private static int painted(byte[] pixels) {
        int count = 0;
        for (int at = 0; at < pixels.length; at += 4)
            if ((pixels[at] & 255) > 2 || (pixels[at + 1] & 255) > 2 || (pixels[at + 2] & 255) > 2) ++count;
        return count;
    }

    private static int magentaLeft(byte[] pixels) {
        int count = 0;
        for (int y = 0; y < SIZE; ++y) for (int x = 0; x < SIZE / 2; ++x) {
            int at = (y * SIZE + x) * 4;
            if ((pixels[at] & 255) == 255 && pixels[at + 1] == 0 && (pixels[at + 2] & 255) == 255) ++count;
        }
        return count;
    }

    private static int paintedRight(byte[] pixels) {
        int count = 0;
        for (int y = 0; y < SIZE; ++y) for (int x = SIZE / 2; x < SIZE; ++x) {
            int at = (y * SIZE + x) * 4;
            if ((pixels[at] & 255) > 2 || (pixels[at + 1] & 255) > 2 || (pixels[at + 2] & 255) > 2) ++count;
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

    private record State(boolean texture, boolean lighting, boolean cull, boolean blend, boolean alpha, boolean depth,
        boolean depthWrite, int activeTexture, int boundTexture, int blendSrc, int blendDst, int alphaFunc,
        float alphaReference, int mode, int stack, float[] color) {}
}
