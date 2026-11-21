package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFollowOwner;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/**
 * PORT: upstream {@code MaidFollowOwnerTask} lives on the Brain; the 1.7.10
 * port wraps {@link EntityAIMaidFollowOwner}.
 */
public class TaskFollowOwner implements IMaidTask {

    public static final String ID = "touhou_little_maid:follow_owner";

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.lead);
    }

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFollowOwner(maid);
    }
}
