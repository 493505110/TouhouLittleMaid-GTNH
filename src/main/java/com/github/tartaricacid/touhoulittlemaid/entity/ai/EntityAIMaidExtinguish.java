package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

// PORT: upstream MaidExtinguishingTask — owner pursuit and independent local area actions share one vanilla goal.
public class EntityAIMaidExtinguish extends EntityAIBase {

    private static final double REACH_SQ = 4.0D;
    private static final int CHECK_INTERVAL = 12;

    private final EntityMaid maid;
    private int scanCooldown;
    private int actionCooldown;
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
        scanCooldown = CHECK_INTERVAL;
        return hasWork();
    }

    @Override
    public void startExecuting() {
        actionCooldown = 0;
    }

    @Override
    public boolean continueExecuting() {
        return hasTool() && hasWork();
    }

    private boolean hasWork() {
        return ownerNeedingHelp() != null || maid.isBurning() || hasNearbyBurningTameable();
    }

    private EntityLivingBase ownerNeedingHelp() {
        EntityLivingBase owner = maid.getOwner();
        return needsHelp(owner) && isWithinHome(owner) && maid.getDistanceSqToEntity(owner) <= 144.0D ? owner : null;
    }

    private boolean hasNearbyBurningTameable() {
        for (Object candidate : maid.worldObj
            .getEntitiesWithinAABB(EntityTameable.class, maid.boundingBox.expand(2.0D, 1.0D, 2.0D))) {
            if (needsHelp((EntityTameable) candidate)) {
                return true;
            }
        }
        return false;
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
        if (!hasTool()) {
            return;
        }
        boolean performActions = --actionCooldown <= 0;
        if (performActions) {
            actionCooldown = CHECK_INTERVAL;
        }

        EntityLivingBase owner = ownerNeedingHelp();
        if (owner != null && maid.getDistanceSqToEntity(owner) > REACH_SQ) {
            if (--pathCooldown <= 0) {
                pathCooldown = 10;
                maid.getNavigator()
                    .tryMoveToEntityLiving(owner, EntityMaid.TASK_SPEED);
            }
            maid.getLookHelper()
                .setLookPositionWithEntity(owner, 30.0F, maid.getVerticalFaceSpeed());
        } else {
            maid.getNavigator()
                .clearPathEntity();
            pathCooldown = 0;
            if (owner != null && performActions) {
                launchAt(owner.posX, owner.posY, owner.posZ);
            }
        }

        if (!performActions) {
            return;
        }
        // Upstream uses independent owner, self and nearby-tameable branches in that order.
        // A remote burning owner must not prevent immediate local area protection.
        if (maid.isBurning()) {
            launchAt(maid.posX, maid.posY, maid.posZ);
        }
        if (hasNearbyBurningTameable()) {
            launchAt(maid.posX, maid.posY, maid.posZ);
        }
    }

    private void launchAt(double x, double y, double z) {
        // Resolve the hand for every branch: an earlier successful launch may break its tool.
        int hand = findToolHand();
        if (hand < 0) {
            return;
        }
        ItemStack tool = maid.getItemInHand(hand);
        EntityExtinguishingAgent agent = new EntityExtinguishingAgent(this.maid.worldObj, x, y, z);
        if (!this.maid.worldObj.spawnEntityInWorld(agent)) {
            return;
        }
        tool.damageItem(1, maid);
        if (tool.stackSize <= 0) {
            maid.getMaidInventory()
                .setInventorySlotContents(hand, null);
        }
        maid.swingHand(hand);
    }

    @Override
    public void resetTask() {
        maid.getNavigator()
            .clearPathEntity();
        pathCooldown = 0;
        actionCooldown = 0;
    }
}
