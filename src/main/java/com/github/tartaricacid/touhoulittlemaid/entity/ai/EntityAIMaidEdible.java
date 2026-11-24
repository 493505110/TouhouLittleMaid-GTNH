package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// PORT: upstream MaidStealEdibleMoveBlockTask / MaidStealEdibleUseTask.
public final class EntityAIMaidEdible extends EntityAIBase {

    private static final int HORIZONTAL_SEARCH_RANGE = 5;
    private static final int VERTICAL_SEARCH_RANGE = 4;
    private static final int CHECK_INTERVAL = 45 * 20;
    private static final double REACH_SQUARED = 2.25D;

    private final EntityMaid maid;
    private IMaidEdibleBlock edibleBlock;
    private PathEntity path;
    private int targetX;
    private int targetY;
    private int targetZ;
    private int itemSlot = -1;
    private int nextCheckTick;
    private boolean placing;

    public EntityAIMaidEdible(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (!canSearch() || this.maid.ticksExisted < this.nextCheckTick) {
            return false;
        }
        this.nextCheckTick = this.maid.ticksExisted + CHECK_INTERVAL;
        return findTarget();
    }

    @Override
    public void startExecuting() {
        if (this.path != null) {
            this.maid.getNavigator()
                .setPath(this.path, EntityMaid.FOLLOW_SPEED);
        }
    }

    @Override
    public boolean continueExecuting() {
        return this.edibleBlock != null && canSearch()
            && (this.maid.getDistanceSq(this.targetX + 0.5D, this.targetY + 0.5D, this.targetZ + 0.5D) <= REACH_SQUARED
                || !this.maid.getNavigator()
                    .noPath());
    }

    @Override
    public void updateTask() {
        if (this.maid.getDistanceSq(this.targetX + 0.5D, this.targetY + 0.5D, this.targetZ + 0.5D) > REACH_SQUARED) {
            return;
        }
        boolean succeeded;
        if (this.placing) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(this.itemSlot);
            succeeded = this.edibleBlock.canPlaceAsFood(this.maid, stack, this.itemSlot) && this.edibleBlock
                .placeAsFood(this.maid, this.targetX, this.targetY, this.targetZ, stack, this.itemSlot);
            if (succeeded) {
                this.placing = false;
                this.itemSlot = -1;
                this.maid.swingItem();
                return;
            }
        } else {
            Block block = this.maid.worldObj.getBlock(this.targetX, this.targetY, this.targetZ);
            int metadata = this.maid.worldObj.getBlockMetadata(this.targetX, this.targetY, this.targetZ);
            succeeded = this.edibleBlock
                .shouldMoveTo(this.maid, this.targetX, this.targetY, this.targetZ, block, metadata)
                && this.edibleBlock.consume(this.maid, this.targetX, this.targetY, this.targetZ, block, metadata);
            if (succeeded) {
                this.maid.recordEdibleBlock(
                    this.edibleBlock
                        .getFavorabilityPoints(this.maid, this.targetX, this.targetY, this.targetZ, block, metadata));
            }
        }
        if (succeeded) {
            this.maid.swingItem();
        }
        this.edibleBlock = null;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    @Override
    public void resetTask() {
        this.edibleBlock = null;
        this.path = null;
        this.itemSlot = -1;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private boolean findTarget() {
        List<IMaidEdibleBlock> edibleBlocks = MaidEdibleBlockManager.getEdibleBlocks();
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < this.maid.getAvailableBackpackIndex(); slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            for (int x = -HORIZONTAL_SEARCH_RANGE; x <= HORIZONTAL_SEARCH_RANGE; x++) {
                for (int z = -HORIZONTAL_SEARCH_RANGE; z <= HORIZONTAL_SEARCH_RANGE; z++) {
                    for (int y = -VERTICAL_SEARCH_RANGE; y <= VERTICAL_SEARCH_RANGE; y++) {
                        int blockX = MathHelper.floor_double(this.maid.posX) + x;
                        int blockY = MathHelper.floor_double(this.maid.posY) + y;
                        int blockZ = MathHelper.floor_double(this.maid.posZ) + z;
                        if (!this.maid.worldObj.blockExists(blockX, blockY, blockZ)) {
                            continue;
                        }
                        for (IMaidEdibleBlock edible : edibleBlocks) {
                            if (edible.canPlaceAsFood(this.maid, stack, slot)
                                && edible.shouldPlaceTo(this.maid, blockX, blockY, blockZ, stack)
                                && setTarget(edible, blockX, blockY, blockZ, slot, true)) {
                                return true;
                            }
                        }
                    }
                }
            }
        }
        for (int x = -HORIZONTAL_SEARCH_RANGE; x <= HORIZONTAL_SEARCH_RANGE; x++) {
            for (int z = -HORIZONTAL_SEARCH_RANGE; z <= HORIZONTAL_SEARCH_RANGE; z++) {
                for (int y = -VERTICAL_SEARCH_RANGE; y <= VERTICAL_SEARCH_RANGE; y++) {
                    int blockX = MathHelper.floor_double(this.maid.posX) + x;
                    int blockY = MathHelper.floor_double(this.maid.posY) + y;
                    int blockZ = MathHelper.floor_double(this.maid.posZ) + z;
                    if (!this.maid.worldObj.blockExists(blockX, blockY, blockZ)) {
                        continue;
                    }
                    Block block = this.maid.worldObj.getBlock(blockX, blockY, blockZ);
                    int metadata = this.maid.worldObj.getBlockMetadata(blockX, blockY, blockZ);
                    for (IMaidEdibleBlock edible : edibleBlocks) {
                        if (edible.shouldMoveTo(this.maid, blockX, blockY, blockZ, block, metadata)
                            && setTarget(edible, blockX, blockY, blockZ, -1, false)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private boolean setTarget(IMaidEdibleBlock edible, int x, int y, int z, int slot, boolean placing) {
        if (!this.maid.isWithinHomeDistance(x, y, z)) {
            return false;
        }
        PathEntity candidate = this.maid.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) <= REACH_SQUARED ? null
            : this.maid.getNavigator()
                .getPathToXYZ(x + 0.5D, y, z + 0.5D);
        if (candidate != null) {
            PathPoint end = candidate.getFinalPathPoint();
            if (end == null || Math.abs(end.xCoord - x) > 1
                || Math.abs(end.yCoord - y) > 1
                || Math.abs(end.zCoord - z) > 1) {
                return false;
            }
        } else if (this.maid.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > REACH_SQUARED) {
            return false;
        }
        this.edibleBlock = edible;
        this.path = candidate;
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
        this.itemSlot = slot;
        this.placing = placing;
        return true;
    }

    private boolean canSearch() {
        MaidActivity activity = this.maid.getBrain()
            .getActivity();
        return this.maid.isTamed() && !this.maid.isSitting()
            && this.maid.ridingEntity == null
            && (activity == MaidActivity.IDLE || activity == MaidActivity.WORK)
            && this.maid.canTakeEdibleBlock();
    }
}
