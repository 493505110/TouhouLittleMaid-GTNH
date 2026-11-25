package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Items;
import net.minecraft.item.ItemBow;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// PORT: upstream TaskBowAttack / MaidShootTargetTask — vanilla 1.7.10 projectiles and enchantments.
public class EntityAIMaidBowAttack extends EntityAIBase {

    private final EntityMaid maid;
    private final MaidRangedShot shot;
    private EntityLivingBase target;

    public EntityAIMaidBowAttack(EntityMaid maid) {
        this.maid = maid;
        this.shot = new MaidRangedShot(maid);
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
        float range = maid.getTask()
            .searchRadius(maid);
        return maid.canAttackTarget(candidate) && maid.isWithinHome(candidate)
            && maid.getDistanceSqToEntity(candidate) <= range * range;
    }

    @Override
    public boolean shouldExecute() {
        if (!maid.isTamed() || !hasBow(maid) || findArrowSlot(maid) < 0) {
            return false;
        }
        target = IRangedAttackTask.findFirstValidAttackTarget(maid)
            .orElse(null);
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
        boolean visible = maid.canSee(target);
        shot.tick(target, MaidInventory.MAIN_HAND, visible);
        if (!visible) {
            if (maid.ridingEntity == null) {
                maid.getNavigator()
                    .tryMoveToEntityLiving(target, EntityMaid.FOLLOW_SPEED);
            }
            return;
        }
        maid.getNavigator()
            .clearPathEntity();
    }

    @Override
    public void resetTask() {
        target = null;
        shot.reset();
        maid.setAttackTarget(null);
        maid.getNavigator()
            .clearPathEntity();
    }
}
