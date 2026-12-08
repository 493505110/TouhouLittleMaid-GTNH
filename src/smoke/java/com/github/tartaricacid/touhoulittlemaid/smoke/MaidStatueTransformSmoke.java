// MIT. Native chisel volumes provide the independent center oracle for actual TESR pixels.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.MaidPreviewRenderer;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.tileentity.TileEntityStatueRenderer;
import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityStatue;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(
    modid = "tlm_statue_transform_smoke",
    name = "Statue transform acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidStatueTransformSmoke {

    private static final int SIZE = 512;
    private static final int X = 8, Y = 90, Z = 8;
    private volatile List<NBTTagCompound> statues;
    private volatile Throwable serverFailure;
    private volatile boolean requested;
    private boolean serverDone;
    private int ticks;
    private int ready;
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
                "StatueTransform-" + System.currentTimeMillis(),
                "Statue transform",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 12000, "client bootstrap bounded");
            if (mc.theWorld != null && mc.thePlayer != null && ++this.ready >= 20) this.requested = true;
            if (this.serverFailure != null) throw new AssertionError("server chisel failed", this.serverFailure);
        } catch (Throwable failure) {
            finish(mc, failure);
        }
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (!this.requested || this.serverDone || event.phase != TickEvent.Phase.END) return;
        this.serverDone = true;
        try {
            MinecraftServer server = MinecraftServer.getServer();
            WorldServer world = server.worldServerForDimension(0);
            world.theChunkProviderServer.loadChunk(0, 0);
            EntityPlayerMP player = new EntityPlayerMP(
                server,
                world,
                new GameProfile(UUID.randomUUID(), "StatueTransform"),
                new ItemInWorldManager(world));
            player.setPosition(X, Y, Z - 4);
            player.inventory.currentItem = 0;
            player.theItemInWorldManager.setGameType(WorldSettings.GameType.CREATIVE);
            player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

                @Override
                public void sendPacket(Packet packet) {}
            };
            List<NBTTagCompound> result = new ArrayList<>();
            NBTTagCompound maid = new NBTTagCompound();
            new EntityMaid(world).writeToNBT(maid);
            maid.setString("MaidSkin", "geckolib:winefox");
            int[] sides = { 2, 5, 3, 4 };
            for (TileEntityStatue.Size size : TileEntityStatue.Size.values())
                for (int facing = 0; facing < 4; facing++) {
                    for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++)
                        for (int dy = 0; dy < 7; dy++) world.setBlockToAir(X + dx, Y + dy, Z + dz);
                    for (int dx = 0; dx < size.getSizeX(); dx++)
                        for (int dz = 0; dz < size.getSizeZ(); dz++) for (int dy = 0; dy < size.getSizeY(); dy++) {
                            int px = facing < 2 ? X - dx : X + dx;
                            int pz = facing == 0 || facing == 3 ? Z + dz : Z - dz;
                            world.setBlock(px, Y + dy, pz, Blocks.clay);
                        }
                    ItemStack photo = new ItemStack(ModItems.PHOTO);
                    AbstractStoreMaidItem.setMaidData(photo, (NBTTagCompound) maid.copy());
                    player.inventory.setInventorySlotContents(
                        BackhandCompat.isLoaded() ? BackhandCompat.getOffhandSlot(player) : 1,
                        photo);
                    ItemStack chisel = new ItemStack(ModItems.CHISEL);
                    player.inventory.setInventorySlotContents(0, chisel);
                    if (!player.theItemInWorldManager
                        .activateBlockOrUseItem(player, world, chisel, X, Y, Z, sides[facing], .5F, .5F, .5F))
                        throw new AssertionError("native chisel rejected " + size + "/" + facing);
                    TileEntityStatue tile = (TileEntityStatue) world.getTileEntity(X, Y, Z);
                    if (tile.getSize() != size || tile.getFacing() != facing || !tile.isCoreBlock())
                        throw new AssertionError("native chisel size/direction mismatch");
                    NBTTagCompound snapshot = new NBTTagCompound();
                    tile.writeToNBT(snapshot);
                    result.add(snapshot);
                }
            this.statues = result;
        } catch (Throwable failure) {
            this.serverFailure = failure;
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || this.statues == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            require(this.statues.size() == 16, "all native size/facing combinations captured");
            int mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPushMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPushMatrix();
            Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
            try {
                for (NBTTagCompound snapshot : this.statues) {
                    TileEntityStatue tile = new TileEntityStatue();
                    tile.readFromNBT(snapshot);
                    tile.setWorldObj(mc.theWorld);
                    String id = tile.getSize() + "-" + tile.getFacing();
                    TileEntitySpecialRenderer renderer = TileEntityRendererDispatcher.instance.getSpecialRenderer(tile);
                    require(renderer instanceof TileEntityStatueRenderer, "production TESR registered " + id);
                    int[] blocks = tile.getAllBlocks();
                    double cx = 0, cz = 0;
                    for (int i = 0; i < blocks.length; i += 3) {
                        cx += blocks[i] + .5;
                        cz += blocks[i + 2] + .5;
                    }
                    cx = cx / (blocks.length / 3) - tile.xCoord;
                    cz = cz / (blocks.length / 3) - tile.zCoord;
                    setup(mc, frame);
                    int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
                    renderer.renderTileEntityAt(tile, 0, 0, 0, 0);
                    require(GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH) == depth, "TESR balances matrix " + id);
                    byte[] actual = pixels();
                    require(painted(actual) > 100, "actual registered TESR draws model and base " + id);
                    image(mc, "statue-" + id + ".png", actual);
                    setup(mc, frame);
                    reference(tile, cx, cz);
                    byte[] expected = pixels();
                    if (!Arrays.equals(actual, expected)) {
                        int changed = 0;
                        for (int i = 0; i < actual.length; i += 4) {
                            if (actual[i] != expected[i] || actual[i + 1] != expected[i + 1]
                                || actual[i + 2] != expected[i + 2]) ++changed;
                        }
                        System.out.println(
                            "STATUE_PIXEL_DIAGNOSTIC " + id + " changed=" + changed + " center=" + cx + "," + cz);
                        image(mc, "reference-" + id + ".png", expected);
                    }
                    require(
                        Arrays.equals(actual, expected),
                        "TESR pixels match native occupied center and four-way pose " + id);
                    require(GL11.glGetError() == GL11.GL_NO_ERROR, "no GL errors " + id);
                }
            } finally {
                frame.deleteFramebuffer();
                mc.getFramebuffer()
                    .bindFramebuffer(true);
                GL11.glMatrixMode(GL11.GL_MODELVIEW);
                GL11.glPopMatrix();
                GL11.glMatrixMode(GL11.GL_PROJECTION);
                GL11.glPopMatrix();
                GL11.glMatrixMode(mode);
                GL11.glPopAttrib();
            }
            System.out.println(
                "MAID_STATUE_TRANSFORM_PASS checks=" + this.checks
                    + " nativeChisel=16 actualRegisteredTesr=true nativeVolumeCenter=true fourWayPose=true pixelEquality=true");
            finish(mc, null);
        } catch (Throwable failure) {
            finish(mc, failure);
        }
    }

    private void setup(Minecraft mc, Framebuffer frame) {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        GL11.glDepthMask(true);
        frame.setFramebufferColor(0, 0, 0, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-5, 5, -1, 8, -20, 20);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        GL11.glRotatef(15, 1, 0, 0);
        GL11.glRotatef(25, 0, 1, 0);
        mc.entityRenderer.disableLightmap(0);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, .1F);
        GL11.glColor4f(1, 1, 1, 1);
    }

    private void reference(TileEntityStatue tile, double cx, double cz) {
        float scale = tile.getSize()
            .getScale();
        GL11.glPushMatrix();
        GL11.glTranslated(cx, 0, cz);
        GL11.glPushMatrix();
        GL11.glScalef(scale, scale, scale);
        GL11.glTranslatef(0, 1.5F, 0);
        GL11.glRotatef(180, 0, 0, 1);
        StaticGeoModelRenderer
            .renderBedrock(StaticGeoModelLoader.get("statue_base"), StaticGeoModelLoader.texture("statue_base"));
        GL11.glPopMatrix();
        GL11.glPushMatrix();
        GL11.glTranslatef(0, scale * .21328125F, 0);
        GL11.glScalef(scale, scale, scale);
        switch (tile.getFacing()) {
            case 0 -> GL11.glRotatef(180, 0, 1, 0);
            case 1 -> GL11.glRotatef(90, 0, 1, 0);
            case 3 -> GL11.glRotatef(-90, 0, 1, 0);
        }
        MaidPreviewRenderer.render(
            tile.getExtraMaidData()
                .getString("MaidSkin"));
        GL11.glPopMatrix();
        GL11.glPopMatrix();
    }

    private byte[] pixels() {
        GL11.glFinish();
        ByteBuffer buffer = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
        GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
        byte[] result = new byte[buffer.capacity()];
        buffer.get(result);
        return result;
    }

    private int painted(byte[] pixels) {
        int count = 0;
        for (int i = 0; i < pixels.length; i += 4)
            if (pixels[i] != 0 || pixels[i + 1] != 0 || pixels[i + 2] != 0) ++count;
        return count;
    }

    private void image(Minecraft mc, String name, byte[] pixels) throws Exception {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
            int at = (y * SIZE + x) * 4;
            image.setRGB(
                x,
                SIZE - 1 - y,
                0xff000000 | (pixels[at] & 255) << 16 | (pixels[at + 1] & 255) << 8 | pixels[at + 2] & 255);
        }
        var file = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(name);
        Files.createDirectories(file.getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    private void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        ++this.checks;
    }

    private void finish(Minecraft mc, Throwable failure) {
        this.done = true;
        if (failure != null) failure.printStackTrace();
        try {
            Files.writeString(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                failure == null ? "PASS\n" : "FAIL " + failure,
                StandardCharsets.UTF_8);
        } catch (Exception outputFailure) {
            outputFailure.printStackTrace();
        } finally {
            mc.shutdown();
        }
    }
}
