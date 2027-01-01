package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/task/TaskManager — retain upstream IDs without exposing unimplemented modes.
final class UnavailableTask implements IMaidTask {

    private final String id;

    UnavailableTask(String path) {
        this.id = "touhou_little_maid:" + path;
    }

    @Override
    public String getId() {
        return this.id;
    }

    @Override
    public boolean isAvailable() {
        // Finding a mod/item alone is insufficient: an actual maid AI adapter is required.
        return false;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return null;
    }
}
