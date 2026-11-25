package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;

import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidDanmaku;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments;

public class TaskDanmakuAttack implements IRangedAttackTask {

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
    public void performRangedAttack(EntityMaid maid, EntityLivingBase target, float distanceFactor) {
        int hand = maid.getMaidInventory()
            .findHand(ItemGohei::isGohei);
        if (hand < 0) {
            return;
        }
        ItemStack gohei = maid.getItemInHand(hand);
        int speedy = ModEnchantments.level(gohei, ModEnchantments.SPEEDY);
        long enemies = countNearbyTargets(maid, target);
        int count = enemies > 5 ? 32 : enemies > 1 ? 8 : 1;
        double spread = enemies > 5 ? 2.0D * Math.PI / 3.0D : Math.PI / 3.0D;
        if (!EntityDanmaku.fire(maid, target, count, spread, 0.85F * (speedy + 1), 3.0F, gohei)) {
            return;
        }
        gohei.damageItem(1, maid);
        if (gohei.stackSize <= 0) {
            maid.getMaidInventory()
                .setInventorySlotContents(hand, null);
        }
        maid.swingHand(hand);
        maid.worldObj.playSoundAtEntity(maid, "random.bow", 0.6F, 1.25F);
    }

    private long countNearbyTargets(EntityMaid maid, EntityLivingBase target) {
        return maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(List.of())
            .stream()
            .filter(entity -> entity.getClass() == target.getClass())
            .filter(maid::canAttackTarget)
            .filter(maid::isWithinHome)
            .filter(entity -> canSee(maid, entity))
            .count();
    }

    @Override
    public float searchRadius(EntityMaid maid) {
        return GeneralConfig.maidDanmakuRange;
    }

    @Override
    public AxisAlignedBB searchDimension(EntityMaid maid) {
        if (maid.getMaidInventory()
            .findHand(ItemGohei::isGohei) < 0) {
            return IRangedAttackTask.super.searchDimension(maid);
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
