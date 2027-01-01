// MIT. Real integrated-server gravity and native client entity-tracking regression.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MathHelper;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.item.ItemChair;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

@Mod(
    modid = "tlm_chair_position_sync_smoke",
    name = "Chair position sync smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class ChairPositionSyncSmoke {

    private volatile int command;
    private volatile Snapshot snapshot;
    private volatile Throwable serverFailure;
    private int serverCommand;
    private int phaseTicks;
    private int worldTicks;
    private EntityChair serverChair;
    private int clientTicks;
    private int stage;
    private int settledTicks;
    private int checks;
    private volatile boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || this.command == 0) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            ++this.worldTicks;
            if (this.serverCommand != this.command) {
                this.serverCommand = this.command;
                this.phaseTicks = 0;
                if (this.command == 1) {
                    world.getGameRules()
                        .setOrCreateGameRule("doMobSpawning", "false");
                    world.theChunkProviderServer.loadChunk(0, 0);
                    for (int x = 8; x <= 15; ++x) for (int z = 8; z <= 15; ++z) {
                        world.setBlock(x, 75, z, Blocks.stone);
                        for (int y = 76; y <= 90; ++y) world.setBlockToAir(x, y, z);
                    }
                    EntityPlayerMP player = (EntityPlayerMP) MinecraftServer.getServer()
                        .getConfigurationManager().playerEntityList.get(0);
                    player.setPositionAndUpdate(10.5, 81, 12.5);
                    world.setBlock(12, 80, 12, Blocks.stone);
                    this.serverChair = new EntityChair(world, 12.5, 81, 12.5, 170);
                    this.serverChair.setNoGravity(false);
                    this.serverChair.setTameableCanRide(false);
                    if (!world.spawnEntityInWorld(this.serverChair)) throw new AssertionError("spawn chair");
                } else if (this.command == 2) {
                    world.setBlockToAir(12, 80, 12);
                } else if (this.command == 3) {
                    this.serverChair.setNoGravity(true);
                    this.serverChair.setPosition(12.5, 86, 12.5);
                    this.serverChair.rotationYaw = -170;
                } else if (this.command == 4) {
                    this.serverChair.applyModelData(
                        new ItemChair.Data(
                            this.serverChair.getModelId(),
                            this.serverChair.getMountedHeight(),
                            false,
                            false));
                }
            }
            ++this.phaseTicks;
            EntityChair chair = this.serverChair;
            this.snapshot = new Snapshot(
                this.command,
                this.phaseTicks,
                this.worldTicks,
                chair.getEntityId(),
                chair.posX,
                chair.posY,
                chair.posZ,
                chair.rotationYaw,
                chair.onGround,
                chair.isNoGravity());
        } catch (Throwable failure) {
            this.serverFailure = failure;
        }
    }

    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            ++this.clientTicks;
            mc.gameSettings.pauseOnLostFocus = false;
            if (this.clientTicks == 40) mc.launchIntegratedServer(
                "ChairSync-" + System.currentTimeMillis(),
                "Chair sync",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.clientTicks > 6000)
                throw new AssertionError("client/bootstrap/tracking timeout stage=" + this.stage);
            if (this.serverFailure != null) throw new AssertionError("server failure", this.serverFailure);
            if (mc.theWorld == null || mc.thePlayer == null) return;
            if (this.stage == 0) {
                this.command = 1;
                this.stage = 1;
            }
            Snapshot current = this.snapshot;
            if (current == null || current.command != this.stage) return;
            if (!(mc.theWorld.getEntityByID(current.id) instanceof EntityChair chair)) return;
            if (this.stage == 1 && current.phaseTicks >= 15 && near(chair.posY, 81)) {
                check(chair.worldObj.isRemote, "real client chair");
                check(!chair.isNoGravity(), "initial gravity metadata");
                check(near(current.y, 81), "server initially rests on support");
                verifyPosition(chair, current, "initial spawn");
                advance();
            } else if (this.stage == 2 && current.phaseTicks >= 35 && current.grounded && current.y < 77) {
                if (++this.settledTicks < 10) return;
                verifyPosition(chair, current, "support removed, native tracking");
                check(near(chair.posY, 76), "client chair reached ground");
                check(current.worldTicks >= 50, "natural server ticks advanced");
                advance();
            } else if (this.stage == 3 && current.phaseTicks >= 20 && near(chair.posY, 86)) {
                verifyPosition(chair, current, "absolute move while hovering");
                check(chair.isNoGravity() && current.noGravity, "no-gravity synced and held");
                check(
                    Math.abs(MathHelper.wrapAngleTo180_float(chair.rotationYaw - current.yaw)) < 2,
                    "native yaw update crosses 180 degrees");
                advance();
            } else if (this.stage == 4 && current.phaseTicks >= 40 && current.grounded && current.y < 77) {
                if (++this.settledTicks < 10) return;
                verifyPosition(chair, current, "model gravity restored");
                check(!chair.isNoGravity() && !current.noGravity, "model gravity metadata synced");
                verifyInterpolation(mc);
                System.out.println(
                    "CHAIR_POSITION_SYNC_PASS checks=" + this.checks
                        + " worldTicks="
                        + current.worldTicks
                        + " nativeTracking=true supportRemoval=true modelGravity=true absoluteAndRelativeMovement=true");
                finish(mc, "PASS");
            }
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("CHAIR_POSITION_SYNC_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void advance() {
        this.settledTicks = 0;
        this.command = ++this.stage;
    }

    private void verifyPosition(EntityChair chair, Snapshot current, String detail) {
        check(
            near(chair.posX, current.x) && near(chair.posY, current.y) && near(chair.posZ, current.z),
            detail + " actual=" + chair.posX + "," + chair.posY + "," + chair.posZ + " server=" + current.y);
        check(near(chair.boundingBox.minY, chair.posY), detail + " ray-trace box follows position");
    }

    private void verifyInterpolation(Minecraft mc) {
        EntityChair probe = new EntityChair(mc.theWorld, 4, 90, 4, 170);
        probe.motionY = -3.0D;
        probe.setPositionAndRotation2(7, 93, 7, -170, 30, 3);
        check(probe.posX == 4 && probe.posY == 90, "packet schedules position interpolation");
        check(probe.rotationYaw == -170 && probe.rotationPitch == 30, "network angles apply immediately");
        // Native S14 position-only packets reuse these fields rather than carrying their own angles.
        probe.setPositionAndRotation2(7, 93, 7, probe.rotationYaw, probe.rotationPitch, 3);
        check(probe.rotationYaw == -170 && probe.rotationPitch == 30, "position-only update retains network angles");
        probe.onUpdate();
        check(near(probe.posX, 5) && near(probe.posY, 91) && near(probe.posZ, 5), "first interpolation step");
        probe.onUpdate();
        check(near(probe.posX, 6) && near(probe.posY, 92) && near(probe.posZ, 6), "second interpolation step");
        probe.onUpdate();
        check(
            near(probe.posX, 7) && near(probe.posY, 93) && near(probe.posZ, 7),
            "reaches packet target in three ticks");
        check(near(probe.boundingBox.minY, 93), "interpolation moves actual ray-trace box");
        probe.onUpdate();
        check(near(probe.posY, 93), "client adds no independent gravity");
        probe.setPositionAndRotation2(8, 94, 8, 45, -10, 0);
        check(near(probe.posX, 8) && near(probe.posY, 94), "zero-step update applies immediately");
        check(probe.rotationYaw == 45 && probe.rotationPitch == -10, "zero-step update applies angles");
        probe.setPositionAndRotation2(20, 100, 20, 90, 15, 3);
        probe.setPositionAndRotation2(12.5D, 75, 12.5D, -45, 5, -1);
        check(near(probe.posX, 12.5D) && near(probe.posY, 75), "negative-step update applies without collision push");
        probe.onUpdate();
        check(near(probe.posX, 12.5D) && near(probe.posY, 75), "immediate update cancels prior interpolation");
        check(probe.rotationYaw == -45 && probe.rotationPitch == 5, "immediate update retains last network angles");
    }

    private static boolean near(double actual, double expected) {
        return Math.abs(actual - expected) <= 0.05;
    }

    private void check(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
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

    private record Snapshot(int command, int phaseTicks, int worldTicks, int id, double x, double y, double z,
        float yaw, boolean grounded, boolean noGravity) {}
}
