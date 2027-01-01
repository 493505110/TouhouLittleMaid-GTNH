package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.common.MinecraftForge;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/** MIT. Actual Forge hand-render events and native saddle packets with frame-complete captures. */
@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_carry_hand_smoke",
    name = "Carried maid first-person hand smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidCarryHandSmoke {

    private final List<String> observations = new ArrayList<String>();
    private final List<String> failures = new ArrayList<String>();
    private final int[] frames = new int[3];
    private final int[] canceledFrames = new int[3];
    private volatile int maidId = -1;
    private volatile int worldTicks;
    private volatile Throwable serverFailure;
    private int ticks;
    private int phase;
    private int busChecks;
    private int settleTicks;
    private boolean probing;
    private boolean done;
    private String pendingShot;
    private String lastShot;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (this.done || this.serverFailure != null || event.phase != TickEvent.Phase.END) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (world.playerEntities.isEmpty()) return;
            if (this.maidId < 0) {
                EntityPlayer owner = (EntityPlayer) world.playerEntities.get(0);
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                world.getGameRules()
                    .setOrCreateGameRule("doDaylightCycle", "false");
                world.setWorldTime(6000);
                for (int x = -1; x <= 1; x++)
                    for (int z = -1; z <= 1; z++) world.theChunkProviderServer.loadChunk(x, z);
                for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) world.setBlock(x, 79, z, Blocks.stone);
                owner.capabilities.isCreativeMode = true;
                owner.setPositionAndUpdate(0.5D, 80, 0.5D);
                owner.inventory.setInventorySlotContents(0, new ItemStack(Items.diamond_sword));
                owner.inventory.setInventorySlotContents(1, new ItemStack(Items.saddle));
                EntityMaid maid = new EntityMaid(world);
                maid.setMaidOwner(owner);
                maid.setPickupEnabled(false);
                maid.setRideable(true);
                maid.setSitting(true);
                maid.setPosition(0.5D, 80, 2.0D);
                require(world.spawnEntityInWorld(maid), "spawn real owned maid");
                this.maidId = maid.getEntityId();
            }
            ++this.worldTicks;
        } catch (Throwable failure) {
            this.serverFailure = failure;
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public void hand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (this.done || this.probing || mc.thePlayer == null || this.maidId < 0 || this.worldTicks < 40) return;
        int state = mc.thePlayer.riddenByEntity instanceof EntityMaid ? 1 : this.phase >= 4 ? 2 : 0;
        ++this.frames[state];
        if (event.isCanceled()) ++this.canceledFrames[state];
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.ticks;
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.limitFramerate = 120;
            mc.gameSettings.renderDistanceChunks = 3;
            mc.gameSettings.thirdPersonView = 0;
            mc.gameSettings.hideGUI = false;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "CarryHand-" + System.currentTimeMillis(),
                "Carried maid hand acceptance",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            require(this.ticks < 3600, "carry-hand timeout phase=" + this.phase);
            if (this.serverFailure != null) throw new AssertionError("integrated server", this.serverFailure);
            if (mc.theWorld == null || mc.thePlayer == null
                || this.worldTicks < 40
                || !(mc.theWorld.getEntityByID(this.maidId) instanceof EntityMaid maid)) return;
            mc.displayGuiScreen(null);
            mc.thePlayer.rotationYaw = 0;
            mc.thePlayer.rotationPitch = 10;
            if (this.busChecks == 0) {
                record(
                    "START label=" + System.getProperty("tlm.carry.hand.case", "fixed")
                        + " actualForgeBus=true nativeSaddlePackets=true");
                probe(mc, "none", null, false);
                probe(mc, "ordinary_passenger", new EntityPig(mc.theWorld), false);
                probe(mc, "maid_passenger", maid, true);
            }
            if (this.phase == 0 && this.frames[0] >= 20) {
                this.pendingShot = "01-before-carry.png";
                this.phase = 1;
            } else if (this.phase == 1 && "01-before-carry.png".equals(this.lastShot)) {
                mc.thePlayer.inventory.currentItem = 1;
                require(
                    mc.thePlayer.getHeldItem() != null && mc.thePlayer.getHeldItem()
                        .getItem() == Items.saddle,
                    "real saddle slot synced from integrated server");
                require(
                    mc.playerController.interactWithEntitySendPacket(mc.thePlayer, maid),
                    "native entity interaction packet");
                this.phase = 2;
            } else if (this.phase == 2 && mc.thePlayer.riddenByEntity == maid) {
                require(maid.ridingEntity == mc.thePlayer, "native mounted state synchronized in both directions");
                mc.thePlayer.inventory.currentItem = 0;
                if (++this.settleTicks >= 15 && this.frames[1] >= 20) {
                    this.pendingShot = "02-carrying.png";
                    this.settleTicks = 0;
                    this.phase = 3;
                }
            } else if (this.phase == 3 && "02-carrying.png".equals(this.lastShot)) {
                mc.thePlayer.inventory.currentItem = 1;
                // This method sends C08 even if the saddle's client callback returns its original stack.
                mc.playerController.sendUseItem(mc.thePlayer, mc.theWorld, mc.thePlayer.getHeldItem());
                this.phase = 4;
            } else if (this.phase == 4 && mc.thePlayer.riddenByEntity == null) {
                require(maid.ridingEntity == null, "native air-use dismount synchronized");
                mc.thePlayer.inventory.currentItem = 0;
                if (++this.settleTicks >= 15 && this.frames[2] >= 20) {
                    this.pendingShot = "03-after-release.png";
                    this.phase = 5;
                }
            } else if (this.phase == 5 && "03-after-release.png".equals(this.lastShot)) {
                require(this.busChecks == 6, "all three passenger states and both native render passes checked");
                expect(this.canceledFrames[0] == 0, "unmounted natural frames stay visible");
                expect(
                    this.frames[1] > 0 && this.canceledFrames[1] == this.frames[1],
                    "all carried natural hand events canceled");
                expect(this.canceledFrames[2] == 0, "release restores natural hand rendering");
                record(
                    "SUMMARY busChecks=" + this.busChecks
                        + " naturalFrames="
                        + this.frames[0]
                        + ","
                        + this.frames[1]
                        + ","
                        + this.frames[2]
                        + " canceled="
                        + this.canceledFrames[0]
                        + ","
                        + this.canceledFrames[1]
                        + ","
                        + this.canceledFrames[2]
                        + " failures="
                        + this.failures.size());
                require(this.failures.isEmpty(), "carry-hand failures: " + this.failures);
                finish(null);
            }
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void probe(Minecraft mc, String label, Entity passenger, boolean expected) {
        Entity original = mc.thePlayer.riddenByEntity;
        this.probing = true;
        try {
            // Explicit state-contract probe; the later frame sequence uses native saddle/network mount state.
            mc.thePlayer.riddenByEntity = passenger;
            for (int pass = 0; pass < 2; pass++) {
                boolean canceled = ForgeHooksClient.renderFirstPersonHand(mc.renderGlobal, 0.5F, pass);
                ++this.busChecks;
                record(
                    "BUS state=" + label + " renderPass=" + pass + " canceled=" + canceled + " expected=" + expected);
                expect(canceled == expected, label + " renderPass=" + pass);
            }
        } finally {
            mc.thePlayer.riddenByEntity = original;
            this.probing = false;
        }
    }

    @SubscribeEvent
    public void rendered(TickEvent.RenderTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || this.pendingShot == null) return;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            String name = this.pendingShot;
            ScreenShotHelper.saveScreenshot(mc.mcDataDir, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            Path path = mc.mcDataDir.toPath()
                .resolve("screenshots")
                .resolve(name);
            require(Files.isRegularFile(path), "framebuffer capture exists: " + name);
            BufferedImage image = ImageIO.read(path.toFile());
            require(
                image != null && image.getWidth() == mc.displayWidth && image.getHeight() == mc.displayHeight,
                "framebuffer capture dimensions: " + name);
            record("SCREENSHOT " + name + " " + image.getWidth() + "x" + image.getHeight());
            this.lastShot = name;
            this.pendingShot = null;
        } catch (Throwable failure) {
            finish(failure);
        }
    }

    private void expect(boolean condition, String description) {
        if (!condition) this.failures.add(description);
    }

    private void record(String line) {
        this.observations.add(line);
        System.out.println("MAID_CARRY_HAND " + line);
    }

    private void finish(Throwable failure) {
        if (this.done) return;
        this.done = true;
        if (failure != null) failure.printStackTrace();
        try {
            record(failure == null ? "PASS" : "FAIL " + failure);
            Files.write(Paths.get("observations.txt"), this.observations, StandardCharsets.UTF_8);
            Files.write(Paths.get("result.txt"), (failure == null ? "PASS" : "FAIL").getBytes(StandardCharsets.UTF_8));
        } catch (Throwable outputFailure) {
            outputFailure.printStackTrace();
        } finally {
            Minecraft.getMinecraft()
                .shutdown();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
