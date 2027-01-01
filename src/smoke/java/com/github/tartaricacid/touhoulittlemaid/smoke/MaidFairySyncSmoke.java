// MIT. Native client/integrated-server spawn and metadata synchronization for fairy dimensions.
package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import com.github.tartaricacid.touhoulittlemaid.entity.monster.EntityFairy;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(
    modid = "tlm_fairy_sync_smoke",
    name = "Fairy geometry sync smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public class MaidFairySyncSmoke {

    private volatile int requested;
    private volatile int completed;
    private volatile int fairyId;
    private volatile Throwable serverFailure;
    private EntityFairy serverFairy;
    private int ticks;
    private int checks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void serverTick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || this.requested == this.completed) return;
        try {
            WorldServer world = MinecraftServer.getServer()
                .worldServerForDimension(0);
            if (this.requested == 1) {
                List players = world.playerEntities;
                if (players.isEmpty()) return;
                EntityPlayer player = (EntityPlayer) players.get(0);
                world.getGameRules()
                    .setOrCreateGameRule("doMobSpawning", "false");
                this.serverFairy = new EntityFairy(world);
                this.serverFairy.setPosition(player.posX + 2, player.posY + 2, player.posZ);
                require(world.spawnEntityInWorld(this.serverFairy), "spawn tracked fairy");
                this.fairyId = this.serverFairy.getEntityId();
            } else if (this.requested == 2) {
                this.serverFairy.setBabyFairy(true);
            } else if (this.requested == 3) {
                this.serverFairy.setBabyFairy(false);
            } else if (this.requested == 4) {
                // Spawn as baby to check first-spawn metadata, not only an already-tracked update.
                EntityPlayer player = (EntityPlayer) world.playerEntities.get(0);
                this.serverFairy.setDead();
                this.serverFairy = new EntityFairy(world);
                this.serverFairy.setBabyFairy(true);
                this.serverFairy.setPosition(player.posX + 2, player.posY + 2, player.posZ);
                require(world.spawnEntityInWorld(this.serverFairy), "spawn baby tracked fairy");
                this.fairyId = this.serverFairy.getEntityId();
            }
            this.completed = this.requested;
        } catch (Throwable failure) {
            this.serverFailure = failure;
        }
    }

    @SubscribeEvent
    public void clientTick(TickEvent.ClientTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();
        try {
            this.ticks++;
            mc.gameSettings.pauseOnLostFocus = false;
            if (this.ticks == 40) mc.launchIntegratedServer(
                "FairySync-" + System.currentTimeMillis(),
                "Fairy sync",
                new WorldSettings(0, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            if (this.ticks >= 12000) throw new AssertionError("fairy native bootstrap timeout");
            if (this.serverFailure != null)
                throw new AssertionError("integrated-server fairy fixture", this.serverFailure);
            if (mc.theWorld == null || mc.thePlayer == null) return;
            mc.displayGuiScreen(null);
            if (this.requested == 0) {
                this.requested = 1;
                return;
            }
            if (this.completed != this.requested) return;
            Entity entity = mc.theWorld.getEntityByID(this.fairyId);
            if (!(entity instanceof EntityFairy fairy)) return;
            boolean baby = this.requested == 2 || this.requested == 4;
            if (fairy.isBabyFairy() != baby) return;
            verify(fairy, baby);
            if (this.requested < 4) {
                this.requested++;
                return;
            }
            System.out.println(
                "MAID_FAIRY_SYNC_PASS checks=" + this.checks
                    + " adultSpawn=true babyUpdate=true adultUpdate=true babySpawn=true nativePackets=true");
            finish(mc, "PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_FAIRY_SYNC_FAIL " + failure);
            finish(mc, "FAIL");
        }
    }

    private void verify(EntityFairy fairy, boolean baby) {
        double width = baby ? 0.45D : 0.6D;
        double height = baby ? 1.125D : 1.5D;
        close(width, fairy.width, "native metadata physical width");
        close(height, fairy.height, "native metadata physical height");
        close(width, fairy.boundingBox.maxX - fairy.boundingBox.minX, "native metadata AABB width");
        close(height, fairy.boundingBox.maxY - fairy.boundingBox.minY, "native metadata AABB height");
        close(fairy.posX, (fairy.boundingBox.maxX + fairy.boundingBox.minX) * 0.5D, "native metadata center X");
        close(fairy.posZ, (fairy.boundingBox.maxZ + fairy.boundingBox.minZ) * 0.5D, "native metadata center Z");
        close(baby ? 0.85625D : 1.275D, fairy.getEyeHeight(), "native metadata eye height");
        require(fairy.getTotalArmorValue() == 1, "client base natural armor");
    }

    private void close(double expected, double actual, String label) {
        require(Math.abs(expected - actual) < 0.0001D, label + " expected=" + expected + " actual=" + actual);
    }

    private void require(boolean condition, String label) {
        this.checks++;
        if (!condition) throw new AssertionError(label);
    }

    private void finish(Minecraft mc, String result) {
        this.done = true;
        try {
            Files.write(
                mc.mcDataDir.toPath()
                    .resolve("result.txt"),
                result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            failure.printStackTrace();
        }
        mc.shutdown();
    }
}
