package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidFeedAnimal;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

// PORT: upstream entity/task/TaskFeedAnimal — breeding and population control use EntityAIBase.
public class TaskFeedAnimal implements IMaidTask {

    @Override
    public String getId() {
        return "touhou_little_maid:feed_animal";
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.wheat);
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.environmentSound(maid, "mode.feed", 0.5F);
    }

    @Override
    public boolean enablePanic(EntityMaid maid) {
        return false;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFeedAnimal(maid);
    }
}
