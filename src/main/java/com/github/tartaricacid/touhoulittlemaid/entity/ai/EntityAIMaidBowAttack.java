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
    private final MaidRangedWalkToTarget walk;
    private final MaidAttackStrafing strafing;
    private EntityLivingBase target;

    public EntityAIMaidBowAttack(EntityMaid maid) {
        this.maid = maid;
        this.shot = new MaidRangedShot(maid);
        this.walk = new MaidRangedWalkToTarget(maid);
        this.strafing = new MaidAttackStrafing(maid);
        setMutexBits(3);
    }

    public static boolean hasBow(EntityMaid maid) {
        ItemStack bow = maid.getHeldItem();
        return bow != null && bow.stackSize > 0 && bow.getItem() instanceof ItemBow;
    }

    public static int findArrowSlot(EntityMaid maid) {
        if (!hasBow(maid)) {
            return -1;
        }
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
        return maid.canAttackTarget(candidate) && maid.getDistanceSqToEntity(candidate) <= range * range;
    }

    private boolean hasOrRequestsArrows() {
        return maid.getMaidInventory()
            .findItemOrRequest(stack -> stack.getItem() == Items.arrow) >= 0;
    }

    @Override
    public boolean shouldExecute() {
        if (!maid.isTamed() || !hasBow(maid)) {
            return false;
        }
        target = IRangedAttackTask.findFirstValidAttackTarget(maid)
            .orElse(null);
        if (target == null || !hasOrRequestsArrows()) {
            return false;
        }
        maid.setAttackTarget(target);
        return true;
    }

    @Override
    public boolean continueExecuting() {
        return hasBow(maid) && valid(target) && hasOrRequestsArrows();
    }

    @Override
    public void updateTask() {
        maid.getLookHelper()
            .setLookPositionWithEntity(target, 30.0F, maid.getVerticalFaceSpeed());
        boolean visible = maid.canSee(target);
        strafing.tick(target, walk.tick(target, visible));
        shot.tick(target, MaidInventory.MAIN_HAND, visible);
    }

    @Override
    public void resetTask() {
        target = null;
        shot.reset();
        maid.setAttackTarget(null);
        walk.stop();
        strafing.stop();
    }
}
