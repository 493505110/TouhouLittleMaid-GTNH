package com.github.tartaricacid.touhoulittlemaid.network;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

// 1.7.10 has no MinecraftServer#addScheduledTask. Mutations from new packets run on the server tick.
public class ServerTasks {

    private static final Queue<Runnable> TASKS = new ConcurrentLinkedQueue<>();

    public static void submit(Runnable task) {
        TASKS.add(task);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            Runnable task;
            while ((task = TASKS.poll()) != null) {
                task.run();
            }
        }
    }
}
