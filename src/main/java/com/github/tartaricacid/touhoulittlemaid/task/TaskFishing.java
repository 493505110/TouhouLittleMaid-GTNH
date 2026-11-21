package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFishing;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/task/TaskFishing — a chair or boat supplies the work point.
public class TaskFishing implements IMaidTask {

    public static final String ID = "touhou_little_maid:fishing";

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.fishing_rod);
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFishing(maid);
    }
}
