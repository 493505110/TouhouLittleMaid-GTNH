package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.EnumMap;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockAction;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// PORT: upstream entity/ai/brain/task/MaidStealEdibleMoveBlockTask / MaidStealEdibleUseTask.
// Native EntityAITasks scans starts every three ticks; eligible cooldowns tick separately.
public final class EntityAIMaidEdible extends EntityAIBase {

    private static final int HORIZONTAL_SEARCH_RANGE = 5;
    private static final int VERTICAL_SEARCH_RANGE = 4;
    private static final int CHECK_INTERVAL = 45 * 20;
    private static final double REACH_SQUARED = 2.25D;

    private final EntityMaid maid;
    private final EnumMap<MaidActivity, Integer> searchCooldowns = new EnumMap<>(MaidActivity.class);
    private IMaidEdibleBlock edibleBlock;
    private PathEntity path;
    private int targetX;
    private int targetY;
    private int targetZ;
    private int itemSlot = -1;
    private boolean checkBlocked;
    private boolean placing;

    public EntityAIMaidEdible(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    /** Called once per server living tick, before the native goal scheduler. */
    public void tickSearchCooldown() {
        this.checkBlocked = false;
        if (!canSearch() || this.edibleBlock != null
            || !this.maid.getNavigator()
                .noPath()) {
            return;
        }
        MaidActivity activity = this.maid.getBrain()
            .getActivity();
        int remaining = this.searchCooldowns.getOrDefault(activity, 0);
        if (remaining > 0) {
            this.searchCooldowns.put(activity, remaining - 1);
            this.checkBlocked = true;
        }
    }

    @Override
    public boolean shouldExecute() {
        if (!canSearch() || this.edibleBlock != null
            || !this.maid.getNavigator()
                .noPath()
            || this.checkBlocked) {
            return false;
        }
        MaidActivity activity = this.maid.getBrain()
            .getActivity();
        if (this.searchCooldowns.getOrDefault(activity, 0) > 0) {
            return false;
        }
        this.searchCooldowns.put(
            activity,
            CHECK_INTERVAL + this.maid.getRNG()
                .nextInt(CHECK_INTERVAL));
        if (!findTarget()) {
            return false;
        }
        this.searchCooldowns.put(activity, CHECK_INTERVAL);
        return true;
    }

    @Override
    public void startExecuting() {
        if (this.path != null) {
            this.maid.getNavigator()
                .setPath(this.path, EntityMaid.TASK_SPEED);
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
        resetTask();
    }

    @Override
    public void resetTask() {
        this.edibleBlock = null;
        this.path = null;
        this.itemSlot = -1;
        this.placing = false;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private boolean findTarget() {
        List<IMaidEdibleBlock> edibleBlocks = MaidEdibleBlockManager.getEdibleBlocks();
        MaidEdibleBlockAction previous = this.maid.getBrain()
            .getMemory(MaidBrain.EDIBLE_BLOCK_ACTION)
            .orElse(null);
        if (previous == MaidEdibleBlockAction.TRY_STEAL) {
            int slot = findPlaceSlot(edibleBlocks);
            if (slot >= 0) {
                this.maid.getBrain()
                    .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_PLACE);
                return findPlacementTarget(edibleBlocks, slot);
            }
        }
        this.maid.getBrain()
            .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
        return findStealTarget(edibleBlocks);
    }

    private int findPlaceSlot(List<IMaidEdibleBlock> edibleBlocks) {
        for (int slot = MaidInventory.EQUIPMENT_SLOTS; slot < this.maid.getAvailableBackpackIndex(); slot++) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            for (IMaidEdibleBlock edible : edibleBlocks) {
                if (edible.canPlaceAsFood(this.maid, stack, slot)) {
                    return slot;
                }
            }
        }
        return -1;
    }

    private boolean findPlacementTarget(List<IMaidEdibleBlock> edibleBlocks, int slot) {
        ItemStack stack = this.maid.getMaidInventory()
            .getStackInSlot(slot);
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
        return false;
    }

    private boolean findStealTarget(List<IMaidEdibleBlock> edibleBlocks) {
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
            && (activity == MaidActivity.IDLE || activity == MaidActivity.WORK);
    }
}
