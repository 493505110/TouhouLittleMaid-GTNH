package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Separate regression controller; the shared physics checks never own server shutdown. */
@Mod(
    modid = "tlm_maid_bed_piston_smoke",
    name = "Maid bed piston smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidBedPistonSmoke {

    private final DedicatedBedPistonChecks checks = new DedicatedBedPistonChecks(true);
    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        MinecraftForge.EVENT_BUS.register(checks);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (done || event.phase != TickEvent.Phase.END || ++ticks < 40) return;
        try {
            if (checks.step(
                MinecraftServer.getServer()
                    .worldServerForDimension(0)))
                finish("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_BED_PISTON_FAIL " + failure);
            finish("FAIL");
        }
    }

    private void finish(String result) {
        done = true;
        try {
            Files.write(Paths.get("result.txt"), (result + "\n").getBytes(StandardCharsets.UTF_8));
        } catch (java.io.IOException failure) {
            throw new RuntimeException(failure);
        } finally {
            MinecraftServer.getServer()
                .initiateShutdown();
        }
    }
}
