package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidDanmaku;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.ToolDurability;
import com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments;

// PORT: upstream entity/task/TaskDanmakuAttack — launch through the 1.7.10 EntityThrowable implementation.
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
        float distance = maid.getDistanceToEntity(target);
        float speed = 0.3F * (distanceFactor + 1.0F) * (speedy + 1)
            + MathHelper.clamp_float(distance / 40.0F - 0.4F, 0.0F, 2.4F);
        float inaccuracy = 1.0F - MathHelper.clamp_float(distance / 100.0F, 0.0F, 0.8F);
        float attackDamage = (float) maid.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getBaseValue();
        List<EntityLivingBase> nearby = maid.getBrain()
            .getMemory(MaidBrain.NEARBY_LIVING)
            .orElse(null);
        if (nearby == null) {
            return;
        }
        long enemies = countNearbyTargets(maid, target, nearby);
        boolean multishot = enemies <= 1 && ModEnchantments.level(gohei, ModEnchantments.MULTISHOT) > 0;
        int count = enemies > 5 ? 32 : enemies > 1 ? 8 : multishot ? 3 : 1;
        double spread = enemies > 5 ? 2.0D * Math.PI / 3.0D : multishot ? Math.PI / 12.0D : Math.PI / 3.0D;
        float damage = attackDamage * (distanceFactor + (enemies > 5 ? 1.5F : count > 1 ? 1.2F : 1.0F));
        if (!multishot) {
            inaccuracy /= 5.0F;
        }
        boolean fired = EntityDanmaku.fire(maid, target, count, spread, speed, damage, inaccuracy, gohei);
        ToolDurability.hurtAndBreak(gohei, 1, maid);
        if (gohei.stackSize <= 0 && maid.getItemInHand(hand) == gohei) {
            maid.getMaidInventory()
                .setInventorySlotContents(hand, null);
        }
        if (fired) {
            maid.swingHand(hand);
            maid.worldObj.playSoundAtEntity(maid, "random.bow", 1.0F, 0.8F);
        }
    }

    private long countNearbyTargets(EntityMaid maid, EntityLivingBase target, List<EntityLivingBase> nearby) {
        return nearby.stream()
            .filter(entity -> entity.getClass() == target.getClass())
            .filter(maid::canAttackTarget)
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
