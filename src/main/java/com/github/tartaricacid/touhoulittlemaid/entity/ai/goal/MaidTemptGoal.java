package com.github.tartaricacid.touhoulittlemaid.entity.ai.goal;

import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// MIT. PORT: upstream entity/ai/goal/MaidTemptGoal — native goals and the original animal's single-item predicate.
public final class MaidTemptGoal extends EntityAIBase {

    private final EntityCreature mob;
    private final double speedModifier;
    private final Item item;
    private final boolean canScare;
    private EntityMaid maid;
    private double px;
    private double py;
    private double pz;
    private int calmDownUntil;
    private boolean coolingDown;
    private boolean running;

    public MaidTemptGoal(EntityCreature mob, double speedModifier, Item item, boolean canScare) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.item = item;
        this.canScare = canScare;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (this.coolingDown && this.mob.ticksExisted - this.calmDownUntil < 0) {
            return false;
        }
        this.coolingDown = false;
        this.maid = null;
        double closest = Double.MAX_VALUE;
        for (Object object : this.mob.worldObj
            .getEntitiesWithinAABB(EntityMaid.class, this.mob.boundingBox.expand(10.0D, 10.0D, 10.0D))) {
            EntityMaid candidate = (EntityMaid) object;
            if (candidate == this.mob || !candidate.isEntityAlive() || !shouldFollow(candidate)) {
                continue;
            }
            double distance = this.mob.getDistanceSqToEntity(candidate);
            double radius = visibilityRange(candidate);
            if (distance <= radius * radius && distance < closest) {
                closest = distance;
                this.maid = candidate;
            }
        }
        return this.maid != null;
    }

    private boolean shouldFollow(EntityMaid candidate) {
        return matches(candidate.getHeldItem()) || matches(candidate.getItemInHand(MaidInventory.OFF_HAND));
    }

    private boolean matches(ItemStack stack) {
        return stack != null && stack.stackSize > 0 && stack.getItem() == this.item;
    }

    // PORT: TargetingConditions.forNonCombat().range(10).ignoreLineOfSight() still tests visibility.
    private static double visibilityRange(EntityMaid maid) {
        double visibility = maid.isSneaking() ? 0.8D : 1.0D;
        if (maid.isInvisible()) {
            int armor = 0;
            for (int slot = 0; slot < 4; slot++) {
                if (maid.func_130225_q(slot) != null) {
                    armor++;
                }
            }
            visibility *= 0.7D * Math.max(0.1F, armor / 4.0F);
        }
        return Math.max(2.0D, 10.0D * visibility);
    }

    @Override
    public boolean continueExecuting() {
        if (this.maid == null) {
            return false;
        }
        if (this.canScare) {
            if (this.mob.getDistanceSqToEntity(this.maid) < 36.0D) {
                if (this.maid.getDistanceSq(this.px, this.py, this.pz) > 0.01D) {
                    return false;
                }
            } else {
                rememberPosition();
            }
        }
        return shouldExecute();
    }

    private void rememberPosition() {
        this.px = this.maid.posX;
        this.py = this.maid.posY;
        this.pz = this.maid.posZ;
    }

    @Override
    public void startExecuting() {
        rememberPosition();
        this.running = true;
    }

    @Override
    public void resetTask() {
        this.maid = null;
        this.mob.getNavigator()
            .clearPathEntity();
        // PORT: modern reducedTickDelay(100)=50 checks, scheduled every other tick: 100 loaded entity ticks.
        this.calmDownUntil = this.mob.ticksExisted + 100;
        this.coolingDown = true;
        this.running = false;
    }

    @Override
    public void updateTask() {
        // 1.7.10 lacks getMaxHeadYRot; modern ordinary animals use 75 + 20 degrees here.
        this.mob.getLookHelper()
            .setLookPositionWithEntity(this.maid, 95.0F, this.mob.getVerticalFaceSpeed());
        if (this.mob.getDistanceSqToEntity(this.maid) < 6.25D) {
            this.mob.getNavigator()
                .clearPathEntity();
        } else {
            this.mob.getNavigator()
                .tryMoveToEntityLiving(this.maid, this.speedModifier);
        }
    }

    public boolean isRunning() {
        return this.running;
    }
}
