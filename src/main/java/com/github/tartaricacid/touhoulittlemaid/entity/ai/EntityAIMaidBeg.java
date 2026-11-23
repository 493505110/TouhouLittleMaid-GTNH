package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/ai/brain/task/MaidBegTask.java — follow the tempting owner through the 1.7.10 navigator.
public final class EntityAIMaidBeg extends EntityAIBase {

    private final EntityMaid maid;
    private EntityPlayer owner;
    private int repathCooldown;

    public EntityAIMaidBeg(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (!(maid.getOwner() instanceof EntityPlayer player) || !canBeg(player)) {
            return false;
        }
        owner = player;
        return true;
    }

    @Override
    public boolean continueExecuting() {
        return owner != null && canBeg(owner);
    }

    private boolean canBeg(EntityPlayer player) {
        return player.isEntityAlive() && maid.isOwnedBy(player)
            && maid.isEntityAlive()
            && !maid.isSitting()
            && !maid.isSleeping()
            && maid.ridingEntity == null
            && maid.isWithinHome(player)
            && maid.getDistanceSqToEntity(player) <= 36
            && maid.getEntitySenses()
                .canSee(player)
            && EntityMaid.isTemptationItem(player.getHeldItem());
    }

    @Override
    public void startExecuting() {
        repathCooldown = 0;
        maid.setBegging(true);
    }

    @Override
    public void updateTask() {
        maid.getLookHelper()
            .setLookPositionWithEntity(owner, 10.0F, maid.getVerticalFaceSpeed());
        if (maid.getDistanceSqToEntity(owner) <= 4) {
            maid.getNavigator()
                .clearPathEntity();
        } else if (--repathCooldown <= 0) {
            repathCooldown = 10;
            maid.getNavigator()
                .tryMoveToEntityLiving(owner, EntityMaid.FOLLOW_SPEED);
        }
    }

    @Override
    public void resetTask() {
        owner = null;
        maid.setBegging(false);
        maid.getNavigator()
            .clearPathEntity();
    }
}
