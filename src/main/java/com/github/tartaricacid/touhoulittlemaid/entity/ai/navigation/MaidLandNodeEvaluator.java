package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// MIT. PORT: upstream entity/ai/navigation/MaidNodeEvaluator — share land types and costs between A* and food BFS.
// PORT: vanilla 1.20 WalkNodeEvaluator — use its typed step/fall recursion with actual 1.7.10 block callbacks.
final class MaidLandNodeEvaluator {

    private static final int[] STEP_X = { 0, -1, 1, 0 };
    private static final int[] STEP_Z = { 1, 0, 0, -1 };
    private static final int[] DIAGONAL_X = { -1, 1, -1, 1 };
    private static final int[] DIAGONAL_Z = { -1, -1, 1, 1 };
    private static final int[][] DIAGONAL_SIDES = { { 1, 3 }, { 2, 3 }, { 1, 0 }, { 2, 0 } };

    private final EntityMaid maid;
    private final World world;
    private final MaidPathTerrain terrain;
    private final PathPoint size;
    private final Function<PathPoint, Integer> terrainCostFunction;
    private final Function<PathPoint, MaidPathTerrain.Terrain> classifyFunction;
    private final Map<PathPoint, Integer> costs = new HashMap<>();
    private final Map<PathPoint, MaidPathTerrain.Terrain> types = new HashMap<>();
    private final Map<PathPoint, MaidPathTerrain.Terrain> nodeTypes = new HashMap<>();
    private final Set<PathPoint> closed = new HashSet<>();
    private final Map<PathPoint, Double> floorLevels = new HashMap<>();

    MaidLandNodeEvaluator(EntityMaid maid) {
        this.maid = maid;
        this.world = maid.worldObj;
        this.terrain = MaidPathTerrain.forLand(maid);
        // Keep computeIfAbsent's single lookup while avoiding a captured callback per cache query.
        this.terrainCostFunction = this::terrainCost;
        this.classifyFunction = this.terrain::classify;
        this.size = new PathPoint(
            MathHelper.floor_float(maid.width + 1.0F),
            MathHelper.floor_float(maid.height + 1.0F),
            MathHelper.floor_float(maid.width + 1.0F));
    }

    PathPoint start() {
        PathPoint current = new PathPoint(
            MathHelper.floor_double(this.maid.posX),
            MathHelper.floor_double(this.maid.posY + 0.5D),
            MathHelper.floor_double(this.maid.posZ));
        if (this.maid.isInWater()) {
            int y = MathHelper.floor_double(this.maid.posY);
            while (y < this.world.getActualHeight() && this.world.blockExists(current.xCoord, y, current.zCoord)
                && this.world.getBlock(current.xCoord, y, current.zCoord)
                    .getMaterial() == Material.water) {
                y++;
            }
            return validStartOrCorner(new PathPoint(current.xCoord, y - 1, current.zCoord));
        }
        if (this.maid.onGround) {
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
        return hasLoadedEvaluationColumn(point.xCoord, point.yCoord, point.zCoord)
            && type(point) != MaidPathTerrain.Terrain.OPEN
            && cost(point) >= 0;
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
        return block.isAir(this.world, x, y, z) || block.getBlocksMovement(this.world, x, y, z);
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
            cardinal[i] = safePoint(from, x, from.yCoord, z, stepNodes, STEP_X[i], STEP_Z[i]);
            offer(result, from, cardinal[i]);
        }
        for (int i = 0; i < DIAGONAL_X.length; i++) {
            int x = from.xCoord + DIAGONAL_X[i];
            int z = from.zCoord + DIAGONAL_Z[i];
            // WalkNodeEvaluator passes the north/south direction for a diagonal's recursive clearance column.
            PathPoint diagonal = safePoint(from, x, from.yCoord, z, stepNodes, 0, DIAGONAL_Z[i]);
            PathPoint xSide = cardinal[DIAGONAL_SIDES[i][0]];
            PathPoint zSide = cardinal[DIAGONAL_SIDES[i][1]];
            if (isDiagonalValid(from, xSide, zSide, diagonal)) {
                offer(result, from, diagonal);
            }
        }
        if (this.maid.isActiveClimbing()) {
            addSpecialNeighbors(from, result);
        }
        return new ArrayList<>(result.values());
    }

    private int maxStepNodes(PathPoint from) {
        if (terrainCost(new PathPoint(from.xCoord, from.yCoord + 1, from.zCoord)) < 0) {
            return 0;
        }
        // Modern STICKY_HONEY disables stepping; 1.7.10 has no honey block/state. Water does not disable it.
        return MathHelper.floor_float(Math.max(1.0F, this.maid.stepHeight));
    }

    private PathPoint safePoint(PathPoint from, int x, int y, int z, int maxStepNodes, int directionX, int directionZ) {
        if (!hasLoadedEvaluationColumn(x, y, z)) {
            return null;
        }
        PathPoint cell = new PathPoint(x, y, z);
        if (!floorRiseAllowed(from, cell)) {
            return null;
        }
        MaidPathTerrain.Terrain cellType = type(cell);
        PathPoint accepted = terrainCost(cell) >= 0 ? accepted(cell) : null;
        if (requiresSpecialSourceSweep(from) && accepted != null && !sweepTo(accepted)) {
            accepted = null;
        }
        if (cellType == MaidPathTerrain.Terrain.WALKABLE) {
            return accepted;
        }
        if (accepted == null && maxStepNodes > 0 && !cannotStepPast(cellType)) {
            accepted = safePoint(from, x, y + 1, z, maxStepNodes - 1, directionX, directionZ);
            if (accepted != null && requiresStepClearance(accepted)
                && !stepClearance(x - directionX, y + 1, z - directionZ, accepted)) {
                accepted = null;
            }
        }
        // Land navigation has canFloat=true, so WATER stays at its surface rather than sinking to the bottom.
        if (cellType == MaidPathTerrain.Terrain.OPEN) {
            int fall = 0;
            while (cellType == MaidPathTerrain.Terrain.OPEN) {
                if (--y < 0) {
                    return blocked(cell);
                }
                if (fall++ >= this.maid.getMaxSafePointTries()) {
                    return blocked(new PathPoint(x, y, z));
                }
                if (!hasLoadedEvaluationColumn(x, y, z)) {
                    return null;
                }
                PathPoint below = new PathPoint(x, y, z);
                cellType = type(below);
                if (cellType != MaidPathTerrain.Terrain.OPEN && terrainCost(below) >= 0) {
                    accepted = accepted(below);
                    break;
                }
                if (terrainCost(below) < 0) {
                    return blocked(below);
                }
            }
        }
        if (isPartialCollision(cellType) && accepted == null) {
            this.nodeTypes.put(cell, cellType);
            this.costs.put(cell, this.terrain.malus(cellType));
            this.closed.add(cell);
            return cell;
        }
        return accepted;
    }

    private PathPoint blocked(PathPoint cell) {
        this.costs.put(cell, -1);
        this.nodeTypes.put(cell, MaidPathTerrain.Terrain.BLOCKED);
        // Modern getBlockedNode does not close the node or alter the raw terrain-type cache.
        // A later approach with a smaller fall must be able to accept this coordinate again.
        return cell;
    }

    private PathPoint accepted(PathPoint cell) {
        this.nodeTypes.put(cell, type(cell));
        this.costs.put(cell, Math.max(this.costs.getOrDefault(cell, 0), terrainCost(cell)));
        return cell;
    }

    private static boolean isPartialCollision(MaidPathTerrain.Terrain type) {
        return type == MaidPathTerrain.Terrain.FENCE || type == MaidPathTerrain.Terrain.DOOR_WOOD_CLOSED
            || type == MaidPathTerrain.Terrain.DOOR_IRON_CLOSED;
    }

    boolean requiresSpecialSourceSweep(PathPoint from) {
        return isPartialCollision(type(from));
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

    private boolean requiresStepClearance(PathPoint point) {
        MaidPathTerrain.Terrain type = nodeType(point);
        return type == MaidPathTerrain.Terrain.OPEN || type == MaidPathTerrain.Terrain.WALKABLE;
    }

    private boolean cannotStepPast(MaidPathTerrain.Terrain type) {
        // Modern recursion stops at fences (unless canWalkOverFences), trapdoors and unpassable rails.
        return type == MaidPathTerrain.Terrain.FENCE || type == MaidPathTerrain.Terrain.TRAPDOOR
            || type == MaidPathTerrain.Terrain.UNPASSABLE_RAIL;
    }

    private boolean isAccepted(PathPoint from, PathPoint point) {
        return point != null && !this.closed.contains(point) && (cost(point) >= 0 || cost(from) < 0);
    }

    private boolean stepClearance(int x, int y, int z, PathPoint to) {
        if (this.maid.width >= 1.0F) {
            return true;
        }
        double floor = floorLevel(new PathPoint(x, y, z));
        double ceiling = floorLevel(to) + this.maid.height;
        if (!Double.isFinite(floor) || !Double.isFinite(ceiling) || ceiling <= floor) {
            return false;
        }
        double halfWidth = this.maid.width * 0.5D;
        double centerX = x + 0.5D;
        double centerZ = z + 0.5D;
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
            || this.closed.contains(diagonal)
            || cost(diagonal) < 0) {
            return false;
        }
        boolean narrowDoubleFence = this.maid.width < 0.5F && nodeType(xSide) == MaidPathTerrain.Terrain.FENCE
            && nodeType(zSide) == MaidPathTerrain.Terrain.FENCE;
        return (xSide.yCoord < origin.yCoord || cost(xSide) >= 0 || narrowDoubleFence)
            && (zSide.yCoord < origin.yCoord || cost(zSide) >= 0 || narrowDoubleFence);
    }

    private boolean isWalkableDoor(PathPoint point) {
        return nodeType(point) == MaidPathTerrain.Terrain.WALKABLE_DOOR;
    }

    int cost(PathPoint point) {
        return this.costs.computeIfAbsent(point, this.terrainCostFunction);
    }

    private int terrainCost(PathPoint cell) {
        return cell.yCoord < 0 || cell.yCoord + this.size.yCoord > this.world.getActualHeight() ? -1
            : this.terrain.malus(type(cell));
    }

    private MaidPathTerrain.Terrain type(PathPoint cell) {
        return this.types.computeIfAbsent(cell, this.classifyFunction);
    }

    private MaidPathTerrain.Terrain nodeType(PathPoint cell) {
        MaidPathTerrain.Terrain nodeType = this.nodeTypes.get(cell);
        return nodeType == null ? type(cell) : nodeType;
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
        if (point != null && !this.closed.contains(point)
            && hasLoadedEvaluationColumn(point.xCoord, point.yCoord, point.zCoord)
            && terrainCost(point) >= 0) {
            // createClimbNode marks a ladder node WALKABLE with zero malus, independent of the
            // ordinary standing-cell malus used by the ground evaluator.
            this.costs.put(point, 0);
            this.nodeTypes.put(point, MaidPathTerrain.Terrain.WALKABLE);
            result.putIfAbsent(point, point);
        }
    }

    private boolean floorRiseAllowed(PathPoint from, PathPoint to) {
        double rise = floorLevel(to) - floorLevel(from);
        return Double.isFinite(rise) && rise <= Math.max(1.125D, this.maid.stepHeight) + 1.0E-7D;
    }

    // PathNavigate rounds standing Y before advancing a node. A tall support (e.g. a
    // fence approached from a slab) can put that Y one above the graph's air cell.
    PathPoint movementPoint(PathPoint point) {
        if (type(point) != MaidPathTerrain.Terrain.WALKABLE) return point;
        double top = floorLevel(point);
        if (top >= point.yCoord + 0.5D && top < point.yCoord + 1.0D) {
            return new PathPoint(point.xCoord, point.yCoord + 1, point.zCoord);
        }
        return point;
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
        if (ladderAt(from.xCoord, y - 1, from.zCoord)) {
            offerClimb(result, new PathPoint(from.xCoord, y - 1, from.zCoord));
        }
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
