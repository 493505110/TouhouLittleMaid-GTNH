package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

import com.github.tartaricacid.touhoulittlemaid.api.event.client.RenderMaidEvent;
import com.github.tartaricacid.touhoulittlemaid.client.resource.MaidModelPacks;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackTank;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidSchedule;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaid;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidConfig;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSkin;
import com.github.tartaricacid.touhoulittlemaid.gui.GuiMaidSound;
import com.github.tartaricacid.touhoulittlemaid.item.ItemKappaCompass;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Native GUI/Gecko checks and active-maid frame/tick sampling; optional full-pack execution. */
@Mod(
    modid = "tlm_client_smoke",
    name = "Maid client acceptance smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidClientSmoke {

    private final boolean performance = "performance".equals(System.getProperty("tlm.client.mode"));
    private final int count = Integer.getInteger("tlm.client.count", 50);
    private final boolean performanceWarmup = Boolean.getBoolean("tlm.client.warmup");
    private final int warmupTicks = Integer.getInteger("tlm.client.warmupTicks", 200);
    private final int warmupFrames = Integer.getInteger("tlm.client.warmupFrames", 120);
    private final int warmupSeconds = Integer.getInteger("tlm.client.warmupSeconds", 30);
    private final int sampleTicks = Integer.getInteger("tlm.client.sampleTicks", 200);
    private final List<EntityMaid> maids = new ArrayList<>();
    private EntityMaid maid;
    private EntityPlayer player;
    private WorldServer world;
    private int clientTicks;
    private volatile int worldTicks;
    private int guiPhase;
    private MaidEntityPlaceholderSmoke entityPlaceholderSmoke;
    private boolean entityPlaceholderSmokeDone;
    private long tickStart;
    private long totalTickNanos;
    private long peakTickNanos;
    private int samples;
    private double[][] movement;
    private volatile boolean sampleFrames;
    private volatile boolean done;
    private volatile boolean shutdownStarted;
    private volatile Throwable failure;
    private volatile int entityId = -1;
    private volatile UUID maidUuid;
    private volatile long frameStart;
    private volatile long frames;
    private volatile long maidRenderCalls;
    private volatile long framesWithMaids;
    private volatile int clientMaidCount;
    private int syncTicks;
    private volatile int visualSyncTicks;
    private EntityMaid camera;
    private boolean screenshotSaved;
    private int maidsThisFrame;
    private volatile boolean warmingUp;
    private volatile long warmupRenderedFrames;
    private volatile long warmupVisibleFrames;
    private long warmupStartNanos;
    private int sampleStartTick = -1;
    private long sampleStartNanos;
    private long sampleStartEpochMillis;
    private boolean worldScreenshotPending;
    private int worldRenderedFrames;
    private int originalMaidRenderCalls;
    private volatile boolean packReloadRequested;
    private volatile boolean packReloadPassed;
    private volatile long packReloadRevisionBefore;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if ("broom-hud".equals(System.getProperty("tlm.client.mode"))) return;
        if ("entity-placeholder".equals(System.getProperty("tlm.client.mode"))) {
            FMLCommonHandler.instance()
                .bus()
                .register(this);
            return;
        }
        if ("alignment".equals(System.getProperty("tlm.client.mode"))) {
            FMLCommonHandler.instance()
                .bus()
                .register(new MaidVisualSmoke());
            return;
        }
        require(
            warmupTicks > 0 && warmupFrames > 0 && warmupSeconds > 0 && sampleTicks > 0,
            "positive performance warmup and sample settings");
        MinecraftForge.EVENT_BUS.register(this);
        MaidReleaseParticleSmoke.register();
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done) return;
        if (event.phase == TickEvent.Phase.START) {
            tickStart = System.nanoTime();
            return;
        }
        try {
            world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            if (maid == null) {
                player = (EntityPlayer) world.playerEntities.get(0);
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                world.getGameRules()
                    .setOrCreateGameRule("doDaylightCycle", "false");
                world.setWorldTime(1000);
                for (int x = -3; x <= 3; x++)
                    for (int z = -3; z <= 3; z++) world.theChunkProviderServer.loadChunk(x, z);
                for (int x = -28; x <= 28; x++) for (int z = -28; z <= 28; z++) world.setBlock(x, 79, z, Blocks.stone);
                player.capabilities.isCreativeMode = true;
                player.setPositionAndUpdate(0.5, 80, 0.5);
                for (int index = 0; index < (performance ? count : 1); index++) {
                    EntityMaid next = new EntityMaid(world);
                    next.getRNG()
                        .setSeed(index);
                    next.setMaidOwner(player);
                    next.setSkinId("winefox");
                    next.setPosition((index % 10) - 4.5, 80, 5.5 + index / 10);
                    next.setSchedule(MaidSchedule.ALL);
                    next.setPickupEnabled(false);
                    require(world.spawnEntityInWorld(next), "spawn client test maid");
                    maids.add(next);
                }
                maid = maids.get(0);
                maidUuid = maid.getUniqueID();
                entityId = maid.getEntityId();
                if (!performance) {
                    player.inventory.setInventorySlotContents(
                        player.inventory.currentItem,
                        new ItemStack(ModItems.MAID_BACKPACK_SMALL));
                    require(maid.interact(player), "equip backpack with real owner");
                    require(
                        maid.getMaidBackpackId()
                            .equals("small_backpack"),
                        "small backpack equipped");
                    player.capabilities.isCreativeMode = false;
                    try {
                        MaidContentSmoke.run(world, player);
                        System.out.println("MAID_CONTENT_ALTAR_PASS");
                    } finally {
                        player.capabilities.isCreativeMode = true;
                    }
                    MaidReleaseParticleSmoke.release(world, player);
                    packReloadRevisionBefore = MaidModelPacks.revision();
                    MinecraftServer server = MinecraftServer.getServer();
                    int commandResult = server.getCommandManager()
                        .executeCommand(server, "tlm pack reload");
                    require(commandResult > 0, "operator pack reload command dispatches from the server console");
                    System.out.println(
                        "MAID_PACK_COMMAND_CLIENT_RELOAD_REQUEST commandResult=" + commandResult + " sender=server");
                    packReloadRequested = true;
                }
            }
            if (performance && clientMaidCount < count) {
                if (++syncTicks % 100 == 0) System.out.println(
                    "MAID_CLIENT_SYNC waiting=" + syncTicks + " server=" + maids.size() + " client=" + clientMaidCount);
                require(syncTicks < 1200, "all spawned maids reach the client count=" + clientMaidCount);
                return;
            }
            ++worldTicks;
            if (!performance) {
                require(
                    maid.isEntityAlive() && world.getEntityByID(entityId) == maid
                        && maidUuid.equals(maid.getUniqueID()),
                    "server visual target remains alive with the original identity");
                require(
                    maid.dimension == player.dimension && maid.getDistanceSqToEntity(player) < 80 * 80,
                    "server visual target remains within its registered tracking range");
                if (visualSyncTicks > 0 && worldTicks % 100 == 0) {
                    System.out.println(
                        "MAID_VISUAL_SYNC_SERVER id=" + entityId
                            + " uuid="
                            + maidUuid
                            + " dimension="
                            + maid.dimension
                            + " maid="
                            + maid.posX
                            + ","
                            + maid.posY
                            + ","
                            + maid.posZ
                            + " player="
                            + player.posX
                            + ","
                            + player.posY
                            + ","
                            + player.posZ
                            + " watching="
                            + world.getPlayerManager()
                                .isPlayerWatchingChunk((EntityPlayerMP) player, maid.chunkCoordX, maid.chunkCoordZ));
                }
            }
            if (performance) {
                double angle = worldTicks * 0.012;
                player.setPositionAndUpdate(8 * Math.cos(angle), 80, 8 * Math.sin(angle));
                long now = System.nanoTime();
                if (performanceWarmup && worldTicks == 1) {
                    warmupStartNanos = now;
                    warmingUp = true;
                    System.out.println(
                        "MAID_ACTIVE_PERFORMANCE_WARMUP_BEGIN epochMillis=" + System.currentTimeMillis()
                            + " nanoTime="
                            + now
                            + " requiredTicks="
                            + warmupTicks
                            + " requiredVisibleFrames="
                            + warmupFrames
                            + " requiredSeconds="
                            + warmupSeconds
                            + " sampleTicks="
                            + sampleTicks
                            + " clientMaids="
                            + clientMaidCount);
                }
                boolean warm = performanceWarmup
                    ? worldTicks >= warmupTicks && warmupVisibleFrames >= warmupFrames
                        && now - warmupStartNanos >= warmupSeconds * 1_000_000_000L
                    : worldTicks >= 200;
                if (sampleStartTick < 0 && warm) {
                    if (performanceWarmup) {
                        warmingUp = false;
                        System.out.println(
                            "MAID_ACTIVE_PERFORMANCE_WARMUP_END epochMillis=" + System.currentTimeMillis()
                                + " nanoTime="
                                + now
                                + " worldTicks="
                                + worldTicks
                                + " renderedFrames="
                                + warmupRenderedFrames
                                + " visibleFrames="
                                + warmupVisibleFrames
                                + " elapsedSeconds="
                                + (now - warmupStartNanos) / 1e9
                                + " clientMaids="
                                + clientMaidCount);
                    }
                    sampleStartTick = worldTicks;
                    sampleStartNanos = now;
                    sampleStartEpochMillis = System.currentTimeMillis();
                    System.out.println(
                        "MAID_ACTIVE_PERFORMANCE_SAMPLE_BEGIN epochMillis=" + sampleStartEpochMillis
                            + " nanoTime="
                            + sampleStartNanos
                            + " worldTicks="
                            + sampleStartTick
                            + " sampleTicks="
                            + sampleTicks
                            + " warmedUp="
                            + performanceWarmup);
                    sampleFrames = true;
                    movement = new double[maids.size()][3];
                    for (int index = 0; index < maids.size(); index++) {
                        movement[index][0] = maids.get(index).posX;
                        movement[index][1] = maids.get(index).posZ;
                    }
                }
                if (sampleStartTick >= 0 && worldTicks > sampleStartTick
                    && worldTicks <= sampleStartTick + sampleTicks) {
                    for (int index = 0; index < maids.size(); index++) {
                        EntityMaid next = maids.get(index);
                        double[] path = movement[index];
                        path[2] += Math.hypot(next.posX - path[0], next.posZ - path[1]);
                        path[0] = next.posX;
                        path[1] = next.posZ;
                    }
                    long nanos = System.nanoTime() - tickStart;
                    totalTickNanos += nanos;
                    peakTickNanos = Math.max(peakTickNanos, nanos);
                    samples++;
                }
                if (sampleStartTick >= 0 && worldTicks == sampleStartTick + sampleTicks) {
                    sampleFrames = false;
                    long sampleEndNanos = System.nanoTime();
                    long sampleEndEpochMillis = System.currentTimeMillis();
                    System.out.println(
                        "MAID_ACTIVE_PERFORMANCE_SAMPLE_END epochMillis=" + sampleEndEpochMillis
                            + " nanoTime="
                            + sampleEndNanos
                            + " worldTicks="
                            + worldTicks
                            + " samples="
                            + samples
                            + " frames="
                            + frames
                            + " framesWithMaids="
                            + framesWithMaids);
                    int moved = 0;
                    for (int index = 0; index < maids.size(); index++) {
                        EntityMaid next = maids.get(index);
                        require(next.isEntityAlive() && next.ticksExisted >= worldTicks - 10, "live ticking maid");
                        // A circular path may end near its starting X; measure actual planar travel.
                        if (movement[index][2] > 0.2) moved++;
                    }
                    double elapsed = (sampleEndNanos - (performanceWarmup ? sampleStartNanos : frameStart)) / 1e9;
                    String result = "count=" + count
                        + " moved="
                        + moved
                        + " samples="
                        + samples
                        + " averageMs="
                        + totalTickNanos / (samples * 1e6)
                        + " peakMs="
                        + peakTickNanos / 1e6
                        + " fps="
                        + frames / elapsed
                        + " averageMaidRenders="
                        + maidRenderCalls / (double) frames
                        + " framesWithMaids="
                        + framesWithMaids
                        + " frames="
                        + frames
                        + " elapsedSeconds="
                        + elapsed
                        + " mods="
                        + cpw.mods.fml.common.Loader.instance()
                            .getModList()
                            .size()
                        + " clientMaids="
                        + clientMaidCount
                        + " sampleStartEpochMillis="
                        + sampleStartEpochMillis
                        + " sampleEndEpochMillis="
                        + sampleEndEpochMillis
                        + " sampleStartNanos="
                        + sampleStartNanos
                        + " sampleEndNanos="
                        + sampleEndNanos
                        + " sampleStartTick="
                        + sampleStartTick
                        + " sampleEndTick="
                        + worldTicks
                        + " warmedUp="
                        + performanceWarmup;
                    Files.write(Paths.get("metrics.txt"), result.getBytes(StandardCharsets.UTF_8));
                    System.out.println("MAID_ACTIVE_PERFORMANCE_SAMPLE " + result);
                    require(moved >= Math.max(1, count * 9 / 10), "90% of maids actively follow moved=" + moved);
                    require(frames > 0 && frameStart > 0 && elapsed > 1, "client actually rendered during sampling");
                    require(framesWithMaids >= frames * 0.8, "maids visible in at least 80% of sampled frames");
                    System.out.println("MAID_ACTIVE_PERFORMANCE_PASS " + result);
                    done = true;
                }
            } else {
                if (worldTicks == 35) {
                    player.inventory
                        .setInventorySlotContents(player.inventory.currentItem, new ItemStack(Items.shears));
                    require(maid.interact(player), "remove backpack with real owner");
                    require(
                        maid.getMaidBackpackType()
                            .getId()
                            .equals("empty"),
                        "backpack removed");
                    maid.getMaidInventory()
                        .setInventorySlotContents(MaidInventory.MAIN_HAND, new ItemStack(Items.iron_sword));
                    maid.setSitting(true);
                    System.out.println("MAID_BACKPACK_COMPONENT_PASS");
                }
            }
        } catch (Throwable error) {
            fail(error);
        }
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) maidsThisFrame = 0;
        if (sampleFrames && event.phase == TickEvent.Phase.END) {
            if (frames++ == 0) frameStart = System.nanoTime();
            if (maidsThisFrame > 0) framesWithMaids++;
        }
        if (warmingUp && event.phase == TickEvent.Phase.END && clientMaidCount >= count) {
            warmupRenderedFrames++;
            if (maidsThisFrame > 0) warmupVisibleFrames++;
        }
        if (worldScreenshotPending && event.phase == TickEvent.Phase.END) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.currentScreen == null && mc.theWorld != null
                && ++worldRenderedFrames >= 2
                && originalMaidRenderCalls > 0) {
                try {
                    ScreenShotHelper.saveScreenshot(
                        mc.mcDataDir,
                        "world-scene.png",
                        mc.displayWidth,
                        mc.displayHeight,
                        mc.getFramebuffer());
                    screenshotSaved = true;
                    worldScreenshotPending = false;
                    System.out.println(
                        "MAID_WORLD_SCREENSHOT_PASS renderedFrames=" + worldRenderedFrames
                            + " originalMaidRenders="
                            + originalMaidRenderCalls
                            + " guiClosed=true");
                    done = true;
                } catch (Throwable error) {
                    fail(error);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void maidRendered(RenderMaidEvent event) {
        if ((sampleFrames || warmingUp) && event.getMaid()
            .getAnimatable()
            .getCurrentModel() != null) {
            maidsThisFrame++;
            if (sampleFrames) maidRenderCalls++;
        }
        if (worldScreenshotPending && maidUuid.equals(
            event.getMaid()
                .getUniqueID())
            && event.getMaid()
                .getAnimatable()
                .getCurrentModel() != null)
            originalMaidRenderCalls++;
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || shutdownStarted) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 4;
            if ("entity-placeholder".equals(System.getProperty("tlm.client.mode"))) {
                if (++clientTicks < 80) return;
                new MaidEntityPlaceholderSmoke().tick(mc);
                Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                mc.shutdown();
                return;
            }
            if (!performance && mc.theWorld != null) MaidReleaseParticleSmoke.install(mc);
            if (++clientTicks == 40) {
                mc.launchIntegratedServer(
                    "MaidAcceptance-" + System.currentTimeMillis(),
                    "Maid acceptance",
                    new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            }
            if (mc.theWorld != null && mc.thePlayer != null) {
                if (packReloadRequested && !packReloadPassed && MaidModelPacks.revision() > packReloadRevisionBefore) {
                    packReloadPassed = true;
                    System.out.println("MAID_PACK_COMMAND_CLIENT_RELOAD_PASS revision=" + MaidModelPacks.revision());
                }
                if (performance) {
                    mc.displayGuiScreen(null);
                    mc.gameSettings.hideGUI = true;
                    int loadedMaids = 0;
                    for (Object entity : mc.theWorld.loadedEntityList) {
                        if (entity instanceof EntityMaid next && next.isEntityAlive()) {
                            loadedMaids++;
                        }
                    }
                    clientMaidCount = loadedMaids;
                    // Keep the whole circular follow course in a fixed view, independently
                    // of player teleport packets and nearby followers crossing the player.
                    if (camera == null || camera.worldObj != mc.theWorld) camera = new EntityMaid(mc.theWorld);
                    camera.setPositionAndRotation(0, 94, 25, 180, 30);
                    camera.prevPosX = camera.lastTickPosX = camera.posX;
                    camera.prevPosY = camera.lastTickPosY = camera.posY;
                    camera.prevPosZ = camera.lastTickPosZ = camera.posZ;
                    camera.prevRotationYaw = camera.rotationYaw;
                    camera.prevRotationPitch = camera.rotationPitch;
                    mc.renderViewEntity = camera;
                    mc.gameSettings.thirdPersonView = 0;
                } else if (worldTicks >= 50 && guiPhase == 0
                    && !(mc.theWorld.getEntityByID(entityId) instanceof EntityMaid)) {
                        if (++visualSyncTicks % 100 == 0) {
                            System.out.println(
                                "MAID_VISUAL_SYNC_WAIT ticks=" + visualSyncTicks
                                    + " id="
                                    + entityId
                                    + " uuid="
                                    + maidUuid
                                    + " clientEntity="
                                    + mc.theWorld.getEntityByID(entityId)
                                    + " dimension="
                                    + mc.thePlayer.dimension
                                    + " player="
                                    + mc.thePlayer.posX
                                    + ","
                                    + mc.thePlayer.posY
                                    + ","
                                    + mc.thePlayer.posZ);
                        }
                        require(visualSyncTicks < 1200, "original visual target reaches the client before timeout");
                    } else if (!worldScreenshotPending && worldTicks >= 50 && clientTicks % 20 == 0) {
                        if (!entityPlaceholderSmokeDone) {
                            if (entityPlaceholderSmoke == null)
                                entityPlaceholderSmoke = new MaidEntityPlaceholderSmoke();
                            entityPlaceholderSmoke.tick(mc);
                            entityPlaceholderSmokeDone = true;
                        }
                        if (guiPhase > 0) ScreenShotHelper
                            .saveScreenshot(mc.mcDataDir, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                        EntityMaid clientMaid = (EntityMaid) mc.theWorld.getEntityByID(entityId);
                        require(clientMaid != null, "spawn reaches client");
                        require(maidUuid.equals(clientMaid.getUniqueID()), "original maid UUID reaches client");
                        GuiScreen screen;
                        switch (guiPhase++) {
                            case 0:
                                require(
                                    clientMaid.getHeldItem() != null && clientMaid.getHeldItem()
                                        .getItem() == Items.iron_sword,
                                    "equipment reaches client");
                                GeckoKeyframeSmoke.run(clientMaid);
                                MaidLocatorSmoke.run(clientMaid);
                                MaidGarageKitParticleSmoke.runChecks(mc);
                                screen = new GuiMaid(mc.thePlayer.inventory, clientMaid);
                                break;
                            case 1:
                                screen = new GuiMaidConfig(mc.thePlayer.inventory, clientMaid);
                                break;
                            case 2:
                                screen = new GuiMaidSkin(clientMaid);
                                break;
                            case 3:
                                screen = new GuiMaidSound(clientMaid);
                                break;
                            default:
                                mc.displayGuiScreen(null);
                                worldScreenshotPending = true;
                                screen = null;
                                break;
                        }
                        if (screen != null) {
                            mc.displayGuiScreen(screen);
                            require(mc.currentScreen == screen, "open native GUI");
                            System.out.println(
                                "MAID_GUI_PASS " + screen.getClass()
                                    .getSimpleName());
                        }
                    }
                if (worldScreenshotPending) {
                    EntityMaid target = (EntityMaid) mc.theWorld.getEntityByID(entityId);
                    require(
                        target != null && maidUuid.equals(target.getUniqueID()),
                        "original world screenshot target");
                    if (camera == null || camera.worldObj != mc.theWorld) camera = new EntityMaid(mc.theWorld);
                    camera.setPositionAndRotation(target.posX, target.posY + 1.6, target.posZ + 4, 180, 10);
                    camera.prevPosX = camera.lastTickPosX = camera.posX;
                    camera.prevPosY = camera.lastTickPosY = camera.posY;
                    camera.prevPosZ = camera.lastTickPosZ = camera.posZ;
                    camera.prevRotationYaw = camera.rotationYaw;
                    camera.prevRotationPitch = camera.rotationPitch;
                    mc.renderViewEntity = camera;
                    mc.gameSettings.thirdPersonView = 0;
                    mc.gameSettings.hideGUI = true;
                }
            }
            if (done) {
                if (failure == null && !performance && !MaidReleaseParticleSmoke.isPassed()) {
                    require(clientTicks < 18000, "client particle acceptance timeout");
                    return;
                }
                if (!screenshotSaved) {
                    ScreenShotHelper
                        .saveScreenshot(mc.mcDataDir, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                    screenshotSaved = true;
                }
                if (failure == null) {
                    if (!performance) {
                        MaidReleaseParticleSmoke.requirePassed();
                        checkItemTooltips(mc);
                        require(packReloadPassed, "pack command reloads client model metadata");
                    }
                    Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                    System.out
                        .println("MAID_CLIENT_COMPLETE_PASS mode=" + System.getProperty("tlm.client.mode", "visual"));
                }
                shutdownStarted = true;
                MaidReleaseParticleSmoke.restore(mc);
                mc.shutdown();
                return;
            }
            require(clientTicks < 18000, "client acceptance timeout");
        } catch (Throwable error) {
            fail(error);
            shutdownStarted = true;
            mc.shutdown();
            return;
        }
    }

    private void fail(Throwable error) {
        error.printStackTrace();
        System.out.println("MAID_CLIENT_FAIL worldTicks=" + worldTicks + " guiPhase=" + guiPhase);
        failure = error;
        done = true;
    }

    private static void checkItemTooltips(Minecraft mc) {
        List<String> lines = new ArrayList<>();
        ModItems.CHAIR.addInformation(new ItemStack(ModItems.CHAIR), mc.thePlayer, lines, false);
        require(
            lines.size() == 3 && !lines.get(2)
                .contains("tooltips."),
            "translated chair GUI hint");
        lines.clear();
        ItemStack tank = new ItemStack(ModItems.TANK_BACKPACK);
        ModItems.TANK_BACKPACK.addInformation(tank, mc.thePlayer, lines, false);
        require(lines.isEmpty() && !tank.hasTagCompound(), "untagged tank has no fluid line");
        BackpackTank.writeToItem(tank, new FluidStack(FluidRegistry.WATER, 2500));
        ModItems.TANK_BACKPACK.addInformation(tank, mc.thePlayer, lines, false);
        require(
            lines.size() == 1 && lines.get(0)
                .contains("2500")
                && !lines.get(0)
                    .contains("/"),
            "tank amount");
        lines.clear();
        ItemStack compass = new ItemStack(ModItems.KAPPA_COMPASS);
        ItemKappaCompass.addDimension(0, compass);
        ItemKappaCompass.addPoint(ItemKappaCompass.WORK, 1, 2, 3, compass);
        ItemKappaCompass.addPoint(ItemKappaCompass.IDLE, 4, 5, 6, compass);
        ItemKappaCompass.addPoint(ItemKappaCompass.REST, 7, 8, 9, compass);
        ModItems.KAPPA_COMPASS.addInformation(compass, mc.thePlayer, lines, false);
        require(
            lines.size() == 9 && lines.get(4)
                .isEmpty(),
            "compass separator");
        int index = 0;
        for (EnumChatFormatting color : new EnumChatFormatting[] { EnumChatFormatting.GOLD, EnumChatFormatting.RED,
            EnumChatFormatting.GREEN, EnumChatFormatting.BLUE }) {
            require(
                lines.get(index++)
                    .startsWith(color.toString()),
                "compass row color " + color);
        }
        System.out.println("MAID_ITEM_TOOLTIPS_PASS chair=true tank=true compass=true");
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
