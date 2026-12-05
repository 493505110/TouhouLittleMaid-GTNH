package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.pathfinding.PathFinder;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.mixin.PathFinderAccessor;

// MIT. PORT: upstream entity/ai/navigation/MaidNodeEvaluator — share land types and costs between A* and food BFS.
// Legacy getSafePoint supplies fall geometry; modern diagonal, step-rise and clearance checks filter the graph.
final class MaidLandNodeEvaluator {

    private static final int[] STEP_X = { 0, -1, 1, 0 };
    private static final int[] STEP_Z = { 1, 0, 0, -1 };
    private static final int[] DIAGONAL_X = { -1, 1, -1, 1 };
    private static final int[] DIAGONAL_Z = { -1, -1, 1, 1 };
    private static final int[][] DIAGONAL_SIDES = { { 1, 3 }, { 2, 3 }, { 1, 0 }, { 2, 0 } };

    private final EntityMaid maid;
    private final World world;
    private final MaidPathTerrain terrain;
    private final PathFinder legacy;
    private final PathPoint size;
    private final Map<PathPoint, Integer> costs = new HashMap<>();
    private final Map<PathPoint, Double> floorLevels = new HashMap<>();

    MaidLandNodeEvaluator(EntityMaid maid) {
        this.maid = maid;
        this.world = maid.worldObj;
        this.terrain = MaidPathTerrain.forLand(maid);
        this.size = new PathPoint(
            MathHelper.floor_float(maid.width + 1.0F),
            MathHelper.floor_float(maid.height + 1.0F),
            MathHelper.floor_float(maid.width + 1.0F));
        // Modern land navigation permits water with a positive malus, rather than forbidding all water cells.
        this.legacy = new PathFinder(this.world, true, maid.isOpenDoor(), false, false) {

            @Override
            public int getVerticalOffset(Entity entity, int x, int y, int z, PathPoint footprint) {
                int offset = super.getVerticalOffset(entity, x, y, z, footprint);
                // Intercept passable cells before getSafePoint uses them for stepping or falling.
                // Solid supports retain the native blocking result; a negative standing type is never emitted.
                return (offset == 1 || offset == 2) && cost(new PathPoint(x, y, z)) < 0 ? 0 : offset;
            }
        };
    }

    PathPoint start() {
        PathPoint current = new PathPoint(
            MathHelper.floor_double(this.maid.posX),
            MathHelper.floor_double(this.maid.posY + 0.5D),
            MathHelper.floor_double(this.maid.posZ));
        if (this.maid.onGround || this.maid.isInWater()) {
            return validStartOrCorner(current);
        }
        return validStartOrCorner(findAirborneStart(current));
    }

    private PathPoint validStartOrCorner(PathPoint center) {
        if (isValidStart(center)) {
            return center;
        }
        int minX = MathHelper.floor_double(this.maid.boundingBox.minX);
        int maxX = MathHelper.floor_double(this.maid.boundingBox.maxX);
        int minZ = MathHelper.floor_double(this.maid.boundingBox.minZ);
        int maxZ = MathHelper.floor_double(this.maid.boundingBox.maxZ);
        PathPoint[] corners = { new PathPoint(minX, center.yCoord, minZ), new PathPoint(minX, center.yCoord, maxZ),
            new PathPoint(maxX, center.yCoord, minZ), new PathPoint(maxX, center.yCoord, maxZ) };
        for (PathPoint corner : corners) {
            if (isValidStart(corner)) {
                return corner;
            }
        }
        return center;
    }

    private boolean isValidStart(PathPoint point) {
        return hasLoadedEvaluationColumn(point.xCoord, point.yCoord, point.zCoord) && cost(point) >= 0;
    }

    private PathPoint findAirborneStart(PathPoint current) {
        for (int y = current.yCoord; y > 0; y--) {
            if (!this.world.blockExists(current.xCoord, y, current.zCoord)) {
                return current;
            }
            Block block = this.world.getBlock(current.xCoord, y, current.zCoord);
            if (!isAirOrPathfindable(block, current.xCoord, y, current.zCoord)) {
                int startY = y + 1;
                return hasLoadedEvaluationColumn(current.xCoord, startY, current.zCoord)
                    ? new PathPoint(current.xCoord, startY, current.zCoord)
                    : current;
            }
        }
        // 1.7.10 has a fixed zero build-height floor; mirror the modern above-stop candidate there.
        return new PathPoint(current.xCoord, 1, current.zCoord);
    }

    private boolean isAirOrPathfindable(Block block, int x, int y, int z) {
        if (block.isAir(this.world, x, y, z) || block.getBlocksMovement(this.world, x, y, z)) {
            return true;
        }
        if (block instanceof BlockDoor door) {
            return door.func_150015_f(this.world, x, y, z);
        }
        return block instanceof BlockFenceGate && BlockFenceGate.isFenceGateOpen(this.world.getBlockMetadata(x, y, z));
    }

    List<PathPoint> neighbors(PathPoint from) {
        Map<PathPoint, PathPoint> result = new LinkedHashMap<>();
        if (!hasLoadedEvaluationColumn(from.xCoord, from.yCoord, from.zCoord)) {
            return new ArrayList<>();
        }
        int stepNodes = maxStepNodes(from);
        PathPoint[] cardinal = new PathPoint[STEP_X.length];
        for (int i = 0; i < STEP_X.length; i++) {
            int x = from.xCoord + STEP_X[i];
            int z = from.zCoord + STEP_Z[i];
            cardinal[i] = safePoint(from, x, from.yCoord, z, stepNodes);
            offer(result, from, cardinal[i]);
        }
        for (int i = 0; i < DIAGONAL_X.length; i++) {
            int x = from.xCoord + DIAGONAL_X[i];
            int z = from.zCoord + DIAGONAL_Z[i];
            PathPoint diagonal = safePoint(from, x, from.yCoord, z, stepNodes);
            PathPoint xSide = cardinal[DIAGONAL_SIDES[i][0]];
            PathPoint zSide = cardinal[DIAGONAL_SIDES[i][1]];
            if (isDiagonalValid(from, xSide, zSide, diagonal)) {
                offer(result, from, diagonal);
            }
        }
        if (this.maid.isOpenDoor() || this.maid.isOpenFenceGate() || this.maid.isActiveClimbing()) {
            addSpecialNeighbors(from, result);
        }
        return new ArrayList<>(result.values());
    }

    private int maxStepNodes(PathPoint from) {
        MaidPathTerrain.Terrain origin = this.terrain.typeAt(from.xCoord, from.yCoord, from.zCoord);
        MaidPathTerrain.Terrain above = this.terrain.typeAt(from.xCoord, from.yCoord + 1, from.zCoord);
        if (origin == MaidPathTerrain.Terrain.WATER || this.terrain.malus(above) < 0) {
            return 0;
        }
        return MathHelper.floor_float(Math.max(1.0F, this.maid.stepHeight));
    }

    private PathPoint safePoint(PathPoint from, int x, int y, int z, int maxStepNodes) {
        if (!hasLoadedEvaluationColumn(x, y, z) || !hasLoadedEvaluationColumn(x, y + maxStepNodes, z)) {
            return null;
        }
        PathFinderAccessor accessor = (PathFinderAccessor) this.legacy;
        PathPoint direct = accessor.touhou_little_maid$getSafePoint(this.maid, x, y, z, this.size, 0);
        if (isAccepted(from, direct)) {
            if (!requiresSpecialSourceSweep(from) || sweepTo(direct)) {
                return direct;
            }
        }
        PathPoint raised = findRaisedNode(from, x, y + 1, z, maxStepNodes - 1, accessor);
        return raised != null && requiresStepClearance(raised) && !stepClearance(from, raised) ? null : raised;
    }

    boolean requiresSpecialSourceSweep(PathPoint from) {
        MaidPathTerrain.Terrain type = this.terrain.classify(from);
        return type == MaidPathTerrain.Terrain.FENCE || type == MaidPathTerrain.Terrain.DOOR_WOOD_CLOSED
            || type == MaidPathTerrain.Terrain.DOOR_IRON_CLOSED;
    }

    boolean sweepTo(PathPoint target) {
        double dx = target.xCoord - this.maid.posX + this.maid.width * 0.5D;
        double dy = target.yCoord - this.maid.posY + this.maid.height * 0.5D;
        double dz = target.zCoord - this.maid.posZ + this.maid.width * 0.5D;
        int samples = (int) Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) / this.maid.width);
        if (samples == 0) {
            return true;
        }
        dx /= samples;
        dy /= samples;
        dz /= samples;
        AxisAlignedBB box = this.maid.boundingBox;
        for (int i = 0; i < samples; i++) {
            box = AxisAlignedBB.getBoundingBox(
                box.minX + dx,
                box.minY + dy,
                box.minZ + dz,
                box.maxX + dx,
                box.maxY + dy,
                box.maxZ + dz);
            if (!this.terrain.isBlockCollisionFree(box)) {
                return false;
            }
        }
        return true;
    }

    private PathPoint findRaisedNode(PathPoint from, int x, int y, int z, int remaining, PathFinderAccessor accessor) {
        if (remaining < 0 || !hasLoadedEvaluationColumn(x, y, z) || !hasLoadedEvaluationColumn(x, y + remaining, z)) {
            return null;
        }
        PathPoint candidate = accessor.touhou_little_maid$getSafePoint(this.maid, x, y, z, this.size, 0);
        if (isAccepted(from, candidate)) {
            return candidate;
        }
        if (remaining == 0 || cannotStepPast(x, y, z)) {
            return null;
        }
        PathPoint raised = findRaisedNode(from, x, y + 1, z, remaining - 1, accessor);
        if (raised == null) {
            return null;
        }
        return requiresStepClearance(raised) && !stepClearance(from, raised) ? null : raised;
    }

    private boolean requiresStepClearance(PathPoint point) {
        MaidPathTerrain.Terrain type = this.terrain.typeAt(point.xCoord, point.yCoord, point.zCoord);
        return type == MaidPathTerrain.Terrain.OPEN || type == MaidPathTerrain.Terrain.WALKABLE;
    }

    private boolean cannotStepPast(int x, int y, int z) {
        MaidPathTerrain.Terrain type = this.terrain.typeAt(x, y, z);
        // Modern recursion stops at fences (unless canWalkOverFences), trapdoors and unpassable rails.
        return type == MaidPathTerrain.Terrain.FENCE || type == MaidPathTerrain.Terrain.TRAPDOOR
            || type == MaidPathTerrain.Terrain.UNPASSABLE_RAIL;
    }

    private boolean isAccepted(PathPoint from, PathPoint point) {
        return point != null && cost(point) >= 0 && floorRiseAllowed(from, point);
    }

    private boolean stepClearance(PathPoint from, PathPoint to) {
        if (this.maid.width >= 1.0F) {
            return true;
        }
        double floor = floorLevel(from);
        double ceiling = floorLevel(to) + this.maid.height;
        if (!Double.isFinite(floor) || !Double.isFinite(ceiling) || ceiling <= floor) {
            return false;
        }
        double halfWidth = this.maid.width * 0.5D;
        double centerX = from.xCoord + 0.5D;
        double centerZ = from.zCoord + 0.5D;
        AxisAlignedBB clearance = AxisAlignedBB.getBoundingBox(
            centerX - halfWidth,
            floor + 0.001D,
            centerZ - halfWidth,
            centerX + halfWidth,
            ceiling - 0.002D,
            centerZ + halfWidth);
        return this.terrain.isBlockCollisionFree(clearance);
    }

    private boolean isDiagonalValid(PathPoint origin, PathPoint xSide, PathPoint zSide, PathPoint diagonal) {
        if (xSide == null || zSide == null
            || diagonal == null
            || xSide.yCoord > origin.yCoord
            || zSide.yCoord > origin.yCoord
            || isWalkableDoor(xSide)
            || isWalkableDoor(zSide)
            || isWalkableDoor(diagonal)
            || cost(diagonal) < 0) {
            return false;
        }
        boolean narrowDoubleFence = this.maid.width < 0.5F
            && this.terrain.typeAt(xSide.xCoord, xSide.yCoord, xSide.zCoord) == MaidPathTerrain.Terrain.FENCE
            && this.terrain.typeAt(zSide.xCoord, zSide.yCoord, zSide.zCoord) == MaidPathTerrain.Terrain.FENCE;
        return (xSide.yCoord < origin.yCoord || cost(xSide) >= 0 || narrowDoubleFence)
            && (zSide.yCoord < origin.yCoord || cost(zSide) >= 0 || narrowDoubleFence);
    }

    private boolean isWalkableDoor(PathPoint point) {
        return this.terrain.typeAt(point.xCoord, point.yCoord, point.zCoord) == MaidPathTerrain.Terrain.WALKABLE_DOOR;
    }

    int cost(PathPoint point) {
        return this.costs.computeIfAbsent(point, cell -> {
            if (cell.yCoord < 0 || cell.yCoord + this.size.yCoord > this.world.getActualHeight()) {
                return -1;
            }
            return this.terrain.malus(this.terrain.classify(cell));
        });
    }

    private void offer(Map<PathPoint, PathPoint> result, PathPoint from, PathPoint point) {
        if (isAccepted(from, point)) {
            result.putIfAbsent(point, point);
        }
    }

    /**
     * Modern createClimbNode adds ladder nodes as walkable nodes directly. A ladder-to-ladder
     * move is not a ground step, so applying the ordinary floor-rise gate can disconnect a run.
     */
    private void offerClimb(Map<PathPoint, PathPoint> result, PathPoint point) {
        if (point != null && hasLoadedEvaluationColumn(point.xCoord, point.yCoord, point.zCoord) && cost(point) >= 0) {
            // createClimbNode marks a ladder node WALKABLE with zero malus, independent of the
            // ordinary standing-cell malus used by the ground evaluator.
            this.costs.put(point, 0);
            result.putIfAbsent(point, point);
        }
    }

    private boolean floorRiseAllowed(PathPoint from, PathPoint to) {
        double rise = floorLevel(to) - floorLevel(from);
        return Double.isFinite(rise) && rise <= Math.max(1.125D, this.maid.stepHeight) + 1.0E-7D;
    }

    private double floorLevel(PathPoint point) {
        return this.floorLevels.computeIfAbsent(point, cell -> {
            if (this.terrain.typeAt(cell.xCoord, cell.yCoord, cell.zCoord) == MaidPathTerrain.Terrain.WATER) {
                // MaidPathNavigation enables floating; modern WalkNodeEvaluator puts water feet at mid-block.
                return cell.yCoord + 0.5D;
            }
            int floorY = cell.yCoord - 1;
            if (!this.world.blockExists(cell.xCoord, floorY, cell.zCoord)) {
                return Double.NaN;
            }
            Block block = this.world.getBlock(cell.xCoord, floorY, cell.zCoord);
            if (!this.terrain.canReadCollisionShape(block, cell.xCoord, floorY, cell.zCoord)) {
                return Double.NaN;
            }
            AxisAlignedBB mask = AxisAlignedBB.getBoundingBox(
                cell.xCoord,
                floorY,
                cell.zCoord,
                cell.xCoord + 1.0D,
                floorY + 1.0D,
                cell.zCoord + 1.0D);
            List<AxisAlignedBB> boxes = new ArrayList<>();
            block.addCollisionBoxesToList(this.world, cell.xCoord, floorY, cell.zCoord, mask, boxes, null);
            double top = Double.NEGATIVE_INFINITY;
            for (AxisAlignedBB box : boxes) {
                top = Math.max(top, box.maxY);
            }
            // Modern getFloorLevel returns the below-cell Y when its collision shape is empty.
            return Double.isInfinite(top) ? floorY : top;
        });
    }

    private void addSpecialNeighbors(PathPoint from, Map<PathPoint, PathPoint> result) {
        int y = from.yCoord;
        if (ladderAt(from.xCoord, y + 1, from.zCoord)) {
            offerClimb(result, new PathPoint(from.xCoord, y + 1, from.zCoord));
        }
        for (int i = 0; i < STEP_X.length; i++) {
            int x = from.xCoord + STEP_X[i];
            int z = from.zCoord + STEP_Z[i];
            if (!hasLoadedEvaluationColumn(x, y, z)) {
                continue;
            }
            if (canStand(x, y, z)) {
                offer(result, from, new PathPoint(x, y, z));
            } else if (isClear(from.xCoord, y + 2, from.zCoord) && canStand(x, y + 1, z)) {
                offer(result, from, new PathPoint(x, y + 1, z));
            } else if (isClear(x, y + 1, z) && isClear(x, y, z) && canStand(x, y - 1, z)) {
                offer(result, from, new PathPoint(x, y - 1, z));
            }
        }
        if (ladderAt(from.xCoord, y, from.zCoord) && isClear(from.xCoord, y + 2, from.zCoord)
            && canStand(from.xCoord, y + 1, from.zCoord)) {
            offerClimb(result, new PathPoint(from.xCoord, y + 1, from.zCoord));
        }
        if (ladderAt(from.xCoord, y - 1, from.zCoord)) {
            offerClimb(result, new PathPoint(from.xCoord, y - 1, from.zCoord));
        }
    }

    private boolean canStand(int x, int y, int z) {
        return y > 0 && y + this.size.yCoord <= this.world.getActualHeight()
            && isClear(x, y, z)
            && isClear(x, y + 1, z)
            && (World.doesBlockHaveSolidTopSurface(this.world, x, y - 1, z) || ladderAt(x, y, z)
                || ladderAt(x, y - 1, z));
    }

    private boolean isClear(int x, int y, int z) {
        if (!this.world.blockExists(x, y, z)) {
            return false;
        }
        Block block = this.world.getBlock(x, y, z);
        Material material = block.getMaterial();
        if (material.isLiquid()) {
            return false;
        }
        return block.getBlocksMovement(this.world, x, y, z)
            || block instanceof BlockDoor && material == Material.wood && this.maid.isOpenDoor()
            || block instanceof BlockFenceGate && this.maid.isOpenFenceGate()
            || ladderAt(x, y, z);
    }

    private boolean ladderAt(int x, int y, int z) {
        return this.maid.isActiveClimbing() && this.world.blockExists(x, y, z)
            && this.world.getBlock(x, y, z)
                .isLadder(this.world, x, y, z, this.maid);
    }

    private boolean hasLoadedEvaluationColumn(int x, int y, int z) {
        int lowestY = Math.max(0, y - this.maid.getMaxSafePointTries() - 1);
        int highestY = Math.min(this.world.getActualHeight() - 1, y + this.size.yCoord + 1);
        return this.world.checkChunksExist(x, lowestY, z, x + this.size.xCoord - 1, highestY, z + this.size.zCoord - 1);
    }
}
