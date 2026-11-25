package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;

import com.github.tartaricacid.touhoulittlemaid.api.task.IAttackTask;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBowAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

// PORT: upstream entity/task/TaskBowAttack — use the 1.7.10 EntityArrow implementation.
public class TaskBowAttack implements IAttackTask {

    @Override
    public String getId() {
        return "touhou_little_maid:ranged_attack";
    }

    @Override
    public ItemStack getIcon() {
        return new ItemStack(Items.bow);
    }

    @Override
    public boolean isWeapon(EntityMaid maid, ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() instanceof ItemBow;
    }

    @Override
    public String getAmbientSound(EntityMaid maid) {
        return SoundUtil.attackSound(maid, "mode.range_attack", 0.5F);
    }

    @Override
    public List<Condition> getConditions(EntityMaid maid) {
        return List.of(
            new Condition("has_bow", EntityAIMaidBowAttack.hasBow(maid)),
            new Condition("has_arrow", EntityAIMaidBowAttack.findArrowSlot(maid) >= 0));
    }

    @Override
    public float searchRadius(EntityMaid maid) {
        return GeneralConfig.bowRange;
    }

    @Override
    public AxisAlignedBB searchDimension(EntityMaid maid) {
        if (!EntityAIMaidBowAttack.hasBow(maid)) {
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
        return new EntityAIMaidBowAttack(maid);
    }
}
