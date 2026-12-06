package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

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
        return SoundUtil.environmentSound(maid, "mode.feed_animal", 0.5F);
    }

    @Override
    public boolean enablePanic(EntityMaid maid) {
        return false;
    }

    @Override
    public List<Condition> getConditions(EntityMaid maid) {
        return List
            .of(new Condition("can_feed", true), new Condition("assault_weapon", TaskAttack.hasAssaultWeapon(maid)));
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidFeedAnimal(maid);
    }

    @Override
    public List<WorkGoal> createWorkGoals(EntityMaid maid) {
        return List
            .of(new WorkGoal(5, createTask(maid)), new WorkGoal(6, EntityAIMaidFeedAnimal.populationControl(maid)));
    }
}
