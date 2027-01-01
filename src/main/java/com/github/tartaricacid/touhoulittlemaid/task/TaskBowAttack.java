package com.github.tartaricacid.touhoulittlemaid.task;

import java.util.List;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.EntityAIMaidBowAttack;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityMaidArrow;
import com.github.tartaricacid.touhoulittlemaid.item.ToolDurability;
import com.github.tartaricacid.touhoulittlemaid.util.SoundUtil;

// PORT: upstream entity/task/TaskBowAttack — use the 1.7.10 EntityArrow implementation.
public class TaskBowAttack implements IRangedAttackTask {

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
    public void performRangedAttack(EntityMaid maid, EntityLivingBase target, float distanceFactor) {
        ItemStack bow = maid.getHeldItem();
        int slot = EntityAIMaidBowAttack.findArrowSlot(maid);
        if (!isWeapon(maid, bow) || slot < 0) {
            return;
        }
        EntityArrow arrow = new EntityMaidArrow(maid.worldObj);
        arrow.shootingEntity = maid;
        double shooterEyeY = maid.posY + maid.getEyeHeight();
        arrow.setPosition(maid.posX, shooterEyeY - 0.1D, maid.posZ);
        double x = target.posX - maid.posX;
        double y = target.posY + target.getEyeHeight() - shooterEyeY;
        double z = target.posZ - maid.posZ;
        if (x == 0.0D && y == 0.0D && z == 0.0D) {
            Vec3 direction = maid.getLookVec();
            x = direction.xCoord;
            y = direction.yCoord;
            z = direction.zCoord;
        }
        float distance = maid.getDistanceToEntity(target);
        float velocity = MathHelper.clamp_float(distance / 10.0F, 1.6F, 3.2F);
        float inaccuracy = 1.0F - MathHelper.clamp_float(distance / 100.0F, 0.0F, 0.9F);
        arrow.setThrowableHeading(x, y, z, velocity, inaccuracy);

        double damage = distanceFactor * 2.0F + maid.getRNG()
            .nextGaussian() * 0.25D + maid.worldObj.difficultySetting.getDifficultyId() * 0.11F;
        int power = EnchantmentHelper.getEnchantmentLevel(Enchantment.power.effectId, bow);
        if (power > 0) {
            damage += power * 0.5D + 0.5D;
        }
        double attackDamage = maid.getEntityAttribute(SharedMonsterAttributes.attackDamage)
            .getBaseValue();
        arrow.setDamage(Math.max(0.0D, damage * (attackDamage / 2.0D)));
        arrow.setKnockbackStrength(EnchantmentHelper.getEnchantmentLevel(Enchantment.punch.effectId, bow));
        if (EnchantmentHelper.getEnchantmentLevel(Enchantment.flame.effectId, bow) > 0) {
            arrow.setFire(100);
        }
        boolean infinite = EnchantmentHelper.getEnchantmentLevel(Enchantment.infinity.effectId, bow) > 0;
        arrow.canBePickedUp = infinite ? 0 : 1;
        // Upstream consumes the shot before Forge can cancel the spawn or replace inventory slots.
        if (!infinite) {
            maid.getMaidInventory()
                .decrStackSize(slot, 1);
        }
        ToolDurability.hurtAndBreak(bow, 1, maid);
        if (bow.stackSize <= 0 && maid.getHeldItem() == bow) {
            maid.getMaidInventory()
                .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
        }
        maid.playSound(
            "random.bow",
            1.0F,
            1.0F / (maid.getRNG()
                .nextFloat() * 0.4F + 0.8F));
        maid.worldObj.spawnEntityInWorld(arrow);
        maid.swingItem();
    }

    @Override
    public float searchRadius(EntityMaid maid) {
        return GeneralConfig.bowRange;
    }

    @Override
    public AxisAlignedBB searchDimension(EntityMaid maid) {
        if (!EntityAIMaidBowAttack.hasBow(maid)) {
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
        return new EntityAIMaidBowAttack(maid);
    }
}
