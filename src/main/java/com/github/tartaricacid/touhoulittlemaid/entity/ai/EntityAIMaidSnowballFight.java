package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.EntityMaidSnowball;

/** PORT: upstream MaidStartSnowballAttacking and MaidSnowballTargetTask — one 1.7.10 goal. */
public final class EntityAIMaidSnowballFight extends EntityAIBase {

    private static final double SEARCH_RANGE = 16.0D;
    private static final float CHANCE_STOPPING = 1.0F / 32.0F;
    private static final int THROW_INTERVAL = 50;
    private static final int PICKUP_DELAY = 25;
    private static final int PICKUP_TICKS = 35;

    private final EntityMaid maid;
    private EntityLivingBase target;
    private EntityLivingBase releasedTarget;
    private int releasedTargetTick = -1;
    private int hand;
    private int ticksToThrow;
    private int pickupStart;

    public EntityAIMaidSnowballFight(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (!canPlay()) {
            return false;
        }
        ItemStack main = this.maid.getItemInHand(MaidInventory.MAIN_HAND);
        ItemStack off = this.maid.getItemInHand(MaidInventory.OFF_HAND);
        if (!canUseHand(main) && !canUseHand(off)) {
            return false;
        }
        this.hand = canUseHand(main) ? MaidInventory.MAIN_HAND : MaidInventory.OFF_HAND;
        List<EntityLivingBase> candidates = this.maid.worldObj.getEntitiesWithinAABB(
            EntityLivingBase.class,
            this.maid.boundingBox.expand(SEARCH_RANGE, SEARCH_RANGE, SEARCH_RANGE));
        this.target = null;
        // The 1.7.10 scheduler may retry shouldExecute in the same update that stops this goal.
        EntityLivingBase skipTarget = this.releasedTargetTick == this.maid.ticksExisted ? this.releasedTarget : null;
        if (this.releasedTargetTick != this.maid.ticksExisted) {
            this.releasedTarget = null;
            this.releasedTargetTick = -1;
        }
        double closestDistance = SEARCH_RANGE * SEARCH_RANGE;
        for (EntityLivingBase candidate : candidates) {
            double distance = this.maid.getDistanceSqToEntity(candidate);
            if (candidate != skipTarget && distance < closestDistance && validTarget(candidate)) {
                this.target = candidate;
                closestDistance = distance;
            }
        }
        return this.target != null;
    }

    @Override
    public boolean continueExecuting() {
        if (this.maid.getRNG()
            .nextFloat() <= CHANCE_STOPPING) {
            // Keep the same target from being selected again by that same scheduler update.
            this.releasedTarget = this.target;
            this.releasedTargetTick = this.maid.ticksExisted;
            return false;
        }
        return canPlay() && canUseHand(this.maid.getItemInHand(this.hand))
            && validTarget(this.target)
            && this.maid.getDistanceSqToEntity(this.target) < SEARCH_RANGE * SEARCH_RANGE;
    }

    @Override
    public void startExecuting() {
        this.ticksToThrow = PICKUP_TICKS;
        this.pickupStart = PICKUP_TICKS;
        this.maid.setSnowballFightPose(this.hand, true);
    }

    @Override
    public void updateTask() {
        this.maid.getNavigator()
            .clearPathEntity();
        this.maid.getLookHelper()
            .setLookPositionWithEntity(this.target, 30.0F, this.maid.getVerticalFaceSpeed());
        if (--this.ticksToThrow > 0) {
            boolean pickingUp = this.ticksToThrow <= this.pickupStart
                && this.ticksToThrow > this.pickupStart - PICKUP_TICKS;
            this.maid.setSnowballFightPose(this.hand, pickingUp);
            return;
        }
        this.maid.setSnowballFightPose(this.hand, false);
        throwSnowball();
        this.ticksToThrow = THROW_INTERVAL + this.maid.getRNG()
            .nextInt(THROW_INTERVAL);
        this.pickupStart = this.ticksToThrow - PICKUP_DELAY;
    }

    @Override
    public void resetTask() {
        this.target = null;
        this.maid.setSnowballFightPose(-1, false);
    }

    private boolean canPlay() {
        if (!this.maid.isTamed() || !this.maid.isEntityAlive()
            || this.maid.isSitting()
            || this.maid.ridingEntity != null
            || this.maid.isInWater()) {
            return false;
        }
        // Snow layers have zero collision height at metadata 0 in 1.7.10.
        int x = MathHelper.floor_double(this.maid.posX);
        int y = MathHelper.floor_double(this.maid.boundingBox.minY);
        int z = MathHelper.floor_double(this.maid.posZ);
        return this.maid.worldObj.getBlock(x, y, z) == Blocks.snow_layer
            && this.maid.worldObj.getBiomeGenForCoords(x, z)
                .getFloatTemperature(x, y, z) <= 0.15F;
    }

    private boolean validTarget(EntityLivingBase candidate) {
        if (candidate == null || candidate == this.maid || !candidate.isEntityAlive()) {
            return false;
        }
        EntityLivingBase owner = this.maid.getOwner();
        if (owner == null
            || (candidate != owner && !(candidate instanceof EntityMaid other && other.isOwnedBy(owner)))) {
            return false;
        }
        double x = candidate.posX - this.maid.posX;
        double z = candidate.posZ - this.maid.posZ;
        return x * x + z * z >= 1.0D && this.maid.isWithinHome(candidate)
            && this.maid.getEntitySenses()
                .canSee(candidate);
    }

    private static boolean canUseHand(ItemStack stack) {
        return stack == null || stack.getItem() == Items.snowball;
    }

    private void throwSnowball() {
        double x = this.target.posX - this.maid.posX;
        double z = this.target.posZ - this.maid.posZ;
        double distance = Math.sqrt(x * x + z * z);
        // Start beyond the thrower's collision box, since there is no owner to ignore on impact.
        double offset = 0.9D / distance;
        EntityMaidSnowball snowball = new EntityMaidSnowball(
            this.maid.worldObj,
            this.maid.posX + x * offset,
            this.maid.posY + this.maid.getEyeHeight(),
            this.maid.posZ + z * offset);
        double y = this.target.boundingBox.minY + this.target.height / 3.0D - snowball.posY;
        snowball.setThrowableHeading(x * (1.0D - offset), y + distance * 0.15D, z * (1.0D - offset), 1.6F, 1.0F);
        if (this.maid.worldObj.spawnEntityInWorld(snowball)) {
            this.maid.swingHand(this.hand);
            this.maid.playSound(
                "random.bow",
                0.5F,
                0.4F / (this.maid.getRNG()
                    .nextFloat() * 0.4F + 0.8F));
        }
    }
}
