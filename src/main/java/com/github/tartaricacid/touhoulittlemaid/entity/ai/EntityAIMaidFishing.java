package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityBoat;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.api.entity.fishing.IFishingType;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.fishing.FishingTypeManager;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityChair;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook;

// PORT: upstream MaidFindSitTask / MaidRideFindWaterTask — loaded seats and water replace Brain memories.
public class EntityAIMaidFishing extends EntityAIBase {

    private static final String NO_SEAT_BUBBLE = "chat_bubble.touhou_little_maid.inner.fishing.no_sit";

    private final EntityMaid maid;
    private Entity seat;
    private MaidFishingHook hook;
    private int nextSeatScan;
    private int waterCooldown;
    private Vec3 fishingSpot;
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
            return chair.isTameableCanRide();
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
        if (maid.ticksExisted < nextSeatScan) {
            return false;
        }
        nextSeatScan = maid.ticksExisted + 13
            + maid.getRNG()
                .nextInt(12);
        List<Entity> candidates = maid.worldObj.getEntitiesWithinAABBExcludingEntity(
            maid,
            maid.getTask()
                .searchDimension(maid));
        seat = null;
        double distance = Double.POSITIVE_INFINITY;
        for (Entity candidate : candidates) {
            double nextDistance = maid.getDistanceSqToEntity(candidate);
            if (candidate.riddenByEntity == null && usableSeat(candidate)
                && maid.canEntityBeSeen(candidate)
                && nextDistance < distance) {
                seat = candidate;
                distance = nextDistance;
            }
        }
        targetTicks = 0;
        if (seat == null) {
            maid.showChatBubble(NO_SEAT_BUBBLE, 15 * 20);
        }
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
            if (maid.getDistanceSqToEntity(seat) < 4.0D) {
                maid.getNavigator()
                    .clearPathEntity();
                maid.mountEntity(seat);
                waterCooldown = 0;
            } else {
                maid.getNavigator()
                    .tryMoveToEntityLiving(seat, EntityMaid.TASK_SPEED);
            }
            return;
        }
        maid.getNavigator()
            .clearPathEntity();
        boolean fishing = hook != null && !hook.isDead;
        if (fishing) {
            maid.getLookHelper()
                .setLookPositionWithEntity(hook, 30.0F, maid.getVerticalFaceSpeed());
        }
        // PORT: MaidRideFindWaterTask advances its check rate even with a live hook.
        if (waterCooldown > 0) {
            waterCooldown--;
            return;
        }
        waterCooldown = 100 + maid.getRNG()
            .nextInt(100);
        if (fishing) return;
        ItemStack rod = maid.getHeldItem();
        IFishingType type = FishingTypeManager.getFishingType(rod);
        if (type == null) return;
        if (fishingSpot == null) {
            fishingSpot = findFishingSpot(maid, rod, type);
            if (fishingSpot != null) {
                waterCooldown = 5;
                maid.getLookHelper()
                    .setLookPosition(
                        fishingSpot.xCoord,
                        fishingSpot.yCoord,
                        fishingSpot.zCoord,
                        30.0F,
                        maid.getVerticalFaceSpeed());
            }
            return;
        }
        int x = MathHelper.floor_double(fishingSpot.xCoord);
        int y = MathHelper.floor_double(fishingSpot.yCoord);
        int z = MathHelper.floor_double(fishingSpot.zCoord);
        if (!canCastAt(rod, type, x, y, z)) {
            fishingSpot = null;
            return;
        }
        hook = type.getFishingHook(maid, maid.worldObj, rod, fishingSpot);
        if (maid.worldObj.spawnEntityInWorld(hook)) {
            maid.swingItem();
            maid.playSound(
                "random.bow",
                0.5F,
                0.4F / (maid.getRNG()
                    .nextFloat() * 0.4F + 0.8F));
        } else {
            hook.setDead();
        }
    }

    private boolean canCastAt(ItemStack rod, IFishingType type, int x, int y, int z) {
        // The upstream distance check uses the integer block position, not the bobber centre.
        if (maid.getDistanceSq(x, y, z) >= 36.0D || !maid.worldObj.blockExists(x, y, z)
            || !maid.isWithinHomeDistance(x, y, z)
            || !type.suitableFishingHook(maid, maid.worldObj, rod, x, y, z)) {
            return false;
        }
        Vec3 eye = Vec3.createVectorHelper(maid.posX, maid.posY + maid.getEyeHeight(), maid.posZ);
        Vec3 surface = Vec3.createVectorHelper(x + 0.5D, y + 1.05D, z + 0.5D);
        return maid.worldObj.rayTraceBlocks(eye, surface) == null;
    }

    private Vec3 findFishingSpot(Entity center, ItemStack rod, IFishingType type) {
        int x;
        int y;
        int z;
        if (maid.isHomeMode() && maid.hasHome()) {
            // PORT: upstream EntityMaid#getBrainSearchPos — the active home restriction is the search origin.
            ChunkCoordinates home = maid.getHomePosition();
            x = home.posX;
            y = home.posY;
            z = home.posZ;
        } else {
            x = MathHelper.floor_double(center.posX);
            y = MathHelper.floor_double(center.posY);
            z = MathHelper.floor_double(center.posZ);
        }
        for (int dy = 0; dy <= 3; dy = dy > 0 ? -dy : 1 - dy) {
            for (int ring = 0; ring < 6; ring++) {
                for (int dx = 0; dx <= ring; dx = dx > 0 ? -dx : 1 - dx) {
                    int startZ = dx < ring && dx > -ring ? ring : 0;
                    for (int dz = startZ; dz <= ring; dz = dz > 0 ? -dz : 1 - dz) {
                        int wx = x + dx;
                        int wy = y + dy - 1;
                        int wz = z + dz;
                        if (canCastAt(rod, type, wx, wy, wz)) {
                            return Vec3.createVectorHelper(wx + 0.5D, wy + 0.5D, wz + 0.5D);
                        }
                    }
                }
            }
        }
        return null;
    }

    @Override
    public void resetTask() {
        if (hook != null) {
            hook.setDead();
            hook = null;
        }
        seat = null;
        fishingSpot = null;
        waterCooldown = 0;
        maid.getNavigator()
            .clearPathEntity();
    }
}
