package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityDanmaku;
import com.github.tartaricacid.touhoulittlemaid.item.ItemGohei;

// PORT: upstream TaskDanmakuAttack — use the 1.7.10 scheduler and ranged entity sensing.
public class EntityAIMaidDanmaku extends EntityAIBase {

    private final EntityMaid maid;
    private EntityLivingBase target;
    private int scanCooldown;
    private int shotCooldown;
    private int pathCooldown;

    public EntityAIMaidDanmaku(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--scanCooldown > 0 || findGoheiHand() < 0) {
            return false;
        }
        scanCooldown = 10;
        int range = GeneralConfig.maidDanmakuRange;
        double bestDistance = range * range;
        target = null;
        for (Object entry : maid.worldObj
            .getEntitiesWithinAABB(EntityLivingBase.class, maid.boundingBox.expand(range, range, range))) {
            EntityLivingBase entity = (EntityLivingBase) entry;
            double distance = maid.getDistanceSqToEntity(entity);
            if (distance < bestDistance && validTarget(entity)
                && maid.getEntitySenses()
                    .canSee(entity)) {
                target = entity;
                bestDistance = distance;
            }
        }
        return target != null;
    }

    private boolean validTarget(EntityLivingBase entity) {
        return entity != null && (entity instanceof IMob || entity instanceof net.minecraft.entity.boss.EntityDragon)
            && entity.isEntityAlive()
            && !GeneralConfig.ignoresMaidTarget(entity)
            && maid.isWithinHomeDistance(
                MathHelper.floor_double(entity.posX),
                MathHelper.floor_double(entity.posY),
                MathHelper.floor_double(entity.posZ));
    }

    @Override
    public void startExecuting() {
        maid.setAttackTarget(target);
    }

    @Override
    public boolean continueExecuting() {
        int range = GeneralConfig.maidDanmakuRange;
        return validTarget(target) && findGoheiHand() >= 0 && maid.getDistanceSqToEntity(target) <= range * range;
    }

    @Override
    public void updateTask() {
        if (!continueExecuting()) {
            return;
        }
        maid.getLookHelper()
            .setLookPositionWithEntity(target, 30.0F, maid.getVerticalFaceSpeed());
        if (shotCooldown > 0) {
            shotCooldown--;
        }
        if (!maid.getEntitySenses()
            .canSee(target) || maid.getDistanceSqToEntity(target) > 100.0D) {
            if (--pathCooldown <= 0) {
                maid.getNavigator()
                    .tryMoveToEntityLiving(target, EntityMaid.FOLLOW_SPEED);
                pathCooldown = 10;
            }
            return;
        }
        maid.getNavigator()
            .clearPathEntity();
        if (shotCooldown > 0) {
            return;
        }
        int enemies = 0;
        for (Object entry : maid.worldObj
            .getEntitiesWithinAABB(target.getClass(), target.boundingBox.expand(5.0D, 3.0D, 5.0D))) {
            EntityLivingBase entity = (EntityLivingBase) entry;
            if (validTarget(entity) && maid.getEntitySenses()
                .canSee(entity)) {
                enemies++;
            }
        }
        int count = enemies > 5 ? 32 : enemies > 1 ? 8 : 1;
        double spread = enemies > 5 ? 2.0D * Math.PI / 3.0D : Math.PI / 3.0D;
        int hand = findGoheiHand();
        ItemStack gohei = maid.getItemInHand(hand);
        int speedy = com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments
            .level(gohei, com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments.SPEEDY);
        if (EntityDanmaku.fire(maid, target, count, spread, 0.85F * (speedy + 1), 3.0F, gohei)) {
            gohei.damageItem(1, maid);
            if (gohei.stackSize <= 0) {
                maid.getMaidInventory()
                    .setInventorySlotContents(hand, null);
            }
            maid.swingHand(hand);
            maid.worldObj.playSoundAtEntity(maid, "random.bow", 0.6F, 1.25F);
        }
        shotCooldown = 20;
    }

    private int findGoheiHand() {
        return maid.getMaidInventory()
            .findHand(ItemGohei::isGohei);
    }

    @Override
    public void resetTask() {
        target = null;
        maid.setAttackTarget(null);
        maid.getNavigator()
            .clearPathEntity();
        pathCooldown = 0;
    }
}
