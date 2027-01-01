package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.EnumMap;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.RandomPositionGenerator;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;
import com.github.tartaricacid.touhoulittlemaid.config.GeneralConfig;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidBrain;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockAction;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.edible.MaidEdibleBlockManager;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidPathFindingBFS;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

// PORT: upstream entity/ai/brain/task/MaidStealEdibleMoveBlockTask / MaidStealEdibleUseTask.
// Native EntityAITasks scans starts every three ticks; eligible cooldowns tick separately.
public final class EntityAIMaidEdible extends EntityAIBase {

    private static final int HORIZONTAL_SEARCH_RANGE = 5;
    // PORT: upstream MaidMoveToBlockTask(movementSpeed, 2), verticalSearchStart=0,
    // and candidate y = centerY + searchY - 1.
    private static final int[] VERTICAL_SEARCH_OFFSETS = { -1, 0, -2, 1, -3 };
    private static final int CHECK_INTERVAL = 45 * 20;
    // PORT: upstream MaidStealEdibleUseTask(2) accepts targets within two blocks.
    private static final double REACH_SQUARED = 4.0D;

    private final EntityMaid maid;
    private final EnumMap<MaidActivity, Integer> searchCooldowns = new EnumMap<>(MaidActivity.class);
    private final EnumMap<MaidActivity, int[]> workSearchPositions = new EnumMap<>(MaidActivity.class);
    private boolean hasTarget;
    private PathEntity path;
    private int targetX;
    private int targetY;
    private int targetZ;
    private boolean checkBlocked;
    private boolean fallbackPath;

    public EntityAIMaidEdible(EntityMaid maid) {
        this.maid = maid;
        setMutexBits(3);
    }

    /** Called once per server living tick, before the native goal scheduler. */
    public void tickSearchCooldown() {
        this.checkBlocked = false;
        if (!canSearch() || this.hasTarget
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
        if (!canSearch() || this.hasTarget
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
        if (!findTarget(activity)) {
            this.workSearchPositions.remove(activity);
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
        return this.hasTarget && canSearch()
            && (this.maid.getDistanceSq(this.targetX + 0.5D, this.targetY + 0.5D, this.targetZ + 0.5D) <= REACH_SQUARED
                || !this.maid.getNavigator()
                    .noPath()
                || this.fallbackPath);
    }

    @Override
    public void updateTask() {
        if (this.maid.getDistanceSq(this.targetX + 0.5D, this.targetY + 0.5D, this.targetZ + 0.5D) > REACH_SQUARED) {
            if (this.fallbackPath && this.maid.getNavigator()
                .noPath()) {
                this.fallbackPath = false;
                PathEntity targetPath = this.maid.getNavigator()
                    .getPathToXYZ(this.targetX + 0.5D, this.targetY, this.targetZ + 0.5D);
                if (targetPath == null || !this.maid.getNavigator()
                    .setPath(targetPath, EntityMaid.TASK_SPEED)) {
                    resetTask();
                }
            }
            return;
        }
        MaidEdibleBlockAction action = this.maid.getBrain()
            .getMemory(MaidBrain.EDIBLE_BLOCK_ACTION)
            .orElse(null);
        if (action == MaidEdibleBlockAction.TRY_PLACE) {
            placeCurrentTarget();
        } else if (action == MaidEdibleBlockAction.TRY_STEAL) {
            consumeCurrentTarget();
        }
    }

    // PORT: upstream MaidStealEdibleUseTask resolves current inventory and handlers on arrival.
    // With no matching action/item/block, retain the destination and wait for a later tick.
    private void placeCurrentTarget() {
        List<IMaidEdibleBlock> edibleBlocks = MaidEdibleBlockManager.getEdibleBlocks();
        for (int slot = MaidInventory.MAIN_HAND; slot
            < this.maid.getAvailableBackpackIndex(); slot = nextAvailableSlot(slot)) {
            ItemStack stack = this.maid.getMaidInventory()
                .getStackInSlot(slot);
            if (stack == null || stack.stackSize <= 0) {
                continue;
            }
            for (IMaidEdibleBlock edible : edibleBlocks) {
                if (edible.canPlaceAsFood(this.maid, stack, slot)) {
                    finishUse(edible.placeAsFood(this.maid, this.targetX, this.targetY, this.targetZ, stack, slot));
                    return;
                }
            }
        }
    }

    private void consumeCurrentTarget() {
        Block block = this.maid.worldObj.getBlock(this.targetX, this.targetY, this.targetZ);
        int metadata = this.maid.worldObj.getBlockMetadata(this.targetX, this.targetY, this.targetZ);
        for (IMaidEdibleBlock edible : MaidEdibleBlockManager.getEdibleBlocks()) {
            if (edible.shouldMoveTo(this.maid, this.targetX, this.targetY, this.targetZ, block, metadata)) {
                boolean succeeded = edible
                    .consume(this.maid, this.targetX, this.targetY, this.targetZ, block, metadata);
                if (succeeded) {
                    this.maid.recordEdibleBlock(
                        edible.getFavorabilityPoints(
                            this.maid,
                            this.targetX,
                            this.targetY,
                            this.targetZ,
                            block,
                            metadata));
                }
                finishUse(succeeded);
                return;
            }
        }
    }

    private void finishUse(boolean succeeded) {
        if (succeeded) {
            this.maid.swingItem();
        }
        resetTask();
    }

    @Override
    public void resetTask() {
        this.hasTarget = false;
        this.path = null;
        this.fallbackPath = false;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private boolean findTarget(MaidActivity activity) {
        List<IMaidEdibleBlock> edibleBlocks = MaidEdibleBlockManager.getEdibleBlocks();
        // PORT: one arrival map per search, shared by every candidate using the current navigation graph.
        MaidPathFindingBFS arrivalMap = new MaidPathFindingBFS(this.maid);
        MaidEdibleBlockAction previous = this.maid.getBrain()
            .getMemory(MaidBrain.EDIBLE_BLOCK_ACTION)
            .orElse(null);
        if (previous == MaidEdibleBlockAction.TRY_STEAL) {
            int slot = findPlaceSlot(edibleBlocks);
            if (slot >= 0) {
                this.maid.getBrain()
                    .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_PLACE);
                return findPlacementTarget(edibleBlocks, slot, activity, arrivalMap);
            }
        }
        this.maid.getBrain()
            .setMemory(MaidBrain.EDIBLE_BLOCK_ACTION, MaidEdibleBlockAction.TRY_STEAL);
        return findStealTarget(edibleBlocks, activity, arrivalMap);
    }

    private int findPlaceSlot(List<IMaidEdibleBlock> edibleBlocks) {
        for (int slot = MaidInventory.MAIN_HAND; slot
            < this.maid.getAvailableBackpackIndex(); slot = nextAvailableSlot(slot)) {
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

    /** Keep callback indices in this port's physical inventory, skipping armor. */
    private static int nextAvailableSlot(int slot) {
        return slot == MaidInventory.OFF_HAND ? MaidInventory.EQUIPMENT_SLOTS : slot + 1;
    }

    private boolean findPlacementTarget(List<IMaidEdibleBlock> edibleBlocks, int slot, MaidActivity activity,
        MaidPathFindingBFS arrivalMap) {
        ItemStack stack = this.maid.getMaidInventory()
            .getStackInSlot(slot);
        int[] center = getSearchCenter(activity);
        return visitSearchPositions(center, getHorizontalSearchRange(), (blockX, blockY, blockZ) -> {
            for (IMaidEdibleBlock edible : edibleBlocks) {
                if (edible.shouldPlaceTo(this.maid, blockX, blockY, blockZ, stack)
                    && setTarget(blockX, blockY, blockZ, activity, arrivalMap)) {
                    return true;
                }
            }
            return false;
        });
    }

    private boolean findStealTarget(List<IMaidEdibleBlock> edibleBlocks, MaidActivity activity,
        MaidPathFindingBFS arrivalMap) {
        int[] center = getSearchCenter(activity);
        return visitSearchPositions(center, getHorizontalSearchRange(), (blockX, blockY, blockZ) -> {
            Block block = this.maid.worldObj.getBlock(blockX, blockY, blockZ);
            int metadata = this.maid.worldObj.getBlockMetadata(blockX, blockY, blockZ);
            for (IMaidEdibleBlock edible : edibleBlocks) {
                if (edible.shouldMoveTo(this.maid, blockX, blockY, blockZ, block, metadata)
                    && setTarget(blockX, blockY, blockZ, activity, arrivalMap)) {
                    return true;
                }
            }
            return false;
        });
    }

    // PORT: upstream MaidMoveToBlockTask#searchForDestination scans y layers, then increasing square rings.
    private boolean visitSearchPositions(int[] center, int searchRange, SearchPositionVisitor visitor) {
        for (int yOffset : VERTICAL_SEARCH_OFFSETS) {
            for (int ring = 0; ring < searchRange; ring++) {
                for (int x = 0; x <= ring; x = x > 0 ? -x : 1 - x) {
                    int firstZ = x < ring && x > -ring ? ring : 0;
                    for (int z = firstZ; z <= ring; z = z > 0 ? -z : 1 - z) {
                        int blockX = center[0] + x;
                        int blockY = center[1] + yOffset;
                        int blockZ = center[2] + z;
                        if (!this.maid.worldObj.blockExists(blockX, blockY, blockZ)
                            || !isWithinSearchRestriction(blockX, blockY, blockZ)) {
                            continue;
                        }
                        if (visitor.visit(blockX, blockY, blockZ)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private int[] getSearchCenter(MaidActivity activity) {
        if (this.maid.hasHome()) {
            int[] previous = this.workSearchPositions.get(activity);
            if (previous != null && this.maid.isWithinHomeDistance(previous[0], previous[1], previous[2])) {
                return new int[] { previous[0], previous[1], previous[2] };
            }
            var home = this.maid.getHomePosition();
            return new int[] { home.posX, home.posY, home.posZ };
        }
        return new int[] { MathHelper.floor_double(this.maid.posX), MathHelper.floor_double(this.maid.posY),
            MathHelper.floor_double(this.maid.posZ) };
    }

    private int getHorizontalSearchRange() {
        int restrictionRadius = this.maid.hasHome() ? (int) this.maid.func_110174_bM() : GeneralConfig.maidNonHomeRange;
        return Math.max(0, Math.min(restrictionRadius, HORIZONTAL_SEARCH_RANGE));
    }

    private boolean isWithinSearchRestriction(int x, int y, int z) {
        return !this.maid.hasHome() || this.maid.isWithinHomeDistance(x, y, z);
    }

    private boolean setTarget(int x, int y, int z, MaidActivity activity, MaidPathFindingBFS arrivalMap) {
        if (!this.maid.isWithinHomeDistance(x, y, z)) {
            return false;
        }
        if (!arrivalMap.canReachEdible(x, y, z)) {
            return false;
        }
        boolean needsPath = this.maid.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) > REACH_SQUARED;
        PathEntity candidate = needsPath ? this.maid.getNavigator()
            .getPathToXYZ(x + 0.5D, y, z + 0.5D) : null;
        boolean usesFallback = false;
        if (needsPath && candidate == null) {
            // PORT: upstream MoveToTargetSink tries one random point towards the original target.
            // 1.7.10's generator has different sampling rules, but preserves the directional fallback.
            Vec3 backup = RandomPositionGenerator
                .findRandomTargetBlockTowards(this.maid, 10, 7, Vec3.createVectorHelper(x + 0.5D, y + 0.5D, z + 0.5D));
            if (backup != null) {
                candidate = this.maid.getNavigator()
                    .getPathToXYZ(backup.xCoord, backup.yCoord, backup.zCoord);
                usesFallback = candidate != null;
            }
            if (candidate == null) {
                return false;
            }
        }
        if (!this.maid.isHomeMode()) {
            // PORT: upstream MaidMoveToBlockTask#checkOwnerPos uses a strict center distance of eight blocks.
            EntityLivingBase owner = this.maid.getOwner();
            if (owner == null || !(owner.getDistanceSq(x + 0.5D, y + 0.5D, z + 0.5D) < 64.0D)) {
                return false;
            }
        }
        this.hasTarget = true;
        this.path = candidate;
        this.fallbackPath = usesFallback;
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
        this.workSearchPositions.put(activity, new int[] { x, y, z });
        return true;
    }

    private boolean canSearch() {
        MaidActivity activity = this.maid.getBrain()
            .getActivity();
        return this.maid.isTamed() && !this.maid.isSitting()
            && this.maid.ridingEntity == null
            && (activity == MaidActivity.IDLE || activity == MaidActivity.WORK);
    }

    @FunctionalInterface
    private interface SearchPositionVisitor {

        boolean visit(int x, int y, int z);
    }
}
