package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidPlaceTorch;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code TaskTorch}.
 */
public class TaskTorch implements IMaidTask {

    public static final String ID = "touhou_little_maid:torch";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Item.getItemFromBlock(Blocks.torch));
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidPlaceTorch(maid);
    }
}
