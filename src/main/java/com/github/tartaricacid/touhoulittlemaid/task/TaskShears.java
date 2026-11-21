package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidShears;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code TaskShears}.
 */
public class TaskShears implements IMaidTask {

    public static final String ID = "touhou_little_maid:shears";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.shears);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidShears(maid);
    }
}
