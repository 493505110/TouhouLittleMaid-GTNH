package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFeedTask;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;
import com.github.tartaricacid.touhoulittlemaid.task.TaskFeedOwner;

/**
 * PORT: upstream {@code TaskFeedOwner}. The maid can feed a hungry or low-health
 * owner and use milk to clear harmful effects. Vanilla eating hooks preserve
 * item containers and effects.
 */
public class EntityAIMaidFeedOwner extends EntityAIBase {

    private static final double FEED_DISTANCE_SQ = 4.0D;
    private static final int REPATH_INTERVAL = 5;

    private final EntityMaid maid;
    private final IFeedTask task;
    private EntityPlayer owner;
    private int nextScanTick;
    private int repathCooldown;
    private boolean finished;

    public EntityAIMaidFeedOwner(EntityMaid maid) {
        this(maid, new TaskFeedOwner());
    }

    public EntityAIMaidFeedOwner(EntityMaid maid, IFeedTask task) {
        this.maid = maid;
        this.task = task;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        EntityLivingBase ownerBase = this.maid.getOwner();
        if (this.maid.ticksExisted < this.nextScanTick) {
            return false;
        }
        this.nextScanTick = maid.ticksExisted + 21
            + this.maid.getRNG()
                .nextInt(20);
        if (!(ownerBase instanceof EntityPlayer) || !ownerBase.isEntityAlive()
            || ownerBase.dimension != this.maid.dimension
            || !this.maid.isWithinHome(ownerBase)) {
            return false;
        }
        this.owner = (EntityPlayer) ownerBase;
        this.repathCooldown = 0;
        this.finished = false;
        return true;
    }

    @Override
    public boolean continueExecuting() {
        return !this.finished && this.owner != null
            && this.maid.isWithinHome(this.owner)
            && this.owner.isEntityAlive()
            && this.owner.dimension == this.maid.dimension;
    }

    @Override
    public void updateTask() {
        if (this.owner == null || this.finished) {
            return;
        }
        this.maid.getLookHelper()
            .setLookPositionWithEntity(this.owner, 10.0F, this.maid.getVerticalFaceSpeed());
        if (this.maid.getDistanceSqToEntity(this.owner) >= FEED_DISTANCE_SQ) {
            if (--this.repathCooldown <= 0 || this.maid.getNavigator()
                .noPath()) {
                this.repathCooldown = REPATH_INTERVAL;
                this.maid.getNavigator()
                    .tryMoveToEntityLiving(this.owner, EntityMaid.TASK_SPEED);
            }
            return;
        }
        this.maid.getNavigator()
            .clearPathEntity();
        this.maid.getMaidInventory()
            .findItemOrRequest(stack -> this.task.isFood(stack, this.owner));
        feed(
            this.maid.getMaidInventory()
                .findItem(this::canFeed));
        this.finished = true;
    }

    @Override
    public void resetTask() {
        this.owner = null;
        this.finished = false;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private void feed(int slot) {
        if (slot < 0) {
            return;
        }
        ItemStack food = this.maid.getMaidInventory()
            .getStackInSlot(slot);
        if (food == null || !this.task.isFood(food, this.owner)) {
            return;
        }
        this.maid.swingHand(slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND);
        ItemStack result = this.task.feed(food, this.owner);
        this.maid.getMaidInventory()
            .setInventorySlotContents(slot, result == null || result.stackSize <= 0 ? null : result);
        this.nextScanTick = maid.ticksExisted + 6;
        MaidAchievements.MAID_FEED_PLAYER.award(this.owner);
    }

    // PORT: MaidFeedOwnerTask stops at the first eligible stack, with hands first.
    private boolean canFeed(ItemStack stack) {
        return this.task.isFood(stack, this.owner) && switch (this.task.getPriority(stack, this.owner)) {
            case HIGH, LOW -> true;
            case LOWEST -> this.owner.getHealth() * 2.0F < this.owner.getMaxHealth();
            case NONE -> false;
        };
    }
}
