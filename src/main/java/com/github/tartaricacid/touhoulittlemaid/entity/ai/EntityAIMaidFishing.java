package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.api.entity.fishing.IFishingType;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.fishing.FishingTypeManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook;

// PORT: upstream MaidFindSitTask / MaidRideFindWaterTask — loaded seats and water replace Brain memories.
public class EntityAIMaidFishing extends EntityAIBase {

    private final EntityMaid maid;
    private Entity seat;
    private MaidFishingHook hook;
    private int cooldown;
    private int targetTicks;

    public EntityAIMaidFishing(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    private boolean usableSeat(Entity candidate) {
        if (!candidate.isEntityAlive() || !maid.isWithinHome(candidate)) {
            return false;
        }
        if (candidate instanceof EntityChair chair) {
            return chair.isTameableCanRide() && (chair.getOwner()
                .isEmpty()
                || chair.getOwner()
                    .equals(maid.func_152113_b()));
        }
        return candidate instanceof EntityBoat;
    }

    @Override
    public boolean shouldExecute() {
        if (!maid.isTamed() || maid.isSitting() || maid.isBoardingOnCooldown()) {
            return false;
        }
        ItemStack rod = maid.getHeldItem();
        IFishingType type = FishingTypeManager.getFishingType(rod);
        if (type == null) {
            return false;
        }
        if (maid.ridingEntity != null) {
            seat = maid.ridingEntity;
            return usableSeat(seat);
        }
        if (--cooldown > 0) {
            return false;
        }
        cooldown = 12 + maid.getRNG()
            .nextInt(12);
        List<Entity> candidates = maid.worldObj
            .getEntitiesWithinAABBExcludingEntity(maid, maid.boundingBox.expand(12, 4, 12));
        seat = null;
        double distance = 12 * 12;
        for (Entity candidate : candidates) {
            double nextDistance = maid.getDistanceSqToEntity(candidate);
            if (candidate.riddenByEntity == null && usableSeat(candidate)
                && nextDistance < distance
                && findFishingSpot(candidate, rod, type) != null
                && (nextDistance <= 4 || maid.getNavigator()
                    .getPathToEntityLiving(candidate) != null)) {
                seat = candidate;
                distance = nextDistance;
            }
        }
        targetTicks = 0;
        return seat != null;
    }

    @Override
    public boolean continueExecuting() {
        return FishingTypeManager.getFishingType(maid.getHeldItem()) != null && seat != null
            && usableSeat(seat)
            && !maid.isSitting()
            && !maid.isBoardingOnCooldown()
            && (seat.riddenByEntity == maid || (seat.riddenByEntity == null && ++targetTicks < 300));
    }

    @Override
    public void updateTask() {
        if (maid.ridingEntity != seat) {
            if (maid.getDistanceSqToEntity(seat) <= 2.25D) {
                maid.getNavigator()
                    .clearPathEntity();
                maid.mountEntity(seat);
                cooldown = 5;
            } else {
                maid.getNavigator()
                    .tryMoveToEntityLiving(seat, EntityMaid.TASK_SPEED);
            }
            return;
        }
        maid.getNavigator()
            .clearPathEntity();
        if (hook != null && !hook.isDead) {
            maid.getLookHelper()
                .setLookPositionWithEntity(hook, 30.0F, maid.getVerticalFaceSpeed());
            return;
        }
        if (--cooldown > 0) {
            return;
        }
        cooldown = 100 + maid.getRNG()
            .nextInt(100);
        ItemStack rod = maid.getHeldItem();
        IFishingType type = FishingTypeManager.getFishingType(rod);
        if (type == null) {
            return;
        }
        Vec3 position = findFishingSpot(maid, rod, type);
        if (position != null) {
            hook = type.getFishingHook(maid, maid.worldObj, rod, position);
            if (maid.worldObj.spawnEntityInWorld(hook)) {
                maid.swingItem();
                maid.playSound("random.bow", 0.5F, 0.5F);
            } else {
                hook.setDead();
            }
        }
    }

    private Vec3 findFishingSpot(Entity center, ItemStack rod, IFishingType type) {
        int x = MathHelper.floor_double(center.posX);
        int y = MathHelper.floor_double(center.posY);
        int z = MathHelper.floor_double(center.posZ);
        Vec3 best = null;
        double distance = 36.0D;
        for (int dy = -3; dy <= 3; dy++) {
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -6; dz <= 6; dz++) {
                    int wx = x + dx;
                    int wy = y + dy;
                    int wz = z + dz;
                    if (!maid.worldObj.blockExists(wx, wy, wz) || !maid.isWithinHomeDistance(wx, wy, wz)
                        || !type.suitableFishingHook(maid, maid.worldObj, rod, wx, wy, wz)) {
                        continue;
                    }
                    double nextDistance = center.getDistanceSq(wx + 0.5D, wy + 0.85D, wz + 0.5D);
                    Vec3 eye = Vec3.createVectorHelper(center.posX, center.posY + center.getEyeHeight(), center.posZ);
                    Vec3 surface = Vec3.createVectorHelper(wx + 0.5D, wy + 1.05D, wz + 0.5D);
                    if (nextDistance < distance && maid.worldObj.rayTraceBlocks(eye, surface) == null) {
                        best = Vec3.createVectorHelper(wx + 0.5D, wy + 0.85D, wz + 0.5D);
                        distance = nextDistance;
                    }
                }
            }
        }
        return best;
    }

    @Override
    public void resetTask() {
        if (hook != null) {
            hook.setDead();
            hook = null;
        }
        seat = null;
        maid.getNavigator()
            .clearPathEntity();
    }
}
