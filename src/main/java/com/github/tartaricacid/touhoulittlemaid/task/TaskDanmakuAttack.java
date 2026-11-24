package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidDanmaku;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

public class TaskDanmakuAttack implements IAttackTask {

    @Override
    public String getId() {
        return "touhou_little_maid:danmaku_attack";
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(ModItems.HAKUREI_GOHEI);
    }

    @Override
    public List<Condition> getConditions(EntityMaid maid) {
        return List.of(
            new Condition(
                "has_gohei",
                maid.getMaidInventory()
                    .findHand(ItemGohei::isGohei) >= 0));
    }

    @Override
    public boolean canWorkWhileRiding() {
        return true;
    }

    @Override
    public EntityAIBase createTask(EntityMaid maid) {
        return new EntityAIMaidDanmaku(maid);
    }
}
