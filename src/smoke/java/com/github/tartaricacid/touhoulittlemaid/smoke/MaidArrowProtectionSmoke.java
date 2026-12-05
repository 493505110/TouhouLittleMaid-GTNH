package com.github.tartaricacid.touhoulittlemaid.smoke;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import net.minecraft.server.MinecraftServer;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/** MIT. Standalone launch wrapper; full-pack controllers can include only MaidArrowProtectionChecks. */
@Mod(
    modid = "tlm_arrow_protection_smoke",
    name = "Maid arrow protection smoke",
    version = "1",
    dependencies = "required-after:touhou_little_maid")
public final class MaidArrowProtectionSmoke {

    private int ticks;
    private boolean done;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        FMLCommonHandler.instance()
            .bus()
            .register(this);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (this.done || event.phase != TickEvent.Phase.END || ++this.ticks < 40) {
            return;
        }
        try {
            MaidArrowProtectionChecks.run(
                MinecraftServer.getServer()
                    .worldServerForDimension(0));
            complete("PASS");
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.err.println("MAID_ARROW_PROTECTION_FAIL " + failure);
            complete("FAIL");
        }
    }

    private void complete(String result) {
        this.done = true;
        try {
            Files.write(Paths.get("result.txt"), result.getBytes(StandardCharsets.UTF_8));
        } catch (Exception failure) {
            throw new IllegalStateException("write arrow protection smoke result", failure);
        }
        MinecraftServer.getServer()
            .initiateShutdown();
    }
}
