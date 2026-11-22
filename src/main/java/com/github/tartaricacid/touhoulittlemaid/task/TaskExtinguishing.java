package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidExtinguish;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream entity/task/TaskExtinguishing — register a vanilla AI task instead of a Brain behavior.
public class TaskExtinguishing implements IMaidTask {

    @Override
    public String getId() {
        return "touhou_little_maid:extinguishing";
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(ModItems.EXTINGUISHER);
    }

    @Override
    public boolean enablePanic(EntityMaid maid) {
        return false;
    }

    @Override
    public List<Condition> getConditions(EntityMaid maid) {
        return List.of(
            new Condition(
                "has_extinguisher",
                maid.getMaidInventory()
                    .findHand(stack -> stack.getItem() == ModItems.EXTINGUISHER) >= 0));
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidExtinguish(maid);
    }
}
