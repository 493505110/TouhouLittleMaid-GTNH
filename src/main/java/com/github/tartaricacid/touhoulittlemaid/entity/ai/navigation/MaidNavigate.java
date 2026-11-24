package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream MaidInteractWithDoor/MaidClimbTask. Follow vanilla paths for normal movement
// and handle openable blocks and vertical ladder segments before the 1.7.10 move helper ticks.
public final class MaidNavigate extends PathNavigate {

    private final EntityMaid maid;
    private final World world;
    private final Map<PathPoint, Block> opened = new HashMap<>();

    public MaidNavigate(EntityMaid maid) {
        super(maid, maid.worldObj);
        this.maid = maid;
        this.world = maid.worldObj;
    }

    @Override
    public PathEntity getPathToXYZ(double x, double y, double z) {
        setBreakDoors(this.maid.isOpenDoor());
        PathEntity path = super.getPathToXYZ(x, y, z);
        return completePath(path, x, y, z);
    }

    @Override
    public PathEntity getPathToEntityLiving(Entity target) {
        setBreakDoors(this.maid.isOpenDoor());
        PathEntity path = super.getPathToEntityLiving(target);
        return completePath(path, target.posX, target.boundingBox.minY, target.posZ);
    }

    private PathEntity completePath(PathEntity path, double x, double y, double z) {
        if (this.world.isRemote || this.maid.isInWater()
            || this.maid.isRiding()
            || !(this.maid.isOpenDoor() || this.maid.isOpenFenceGate() || this.maid.isActiveClimbing())) {
            return path;
        }
        PathPoint goal = new PathPoint(
            MathHelper.floor_double(x),
            MathHelper.floor_double(y),
            MathHelper.floor_double(z));
        float range = getPathSearchRange();
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        if (goal.equals(end) || this.maid.getDistanceSq(x, y, z) > range * range) {
            return path;
        }
        PathEntity alternate = new MaidPathFinder(this.maid, goal, range).find();
        return alternate == null ? path : alternate;
    }

    @Override
    public void onUpdateNavigation() {
        if (!noPath()) {
            PathEntity path = getPath();
            PathPoint end = path.getFinalPathPoint();
            // PORT: upstream MaidAwaitTask clears stale targets when the home bounds change.
            if (end != null && !this.maid.isWithinHomeDistance(end.xCoord, end.yCoord, end.zCoord)) {
                clearPathEntity();
                closePassedDoors();
                return;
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
        }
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
            if (this.world.getBlock(x, y, z) != block || !block.getBlocksMovement(this.world, x, y, z)
                || this.world.isBlockIndirectlyGettingPowered(x, y, z)
                || (block instanceof BlockDoor && this.world.isBlockIndirectlyGettingPowered(x, y + 1, z))) {
                iterator.remove();
                continue;
            }
            if (this.maid.getDistanceSq(x + 0.5D, y, z + 0.5D) <= 2.25D && !noPath()) {
                continue;
            }
            AxisAlignedBB area = AxisAlignedBB.getBoundingBox(x, y, z, x + 1, y + 2, z + 1)
                .expand(0.15D, 0, 0.15D);
            if (this.world.getEntitiesWithinAABB(EntityLivingBase.class, area)
                .isEmpty()) {
                setOpen(door, block, false);
                iterator.remove();
            }
        }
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
        if (Math.abs(rise) < 0.05D && index + 1 < path.getCurrentPathLength()) {
            PathPoint next = path.getPathPointFromIndex(index + 1);
            if (point.xCoord == next.xCoord && point.zCoord == next.zCoord && point.yCoord != next.yCoord) {
                path.incrementPathIndex();
                point = next;
            } else if (index > 0) {
                PathPoint previous = path.getPathPointFromIndex(index - 1);
                if (previous.xCoord == point.xCoord && previous.zCoord == point.zCoord
                    && previous.yCoord != point.yCoord) {
                    path.incrementPathIndex();
                    if (previous.yCoord < point.yCoord) {
                        this.maid.motionY = 0.18D;
                    }
                    return false;
                }
            }
        }
        rise = point.yCoord - feet;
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
