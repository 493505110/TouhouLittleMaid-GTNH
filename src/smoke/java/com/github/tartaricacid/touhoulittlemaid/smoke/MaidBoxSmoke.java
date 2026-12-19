package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.shader.Framebuffer;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import com.github.tartaricacid.touhoulittlemaid.client.model.bedrock.StaticGeoModelLoader;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.RenderEntityBox;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBox;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Real client frames and integrated-server box interactions; excluded from the distribution JAR. */
@Mod(
    modid = "tlm_box_smoke",
    name = "Maid box smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBoxSmoke {

    private EntityBox box;
    private EntityBox restored;
    private EntityPlayer player;
    private WorldServer world;
    private volatile int boxId = -1;
    private volatile int restoredId = -1;
    private volatile int request;
    private volatile int applied;
    private volatile int worldTicks;
    private volatile boolean serverDone;
    private volatile Throwable failure;
    private int baselinePaper;
    private int ticks;
    private int phase;
    private int animationSamples;
    private boolean interpolation;
    private boolean finished;
    private float previousProgress;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || failure != null || finished) return;
        try {
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            if (box == null) setup();
            worldTicks++;
            if (request != applied) {
                if (request == 1) {
                    int before = maidCount();
                    require(box.interactFirst(player) && box.getStage() == EntityBox.OPEN, "first click opens lid");
                    require(maidCount() == before + 1, "first click summons one maid");
                    for (Object value : world.loadedEntityList) if (value instanceof EntityMaid maid) {
                        maid.setPickupEnabled(false);
                        maid.setSitting(true);
                    }
                } else if (request == 2) {
                    int before = maidCount();
                    require(box.interactFirst(player) && box.getStage() == EntityBox.COLLAPSED, "second click unfolds");
                    require(maidCount() == before, "second click does not summon again");
                } else if (request == 3) {
                    NBTTagCompound tag = new NBTTagCompound();
                    box.writeToNBT(tag);
                    UUID id = UUID.randomUUID();
                    tag.setLong("UUIDMost", id.getMostSignificantBits());
                    tag.setLong("UUIDLeast", id.getLeastSignificantBits());
                    restored = new EntityBox(world);
                    restored.readFromNBT(tag);
                    require(restored.getCollapseProgress(0) == 0 && !tag.hasKey("CollapseTicks"), "reload resets age");
                    // Exercise legacy progress migration and a late tracker at the live box's age.
                    tag.removeTag("TextureIndex");
                    tag.setInteger("Color", box.getColorIndex());
                    tag.setInteger("CollapseTicks", Math.round(box.getCollapseProgress(0) * 60));
                    restored.readFromNBT(tag);
                    require(
                        Math.abs(restored.getCollapseProgress(0) - box.getCollapseProgress(0)) < 0.0001F,
                        "NBT preserves in-progress unfolding");
                    restored.setPosition(6.5, 80, 4.5);
                    require(world.spawnEntityInWorld(restored), "late-tracked restored box spawns");
                    restoredId = restored.getEntityId();
                    System.out.println("MAID_BOX_NBT_RESTORE_PASS age=" + tag.getInteger("CollapseTicks"));
                } else if (request == 4) {
                    if (box.getCollapseProgress(0) < 1) return;
                    require(box.getCollapseProgress(0) == 1, "animation reaches upstream end angle");
                    require(box.interactFirst(player) && box.isDead, "third click clears box");
                    require(paperCount() == baselinePaper + 1, "manual cleanup drops one paper");
                    box.interactFirst(player);
                    require(paperCount() == baselinePaper + 1, "repeated interaction does not duplicate paper");
                }
                applied = request;
            }
            if (applied == 4 && restored.isDead && !serverDone) {
                require(paperCount() == baselinePaper + 2, "automatic cleanup drops exactly one more paper");
                serverDone = true;
                System.out.println("MAID_BOX_INTERACTION_PASS summon=1 stages=3 manualPaper=1 automaticPaper=1");
            }
        } catch (Throwable error) {
            fail(error);
        }
    }

    private void setup() {
        player = (EntityPlayer) world.playerEntities.get(0);
        world.getGameRules()
            .setOrCreateGameRule("doMobSpawning", "false");
        world.getGameRules()
            .setOrCreateGameRule("doDaylightCycle", "false");
        world.setWorldTime(6000);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) world.theChunkProviderServer.loadChunk(x, z);
        for (int x = -12; x <= 16; x++) for (int z = -12; z <= 16; z++) world.setBlock(x, 79, z, Blocks.stone);
        player.setPositionAndUpdate(0.5, 80, -5.5);
        box = new EntityBox(world);
        box.setPosition(0.5, 80, 4.5);
        baselinePaper = paperCount();
        require(world.spawnEntityInWorld(box), "box spawns");
        boxId = box.getEntityId();
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || finished) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            require(failure == null, "server checks passed");
            mc.gameSettings.pauseOnLostFocus = false;
            if (++ticks == 40) mc.launchIntegratedServer(
                "MaidBox-" + System.currentTimeMillis(),
                "Maid box regression",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(ticks < 2400, "box regression timeout phase=" + phase);
            if (mc.theWorld == null || mc.thePlayer == null || worldTicks < 30 || boxId < 0) return;
            mc.displayGuiScreen(null);
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.rotationPitch = 0;
            EntityBox client = (EntityBox) mc.theWorld.getEntityByID(boxId);
            if (phase == 0 && client != null) {
                require(client.getStage() == EntityBox.CLOSED, "initial stage synchronized");
                require(
                    RenderManager.instance.getEntityRenderObject(client) instanceof RenderEntityBox,
                    "real entity renderer registered");
                gallery();
                request = 1;
                phase = 1;
            } else if (phase == 1 && client != null && client.getStage() == EntityBox.OPEN) {
                require(client.getCollapseProgress(0) == 0, "open lid retains upright sides");
                request = 2;
                phase = 2;
            } else if (phase == 2 && client != null && client.getStage() == EntityBox.COLLAPSED) {
                float progress = client.getCollapseProgress(0.5F);
                require(progress + 0.0001F >= previousProgress, "client unfolding remains monotonic");
                previousProgress = progress;
                if (progress > 0.05F && progress < 0.95F) animationSamples++;
                if (client.getCollapseProgress(0.75F) > client.getCollapseProgress(0.25F)) interpolation = true;
                if (request == 2 && progress > 0.35F) request = 3;
                EntityBox late = restoredId < 0 ? null : (EntityBox) mc.theWorld.getEntityByID(restoredId);
                if (late != null) {
                    require(late.getCollapseProgress(0) > 0.25F, "late tracker starts at saved animation age");
                    require(
                        Math.abs(late.getCollapseProgress(0) - progress) < 0.15F,
                        "late tracker agrees with live box");
                    if (progress == 1) {
                        require(animationSamples >= 10 && interpolation, "real ticks and partial-frame interpolation");
                        request = 4;
                        phase = 3;
                        System.out.println(
                            "MAID_BOX_ANIMATION_SYNC_PASS samples=" + animationSamples
                                + " lateTracker=true partialTicks=true");
                    }
                }
            } else if (phase == 3 && serverDone && client == null && mc.theWorld.getEntityByID(restoredId) == null) {
                Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                System.out.println("MAID_BOX_SMOKE_PASS");
                finished = true;
                mc.shutdown();
            }
        } catch (Throwable error) {
            fail(error);
            finished = true;
            mc.shutdown();
        }
    }

    private void gallery() throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        require(OpenGlHelper.isFramebufferEnabled(), "native framebuffer supported");
        ResourceLocation geometry = new ResourceLocation("touhou_little_maid", "models/bedrock/entity/cake_box.json");
        require(StaticGeoModelLoader.get(geometry) != null, "upstream cake box geometry loads");
        RenderEntityBox renderer = new RenderEntityBox();
        renderer.setRenderManager(RenderManager.instance);
        int width = 1280;
        int height = 1760;
        int matrixMode = GL11.glGetInteger(GL11.GL_MATRIX_MODE);
        Framebuffer frame = new Framebuffer(width, height, true);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        Set<Long> colors = new HashSet<>();
        try {
            frame.setFramebufferColor(0.18F, 0.20F, 0.23F, 1);
            frame.framebufferClear();
            frame.bindFramebuffer(true);
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glLoadIdentity();
            GL11.glOrtho(0, width, height, 0, -1000, 1000);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glLoadIdentity();
            for (int color = 0; color < 8; color++) {
                ResourceLocation texture = new ResourceLocation(
                    "touhou_little_maid",
                    "textures/bedrock/entity/cake_box/cake_box_" + color + ".png");
                Set<Integer> sourcePalette = new HashSet<>();
                try (java.io.InputStream stream = mc.getResourceManager()
                    .getResource(texture)
                    .getInputStream()) {
                    BufferedImage image = ImageIO.read(stream);
                    require(
                        image != null && image.getWidth() == 256 && image.getHeight() == 256,
                        "original texture " + color);
                    for (int py = 0; py < image.getHeight(); py++) for (int px = 0; px < image.getWidth(); px++) {
                        int argb = image.getRGB(px, py);
                        if ((argb >>> 24) > 25) sourcePalette.add(argb & 0xFFFFFF);
                    }
                }
                Set<Long> stages = new HashSet<>();
                for (int stage = 0; stage < 4; stage++) {
                    EntityBox preview = new EntityBox(mc.theWorld);
                    NBTTagCompound tag = new NBTTagCompound();
                    preview.writeToNBT(tag);
                    tag.removeTag("TextureIndex");
                    tag.setInteger("OpenStage", Math.min(stage, EntityBox.COLLAPSED));
                    tag.setInteger("Color", color);
                    tag.setInteger("CollapseTicks", stage == 2 ? 30 : stage == 3 ? 60 : 0);
                    preview.readFromNBT(tag);
                    int x = stage * 320;
                    int y = color * 220;
                    GL11.glPushMatrix();
                    try {
                        GL11.glTranslatef(x + 160, y + 180, 0);
                        GL11.glScalef(48, -48, 48);
                        GL11.glRotatef(20, 1, 0, 0);
                        GL11.glRotatef(-30, 0, 1, 0);
                        GL11.glEnable(GL11.GL_DEPTH_TEST);
                        GL11.glEnable(GL11.GL_TEXTURE_2D);
                        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                        boolean lighting = GL11.glIsEnabled(GL11.GL_LIGHTING);
                        boolean culling = GL11.glIsEnabled(GL11.GL_CULL_FACE);
                        renderer.doRender(preview, 0, 0, 0, 0, 0);
                        require(
                            lighting == GL11.glIsEnabled(GL11.GL_LIGHTING)
                                && culling == GL11.glIsEnabled(GL11.GL_CULL_FACE),
                            "renderer restores GL enable state");
                    } finally {
                        GL11.glPopMatrix();
                    }
                    ByteBuffer pixels = BufferUtils.createByteBuffer(320 * 220 * 4);
                    GL11.glReadPixels(x, height - y - 220, 320, 220, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
                    long hash = 0xcbf29ce484222325L;
                    Set<Integer> tones = new HashSet<>();
                    Set<Integer> sampledPalette = new HashSet<>();
                    int texturedPixels = 0;
                    for (int i = 0; i < pixels.capacity(); i += 4) {
                        int rgb = (pixels.get(i) & 255) << 16 | (pixels.get(i + 1) & 255) << 8
                            | pixels.get(i + 2) & 255;
                        tones.add(rgb);
                        if (sourcePalette.contains(rgb)) {
                            sampledPalette.add(rgb);
                            texturedPixels++;
                        }
                        hash = (hash ^ rgb) * 0x100000001b3L;
                    }
                    if (tones.size() <= 8) {
                        ScreenShotHelper.saveScreenshot(
                            mc.mcDataDir,
                            "box-palette-diagnostic-" + color + "-" + stage + ".png",
                            width,
                            height,
                            frame);
                        System.out.println(
                            "MAID_BOX_PALETTE_DIAGNOSTIC color=" + color
                                + " stage="
                                + stage
                                + " sourceColors="
                                + sourcePalette.size()
                                + " nativeColors="
                                + tones.size()
                                + " sourceMatches="
                                + sampledPalette.size()
                                + " texturedPixels="
                                + texturedPixels);
                    }
                    require(
                        texturedPixels > 64 && sampledPalette.size() >= Math.min(2, sourcePalette.size()),
                        "native pixels match actual texture palette color=" + color + " stage=" + stage);
                    require(stages.add(hash), "four distinct rendered stages color=" + color);
                    if (stage == 0) require(colors.add(hash), "eight distinct rendered textures");
                    mc.fontRenderer.drawString(
                        "texture " + color
                            + " / "
                            + new String[] { "closed", "lid open", "unfold 50%", "unfold 100%" }[stage],
                        x + 8,
                        y + 8,
                        0xFFFFFF);
                    require(GL11.glGetError() == GL11.GL_NO_ERROR, "native box GL state");
                }
            }
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "box-stages.png", width, height, frame);
            System.out
                .println("MAID_BOX_RENDER_PASS textures=8 stages=4 nativeFrames=32 uniquePixels=true glRestored=true");
        } catch (Exception | AssertionError failure) {
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, "box-stages-failed.png", width, height, frame);
            throw failure;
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

    private int maidCount() {
        int count = 0;
        for (Object value : world.loadedEntityList) if (value instanceof EntityMaid maid && !maid.isDead) count++;
        return count;
    }

    private int paperCount() {
        int count = 0;
        for (Object value : world.loadedEntityList) if (value instanceof EntityItem item && !item.isDead
            && item.getEntityItem()
                .getItem() == Items.paper)
            count += item.getEntityItem().stackSize;
        return count;
    }

    private void fail(Throwable error) {
        error.printStackTrace();
        failure = error;
        System.out.println("MAID_BOX_SMOKE_FAIL phase=" + phase);
    }

    private static void require(boolean state, String note) {
        if (!state) throw new AssertionError(note);
    }
}
