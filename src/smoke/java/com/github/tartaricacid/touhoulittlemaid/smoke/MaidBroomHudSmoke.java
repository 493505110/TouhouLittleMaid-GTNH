package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.RenderGameOverlayEvent;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBroom;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Native integrated-client acceptance for the broom unable-to-fly HUD. */
@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_broom_hud_smoke",
    name = "Broom HUD acceptance smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBroomHudSmoke {

    private volatile EntityBroom serverBroom;
    private volatile int broomId = -1;
    private volatile boolean addMaid;
    private volatile boolean maidAdded;
    private volatile Throwable serverFailure;
    private int ticks;
    private int emptyBroomFrames;
    private int occupiedBroomFrames;
    private int phase;
    private int delay;
    private int resumeFrames;
    private boolean done;
    private boolean interacted;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (!"broom-hud".equals(System.getProperty("tlm.client.mode"))) return;
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            EntityPlayer owner = (EntityPlayer) world.playerEntities.get(0);
            world.getGameRules()
                .setOrCreateGameRule("doMobSpawning", "false");
            if (serverBroom == null) {
                serverBroom = new EntityBroom(world, owner.posX, owner.posY, owner.posZ);
                serverBroom.setOwner(
                    owner.getUniqueID()
                        .toString());
                require(world.spawnEntityInWorld(serverBroom), "spawn empty broom");
                broomId = serverBroom.getEntityId();
            }
            if (addMaid && !maidAdded) {
                EntityMaid maid = new EntityMaid(world);
                maid.setMaidOwner(owner);
                maid.setSitting(false);
                maid.setPickupEnabled(false);
                maid.setPosition(serverBroom.posX, serverBroom.posY, serverBroom.posZ);
                require(world.spawnEntityInWorld(maid), "spawn owned maid for broom seat");
                maidAdded = true;
            }
        } catch (Throwable failure) {
            serverFailure = failure;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void overlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.CROSSHAIRS) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || !(mc.thePlayer.ridingEntity instanceof EntityBroom broom)) return;
        if (broom.getMaidPassenger() == null) emptyBroomFrames++;
        else occupiedBroomFrames++;
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            mc.gameSettings.hideGUI = phase == 1;
            mc.gameSettings.thirdPersonView = 0;
            if (ticks == 40) mc.launchIntegratedServer(
                "BroomHud-" + System.currentTimeMillis(),
                "Broom HUD acceptance",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (ticks % 200 == 0) System.out.println(
                "MAID_BROOM_HUD_STATE phase=" + phase
                    + " broom="
                    + broomId
                    + " rider="
                    + (mc.thePlayer == null ? "none" : mc.thePlayer.ridingEntity)
                    + " emptyFrames="
                    + emptyBroomFrames
                    + " occupiedFrames="
                    + occupiedBroomFrames);
            require(ticks < 3600, "broom HUD smoke timeout");
            if (serverFailure != null) throw new AssertionError("broom HUD integrated server", serverFailure);
            if (!interacted && mc.thePlayer != null
                && mc.thePlayer.ticksExisted > 40
                && mc.theWorld.getEntityByID(broomId) instanceof EntityBroom target) {
                require(
                    mc.playerController.interactWithEntitySendPacket(mc.thePlayer, target),
                    "native broom interaction");
                interacted = true;
            }
            if (mc.thePlayer == null || !(mc.thePlayer.ridingEntity instanceof EntityBroom broom)) return;
            if (phase == 0 && emptyBroomFrames >= 20) {
                require(broom.getMaidPassenger() == null, "first view is rider-only broom");
                screenshot(mc, "broom-hud-empty.png");
                phase = 1;
            } else if (phase == 1 && ++delay >= 30) {
                require(broom.getMaidPassenger() == null, "F1 view remains rider-only broom");
                screenshot(mc, "broom-hud-hidden.png");
                resumeFrames = emptyBroomFrames;
                phase = 2;
            } else if (phase == 2 && emptyBroomFrames >= resumeFrames + 20) {
                screenshot(mc, "broom-hud-restored.png");
                addMaid = true;
                phase = 3;
            } else if (phase == 3 && broom.getMaidPassenger() != null && occupiedBroomFrames >= 20) {
                screenshot(mc, "broom-hud-occupied.png");
                Files.write(Paths.get("result.txt"), "PASS".getBytes(StandardCharsets.UTF_8));
                System.out.println(
                    "MAID_BROOM_HUD_PASS emptyFrames=" + emptyBroomFrames + " occupiedFrames=" + occupiedBroomFrames);
                done = true;
                mc.shutdown();
            }
        } catch (Throwable failure) {
            System.out.println("MAID_BROOM_HUD_FAIL phase=" + phase);
            failure.printStackTrace();
            done = true;
            mc.shutdown();
        }
    }

    private static void screenshot(Minecraft mc, String name) throws Exception {
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        Path path = mc.mcDataDir.toPath()
            .resolve("screenshots")
            .resolve(name);
        require(Files.isRegularFile(path), "screenshot saved: " + name);
        BufferedImage image = ImageIO.read(path.toFile());
        require(
            image != null && image.getWidth() == mc.displayWidth && image.getHeight() == mc.displayHeight,
            "readable framebuffer screenshot: " + name);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
