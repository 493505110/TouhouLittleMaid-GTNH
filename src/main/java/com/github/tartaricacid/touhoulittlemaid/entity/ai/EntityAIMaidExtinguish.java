package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.passive.EntityTameable;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityExtinguishingAgent;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;
import com.github.tartaricacid.touhoulittlemaid.item.ToolDurability;

// PORT: upstream MaidExtinguishingTask — owner pursuit and independent local area actions share one vanilla goal.
public class EntityAIMaidExtinguish extends EntityAIBase {

    private static final double REACH_SQ = 4.0D;
    private static final int CHECK_INTERVAL = 12;

    private final EntityMaid maid;
    private int nextScanTick;
    private int actionCooldown;
    private int pathCooldown;

    public EntityAIMaidExtinguish(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        // PORT: MaidCheckRateTask skips N entity ticks, not N polls of the 1.7.10 goal selector.
        if (maid.ticksExisted - nextScanTick < 0) return false;
        nextScanTick = maid.ticksExisted + 1
            + CHECK_INTERVAL
            + maid.getRNG()
                .nextInt(CHECK_INTERVAL);
        return hasTool(maid) && hasWork();
    }

    @Override
    public void startExecuting() {
        actionCooldown = 0;
    }

    @Override
    public boolean continueExecuting() {
        return hasTool(maid) && hasWork();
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

    public static boolean hasTool(EntityMaid maid) {
        return isExtinguisher(maid.getItemInHand(MaidInventory.MAIN_HAND));
    }

    private static boolean isExtinguisher(ItemStack tool) {
        return tool != null && tool.stackSize > 0 && tool.getItem() == ModItems.EXTINGUISHER;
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
        // PORT: upstream MaidExtinguishingTask#start shares one main-hand stack across all three branches.
        ItemStack tool = maid.getItemInHand(MaidInventory.MAIN_HAND);
        if (!isExtinguisher(tool)) {
            return;
        }
        boolean performActions = --actionCooldown <= 0;
        if (performActions) {
            actionCooldown = CHECK_INTERVAL;
        }

        EntityLivingBase owner = ownerNeedingHelp();
        if (owner != null && maid.getDistanceSqToEntity(owner) >= REACH_SQ) {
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
                launchAt(tool, owner.posX, owner.posY, owner.posZ);
            }
        }

        if (!performActions) {
            return;
        }
        // Upstream uses independent owner, self and nearby-tameable branches in that order.
        // A remote burning owner must not prevent immediate local area protection.
        if (maid.isBurning()) {
            launchAt(tool, maid.posX, maid.posY, maid.posZ);
        }
        if (hasNearbyBurningTameable()) {
            launchAt(tool, maid.posX, maid.posY, maid.posZ);
        }
    }

    private void launchAt(ItemStack tool, double x, double y, double z) {
        int hand = MaidInventory.MAIN_HAND;
        if (!isExtinguisher(tool)) return;
        EntityExtinguishingAgent agent = new EntityExtinguishingAgent(this.maid.worldObj, x, y, z);
        // Upstream consumes and swings after every launch attempt, even when Forge cancels entity joining.
        this.maid.worldObj.spawnEntityInWorld(agent);
        ToolDurability.hurtAndBreak(tool, 1, maid);
        if (tool.stackSize <= 0 && maid.getItemInHand(hand) == tool) {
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
