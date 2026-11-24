package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream entity/ai/brain/task/MaidBegTask.java — follow the tempting owner through the 1.7.10 navigator.
public final class EntityAIMaidBeg extends EntityAIBase {

    private final EntityMaid maid;
    private final boolean riding;
    private EntityPlayer owner;
    private int repathCooldown;

    public EntityAIMaidBeg(EntityMaid maid) {
        this(maid, false);
    }

    // PORT: upstream entity/ai/brain/ride/MaidRideBegTask — looking is the only mounted action.
    public EntityAIMaidBeg(EntityMaid maid, boolean riding) {
        this.maid = maid;
        this.riding = riding;
        setMutexBits(riding ? 2 : 3);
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
            && isInBegActivity()
            && !maid.isSleeping()
            && maid.isWithinHome(player)
            && maid.getDistanceSqToEntity(player) <= 36
            && maid.getEntitySenses()
                .canSee(player)
            && EntityMaid.isTemptationItem(player.getHeldItem());
    }

    private boolean isInBegActivity() {
        MaidActivity activity = maid.getBrain()
            .getActivity();
        if (!riding) {
            return (activity == MaidActivity.IDLE || activity == MaidActivity.WORK) && !maid.isSitting()
                && maid.ridingEntity == null;
        }
        return activity == MaidActivity.RIDE_IDLE || activity == MaidActivity.RIDE_WORK;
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
        if (riding) {
            return;
        }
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
        if (!riding) {
            maid.getNavigator()
                .clearPathEntity();
        }
    }
}
