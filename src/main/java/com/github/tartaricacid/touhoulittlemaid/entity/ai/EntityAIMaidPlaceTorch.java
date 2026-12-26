package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code MaidTorchMoveTask} and {@code MaidTorchPlaceTask}.
 * One 1.7.10 goal owns both the route and the placement.
 */
public class EntityAIMaidPlaceTorch extends EntityAIBase {

    private static final int MAX_SCAN_INTERVAL = 120;
    private static final int FOUND_SPOT_RETRY = 5;
    private static final int VERTICAL_RADIUS = 2;
    private static final int DARKNESS = 9;
    private static final double REACH_SQ = 4.0D;
    private static final double OWNER_RANGE_SQ = 64.0D;

    private final EntityMaid maid;
    private int nextScanTick;
    private int targetX;
    private int targetY;
    private int targetZ;
    private PathEntity targetPath;
    private ChunkCoordinates lastWorkPosition;

    public EntityAIMaidPlaceTorch(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (this.maid.ticksExisted < this.nextScanTick) {
            return false;
        }
        this.nextScanTick = this.maid.ticksExisted + 1
            + MAX_SCAN_INTERVAL
            + this.maid.getRNG()
                .nextInt(MAX_SCAN_INTERVAL);
        if (!hasTorch()) {
            return false;
        }
        if (!findSpot()) {
            this.lastWorkPosition = null;
            return false;
        }
        this.nextScanTick = this.maid.ticksExisted + 1 + FOUND_SPOT_RETRY;
        this.lastWorkPosition = new ChunkCoordinates(this.targetX, this.targetY - 1, this.targetZ);
        return true;
    }

    @Override
    public void startExecuting() {
        this.maid.getNavigator()
            .setPath(this.targetPath, EntityMaid.TASK_SPEED);
    }

    @Override
    public boolean continueExecuting() {
        // PORT: MaidTorchPlaceTask checks supplies on arrival, independently of the walk target.
        return this.targetPath != null && isSpotUsable(this.targetX, this.targetY, this.targetZ)
            && (isWithinReach() || !this.maid.getNavigator()
                .noPath());
    }

    @Override
    public void updateTask() {
        if (this.targetPath == null || !isWithinReach()) {
            return;
        }
        int slot = findTorchSlot();
        // PORT: MaidTorchPlaceTask retains its target when arrival-time supply is unavailable.
        if (slot < 0) {
            return;
        }
        World world = this.maid.worldObj;
        int x = this.targetX;
        int y = this.targetY;
        int z = this.targetZ;
        if (isSpotUsable(x, y, z)) {
            int metadata = Blocks.torch.onBlockPlaced(world, x, y, z, ForgeDirection.UP.ordinal(), 0.5F, 0.0F, 0.5F, 0);
            if (metadata != 0 && world.setBlock(x, y, z, Blocks.torch, metadata, 3)
                && world.getBlock(x, y, z) == Blocks.torch) {
                Block.SoundType sound = Blocks.torch.stepSound;
                world.playSoundEffect(
                    x + 0.5D,
                    y + 0.5D,
                    z + 0.5D,
                    sound.func_150496_b(),
                    (sound.getVolume() + 1.0F) / 2.0F,
                    sound.getPitch() * 0.8F);
                consumeTorch(slot);
            }
        }
        resetTask();
    }

    @Override
    public void resetTask() {
        this.targetPath = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private boolean findSpot() {
        int centerX = MathHelper.floor_double(this.maid.posX);
        int centerY = MathHelper.floor_double(this.maid.posY);
        int centerZ = MathHelper.floor_double(this.maid.posZ);
        if (this.maid.hasHome()) {
            ChunkCoordinates last = this.lastWorkPosition;
            boolean useLast = last != null && this.maid.isWithinHomeDistance(last.posX, last.posY, last.posZ);
            ChunkCoordinates center = useLast ? last : this.maid.getHomePosition();
            centerX = center.posX;
            centerY = center.posY + (useLast ? 1 : 0);
            centerZ = center.posZ;
        }
        int radius = Math.round(
            this.maid.getTask()
                .searchRadius(this.maid));
        for (int dy = 0; dy <= VERTICAL_RADIUS; dy = dy > 0 ? -dy : 1 - dy) {
            for (int distance = 0; distance < radius; distance++) {
                for (int dx = 0; dx <= distance; dx = dx > 0 ? -dx : 1 - dx) {
                    int firstZ = Math.abs(dx) == distance ? 0 : distance;
                    for (int dz = firstZ; dz <= distance; dz = dz > 0 ? -dz : 1 - dz) {
                        int x = centerX + dx;
                        int y = centerY + dy;
                        int z = centerZ + dz;
                        if (!isSpotUsable(x, y, z)) {
                            continue;
                        }
                        PathEntity path = this.maid.getNavigator()
                            .getPathToXYZ(x + 0.5D, y, z + 0.5D);
                        PathPoint end = path == null ? null : path.getFinalPathPoint();
                        if (end == null || end.xCoord != x || end.yCoord != y || end.zCoord != z) {
                            continue;
                        }
                        this.targetX = x;
                        this.targetY = y;
                        this.targetZ = z;
                        this.targetPath = path;
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isSpotUsable(int x, int y, int z) {
        World world = this.maid.worldObj;
        if (!world.blockExists(x, y, z) || !this.maid.isWithinHomeDistance(x, y - 1, z)
            || !this.maid.isWithinHomeDistance(x, y, z)
            || !withinOwnerRange(x, y, z)) {
            return false;
        }
        Block block = world.getBlock(x, y, z);
        return !block.getMaterial()
            .isLiquid() && (world.isAirBlock(x, y, z) || block.isReplaceable(world, x, y, z))
            && world.getBlockLightValue_do(x, y, z, false) < DARKNESS
            && (World.doesBlockHaveSolidTopSurface(world, x, y - 1, z) || world.getBlock(x, y - 1, z)
                .canPlaceTorchOnTop(world, x, y - 1, z));
    }

    private boolean withinOwnerRange(int x, int y, int z) {
        if (this.maid.isHomeMode()) {
            return true;
        }
        EntityLivingBase owner = this.maid.getOwner();
        return owner != null && owner.getDistanceSq(x + 0.5D, y - 0.5D, z + 0.5D) < OWNER_RANGE_SQ;
    }

    private boolean isWithinReach() {
        return this.maid.getDistanceSq(this.targetX + 0.5D, this.targetY - 0.5D, this.targetZ + 0.5D) <= REACH_SQ;
    }

    private boolean hasTorch() {
        return findTorchSlot() >= 0;
    }

    private int findTorchSlot() {
        Item torch = Item.getItemFromBlock(Blocks.torch);
        return this.maid.getMaidInventory()
            .findItemOrRequest(stack -> stack.getItem() == torch, false);
    }

    private void consumeTorch(int slot) {
        this.maid.swingHand(slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND);
        this.maid.getMaidInventory()
            .decrStackSize(slot, 1);
    }
}
