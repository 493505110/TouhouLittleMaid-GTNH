package com.github.tartaricacid.touhoulittlemaid.task;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IMaidTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidDanmaku;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

public class TaskDanmakuAttack implements IMaidTask {

    @Override
    public String getId() {
        return "touhou_little_maid:danmaku_attack";
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(ModItems.HAKUREI_GOHEI);
    }

    @Override
    public boolean enablePanic(EntityMaid maid) {
        return false;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidDanmaku(maid);
    }
}
