package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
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
    public boolean isWeapon(EntityMaid maid, ItemStack stack) {
        return stack != null && stack.stackSize > 0 && ItemGohei.isGohei(stack);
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
    public float searchRadius(EntityMaid maid) {
        return GeneralConfig.maidDanmakuRange;
    }

    @Override
    public AxisAlignedBB searchDimension(EntityMaid maid) {
        if (maid.getMaidInventory()
            .findHand(ItemGohei::isGohei) < 0) {
            return IAttackTask.super.searchDimension(maid);
        }
        double radius = searchRadius(maid);
        AxisAlignedBB bounds = maid.boundingBox;
        if (maid.hasHome()) {
            ChunkCoordinates home = maid.getHomePosition();
            bounds = AxisAlignedBB
                .getBoundingBox(home.posX, home.posY, home.posZ, home.posX + 1, home.posY + 1, home.posZ + 1);
        }
        return bounds.expand(radius, radius, radius);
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
