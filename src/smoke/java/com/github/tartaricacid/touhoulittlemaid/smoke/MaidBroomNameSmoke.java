// MIT. Actual native picking must reach names for non-living broom entities.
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
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.Entity;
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
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroomSeat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.mojang.authlib.GameProfile;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(
    modid = "tlm_broom_name_smoke",
    name = "Broom name acceptance",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBroomNameSmoke {

    private static final int SIZE = 512;
    private static final String NAME = "Scarlet Broom";
    private volatile NBTTagCompound[] placed;
    private volatile Throwable serverFailure;
    private volatile boolean requested;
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
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.renderDistanceChunks = 3;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "BroomName-" + System.currentTimeMillis(),
                "Broom names",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.ticks > 12000) throw new AssertionError("client bootstrap bounded");
            if (mc.theWorld != null && mc.thePlayer != null && ++this.ready >= 20) this.requested = true;
            if (this.serverFailure != null) throw new AssertionError("native placement failed", this.serverFailure);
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
                new GameProfile(UUID.randomUUID(), "BroomName"),
                new ItemInWorldManager(world));
            player.theItemInWorldManager.setGameType(WorldSettings.GameType.SURVIVAL);
            player.setPosition(8.5, 90, 4.5);
            player.playerNetServerHandler = new NetHandlerPlayServer(server, new NetworkManager(false), player) {

                @Override
                public void sendPacket(Packet packet) {}
            };
            NBTTagCompound[] result = new NBTTagCompound[2];
            for (int n = 0; n < 2; n++) {
                int x = 8 + n * 4;
                world.setBlock(x, 89, 8, Blocks.stone);
                ItemStack item = new ItemStack(ModItems.BROOM);
                if (n == 0) item.setStackDisplayName(NAME);
                player.inventory.setInventorySlotContents(0, item);
                if (!player.theItemInWorldManager.activateBlockOrUseItem(player, world, item, x, 89, 8, 1, .5F, 1, .5F))
                    throw new AssertionError("native placed broom " + n);
                if (item.stackSize != 0) throw new AssertionError("survival placement consumes one broom");
                List<?> found = world
                    .getEntitiesWithinAABB(EntityBroom.class, AxisAlignedBB.getBoundingBox(x, 90, 8, x + 1, 91, 9));
                if (found.size() != 1) throw new AssertionError("exactly one actual broom spawned " + n);
                EntityBroom broom = (EntityBroom) found.get(0);
                String expected = n == 0 ? NAME : "";
                if (!expected.equals(broom.getCustomName()) || !player.getUniqueID()
                    .toString()
                    .equals(broom.getOwner())) throw new AssertionError("native name and owner copied from item " + n);
                result[n] = new NBTTagCompound();
                broom.writeToNBT(result[n]);
                if (n == 1) {
                    require(
                        world.getCollidingBoundingBoxes(player, broom.boundingBox)
                            .contains(broom.boundingBox),
                        "native movement sees broom");
                    world.setBlock(x, 91, 8, Blocks.stone);
                    EntityMaid maid = new EntityMaid(world);
                    maid.setMaidOwner(player);
                    maid.setSitting(false);
                    maid.setPosition(x + .5, 90, 8.5);
                    require(world.spawnEntityInWorld(maid), "spawn maid");
                    broom.onUpdate();
                    require(broom.getMaidPassenger() == maid, "board under low ceiling");
                    require(maid.posY == broom.posY + maid.getYOffset(), "zero seat offset");
                    world.setBlockToAir(x, 91, 8);
                    world.setBlock(x + 2, 91, 8, Blocks.stone);
                    broom.motionX = 1.5;
                    broom.onUpdate();
                    require(broom.posX > x + 1.5, "maid alone passes low overhang");
                    broom.setPosition(x + .5, 90, 8.5);
                    player.mountEntity(broom);
                    require(
                        !broom.canBeCollidedWith() && broom.getBoundingBox() != null,
                        "occupied collision without picking");
                    broom.motionX = 2;
                    broom.onUpdate();
                    require(broom.posX < x + 1.5 && broom.isCollidedHorizontally, "two riders blocked by overhang");
                    player.mountEntity(null);
                }
            }
            this.placed = result;
        } catch (Throwable failure) {
            this.serverFailure = failure;
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || this.placed == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            verify(mc);
            System.out.println(
                "MAID_BROOM_NAME_PASS checks=" + this.checks
                    + " nativePlacement=2 nativeRayPick=true registeredRenderer=true named/blank/away/hidden/invisible/riders/range/nbt=true");
            finish(mc, null);
        } catch (Throwable failure) {
            finish(mc, failure);
        }
    }

    private void verify(Minecraft mc) throws Exception {
        List<String> tooltip = new ArrayList<>();
        ModItems.BROOM.addInformation(new ItemStack(ModItems.BROOM), mc.thePlayer, tooltip, false);
        require(
            tooltip.size() == 1 && tooltip.get(0)
                .startsWith(EnumChatFormatting.GRAY.toString()),
            "single gray description");
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        EntityBroom broom = new EntityBroom(mc.theWorld);
        broom.readFromNBT(this.placed[0]);
        broom.setPosition(8.5, 90, 8.5);
        require(NAME.equals(broom.getCustomName()), "placed item name survives entity NBT reload");
        require(
            !broom.getPickedResult(null)
                .hasDisplayName(),
            "pick-block item omits the placed entity name");
        mc.theWorld.doPreChunk(0, 0, true);
        mc.theWorld.addEntityToWorld(900001, broom);
        require(mc.theWorld.loadedEntityList.contains(broom), "client chunk contains the native snapshot entity");
        Render renderer = RenderManager.instance.getEntityRenderObject(broom);
        require(renderer instanceof RenderEntityBroom, "normal registration selects production renderer");
        int mode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Framebuffer frame = new Framebuffer(SIZE, SIZE, true);
        boolean hide = mc.gameSettings.hideGUI;
        try {
            mc.gameSettings.hideGUI = false;
            aim(mc, 90);
            require(mc.objectMouseOver == null || mc.objectMouseOver.entityHit != broom, "native ray points away");
            byte[] base = raster(mc, frame, renderer, broom);
            require(painted(base) > 100, "production model renders below the name");
            image(mc, "broom-named-away.png", base);
            aim(mc, 0);
            if (mc.objectMouseOver == null || mc.objectMouseOver.entityHit != broom) {
                System.out.println(
                    "BROOM_PICK_DIAGNOSTIC ray=" + mc.thePlayer.getPosition(1)
                        + " look="
                        + mc.thePlayer.getLook(1)
                        + " box="
                        + broom.boundingBox
                        + " hit="
                        + mc.objectMouseOver
                        + " loaded="
                        + mc.theWorld.loadedEntityList.contains(broom));
            }
            require(
                mc.objectMouseOver != null && mc.objectMouseOver.entityHit == broom,
                "native ray actually selects broom");
            require(mc.pointedEntity == null, "vanilla living-only pointedEntity excludes the broom");
            byte[] named = raster(mc, frame, renderer, broom);
            image(mc, "broom-named-hover.png", named);
            System.out.println(
                "BROOM_FONT_DIAGNOSTIC changed=" + different(base, named)
                    + " gui="
                    + Minecraft.isGuiEnabled()
                    + " invisible="
                    + broom.isInvisibleToPlayer(mc.thePlayer)
                    + " rider="
                    + broom.riddenByEntity
                    + " maid="
                    + broom.getMaidPassenger()
                    + " name="
                    + broom.getCustomName()
                    + " distance="
                    + broom.getDistanceSqToEntity(mc.thePlayer));
            require(different(base, named) > 100, "hovered name adds actual font pixels");
            mc.gameSettings.hideGUI = true;
            require(Arrays.equals(base, raster(mc, frame, renderer, broom)), "hidden GUI suppresses name only");
            mc.gameSettings.hideGUI = false;
            broom.setInvisible(true);
            require(Arrays.equals(base, raster(mc, frame, renderer, broom)), "invisible broom suppresses name");
            broom.setInvisible(false);
            EntityMaid rider = new EntityMaid(mc.theWorld);
            rider.mountEntity(broom);
            require(broom.riddenByEntity == rider, "real mount installs the primary rider");
            require(Arrays.equals(base, raster(mc, frame, renderer, broom)), "primary rider suppresses name");
            rider.mountEntity(null);
            EntityBroomSeat seat = new EntityBroomSeat(mc.theWorld);
            mc.theWorld.addEntityToWorld(900002, rider);
            mc.theWorld.addEntityToWorld(900003, seat);
            // Actual tracking clients reconstruct the second mount from these synced watcher IDs.
            seat.getDataWatcher()
                .updateObject(20, broom.getEntityId());
            seat.getDataWatcher()
                .updateObject(21, rider.getEntityId());
            broom.getDataWatcher()
                .updateObject(21, seat.getEntityId());
            rider.mountEntity(seat);
            require(
                broom.riddenByEntity == null && broom.getMaidPassenger() == rider,
                "synced second seat exposes maid passenger");
            require(Arrays.equals(base, raster(mc, frame, renderer, broom)), "maid seat alone suppresses name");
            rider.mountEntity(null);
            broom.getDataWatcher()
                .updateObject(21, -1);
            mc.theWorld.removeEntityFromWorld(900002);
            mc.theWorld.removeEntityFromWorld(900003);
            // Keep the actual ray result while moving the camera: the native name helper also bounds stale picks.
            mc.thePlayer.setPosition(broom.posX + 64, broom.posY, broom.posZ);
            require(
                Arrays.equals(named, raster(mc, frame, renderer, broom)),
                "cached native pick includes the 64-block boundary");
            mc.thePlayer.setPosition(broom.posX + 65, broom.posY, broom.posZ);
            require(
                Arrays.equals(base, raster(mc, frame, renderer, broom)),
                "cached native pick hides beyond 64 blocks");
            image(mc, "broom-named-too-far.png", raster(mc, frame, renderer, broom));
            aim(mc, 0);
            require(Arrays.equals(named, raster(mc, frame, renderer, broom)), "returning near restores name");
            // Reload the unnamed snapshot into the same tracked instance; ordinary removals wait for a world tick.
            broom.readFromNBT(this.placed[1]);
            broom.setPosition(8.5, 90, 8.5);
            aim(mc, 0);
            require(
                broom.getCustomName()
                    .isEmpty(),
                "ordinary placed broom stays unnamed after NBT reload");
            require(
                mc.objectMouseOver != null && mc.objectMouseOver.entityHit == broom,
                "native ray also selects unnamed broom");
            byte[] blank = raster(mc, frame, renderer, broom);
            require(Arrays.equals(base, blank), "unnamed hovered broom never renders the default entity name");
            image(mc, "broom-unnamed-hover.png", blank);
            aim(mc, 90);
            require(
                Arrays.equals(blank, raster(mc, frame, renderer, broom)),
                "moving off unnamed broom retains only model");
        } finally {
            mc.gameSettings.hideGUI = hide;
            mc.theWorld.removeEntityFromWorld(900001);
            mc.theWorld.removeEntityFromWorld(900002);
            mc.theWorld.removeEntityFromWorld(900003);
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
    }

    private void aim(Minecraft mc, float yaw) {
        double eyeOffset = mc.thePlayer.getEyeHeight() - mc.thePlayer.getDefaultEyeHeight();
        mc.thePlayer.setPosition(8.5, 90.28125 - eyeOffset, 5.5);
        mc.thePlayer.prevPosX = mc.thePlayer.lastTickPosX = mc.thePlayer.posX;
        mc.thePlayer.prevPosY = mc.thePlayer.lastTickPosY = mc.thePlayer.posY;
        mc.thePlayer.prevPosZ = mc.thePlayer.lastTickPosZ = mc.thePlayer.posZ;
        mc.thePlayer.prevRotationYaw = mc.thePlayer.rotationYaw = yaw;
        mc.thePlayer.prevRotationPitch = mc.thePlayer.rotationPitch = 0;
        mc.renderViewEntity = mc.thePlayer;
        mc.entityRenderer.getMouseOver(1);
    }

    private byte[] raster(Minecraft mc, Framebuffer frame, Render renderer, EntityBroom broom) {
        RenderManager.instance.cacheActiveRenderInfo(
            mc.theWorld,
            mc.getTextureManager(),
            mc.fontRenderer,
            mc.thePlayer,
            mc.pointedEntity,
            mc.gameSettings,
            1);
        RenderManager.instance.playerViewY = 0;
        RenderManager.instance.playerViewX = 0;
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        frame.setFramebufferColor(0, 0, 0, 1);
        frame.framebufferClear();
        frame.bindFramebuffer(true);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-2, 2, -.5, 2.5, -10, 10);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        // The picked camera has yaw 0 (looks +Z); its world view includes this half-turn.
        GL11.glRotatef(180, 0, 1, 0);
        mc.entityRenderer.disableLightmap(0);
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_FOG);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glColor4f(1, 1, 1, 1);
        int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        renderer.doRender((Entity) broom, 0, 0, 0, 0, 0);
        require(depth == GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH), "production matrix stack balanced");
        require(GL11.glGetError() == GL11.GL_NO_ERROR, "production rendering leaves no GL error");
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

    private int different(byte[] a, byte[] b) {
        int count = 0;
        for (int i = 0; i < a.length; i += 4) if (a[i] != b[i] || a[i + 1] != b[i + 1] || a[i + 2] != b[i + 2]) ++count;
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
