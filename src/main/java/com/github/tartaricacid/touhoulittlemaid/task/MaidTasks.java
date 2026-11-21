package com.github.tartaricacid.touhoulittlemaid.task;

/** Registers the built-in tasks. */
public final class MaidTasks {

    private MaidTasks() {}

    public static void register() {
        MaidTaskManager.register(new TaskIdle());
        MaidTaskManager.register(new TaskPickupItem());
        MaidTaskManager.register(new TaskTorch());
        MaidTaskManager.register(new TaskAttack());
        MaidTaskManager.register(new TaskDanmakuAttack());
        MaidTaskManager.register(new TaskExtinguishing());
        MaidTaskManager.register(new TaskNormalFarm());
        MaidTaskManager.register(new TaskSugarCane());
        MaidTaskManager.register(new TaskMelon());
        MaidTaskManager.register(new TaskCocoa());
        MaidTaskManager.register(new TaskGrass());
        MaidTaskManager.register(new TaskShears());
        MaidTaskManager.register(new TaskMilk());
        MaidTaskManager.register(new TaskFeedOwner());
    }
}
