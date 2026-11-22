package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBowAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

// PORT: upstream entity/task/TaskBowAttack — use the 1.7.10 EntityArrow implementation.
public class TaskBowAttack implements IMaidTask {

    @Override
    public String getId() {
        return "touhou_little_maid:ranged_attack";
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.bow);
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.attackSound(maid, "mode.range_attack", 0.5F);
    }

    @Override
    public boolean enablePanic(EntityMaid maid) {
        return false;
    }

    @Override
    public List<Condition> getConditions(EntityMaid maid) {
        return List.of(
            new Condition("has_bow", EntityAIMaidBowAttack.hasBow(maid)),
            new Condition("has_arrow", EntityAIMaidBowAttack.findArrowSlot(maid) >= 0));
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidBowAttack(maid);
    }
}
