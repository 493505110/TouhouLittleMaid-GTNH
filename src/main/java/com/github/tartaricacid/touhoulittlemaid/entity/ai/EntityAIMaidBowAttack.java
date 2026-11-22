package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// PORT: upstream TaskBowAttack / MaidShootTargetTask — vanilla 1.7.10 projectiles and enchantments.
public class EntityAIMaidBowAttack extends EntityAIBase {

    private final EntityMaid maid;
    private EntityLivingBase target;
    private int charge;

    public EntityAIMaidBowAttack(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    public static boolean hasBow(EntityMaid maid) {
        ItemStack bow = maid.getHeldItem();
        return bow != null && bow.stackSize > 0 && bow.getItem() instanceof ItemBow;
    }

    public static int findArrowSlot(EntityMaid maid) {
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack offhand = inventory.getStackInSlot(MaidInventory.OFF_HAND);
        if (offhand != null && offhand.stackSize > 0 && offhand.getItem() == Items.arrow) {
            return MaidInventory.OFF_HAND;
        }
        for (int i = MaidInventory.EQUIPMENT_SLOTS; i < maid.getAvailableBackpackIndex(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null && stack.stackSize > 0 && stack.getItem() == Items.arrow) {
                return i;
            }
        }
        return -1;
    }

    private boolean valid(EntityLivingBase candidate) {
        return candidate != null && candidate.isEntityAlive()
            && candidate instanceof IMob
            && !GeneralConfig.ignoresMaidTarget(candidate)
            && maid.isWithinHome(candidate)
            && maid.getDistanceSqToEntity(candidate) <= GeneralConfig.bowRange * GeneralConfig.bowRange;
    }

    @Override
    public boolean shouldExecute() {
        if (!maid.isTamed() || !hasBow(maid) || findArrowSlot(maid) < 0) {
            return false;
        }
        List<EntityLivingBase> mobs = maid.worldObj.getEntitiesWithinAABB(
            EntityLivingBase.class,
            maid.boundingBox.expand(GeneralConfig.bowRange, GeneralConfig.bowRange, GeneralConfig.bowRange));
        target = null;
        double distance = GeneralConfig.bowRange * GeneralConfig.bowRange;
        for (EntityLivingBase candidate : mobs) {
            double nextDistance = maid.getDistanceSqToEntity(candidate);
            if (valid(candidate) && nextDistance < distance
                && maid.getEntitySenses()
                    .canSee(candidate)) {
                target = candidate;
                distance = nextDistance;
            }
        }
        if (target != null) {
            maid.setAttackTarget(target);
        }
        return target != null;
    }

    @Override
    public boolean continueExecuting() {
        return hasBow(maid) && findArrowSlot(maid) >= 0 && valid(target);
    }

    @Override
    public void updateTask() {
        maid.getLookHelper()
            .setLookPositionWithEntity(target, 30.0F, maid.getVerticalFaceSpeed());
        if (!maid.getEntitySenses()
            .canSee(target)) {
            charge = 0;
            maid.getNavigator()
                .tryMoveToEntityLiving(target, EntityMaid.FOLLOW_SPEED);
            return;
        }
        maid.getNavigator()
            .clearPathEntity();
        if (++charge < 20) {
            return;
        }
        charge = 0;
        ItemStack bow = maid.getHeldItem();
        int slot = findArrowSlot(maid);
        EntityArrow arrow = new EntityArrow(maid.worldObj, maid, target, 1.6F, 4.0F);
        int power = EnchantmentHelper.getEnchantmentLevel(Enchantment.power.effectId, bow);
        if (power > 0) {
            arrow.setDamage(arrow.getDamage() + power * 0.5D + 0.5D);
        }
        arrow.setKnockbackStrength(EnchantmentHelper.getEnchantmentLevel(Enchantment.punch.effectId, bow));
        if (EnchantmentHelper.getEnchantmentLevel(Enchantment.flame.effectId, bow) > 0) {
            arrow.setFire(100);
        }
        boolean infinite = EnchantmentHelper.getEnchantmentLevel(Enchantment.infinity.effectId, bow) > 0;
        arrow.canBePickedUp = infinite ? 2 : 1;
        if (maid.worldObj.spawnEntityInWorld(arrow)) {
            if (!infinite) {
                maid.getMaidInventory()
                    .decrStackSize(slot, 1);
            }
            bow.damageItem(1, maid);
            if (bow.stackSize <= 0) {
                maid.getMaidInventory()
                    .setInventorySlotContents(MaidInventory.MAIN_HAND, null);
            }
            maid.playSound(
                "random.bow",
                1.0F,
                1.0F / (maid.getRNG()
                    .nextFloat() * 0.4F + 0.8F));
            maid.swingItem();
        }
    }

    @Override
    public void resetTask() {
        target = null;
        charge = 0;
        maid.setAttackTarget(null);
        maid.getNavigator()
            .clearPathEntity();
    }
}
