// MIT. Player yaw is the independent oracle for native placed collision/rays and actual registered mesh.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.ItemInWorldManager;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.monster.ScarecrowIndex;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.client.registry.RenderingRegistry;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(
    modid = "tlm_scarecrow_facing_smoke",
    name = "Scarecrow facing acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidScarecrowFacingSmoke {

    private static final int X = 8, Y = 90, Z = 8, SIZE = 512;
    // Yaw 0/90/180/270 is SOUTH/WEST/NORTH/EAST in both native runtimes.
    private static final int[] FACING = { 1, 2, 0, 3 };
    private static final double[][] UPPER = { { 4, 2.5, 12, 8.5 }, { 7.5, 4, 13.5, 12 }, { 4, 7.5, 12, 13.5 },
        { 2.5, 4, 8.5, 12 } };
    private volatile boolean requested;
    private volatile int[] placedMetadata;
    private volatile Throwable serverFailure;
    private boolean serverDone;
    private boolean done;
    private int ticks;
    private int ready;
    private int checks;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.renderDistanceChunks = 3;
            if (ticks == 40) mc.launchIntegratedServer(
                "ScarecrowFacing-" + System.currentTimeMillis(),
                "Scarecrow facing",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(ticks < 12000, "bounded client bootstrap");
            if (mc.theWorld != null && mc.thePlayer != null && ++ready >= 20) requested = true;
            if (serverFailure != null) throw new AssertionError("native placement failed", serverFailure);
        } catch (Throwable failure) {
            finish(mc, failure);
        }
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (!requested || serverDone || event.phase != TickEvent.Phase.END) return;
        serverDone = true;
        try {
            MinecraftServer server = MinecraftServer.getServer();
            WorldServer world = server.worldServerForDimension(0);
            world.theChunkProviderServer.loadChunk(0, 0);
            world.theChunkProviderServer.loadChunk(1, 0);
            EntityPlayerMP player = new EntityPlayerMP(
                server,
                world,
                new GameProfile(UUID.randomUUID(), "ScarecrowFacing"),
                new ItemInWorldManager(world));
            player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
            player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

                @Override
                public void sendPacket(Packet packet) {}
            };
            verifyPlacementAndProtection(world, player);
            for (int yaw = 0; yaw < 4; yaw++) {
                int x = X + yaw * 3;
                world.setBlockToAir(x, Y, Z);
                world.setBlockToAir(x, Y + 1, Z);
                world.setBlock(x, Y - 1, Z, Blocks.stone);
                player.setPosition(x + .5, Y, Z - 3);
                player.rotationYaw = yaw * 90;
                ItemStack stack = new ItemStack(ModBlocks.SCARECROW);
                player.inventory.currentItem = 0;
                player.inventory.setInventorySlotContents(0, stack);
                require(
                    player.theItemInWorldManager
                        .activateBlockOrUseItem(player, world, stack, x, Y - 1, Z, 1, .5F, 1, .5F),
                    "native ItemBlock places scarecrow yaw=" + yaw);
                require(
                    world.getBlock(x, Y, Z) == ModBlocks.SCARECROW
                        && world.getBlock(x, Y + 1, Z) == ModBlocks.SCARECROW,
                    "native placement creates both halves");
                require(stack.stackSize == 0, "survival native placement consumes the item");
                require(
                    world.getBlockMetadata(x, Y, Z) == FACING[yaw]
                        && world.getBlockMetadata(x, Y + 1, Z) == (FACING[yaw] | 8),
                    "both native halves face the player yaw=" + yaw);
                double[] r = UPPER[yaw];
                AxisAlignedBB box = ModBlocks.SCARECROW.getCollisionBoundingBoxFromPool(world, x, Y + 1, Z);
                require(
                    close(box.minX, x + r[0] / 16) && close(box.minZ, Z + r[1] / 16)
                        && close(box.maxX, x + r[2] / 16)
                        && close(box.maxZ, Z + r[3] / 16),
                    "placed upper collision follows actual player direction yaw=" + yaw);
                // A thin vertical world ray selects the asymmetric upper block on its occupied side.
                double cx = (r[0] + r[2]) / 32, cz = (r[1] + r[3]) / 32;
                require(
                    world.func_147461_a(
                        AxisAlignedBB
                            .getBoundingBox(x + cx - .01, Y + 1.1, Z + cz - .01, x + cx + .01, Y + 1.2, Z + cz + .01))
                        .size() == 1,
                    "native World collision scan sees the occupied upper side yaw=" + yaw);
                MovingObjectPosition hit = world.rayTraceBlocks(
                    Vec3.createVectorHelper(x + cx, Y + 2, Z + cz),
                    Vec3.createVectorHelper(x + cx, Y + 1.01, Z + cz));
                require(
                    hit != null && hit.blockY == Y + 1 && close(hit.hitVec.yCoord, Y + 1 + 7.5 / 16),
                    "world ray hits actual placed upper shape yaw=" + yaw);
                double ox = 1 - cx, oz = 1 - cz;
                require(
                    world.func_147461_a(
                        AxisAlignedBB
                            .getBoundingBox(x + ox - .01, Y + 1.1, Z + oz - .01, x + ox + .01, Y + 1.2, Z + oz + .01))
                        .isEmpty(),
                    "native World collision scan leaves the opposite upper side open yaw=" + yaw);
                require(
                    world.rayTraceBlocks(
                        Vec3.createVectorHelper(x + ox, Y + 1.3, Z + oz),
                        Vec3.createVectorHelper(x + ox, Y + 1.05, Z + oz)) == null,
                    "opposite empty upper side stays open yaw=" + yaw);
            }
            System.out.println(
                "MAID_SCARECROW_PLACEMENT_PASS cases=4 nativeItemBlock=true survival=true bothHalves=true worldCollision=true worldRay=true");
            int[] metadata = new int[8];
            for (int yaw = 0; yaw < 4; yaw++) for (int half = 0; half < 2; half++)
                metadata[yaw * 2 + half] = world.getBlockMetadata(X + yaw * 3, Y + half, Z);
            placedMetadata = metadata;
        } catch (Throwable failure) {
            serverFailure = failure;
        }
    }

    private void verifyPlacementAndProtection(WorldServer world, EntityPlayerMP player) {
        world.setBlock(X, Y - 1, Z, Blocks.stone);
        world.setBlock(X, Y + 1, Z, Blocks.stone);
        player.setPosition(X + .5, Y, Z - 3);
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(X - 2, Y - 2, Z - 2, X + 3, Y + 3, Z + 3);
        int drops = world.getEntitiesWithinAABB(EntityItem.class, area)
            .size();
        for (WorldSettings.GameType mode : new WorldSettings.GameType[] { WorldSettings.GameType.CREATIVE,
            WorldSettings.GameType.SURVIVAL }) {
            player.theItemInWorldManager.setGameType(mode);
            ItemStack stack = new ItemStack(ModBlocks.SCARECROW);
            player.inventory.currentItem = 0;
            player.inventory.setInventorySlotContents(0, stack);
            require(
                !player.theItemInWorldManager.activateBlockOrUseItem(player, world, stack, X, Y - 1, Z, 1, .5F, 1, .5F),
                "reject obstructed placement " + mode);
            require(
                stack.stackSize == 1 && world.isAirBlock(X, Y, Z) && world.getBlock(X, Y + 1, Z) == Blocks.stone,
                "no mutation " + mode);
            require(
                world.getEntitiesWithinAABB(EntityItem.class, area)
                    .size() == drops,
                "no drops " + mode);
        }
        require(!ModBlocks.SCARECROW.canPlaceBlockAt(world, X, world.getHeight() - 1, Z), "height limit");
        world.setBlockToAir(X, Y + 1, Z);
        world.setBlock(X, Y, Z, ModBlocks.SCARECROW, 0, 2);
        world.setBlock(X, Y + 1, Z, ModBlocks.SCARECROW, 8, 2);
        world.setBlockMetadataWithNotify(X, Y, Z, 3, 3);
        require(world.getBlockMetadata(X, Y + 1, Z) == 11, "lower rotates upper");
        world.setBlockMetadataWithNotify(X, Y + 1, Z, 9, 3);
        require(world.getBlockMetadata(X, Y, Z) == 1, "upper rotates lower");
        require(ScarecrowIndex.isProtected(world, X - 48, 250, Z + 48, 48), "inclusive horizontal corner");
        require(!ScarecrowIndex.isProtected(world, X - 49, Y, Z, 48), "outside square");
        require(ScarecrowIndex.isProtected(world, X, 1, Z, 0), "zero range protects its column");
        require(!ScarecrowIndex.isProtected(world, X, Y, Z + 1, 0), "zero range excludes neighbor");
        require(ScarecrowIndex.isProtected(world, X, Y, Z, Integer.MAX_VALUE), "large range");

        ScarecrowIndex index = (ScarecrowIndex) world.perWorldStorage
            .loadData(ScarecrowIndex.class, "touhou_little_maid_scarecrows");
        NBTTagCompound saved = new NBTTagCompound();
        index.writeToNBT(saved);
        require(saved.getIntArray("Positions").length == 3, "one lower half saved");
        NBTTagCompound remote = new NBTTagCompound();
        remote.setIntArray("Positions", new int[] { -10000, 10000, (Y << 8) | (Z << 4) | X });
        try {
            index.readFromNBT(remote);
            require(
                ScarecrowIndex.isProtected(world, -160000 + X, 255, 160000 + Z, 0) && !world.getChunkProvider()
                    .chunkExists(-10000, 10000),
                "saved position without chunk load");
        } finally {
            index.readFromNBT(saved);
        }
        world.setBlockToAir(X, Y + 1, Z);
        require(world.isAirBlock(X, Y, Z) && !ScarecrowIndex.isProtected(world, X, Y, Z, 0), "upper break");
        world.setBlock(X, Y, Z, ModBlocks.SCARECROW, 0, 2);
        world.setBlock(X, Y + 1, Z, ModBlocks.SCARECROW, 0, 2);
        world.setBlock(X, Y + 2, Z, ModBlocks.SCARECROW, 8, 2);
        world.notifyBlockOfNeighborChange(X, Y, Z, Blocks.stone);
        require(
            world.isAirBlock(X, Y, Z) && world.getBlock(X, Y + 1, Z) == ModBlocks.SCARECROW
                && world.getBlock(X, Y + 2, Z) == ModBlocks.SCARECROW,
            "orphan cannot remove a neighboring pair");
        world.setBlockToAir(X, Y + 1, Z);
        require(world.isAirBlock(X, Y + 2, Z) && !ScarecrowIndex.isProtected(world, X, Y, Z, 0), "lower break");
        world.setBlock(X, Y, Z, ModBlocks.SCARECROW, 8, 2);
        world.notifyBlockOfNeighborChange(X, Y, Z, Blocks.stone);
        require(world.isAirBlock(X, Y, Z), "orphan upper cleanup");
        System.out.println("MAID_SCARECROW_LIFECYCLE_PASS obstruction=true sync=true horizontal=true persisted=true");
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (done || placedMetadata == null || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            // The synthetic native player has no socket/chunk subscription; preserve actual server placement data.
            IBlockAccess access = (IBlockAccess) Proxy.newProxyInstance(
                IBlockAccess.class.getClassLoader(),
                new Class<?>[] { IBlockAccess.class },
                (proxy, method, args) -> {
                    if (method.getName()
                        .equals("getBlock")) return ModBlocks.SCARECROW;
                    if (method.getName()
                        .equals("getBlockMetadata")) {
                        int yaw = ((Integer) args[0] - X) / 3, half = (Integer) args[1] - Y;
                        return placedMetadata[yaw * 2 + half];
                    }
                    return method.invoke(mc.theWorld, args);
                });
            while (GL11.glGetError() != GL11.GL_NO_ERROR) {}
            GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
            int mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPushMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPushMatrix();
            Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
            try {
                OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
                mc.getTextureManager()
                    .bindTexture(TextureMap.locationBlocksTexture);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                for (int yaw = 0; yaw < 4; yaw++) {
                    frame.bindFramebuffer(true);
                    GL11.glClearColor(.15F, .15F, .15F, 1);
                    GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
                    GL11.glMatrixMode(GL11.GL_PROJECTION);
                    GL11.glLoadIdentity();
                    GL11.glOrtho(-1.4, 1.4, -.25, 2.55, -10, 10);
                    GL11.glMatrixMode(GL11.GL_MODELVIEW);
                    GL11.glLoadIdentity();
                    GL11.glRotatef(15, 1, 0, 0);
                    GL11.glRotatef(-30, 0, 1, 0);
                    GL11.glTranslatef(-.5F, 0, -.5F);
                    GL11.glEnable(GL11.GL_TEXTURE_2D);
                    GL11.glDisable(GL11.GL_LIGHTING);
                    GL11.glFrontFace(GL11.GL_CCW);
                    GL11.glCullFace(GL11.GL_BACK);
                    GL11.glEnable(GL11.GL_CULL_FACE);
                    GL11.glDisable(GL11.GL_BLEND);
                    GL11.glDisable(GL11.GL_FOG);
                    GL11.glColor4f(1, 1, 1, 1);
                    GL11.glEnable(GL11.GL_ALPHA_TEST);
                    GL11.glAlphaFunc(GL11.GL_GREATER, .1F);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    int x = X + yaw * 3;
                    GL11.glTranslated(-x, -Y, -Z);
                    for (int half = 0; half < 2; half++) {
                        Tessellator tess = Tessellator.instance;
                        tess.setTranslation(0, 0, 0);
                        tess.startDrawingQuads();
                        require(
                            RenderingRegistry.instance()
                                .renderWorldBlock(
                                    new RenderBlocks(access),
                                    access,
                                    x,
                                    Y + half,
                                    Z,
                                    ModBlocks.SCARECROW,
                                    ModBlocks.SCARECROW.getRenderType()),
                            "registered production handler emits mesh");
                        int[] data = (int[]) field("rawBuffer").get(tess);
                        int count = field("vertexCount").getInt(tess);
                        int stride = field("rawBufferIndex").getInt(tess) / count;
                        require(
                            count > 24 && stride >= 8,
                            "actual tessellator mesh is nonempty with native vertex layout");
                        checkWinding(data, stride, half);
                        // First north-face vertex comes directly from the shipped model's first element.
                        double[] point = half == 0 ? new double[] { 15, 4, 1 } : upperFirstVertex();
                        double[] rotated = resourceRotation(point, yaw);
                        require(
                            close(Float.intBitsToFloat(data[0]), x + rotated[0] / 16)
                                && close(Float.intBitsToFloat(data[1]), Y + half + rotated[1] / 16)
                                && close(Float.intBitsToFloat(data[2]), Z + rotated[2] / 16),
                            "actual emitted first model vertex matches upstream blockstate rotation yaw=" + yaw
                                + " half="
                                + half);
                        if (half == 0) require(
                            (data[5] & 255) == (yaw % 2 == 0 ? 204 : 153),
                            "rotated horizontal face retains native axis shading yaw=" + yaw);
                        tess.draw();
                    }
                    ByteBuffer pixels = BufferUtils.createByteBuffer(SIZE * SIZE * 4);
                    GL11.glFinish();
                    GL11.glReadPixels(0, 0, SIZE, SIZE, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                    BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
                    int painted = 0;
                    for (int py = 0; py < SIZE; py++) for (int px = 0; px < SIZE; px++) {
                        int i = (py * SIZE + px) * 4;
                        image.setRGB(
                            px,
                            SIZE - 1 - py,
                            0xFF000000 | (pixels.get(i) & 255) << 16
                                | (pixels.get(i + 1) & 255) << 8
                                | (pixels.get(i + 2) & 255));
                        if (Math.abs((pixels.get(i) & 255) - 38) > 2 || Math.abs((pixels.get(i + 1) & 255) - 38) > 2
                            || Math.abs((pixels.get(i + 2) & 255) - 38) > 2) painted++;
                    }
                    require(painted > 100, "registered mesh actually draws visible statue pixels");
                    Files.createDirectories(Paths.get("screenshots"));
                    ImageIO.write(
                        image,
                        "png",
                        Paths.get("screenshots", "scarecrow-yaw-" + yaw * 90 + ".png")
                            .toFile());
                    require(GL11.glGetError() == GL11.GL_NO_ERROR, "registered draw leaves no GL error");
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
                "MAID_SCARECROW_FACING_PASS checks=" + checks
                    + " nativePlacement=4 registeredMeshes=8 worldCollision=true worldRay=true modelVertex=true axisShade=true winding=true backFaceCull=true screenshots=4");
            finish(mc, null);
        } catch (Throwable failure) {
            finish(mc, failure);
        }
    }

    private void checkWinding(int[] data, int stride, int half) {
        if (half == 0) {
            for (int element = 0; element < 4; element++) {
                require(
                    faceNormal(data, stride, element * 6 + 4).yCoord > 0
                        && faceNormal(data, stride, element * 6 + 5).yCoord < 0,
                    "base top and bottom face outward for element " + element);
            }
            return;
        }
        // Each leg is a solid box followed by its inward-facing shell in the model JSON.
        for (int leg = 18; leg <= 20; leg += 2) {
            for (int side = 0; side < 2; side++) {
                Vec3 legFace = faceNormal(data, stride, leg * 6 + side);
                Vec3 shellFace = faceNormal(data, stride, (leg + 1) * 6 + side);
                require(legFace.dotProduct(shellFace) < 0, "shell and leg faces have opposite winding for leg " + leg);
            }
        }
    }

    private static Vec3 faceNormal(int[] data, int stride, int quad) {
        int first = quad * 4 * stride;
        return edge(data, first, first + stride).crossProduct(edge(data, first, first + 2 * stride));
    }

    private static Vec3 edge(int[] data, int from, int to) {
        return Vec3.createVectorHelper(
            Float.intBitsToFloat(data[to]) - Float.intBitsToFloat(data[from]),
            Float.intBitsToFloat(data[to + 1]) - Float.intBitsToFloat(data[from + 1]),
            Float.intBitsToFloat(data[to + 2]) - Float.intBitsToFloat(data[from + 2]));
    }

    private static double[] upperFirstVertex() {
        // Resource: from(4.9,-8.75,11.45), to(11.1,1.25,5.05), x=-22.5 around(8,-2.75,5.75).
        double angle = Math.toRadians(-22.5);
        return new double[] { 11.1, -2.75 + 4 * Math.cos(angle) - 5.7 * Math.sin(angle),
            5.75 + 4 * Math.sin(angle) + 5.7 * Math.cos(angle) };
    }

    private static double[] resourceRotation(double[] point, int yaw) {
        // Upstream blockstates: south0, west90, north180, east270, about the block center.
        double angle = Math.toRadians(yaw * 90), x = point[0] - 8, z = point[2] - 8;
        return new double[] { 8 + x * Math.cos(angle) - z * Math.sin(angle), point[1],
            8 + x * Math.sin(angle) + z * Math.cos(angle) };
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = Tessellator.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) < .00001;
    }

    private void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private void finish(Minecraft mc, Throwable failure) {
        if (done) return;
        done = true;
        try {
            if (failure != null) {
                failure.printStackTrace();
                System.err.println("MAID_SCARECROW_FACING_FAIL " + failure);
            }
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Exception error) {
            throw new IllegalStateException("write scarecrow facing result", error);
        } finally {
            mc.shutdown();
        }
    }
}
