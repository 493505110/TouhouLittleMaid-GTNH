package com.github.tartaricacid.touhoulittlemaid.entity.ai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathNavigate;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.task.IFarmTask;
import com.github.tartaricacid.touhoulittlemaid.compat.tconstruct.TConstructHarvestCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation.MaidPathFindingBFS;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.init.MaidAchievements;

/**
 * PORT: upstream {@code MaidFarmMoveTask} plus {@code MaidFarmPlantTask}.
 *
 * <p>
 * Visits plots in upstream search order and keeps the first usable route.
 * Crop callbacks receive the crop coordinates, while movement and restrictions
 * use the plot base one block below.
 * </p>
 */
public class EntityAIMaidFarm extends EntityAIBase {

    private static final int VERTICAL_RADIUS = 2;
    private static final int MAX_SCAN_INTERVAL = 120;
    private static final int FOUND_PLOT_RETRY = 5;
    private static final int MAX_TARGET_TICKS = 300;

    private final EntityMaid maid;
    private final IFarmTask task;
    private final boolean searchSurroundingPlots;
    private int nextScanTick;
    private boolean hasTarget;
    private int targetX;
    private int targetY;
    private int targetZ;
    private int targetTicks;
    private PathEntity targetPath;
    private ChunkCoordinates lastWorkBase;

    public EntityAIMaidFarm(EntityMaid maid, IFarmTask task) {
        this(maid, task, false);
    }

    public EntityAIMaidFarm(EntityMaid maid, IFarmTask task, boolean searchSurroundingPlots) {
        this.maid = maid;
        this.task = task;
        this.searchSurroundingPlots = searchSurroundingPlots;
        setMutexBits(3);
    }

    @Override
    public boolean shouldExecute() {
        if (this.maid.ticksExisted < this.nextScanTick) {
            return false;
        }
        if (!findTarget()) {
            this.lastWorkBase = null;
            this.nextScanTick = this.maid.ticksExisted + 1
                + MAX_SCAN_INTERVAL
                + this.maid.getRNG()
                    .nextInt(MAX_SCAN_INTERVAL);
            return false;
        }
        this.nextScanTick = this.maid.ticksExisted + 1 + FOUND_PLOT_RETRY;
        this.lastWorkBase = new ChunkCoordinates(this.targetX, this.targetY - 1, this.targetZ);
        return true;
    }

    @Override
    public void startExecuting() {
        if (this.targetPath != null && !this.maid.getNavigator()
            .setPath(this.targetPath, EntityMaid.TASK_SPEED)) {
            resetTask();
        }
    }

    @Override
    public boolean continueExecuting() {
        if (!this.hasTarget || ++this.targetTicks > MAX_TARGET_TICKS
            || !isPlotAvailable(this.targetX, this.targetY, this.targetZ)) {
            return false;
        }
        double reachSq = reachSquared();
        return (isWithinReach(this.targetX, this.targetY, this.targetZ, reachSq) || pathEndsWithinReach(
            this.maid.getNavigator()
                .getPath(),
            this.targetX,
            this.targetY,
            this.targetZ,
            reachSq));
    }

    @Override
    public void updateTask() {
        if (!this.hasTarget || !isPlotAvailable(this.targetX, this.targetY, this.targetZ)) {
            return;
        }
        this.maid.getLookHelper()
            .setLookPosition(
                this.targetX + 0.5D,
                this.targetY - 0.5D,
                this.targetZ + 0.5D,
                10.0F,
                this.maid.getVerticalFaceSpeed());
        if (!isWithinReach(this.targetX, this.targetY, this.targetZ, reachSquared())) {
            return;
        }
        boolean harvested = canHarvest(this.targetX, this.targetY, this.targetZ);
        if (harvested) {
            harvest(this.maid, this.task, this.targetX, this.targetY, this.targetZ);
            this.maid.swingItem();
            MaidAchievements.MAID_FARM.award(this.maid.getOwner());
        }
        boolean plantAttempted = plant();
        if (plantAttempted) {
            MaidAchievements.MAID_FARM.award(this.maid.getOwner());
        }
        if (harvested || plantAttempted) {
            resetTask();
        }
    }

    /** Count only a completed harvest, before planting can change the same position again. */
    public static void harvest(EntityMaid maid, IFarmTask task, int x, int y, int z) {
        World world = maid.worldObj;
        ItemStack tool = maid.getHeldItem();
        if (!TConstructHarvestCompat.isTool(tool)) {
            task.harvest(maid, x, y, z);
            return;
        }
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        task.harvest(maid, x, y, z);
        if (world.getBlock(x, y, z) != block || world.getBlockMetadata(x, y, z) != meta) {
            TConstructHarvestCompat.afterHarvest(maid, tool, block, meta, x, y, z);
        }
    }

    @Override
    public void resetTask() {
        this.hasTarget = false;
        this.targetPath = null;
        this.targetTicks = 0;
        this.maid.getNavigator()
            .clearPathEntity();
    }

    private boolean findTarget() {
        ChunkCoordinates center = searchCenter();
        int radius = Math.max(1, MathHelper.floor_float(this.task.searchRadius(this.maid)));
        List<ItemStack> seeds = findSeeds();
        double reachSq = reachSquared();
        // PORT: upstream MaidMoveToBlockTask#searchForDestination shares one reachability BFS across candidates.
        MaidPathFindingBFS arrivalMap = new MaidPathFindingBFS(this.maid);
        for (int dy = 0; dy <= VERTICAL_RADIUS; dy = dy > 0 ? -dy : 1 - dy) {
            for (int ring = 0; ring < radius; ring++) {
                for (int dx = 0; dx <= ring; dx = dx > 0 ? -dx : 1 - dx) {
                    int firstZ = Math.abs(dx) == ring ? 0 : ring;
                    for (int dz = firstZ; dz <= ring; dz = dz > 0 ? -dz : 1 - dz) {
                        if (selectPlot(
                            center.posX + dx,
                            center.posY + dy,
                            center.posZ + dz,
                            seeds,
                            reachSq,
                            arrivalMap)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private ChunkCoordinates searchCenter() {
        if (!this.maid.hasHome()) {
            return new ChunkCoordinates(
                MathHelper.floor_double(this.maid.posX),
                MathHelper.floor_double(this.maid.posY),
                MathHelper.floor_double(this.maid.posZ));
        }
        ChunkCoordinates last = this.lastWorkBase;
        if (last != null && this.maid.isWithinHomeDistance(last.posX, last.posY, last.posZ)) {
            return last;
        }
        return this.maid.getHomePosition();
    }

    private List<ItemStack> findSeeds() {
        List<ItemStack> seeds = new ArrayList<>();
        MaidInventory inventory = this.maid.getMaidInventory();
        for (int slot = MaidInventory.MAIN_HAND; slot < inventory.getAvailableMaxIndex(); slot++) {
            if (slot >= MaidInventory.HEAD && slot < MaidInventory.EQUIPMENT_SLOTS) {
                continue;
            }
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.stackSize > 0 && this.task.isSeed(this.maid, stack)) {
                seeds.add(stack);
            }
        }

        return seeds;
    }

    private boolean isPlotAvailable(int x, int y, int z) {
        World world = this.maid.worldObj;
        return world.blockExists(x, y, z) && this.maid.isWithinHomeDistance(x, y - 1, z)
            && withinOwnerWorkRange(x, y, z)
            && (!this.task.checkCropPosAbove() || world.getBlock(x, y + 1, z)
                .getCollisionBoundingBoxFromPool(world, x, y + 1, z) == null);
    }

    private boolean withinOwnerWorkRange(int x, int y, int z) {
        if (this.maid.isHomeMode()) {
            return true;
        }
        EntityLivingBase owner = this.maid.getOwner();
        return owner != null && owner.worldObj == this.maid.worldObj
            && owner.getDistanceSq(x + 0.5D, y - 0.5D, z + 0.5D) < 8.0D * 8.0D;
    }

    private boolean selectPlot(int x, int y, int z, List<ItemStack> seeds, double reachSq,
        MaidPathFindingBFS arrivalMap) {
        if (!isPlotAvailable(x, y, z) || !canHarvest(x, y, z) && !canPlant(x, y, z, seeds)) {
            return false;
        }
        if (!arrivalMap.canPathReach(x, y - 1, z)
            && (!this.searchSurroundingPlots || !canReachSurroundingPlot(arrivalMap, x, y, z))) {
            return false;
        }
        PathEntity path = null;
        if (!isWithinReach(x, y, z, reachSq)) {
            path = findApproachPath(x, y, z, reachSq);
            if (path == null) {
                return false;
            }
        }
        this.hasTarget = true;
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
        this.targetPath = path;
        this.targetTicks = 0;
        return true;
    }

    private boolean canReachSurroundingPlot(MaidPathFindingBFS arrivalMap, int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (arrivalMap.canPathReach(x + dx, y - 1 + dy, z + dz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean canPlant(int x, int y, int z, List<ItemStack> seeds) {
        for (ItemStack seed : seeds) {
            if (this.task.canPlantAtWorkSite(this.maid, x, y, z, seed)) {
                return true;
            }
        }
        return false;
    }

    private PathEntity findApproachPath(int x, int y, int z, double reachSq) {
        double centerX = x + 0.5D;
        double centerZ = z + 0.5D;
        // 1.7.10 routes can end short of an obstructed crop. Accept the route only
        // when the final waypoint lets the maid work at the plot base.
        var navigator = this.maid.getNavigator();
        PathEntity path = navigator.getPathToXYZ(centerX, y, centerZ);
        if (pathEndsWithinReach(path, x, y, z, reachSq)) {
            return path;
        }
        double dx = centerX - this.maid.posX;
        double dz = centerZ - this.maid.posZ;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length > 1.0E-4D) {
            path = navigator.getPathToXYZ(centerX - dx / length * 1.2D, y, centerZ - dz / length * 1.2D);
            if (pathEndsWithinReach(path, x, y, z, reachSq)) {
                return path;
            }
        }
        return this.searchSurroundingPlots ? findSurroundingPath(navigator, x, y, z, reachSq) : null;
    }

    // PORT: MaidFarmSurroundingMoveTask checks a 3x3 area at the plot base and
    // above it. Its BFS also considers one block above each queried position.
    private PathEntity findSurroundingPath(PathNavigate navigator, int x, int y, int z, double reachSq) {
        World world = this.maid.worldObj;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dy == 0 && dx == 0 && dz == 0 || dx * dx + (dy + 0.5D) * (dy + 0.5D) + dz * dz > reachSq
                        || !world.blockExists(x + dx, y + dy, z + dz)
                        || !this.maid.isWithinHomeDistance(x + dx, y + dy, z + dz)) {
                        continue;
                    }
                    PathEntity path = navigator.getPathToXYZ(x + dx + 0.5D, y + dy, z + dz + 0.5D);
                    if (pathEndsWithinReach(path, x, y, z, reachSq)) {
                        return path;
                    }
                }
            }
        }
        return null;
    }

    private boolean pathEndsWithinReach(PathEntity path, int x, int y, int z, double reachSq) {
        PathPoint endPoint = path == null ? null : path.getFinalPathPoint();
        if (endPoint == null || path.isFinished()
            || !this.maid.isWithinHomeDistance(endPoint.xCoord, endPoint.yCoord, endPoint.zCoord)) {
            return false;
        }
        Vec3 end = path.getVectorFromIndex(this.maid, path.getCurrentPathLength() - 1);
        return end.squareDistanceTo(x + 0.5D, y - 0.5D, z + 0.5D) <= reachSq;
    }

    private double reachSquared() {
        double reach = this.task.getCloseEnoughDist();
        return reach * reach;
    }

    private boolean isWithinReach(int x, int y, int z, double reachSq) {
        return this.maid.getDistanceSq(x + 0.5D, y - 0.5D, z + 0.5D) <= reachSq;
    }

    private boolean canHarvest(int x, int y, int z) {
        World world = this.maid.worldObj;
        return this.task.canHarvest(this.maid, x, y, z) && world.getBlock(x, y, z)
            .canEntityDestroy(world, x, y, z, this.maid);
    }

    private boolean plant() {
        MaidInventory inventory = this.maid.getMaidInventory();
        for (int slot = MaidInventory.MAIN_HAND; slot < inventory.getAvailableMaxIndex(); slot++) {
            if (slot >= MaidInventory.HEAD && slot < MaidInventory.EQUIPMENT_SLOTS) {
                continue;
            }
            ItemStack seed = inventory.getStackInSlot(slot);
            if (seed == null || seed.stackSize <= 0
                || !this.task.isSeed(this.maid, seed)
                || !this.task.canPlantAtWorkSite(this.maid, this.targetX, this.targetY, this.targetZ, seed)) {
                continue;
            }
            int seedsUsed = this.task.plantAtWorkSite(this.maid, this.targetX, this.targetY, this.targetZ, seed);
            // PORT: upstream MaidFarmPlantTask clears its target after any canPlant=true attempt,
            // even when a custom plant callback reports no inventory cost or changes no block.
            this.maid.swingHand(slot == MaidInventory.OFF_HAND ? MaidInventory.OFF_HAND : MaidInventory.MAIN_HAND);
            if (seedsUsed > 0) {
                inventory.decrStackSize(slot, seedsUsed);
            }
            return true;
        }
        // No current seed, or all current seeds vetoed by canPlant: retain the target for retry.
        return false;
    }

    /** Whether the existing block permits a crop to be planted in its place. */
    public static boolean canReplaceForPlanting(World world, int x, int y, int z) {
        if (!world.blockExists(x, y, z)) {
            return false;
        }
        Block existing = world.getBlock(x, y, z);
        return !existing.getMaterial()
            .isLiquid() && existing.isReplaceable(world, x, y, z);
    }

    /** Places a validated crop and returns the seed cost after successful placement. */
    public static int placeCrop(World world, int x, int y, int z, Block crop, int metadata) {
        if (!world.setBlock(x, y, z, crop, metadata, 3) || world.getBlock(x, y, z) != crop) {
            return 0;
        }
        Block.SoundType sound = crop.stepSound;
        world.playSoundEffect(
            x + 0.5D,
            y + 0.5D,
            z + 0.5D,
            sound.func_150496_b(),
            (sound.getVolume() + 1.0F) / 2.0F,
            sound.getPitch() * 0.8F);
        return 1;
    }

    /**
     * PORT: {@code EntityMaid#destroyBlock}. Collects the vanilla drops, plays
     * the destroy particle and stores everything in the maid backpack; any
     * overflow is spawned as an item entity because the maid has no place for
     * it.
     */
    public static void breakBlockIntoInventory(EntityMaid maid, int x, int y, int z) {
        removeBlock(maid, x, y, z, true);
    }

    /** Removes a block with break particles, optionally collecting its drops. */
    public static boolean removeBlock(EntityMaid maid, int x, int y, int z, boolean collectDrops) {
        World world = maid.worldObj;
        Block block = world.getBlock(x, y, z);
        int meta = world.getBlockMetadata(x, y, z);
        List<ItemStack> drops = collectDrops ? block.getDrops(world, x, y, z, meta, 0) : List.of();
        if (!world.setBlockToAir(x, y, z)) {
            return false;
        }
        world.playAuxSFX(2001, x, y, z, Block.getIdFromBlock(block) | (meta << 12));
        storeDrops(maid, x, y, z, drops);
        return true;
    }

    /** Moves drops into the maid backpack, spawning the overflow at the block. */
    public static void storeDrops(EntityMaid maid, int x, int y, int z, List<ItemStack> drops) {
        World world = maid.worldObj;
        for (ItemStack drop : drops) {
            if (drop == null || drop.stackSize <= 0) {
                continue;
            }
            ItemStack remaining = maid.getMaidInventory()
                .addItemStackToInventory(drop);
            // PORT: upstream EntityMaid#dropResourcesToMaidInv uses Block.popResource for overflow.
            if (remaining != null && !world.isRemote
                && world.getGameRules()
                    .getGameRuleBooleanValue("doTileDrops")
                && !world.restoringBlockSnapshots) {
                EntityItem overflow = new EntityItem(world, x + 0.5D, y + 0.5D, z + 0.5D, remaining);
                overflow.delayBeforeCanPickup = 10;
                world.spawnEntityInWorld(overflow);
            }
        }
    }
}
