package com.github.tartaricacid.touhoulittlemaid.task;

/** Registers the built-in tasks. */
public final class MaidTasks {

    private MaidTasks() {}

    public static void register() {
        MaidTaskManager.register(new TaskIdle());
        MaidTaskManager.register(new TaskAttack());
        MaidTaskManager.register(new TaskBowAttack());
        MaidTaskManager.register(new UnavailableTask("crossbow_attack"));
        MaidTaskManager.register(new TaskDanmakuAttack());
        MaidTaskManager.register(new UnavailableTask("trident_attack"));
        MaidTaskManager.register(new TaskNormalFarm());
        MaidTaskManager.register(new TaskSugarCane());
        MaidTaskManager.register(new TaskMelon());
        MaidTaskManager.register(new TaskCocoa());
        MaidTaskManager.register(new UnavailableTask("honey"));
        MaidTaskManager.register(new TaskGrass());
        MaidTaskManager.register(new TaskSnow());
        MaidTaskManager.register(new TaskFeedOwner());
        MaidTaskManager.register(new TaskShears());
        MaidTaskManager.register(new TaskMilk());
        MaidTaskManager.register(new TaskTorch());
        MaidTaskManager.register(new TaskFeedAnimal());
        MaidTaskManager.register(new TaskFishing());
        MaidTaskManager.register(new TaskExtinguishing());
        MaidTaskManager.register(new TaskBoardGames());
        // Preserve existing worlds while removing the port-only mode from the switcher.
        MaidTaskManager.register(new TaskPickupItem());
    }
}
