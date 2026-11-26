package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream MaidExtinguishingTask — vanilla navigation launches a delayed extinguishing agent.
public class EntityAIMaidExtinguish extends EntityAIBase {

    private static final double REACH_SQ = 4.0D;

    private final EntityMaid maid;
    private EntityLivingBase target;
    private int scanCooldown;
    private int pathCooldown;

    public EntityAIMaidExtinguish(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (--scanCooldown > 0 || !hasTool()) {
            return false;
        }
        scanCooldown = 12;
        if (maid.isBurning()) {
            target = maid;
            return true;
        }
        EntityLivingBase owner = maid.getOwner();
        if (needsHelp(owner) && isWithinHome(owner) && maid.getDistanceSqToEntity(owner) <= 144.0D) {
            target = owner;
            return true;
        }
        for (Object candidate : maid.worldObj
            .getEntitiesWithinAABB(EntityTameable.class, maid.boundingBox.expand(2.0D, 1.0D, 2.0D))) {
            EntityTameable pet = (EntityTameable) candidate;
            if (needsHelp(pet)) {
                target = pet;
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean continueExecuting() {
        return hasTool() && needsHelp(target)
            && (target != maid.getOwner() || isWithinHome(target))
            && maid.getDistanceSqToEntity(target) <= 144.0D;
    }

    private boolean hasTool() {
        return findToolHand() >= 0;
    }

    private int findToolHand() {
        return maid.getMaidInventory()
            .findHand(stack -> stack.getItem() == ModItems.EXTINGUISHER);
    }

    private boolean needsHelp(EntityLivingBase entity) {
        return entity != null && entity.isEntityAlive() && entity.isBurning();
    }

    private boolean isWithinHome(EntityLivingBase entity) {
        return maid.isWithinHomeDistance(
            MathHelper.floor_double(entity.posX),
            MathHelper.floor_double(entity.posY),
            MathHelper.floor_double(entity.posZ));
    }

    @Override
    public void updateTask() {
        if (!continueExecuting()) {
            return;
        }
        if (maid.getDistanceSqToEntity(target) > REACH_SQ) {
            if (--pathCooldown <= 0) {
                pathCooldown = 10;
                maid.getNavigator()
                    .tryMoveToEntityLiving(target, EntityMaid.TASK_SPEED);
            }
            maid.getLookHelper()
                .setLookPositionWithEntity(target, 30.0F, maid.getVerticalFaceSpeed());
            return;
        }
        EntityExtinguishingAgent agent = new EntityExtinguishingAgent(
            this.maid.worldObj,
            this.target.posX,
            this.target.posY,
            this.target.posZ);
        if (!this.maid.worldObj.spawnEntityInWorld(agent)) {
            return;
        }
        int hand = findToolHand();
        ItemStack tool = maid.getItemInHand(hand);
        tool.damageItem(1, maid);
        if (tool.stackSize <= 0) {
            maid.getMaidInventory()
                .setInventorySlotContents(hand, null);
        }
        maid.swingHand(hand);
        target = null;
    }

    @Override
    public void resetTask() {
        target = null;
        maid.getNavigator()
            .clearPathEntity();
        pathCooldown = 0;
    }
}
