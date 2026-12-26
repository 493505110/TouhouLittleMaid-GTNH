package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream MaidInteractWithDoor/MaidClimbTask. Follow vanilla paths for normal movement
// and handle openable blocks and vertical ladder segments before the 1.7.10 move helper ticks.
public final class MaidNavigate extends PathNavigate {

    private static final int WATER_LOOKAHEAD = 5;
    private static final int SWIM_RETRY_TICKS = 10;
    private static final double HOLD_DOOR_DISTANCE = 2.0D;
    private static final double MAID_PATH_MARGIN = 0.35D;
    private final EntityMaid maid;
    private final World world;
    private final Map<PathPoint, Block> opened = new HashMap<>();
    private double requestedSpeed;
    private int swimTicksOnNode;
    private int nextSwimAttempt;

    public MaidNavigate(EntityMaid maid) {
        super(maid, maid.worldObj);
        this.maid = maid;
        this.world = maid.worldObj;
    }

    @Override
    public PathEntity getPathToXYZ(double x, double y, double z) {
        setBreakDoors(this.maid.isOpenDoor());
        PathEntity swimming = findSwimPath(x, y, z);
        if (swimming != null) {
            return swimming;
        }
        return findLandPath(x, y, z);
    }

    @Override
    public PathEntity getPathToEntityLiving(Entity target) {
        setBreakDoors(this.maid.isOpenDoor());
        PathEntity swimming = findSwimPath(target.posX, target.boundingBox.minY, target.posZ);
        if (swimming != null) {
            return swimming;
        }
        if (this.world.isRemote || this.maid.isInWater() || this.maid.isRiding()) {
            return super.getPathToEntityLiving(target);
        }
        return findLandPath(target.posX, target.boundingBox.minY, target.posZ);
    }

    // PORT: upstream MaidNavigationManager / MaidUnderWaterPathNavigation.
    private PathEntity findSwimPath(double x, double y, double z) {
        if (world.isRemote || maid.ridingEntity != null || !maid.isInWater()) {
            return null;
        }
        PathPoint goal = new PathPoint(
            MathHelper.floor_double(x),
            MathHelper.floor_double(y + 0.5D),
            MathHelper.floor_double(z));
        PathEntity active = getPath();
        if (active instanceof MaidSwimPathFinder.SwimPath swimming && !active.isFinished()
            && swimming.hasTarget(goal)) {
            return active;
        }
        return new MaidSwimPathFinder(maid).findPath(goal, getPathSearchRange());
    }

    @Override
    public boolean setPath(PathEntity path, double speed) {
        PathEntity previous = getPath();
        if (previous != null && path != null
            && (previous.isFinished() || (previous instanceof MaidSwimPathFinder.SwimPath)
                != (path instanceof MaidSwimPathFinder.SwimPath))) {
            clearPathEntity();
        }
        if (!super.setPath(path, speed)) {
            return false;
        }
        requestedSpeed = speed;
        if (previous != getPath()) {
            swimTicksOnNode = 0;
        }
        return true;
    }

    private PathEntity findLandPath(double x, double y, double z) {
        if (this.world.isRemote || this.maid.isInWater() || this.maid.isRiding()) {
            return super.getPathToXYZ(x, y, z);
        }
        PathPoint goal = new PathPoint(
            MathHelper.floor_double(x),
            MathHelper.floor_double(y),
            MathHelper.floor_double(z));
        float range = getPathSearchRange();
        return new MaidPathFinder(this.maid, goal, range).find();
    }

    @Override
    public void onUpdateNavigation() {
        refreshClimbFallProtection();
        if (!noPath()) {
            PathEntity path = getPath();
            PathPoint end = path.getFinalPathPoint();
            // PORT: upstream MaidAwaitTask clears stale targets when the home bounds change.
            if (end != null && !this.maid.isWithinHomeDistance(end.xCoord, end.yCoord, end.zCoord)) {
                clearPathEntity();
                closePassedDoors();
                return;
            }
            if (path instanceof MaidSwimPathFinder.SwimPath && end != null) {
                closePassedDoors();
                if (!maid.isInWater() && maid.onGround && turnToLand(end)) {
                    super.onUpdateNavigation();
                    return;
                }
                swimAlong(path);
                return;
            }
            if (maid.isInWater() && end != null
                && maid.ticksExisted >= nextSwimAttempt
                && (maid.isInsideOfMaterial(Material.water) || upcomingWater(path))) {
                nextSwimAttempt = maid.ticksExisted + SWIM_RETRY_TICKS;
                PathEntity swimming = findSwimPath(end.xCoord, end.yCoord, end.zCoord);
                if (swimming instanceof MaidSwimPathFinder.SwimPath route && route.canReach()
                    && setPath(route, requestedSpeed)) {
                    closePassedDoors();
                    swimAlong(getPath());
                    return;
                }
            }
            int index = path.getCurrentPathIndex();
            tryOpen(path.getPathPointFromIndex(index));
            if (index + 1 < path.getCurrentPathLength()) {
                tryOpen(path.getPathPointFromIndex(index + 1));
            }
        }
        closePassedDoors();
        if (noPath() || !this.maid.isActiveClimbing() || !climb(getPath())) {
            super.onUpdateNavigation();
            adjustSlabStep();
        }
    }

    // EntityMoveHelper compares integer node heights. A lower slab within stepHeight
    // should use the ordinary collision step instead of requesting a jump.
    private void adjustSlabStep() {
        if (noPath() || !maid.onGround || maid.isInWater()) return;
        PathEntity path = getPath();
        PathPoint point = path.getPathPointFromIndex(path.getCurrentPathIndex());
        double feet = maid.boundingBox.minY;
        double rise = point.yCoord - 0.5D - feet;
        if (rise <= 0 || rise > maid.stepHeight) return;
        int x = point.xCoord;
        int y = point.yCoord - 1;
        int z = point.zCoord;
        if (!world.blockExists(x, y, z) || !(world.getBlock(x, y, z) instanceof BlockSlab slab)) return;
        slab.setBlockBoundsBasedOnState(world, x, y, z);
        AxisAlignedBB box = slab.getCollisionBoundingBoxFromPool(world, x, y, z);
        if (box != null && box.maxY == y + 0.5D) {
            Vec3 target = path.getPosition(maid);
            maid.getMoveHelper()
                .setMoveTo(target.xCoord, feet, target.zCoord, requestedSpeed);
        }
    }

    private boolean turnToLand(PathPoint end) {
        PathEntity route = findLandPath(end.xCoord, end.yCoord, end.zCoord);
        return route != null && end.equals(route.getFinalPathPoint()) && setPath(route, requestedSpeed);
    }

    private boolean upcomingWater(PathEntity path) {
        int start = path.getCurrentPathIndex();
        if (path.getCurrentPathLength() - start < WATER_LOOKAHEAD) {
            return false;
        }
        for (int i = start; i < start + WATER_LOOKAHEAD; i++) {
            PathPoint point = path.getPathPointFromIndex(i);
            if (!world.blockExists(point.xCoord, point.yCoord, point.zCoord)
                || world.getBlock(point.xCoord, point.yCoord, point.zCoord)
                    .getMaterial() != Material.water) {
                return false;
            }
        }
        return true;
    }

    private void swimAlong(PathEntity path) {
        while (!path.isFinished()) {
            Vec3 next = path.getPosition(maid);
            double dx = next.xCoord - maid.posX;
            double dy = next.yCoord - maid.boundingBox.minY;
            double dz = next.zCoord - maid.posZ;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            // Finish rising before turning across a ledge, even when only rounding error remains.
            // Within this tolerance the next movement uses scale=1 and clears the actual shore height.
            if (distance < 0.06D && dy <= 0.0D) {
                path.incrementPathIndex();
                swimTicksOnNode = 0;
                continue;
            }
            if (++swimTicksOnNode > 35) {
                clearPathEntity();
                break;
            }
            double scale = Math.min(1.0D, MathHelper.clamp_double(requestedSpeed * 0.20D, 0.10D, 0.30D) / distance);
            double verticalSpeed = dy * scale;
            if (!maid.isInWater() && dy <= 0.0D
                && Math.abs(dy) < 0.06D
                && MaidSwimPathFinder.hasGroundSupport(world, maid.boundingBox)) {
                // A downward move lets 1.7.10 set onGround even on an exactly level shore.
                verticalSpeed = Math.min(-0.08D, verticalSpeed);
            }
            maid.swimTowards(dx * scale, verticalSpeed, dz * scale);
            return;
        }
        maid.setAIMoveSpeed(0.0F);
        maid.motionX = 0.0D;
        maid.motionY = 0.0D;
        maid.motionZ = 0.0D;
    }

    private void tryOpen(PathPoint point) {
        int x = point.xCoord;
        int y = point.yCoord;
        int z = point.zCoord;
        if (this.maid.getDistanceSq(x + 0.5D, y, z + 0.5D) > 2.25D) {
            return;
        }
        Block block = this.world.getBlock(x, y, z);
        if (block instanceof BlockDoor door && block.getMaterial() == Material.wood && this.maid.isOpenDoor()) {
            if ((door.func_150012_g(this.world, x, y, z) & 8) != 0) {
                y--;
            }
        } else if (!(block instanceof BlockFenceGate && this.maid.isOpenFenceGate())) {
            return;
        }
        if (!block.getBlocksMovement(this.world, x, y, z)) {
            PathPoint door = new PathPoint(x, y, z);
            setOpen(door, block, true);
            this.opened.put(door, block);
        }
    }

    private void closePassedDoors() {
        Iterator<Map.Entry<PathPoint, Block>> iterator = this.opened.entrySet()
            .iterator();
        while (iterator.hasNext()) {
            Map.Entry<PathPoint, Block> entry = iterator.next();
            PathPoint door = entry.getKey();
            Block block = entry.getValue();
            int x = door.xCoord;
            int y = door.yCoord;
            int z = door.zCoord;
            if (this.maid.getDistanceSq(x + 0.5D, y, z + 0.5D) > 64.0D || !this.world.blockExists(x, y, z)
                || this.world.getBlock(x, y, z) != block
                || !block.getBlocksMovement(this.world, x, y, z)
                || this.world.isBlockIndirectlyGettingPowered(x, y, z)
                || (block instanceof BlockDoor && this.world.isBlockIndirectlyGettingPowered(x, y + 1, z))) {
                iterator.remove();
                continue;
            }
            if (this.maid.getDistanceSq(x + 0.5D, y, z + 0.5D) <= 2.25D && !noPath()) {
                continue;
            }
            if (!shouldHoldDoorOpen(door, block instanceof BlockDoor)) {
                setOpen(door, block, false);
                iterator.remove();
            }
        }
    }

    private boolean shouldHoldDoorOpen(PathPoint door, boolean twoBlocksTall) {
        int x = door.xCoord;
        int y = door.yCoord;
        int z = door.zCoord;
        AxisAlignedBB doorway = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 2, z + 1);
        AxisAlignedBB occupancy = doorway.expand(0.15D, 0, 0.15D);
        AxisAlignedBB nearby = doorway.expand(HOLD_DOOR_DISTANCE, HOLD_DOOR_DISTANCE, HOLD_DOOR_DISTANCE);
        for (EntityLivingBase entity : this.world.getEntitiesWithinAABB(EntityLivingBase.class, nearby)) {
            if (occupancy.intersectsWith(entity.boundingBox)) {
                return true;
            }
            if (entity instanceof EntityMaid other && other != this.maid
                && other.isEntityAlive()
                && other.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) < HOLD_DOOR_DISTANCE * HOLD_DOOR_DISTANCE
                && isPassingThrough(other, door, twoBlocksTall, doorway)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isPassingThrough(EntityMaid other, PathPoint door, boolean twoBlocksTall,
        AxisAlignedBB doorway) {
        PathEntity path = other.getNavigator()
            .getPath();
        if (path == null || path.isFinished()) {
            return false;
        }
        int index = path.getCurrentPathIndex();
        if (isDoorNode(door, path.getPathPointFromIndex(index), twoBlocksTall)
            || index > 0 && isDoorNode(door, path.getPathPointFromIndex(index - 1), twoBlocksTall)) {
            return true;
        }
        // The 1.7.10 navigator may skip door nodes on the route computed while it was open.
        double startX = other.posX;
        double startY = other.posY;
        double startZ = other.posZ;
        for (int i = index; i < path.getCurrentPathLength(); i++) {
            Vec3 next = path.getVectorFromIndex(other, i);
            // A matching horizontal projection on another floor must not hold this door open.
            if (Math.min(startY, next.yCoord) < doorway.maxY
                && Math.max(startY, next.yCoord) + other.height > doorway.minY
                && segmentIntersectsDoorway(startX, startZ, next.xCoord, next.zCoord, doorway)) {
                return true;
            }
            startX = next.xCoord;
            startY = next.yCoord;
            startZ = next.zCoord;
        }
        return false;
    }

    private static boolean segmentIntersectsDoorway(double startX, double startZ, double endX, double endZ,
        AxisAlignedBB doorway) {
        double minX = doorway.minX - MAID_PATH_MARGIN;
        double maxX = doorway.maxX + MAID_PATH_MARGIN;
        double minZ = doorway.minZ - MAID_PATH_MARGIN;
        double maxZ = doorway.maxZ + MAID_PATH_MARGIN;
        double low = 0.0D;
        double high = 1.0D;
        double dx = endX - startX;
        if (Math.abs(dx) < 1.0E-7D) {
            if (startX < minX || startX > maxX) {
                return false;
            }
        } else {
            double first = (minX - startX) / dx;
            double second = (maxX - startX) / dx;
            low = Math.max(low, Math.min(first, second));
            high = Math.min(high, Math.max(first, second));
        }
        double dz = endZ - startZ;
        if (Math.abs(dz) < 1.0E-7D) {
            return low <= high && startZ >= minZ && startZ <= maxZ;
        }
        double first = (minZ - startZ) / dz;
        double second = (maxZ - startZ) / dz;
        low = Math.max(low, Math.min(first, second));
        high = Math.min(high, Math.max(first, second));
        return low <= high;
    }

    private static boolean isDoorNode(PathPoint door, PathPoint node, boolean twoBlocksTall) {
        return node.xCoord == door.xCoord && node.zCoord == door.zCoord
            && (node.yCoord == door.yCoord || twoBlocksTall && node.yCoord == door.yCoord + 1);
    }

    private void setOpen(PathPoint point, Block block, boolean open) {
        int x = point.xCoord;
        int y = point.yCoord;
        int z = point.zCoord;
        if (block instanceof BlockDoor door) {
            door.func_150014_a(this.world, x, y, z, open);
        } else {
            int metadata = this.world.getBlockMetadata(x, y, z);
            this.world.setBlockMetadataWithNotify(x, y, z, open ? metadata | 4 : metadata & ~4, 2);
            this.world.playAuxSFX(1003, x, y, z, 0);
        }
    }

    // PORT: upstream EntityMaid#onClimbable renews protection even while vertical movement is paused.
    private void refreshClimbFallProtection() {
        PathEntity path = getPath();
        if (!this.maid.isActiveClimbing() || path == null || path.isFinished() || !hasVerticalClimbSegment(path)) {
            return;
        }
        int x = MathHelper.floor_double(this.maid.posX);
        int y = MathHelper.floor_double(this.maid.boundingBox.minY) - 1;
        int z = MathHelper.floor_double(this.maid.posZ);
        // Keep Forge's native current-box ladder hook and the upstream fallback to a ladder directly below.
        if (this.maid.isOnLadder() || this.world.blockExists(x, y, z) && this.world.getBlock(x, y, z)
            .isLadder(this.world, x, y, z, this.maid)) {
            this.maid.onClimbed();
        }
    }

    private static boolean hasVerticalClimbSegment(PathEntity path) {
        int index = path.getCurrentPathIndex();
        int end = Math.min(path.getCurrentPathLength(), index + 3) - 1;
        for (int i = Math.max(0, index - 3); i < end; ++i) {
            PathPoint first = path.getPathPointFromIndex(i);
            PathPoint second = path.getPathPointFromIndex(i + 1);
            if (first.xCoord == second.xCoord && first.zCoord == second.zCoord && first.yCoord != second.yCoord) {
                return true;
            }
        }
        return false;
    }

    private boolean climb(PathEntity path) {
        int index = path.getCurrentPathIndex();
        PathPoint point = path.getPathPointFromIndex(index);
        double feet = this.maid.boundingBox.minY;
        double dx = point.xCoord + 0.5D - this.maid.posX;
        double dz = point.zCoord + 0.5D - this.maid.posZ;
        if (dx * dx + dz * dz > 0.16D) {
            return false;
        }
        double rise = point.yCoord - feet;
        if (index + 1 < path.getCurrentPathLength()) {
            PathPoint next = path.getPathPointFromIndex(index + 1);
            if (point.xCoord == next.xCoord && point.zCoord == next.zCoord && point.yCoord != next.yCoord) {
                if (Math.abs(rise) < 0.05D) {
                    path.incrementPathIndex();
                    point = next;
                    rise = point.yCoord - feet;
                }
            } else if (index > 0) {
                PathPoint previous = path.getPathPointFromIndex(index - 1);
                if (previous.xCoord == point.xCoord && previous.zCoord == point.zCoord
                    && previous.yCoord != point.yCoord) {
                    // A* may combine the final rise and the first horizontal step. Vanilla air
                    // steering cannot clear that ledge if we leave the ladder one block early.
                    boolean ascending = previous.yCoord < point.yCoord;
                    if (ascending && next.yCoord == point.yCoord + 1) {
                        rise = next.yCoord - feet;
                    }
                    if (Math.abs(rise) < 0.05D) {
                        path.incrementPathIndex();
                        if (ascending) {
                            this.maid.motionY = 0.18D;
                            this.maid.motionX = (next.xCoord - point.xCoord) * 0.15D;
                            this.maid.motionZ = (next.zCoord - point.zCoord) * 0.15D;
                        }
                        return false;
                    }
                }
            }
        }
        int lowerY = Math.min(point.yCoord, MathHelper.floor_double(feet));
        if (Math.abs(rise) < 0.001D || !this.world.getBlock(point.xCoord, lowerY, point.zCoord)
            .isLadder(this.world, point.xCoord, lowerY, point.zCoord, this.maid)) {
            return false;
        }
        this.maid.setAIMoveSpeed(0.0F);
        this.maid.motionX = dx * 0.35D;
        this.maid.motionY = Math.copySign(Math.min(Math.abs(rise), 0.24D), rise);
        this.maid.motionZ = dz * 0.35D;
        this.maid.fallDistance = 0.0F;
        return true;
    }
}
