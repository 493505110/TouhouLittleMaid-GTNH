package com.github.tartaricacid.touhoulittlemaid.task;

/** Registers the built-in tasks. */
public final class MaidTasks {

    private MaidTasks() {}

    public static void register() {
        MaidTaskManager.register(new TaskIdle());
        MaidTaskManager.register(new TaskFollowOwner());
        MaidTaskManager.register(new TaskPickupItem());
        MaidTaskManager.register(new TaskTorch());
        MaidTaskManager.register(new TaskAttack());
        MaidTaskManager.register(new TaskShears());
        MaidTaskManager.register(new TaskMilk());
        MaidTaskManager.register(new TaskFeedOwner());
    }
}
