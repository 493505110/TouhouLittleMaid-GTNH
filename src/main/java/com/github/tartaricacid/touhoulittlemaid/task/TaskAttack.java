package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code TaskAttack}.
 */
public class TaskAttack implements IMaidTask {

    public static final String ID = "touhou_little_maid:attack";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.diamond_sword);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidAttack(maid);
    }
}
