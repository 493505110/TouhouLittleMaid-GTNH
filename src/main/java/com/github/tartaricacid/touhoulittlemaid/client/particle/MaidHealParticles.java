package com.github.tartaricacid.touhoulittlemaid.client.particle;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import net.minecraft.client.Minecraft;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

// MIT. PORT: upstream network/message/SpawnParticleMessage — wait off-thread, resolve on the client thread.
@SideOnly(Side.CLIENT)
public final class MaidHealParticles {

    private static final ScheduledExecutorService DELAYED = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "TouhouLittleMaid-HealParticles");
        thread.setDaemon(true);
        return thread;
    });

    private MaidHealParticles() {}

    public static void schedule(int entityId, int delayTicks) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.func_152344_a(() -> {
            if (delayTicks <= 0) {
                spawn(entityId);
            } else {
                DELAYED
                    .schedule(() -> mc.func_152344_a(() -> spawn(entityId)), delayTicks * 50L, TimeUnit.MILLISECONDS);
            }
        });
    }

    private static void spawn(int entityId) {
        // Match upstream: the entity may appear, disappear or change worlds while the delay is pending.
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld != null && mc.theWorld.getEntityByID(entityId) instanceof EntityMaid maid
            && maid.isEntityAlive()) {
            maid.spawnHealParticles();
        }
    }
}
