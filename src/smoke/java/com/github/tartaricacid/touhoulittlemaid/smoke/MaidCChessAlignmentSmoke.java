// MIT. Native GPU pixels, not a second copy of the renderer's transform, verify board alignment.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.api.game.xqwlight.Position;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityCChessRenderer;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityCChess;
import com.github.tartaricacid.touhoulittlemaid.util.CChessUtil;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_cchess_alignment_smoke",
    name = "Maid Chinese chess alignment smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidCChessAlignmentSmoke {

    private static final int SIZE = 512;
    private static final double SCALE = SIZE / 4.0;
    private static final double CELL = 0.304;
    private int ticks;
    private int worldFrames;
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
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (this.done) {
            mc.shutdown();
            return;
        }
        try {
            this.ticks++;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "CChessAlignment-" + System.currentTimeMillis(),
                "Chinese chess alignment",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.ticks > 12000) throw new AssertionError("client bootstrap timeout");
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || mc.thePlayer == null) {
            this.worldFrames = 0;
            return;
        }
        if (++this.worldFrames < 20 || mc.thePlayer.ticksExisted < 10) return;
        try {
            verify(mc);
            System.out.println(
                "MAID_CCHESS_ALIGNMENT_PASS checks=" + this.checks
                    + " facings=4 clickIntersections=360 gpuIntersections=360 gpuEdgeSamples=36"
                    + " gpuResetAreas=8 pieces=128 selectedFrames=4 negativeControls=4 pngs=8");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            fail(mc, failure);
        }
    }

    private void verify(Minecraft mc) throws Exception {
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        require(StaticGeoModelLoader.get("cchess") != null, "actual board geometry loaded");
        require(StaticGeoModelLoader.get("cchess_pieces") != null, "actual piece geometry loaded");
        TileEntityCChess board = new TileEntityCChess();
        board.setWorldObj(mc.theWorld);
        TileEntityCChessRenderer renderer = new TileEntityCChessRenderer();
        byte[] initial = board.getChessData().squares.clone();
        Path images = mc.mcDataDir.toPath()
            .resolve("screenshots");
        Files.createDirectories(images);
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        try {
            for (int facing = 0; facing < 4; facing++) {
                int yaw = (facing - 2) * 90;
                board.setFacingFromYaw(yaw);
                require(board.getFacing() == facing, "facing setter " + facing);
                double dx = -Math.sin(Math.toRadians(yaw));
                double dz = Math.cos(Math.toRadians(yaw));
                Vec3 seat = board.getMaidSeatPosition();
                require(
                    Math.abs(seat.xCoord - board.xCoord - 0.5 - 2 * dx) < 1e-6
                        && Math.abs(seat.zCoord - board.zCoord - 0.5 - 2 * dz) < 1e-6,
                    "maid across from placer " + facing);
                // The reset strip shifts the general's file 0.149 blocks left of center.
                Vec3 near = board.localHit(-1.37 * dx + 0.149 * dz, -1.37 * dz - 0.149 * dx);
                int square = CChessUtil.getClickPosition(near.xCoord, near.zCoord);
                require(square >= 0 && CChessUtil.isRed(initial[square]), "red on placer side " + facing);
                verifyClicks(board, facing);
                Arrays.fill(board.getChessData().squares, (byte) 0);
                board.setSelectChessPoint(0);
                BufferedImage reversed = capture(frame, renderer, board, true);
                require(
                    missingLeftEdgeSamples(reversed, facing) >= 5,
                    "GPU negative control detects the old reversed atlas facing=" + facing);
                BufferedImage empty = capture(frame, renderer, board, false);
                ImageIO.write(
                    empty,
                    "PNG",
                    images.resolve("cchess-empty-" + facing + ".png")
                        .toFile());
                verifyGridPixels(empty, facing);
                System.arraycopy(initial, 0, board.getChessData().squares, 0, initial.length);
                BufferedImage pieces = capture(frame, renderer, board, false);
                verifyPiecePixels(empty, pieces, initial, facing);
                board.setSelectChessPoint(Position.COORD_XY(Position.FILE_LEFT, Position.RANK_BOTTOM));
                BufferedImage selected = capture(frame, renderer, board, false);
                ImageIO.write(
                    selected,
                    "PNG",
                    images.resolve("cchess-selected-" + facing + ".png")
                        .toFile());
                require(changedPixels(pieces, selected, 0, 0, SIZE, SIZE) > 4, "native selection marker " + facing);
                System.out.println(
                    "MAID_CCHESS_ALIGNMENT_FACING facing=" + facing
                        + " clicks=90 intersections=90 edgeSamples=9 resetAreas=2 pieces=32 selection=true");
            }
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

    private void verifyClicks(TileEntityCChess board, int facing) {
        for (int rank = 0; rank < 10; rank++) for (int file = 0; file < 9; file++) {
            // Independent pixel centers in the upstream 128x128 top-face atlas region.
            double x = (5.5 + file * 13) * 3 / 128 - 1.5;
            double z = (5.5 + rank * 13) * 3 / 128 - 1.5;
            Vec3 physical = worldOffset(facing, x, z);
            Vec3 local = board.localHit(physical.xCoord, physical.zCoord);
            require(
                CChessUtil.getClickPosition(local.xCoord, local.zCoord)
                    == Position.COORD_XY(Position.FILE_LEFT + file, Position.RANK_TOP + rank),
                "atlas intersection click facing=" + facing + " file=" + file + " rank=" + rank);
        }
        for (double z : new double[] { -0.75, 0.75 }) {
            Vec3 physical = worldOffset(facing, 1.30, z);
            Vec3 local = board.localHit(physical.xCoord, physical.zCoord);
            require(CChessUtil.isClickResetArea(local.xCoord, local.zCoord), "reset click " + facing);
        }
    }

    private void verifyGridPixels(BufferedImage image, int facing) {
        for (int rank = 0; rank < 10; rank++) for (int file = 0; file < 9; file++) {
            int[] pixel = pixel(facing, -1.365 + file * CELL, -1.370 + rank * CELL);
            require(
                hasDarkPixel(image, pixel[0], pixel[1], 2),
                "GPU grid intersection facing=" + facing + " file=" + file + " rank=" + rank);
        }
        // Horizontal grid strokes can hide a one-file error at intersections. Sampling the
        // asymmetric first file BETWEEN ranks makes omission of board-only Y180 fail reliably.
        for (int rank = 0; rank < 9; rank++) {
            int[] pixel = pixel(facing, -1.365, -1.370 + (rank + 0.4) * CELL);
            require(hasDarkPixel(image, pixel[0], pixel[1], 2), "GPU left edge facing=" + facing + " rank=" + rank);
        }
        for (double z : new double[] { -0.75, 0.75 }) {
            int[] pixel = pixel(facing, 1.30, z);
            require(hasColor(image, pixel[0], pixel[1], 98, 88, 74, 10), "GPU reset strip at +X facing=" + facing);
        }
    }

    private void verifyPiecePixels(BufferedImage empty, BufferedImage full, byte[] data, int facing) {
        int count = 0;
        for (int rank = 0; rank < 10; rank++) for (int file = 0; file < 9; file++) {
            if (data[Position.COORD_XY(Position.FILE_LEFT + file, Position.RANK_TOP + rank)] == 0) continue;
            int[] pixel = pixel(facing, -1.365 + file * CELL, -1.370 + rank * CELL);
            require(
                changedPixels(empty, full, pixel[0] - 10, pixel[1] - 10, 21, 21) > 30,
                "GPU piece centered on click position facing=" + facing + " file=" + file + " rank=" + rank);
            count++;
        }
        require(count == 32, "all initial pieces rendered " + facing);
    }

    private int missingLeftEdgeSamples(BufferedImage image, int facing) {
        int missing = 0;
        for (int rank = 0; rank < 9; rank++) {
            int[] pixel = pixel(facing, -1.365, -1.370 + (rank + 0.4) * CELL);
            if (!hasDarkPixel(image, pixel[0], pixel[1], 2)) missing++;
        }
        return missing;
    }

    private BufferedImage capture(Framebuffer frame, TileEntityCChessRenderer renderer, TileEntityCChess board,
        boolean reversedAtlas) {
        frame.setFramebufferColor(0.18F, 0.20F, 0.23F, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-2, 2, -2, 2, -10, 10);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        GL11.glRotatef(90, 1, 0, 0);
        // On an empty board, another Y180 reproduces the pre-fix atlas orientation.
        // The real TESR's pixels must then fail the asymmetric physical edge samples.
        if (reversedAtlas) GL11.glRotatef(180, 0, 1, 0);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(true);
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glColor4f(1, 1, 1, 1);
        renderer.renderTileEntityAt(board, -0.5, 0, -0.5, 0);
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "native board render GL state");
        ByteBuffer pixels = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            int index = ((SIZE - y - 1) * SIZE + x) * 4;
            int argb = 0xFF000000 | (pixels.get(index) & 255) << 16
                | (pixels.get(index + 1) & 255) << 8
                | (pixels.get(index + 2) & 255);
            image.setRGB(x, y, argb);
        }
        return image;
    }

    private static Vec3 worldOffset(int facing, double x, double z) {
        return switch (facing) {
            case 1 -> Vec3.createVectorHelper(-z, 0, x);
            case 2 -> Vec3.createVectorHelper(-x, 0, -z);
            case 3 -> Vec3.createVectorHelper(z, 0, -x);
            default -> Vec3.createVectorHelper(x, 0, z);
        };
    }

    private static int[] pixel(int facing, double x, double z) {
        Vec3 physical = worldOffset(facing, x, z);
        return new int[] { (int) Math.round(SIZE / 2.0 + physical.xCoord * SCALE),
            (int) Math.round(SIZE / 2.0 + physical.zCoord * SCALE) };
    }

    private static boolean hasDarkPixel(BufferedImage image, int x, int y, int radius) {
        for (int dy = -radius; dy <= radius; dy++) for (int dx = -radius; dx <= radius; dx++) {
            int rgb = image.getRGB(x + dx, y + dy);
            if (((rgb >> 16) & 255) < 80 && ((rgb >> 8) & 255) < 70 && (rgb & 255) < 60) return true;
        }
        return false;
    }

    private static boolean hasColor(BufferedImage image, int x, int y, int red, int green, int blue, int tolerance) {
        for (int dy = -2; dy <= 2; dy++) for (int dx = -2; dx <= 2; dx++) {
            int rgb = image.getRGB(x + dx, y + dy);
            if (Math.abs(((rgb >> 16) & 255) - red) <= tolerance && Math.abs(((rgb >> 8) & 255) - green) <= tolerance
                && Math.abs((rgb & 255) - blue) <= tolerance) return true;
        }
        return false;
    }

    private static int changedPixels(BufferedImage before, BufferedImage after, int x, int y, int width, int height) {
        int changed = 0;
        for (int dy = 0; dy < height; dy++) for (int dx = 0; dx < width; dx++) {
            if (before.getRGB(x + dx, y + dy) != after.getRGB(x + dx, y + dy)) changed++;
        }
        return changed;
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        this.checks++;
    }

    private void fail(Minecraft mc, Throwable failure) {
        failure.printStackTrace();
        System.err.println("MAID_CCHESS_ALIGNMENT_FAIL " + failure);
        finish(mc, "FAIL");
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
        }
    }
}
