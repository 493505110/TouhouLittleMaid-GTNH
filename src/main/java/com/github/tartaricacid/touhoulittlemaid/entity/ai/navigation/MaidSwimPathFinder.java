package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Set;
import java.util.function.Predicate;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.gtnewhorizon.gtnhlib.blockpos.BlockPos;

// PORT: upstream MaidBreathAirTask / MaidPathFindingBFS — search loaded 1.7.10 water cells in three dimensions.
public final class MaidSwimPathFinder {

    // PORT: PathNavigation constructs its budget once from the default follow range (64 * 16).
    private static final int MAX_VISITS = 1024;
    private static final int MAX_FALLBACK_VISITS = 65_536;
    // PORT: 1.7.10 has no getSeaLevel. Its vanilla overworld generator uses 63; average ground level
    // is the spawn-height proxy (64 normally, 4 for flat worlds), not the sea level.
    private static final int VANILLA_SEA_LEVEL = 63;
    private static final int RANGE = 16;
    private static final int UNLIMITED = -1;
    private static final DirectionStep[] DIRECTIONS = { new DirectionStep(0, 1, 0), new DirectionStep(0, 0, -1),
        new DirectionStep(0, 0, 1), new DirectionStep(-1, 0, 0), new DirectionStep(1, 0, 0),
        new DirectionStep(0, -1, 0) };
    // WalkNodeEvaluator emits south/west/east/north, then northwest/northeast/southwest/southeast.
    // Amphibious vertical neighbors and the maid's explicit surface exit follow these land neighbors.
    private static final DirectionStep[] HORIZONTAL_DIRECTIONS = { new DirectionStep(0, 0, 1),
        new DirectionStep(-1, 0, 0), new DirectionStep(1, 0, 0), new DirectionStep(0, 0, -1) };

    private final World world;
    private final AxisAlignedBB bounds;
    private final double eyeHeight;
    private final int maxFallDistance;
    private final int maxStepNodes;
    private final double maxStepRise;
    private final Node start;
    private final Map<PathPoint, Terrain> terrainCache = new HashMap<>();

    public MaidSwimPathFinder(EntityMaid maid) {
        this.world = maid.worldObj;
        this.bounds = maid.boundingBox.copy();
        this.eyeHeight = maid.posY + maid.getEyeHeight() - bounds.minY;
        // PORT: Entity#getMaxSafePointTries is the legacy pathfinder's safe-fall limit (normally 3).
        this.maxFallDistance = maid.getMaxSafePointTries();
        // PORT: maxUpStep maps to the real legacy movement field, retaining vanilla's one-block jump.
        this.maxStepNodes = MathHelper.floor_float(Math.max(1.0F, maid.stepHeight));
        this.maxStepRise = Math.max(1.125D, maid.stepHeight);
        PathPoint startCell = new PathPoint(
            MathHelper.floor_double(maid.posX),
            MathHelper.floor_double(this.bounds.minY),
            MathHelper.floor_double(maid.posZ));
        this.start = new Node(startCell, null, maid.posX, this.bounds.minY, maid.posZ, 0);
    }

    /** Returns feet positions, omitting the starting position. An empty route means no reachable air was found. */
    public Deque<Vec3> findAir() {
        // Upstream MaidBreathAirTask selects its air candidate through BFS even with a clear column above.
        Node end = search(
            new ArrayDeque<>(),
            node -> eyeMaterial(node) == Material.air,
            this::withinAirSearchBounds,
            UNLIMITED);
        if (end != null) {
            return routeTo(end);
        }
        return findSeaLevelFallback();
    }

    private Deque<Vec3> findSeaLevelFallback() {
        // Forge 1.7.10 has no sea-level getter; average ground level is the available dimension-specific proxy.
        int targetY = this.world.provider.getAverageGroundLevel() + 1;
        if (targetY < 0 || targetY >= this.world.getActualHeight()) {
            return new ArrayDeque<>();
        }
        VisitBudget budget = new VisitBudget(MAX_FALLBACK_VISITS);
        PathPoint center = new PathPoint(this.start.cell.xCoord, targetY, this.start.cell.zCoord);
        if (isSeaLevelAir(center)) {
            Node end = searchFallback(center, budget, MAX_FALLBACK_VISITS / 2);
            if (end != null) {
                return routeTo(end);
            }
        }
        List<PathPoint> alternatives = new ArrayList<>();
        for (int candidate = 1; candidate <= 25; candidate++) {
            int plane = candidate - 1;
            int dx = plane % 5 - 2;
            int dz = plane / 5 - 2;
            if (dx == 0 && dz == 0) {
                continue;
            }
            PathPoint goal = new PathPoint(this.start.cell.xCoord + dx, targetY, this.start.cell.zCoord + dz);
            if (isSeaLevelAir(goal)) {
                alternatives.add(goal);
            }
        }
        for (int i = 0; i < alternatives.size() && budget.remaining > 0; i++) {
            int remainingCandidates = alternatives.size() - i;
            int attemptLimit = Math.max(1, budget.remaining / remainingCandidates);
            Node end = searchFallback(alternatives.get(i), budget, attemptLimit);
            if (end != null) {
                return routeTo(end);
            }
        }
        return new ArrayDeque<>();
    }

    private boolean isSeaLevelAir(PathPoint goal) {
        Node destination = new Node(goal, null, goal.xCoord + 0.5D, goal.yCoord, goal.zCoord + 0.5D, 0);
        return this.world.blockExists(goal.xCoord, goal.yCoord, goal.zCoord)
            && this.world.getBlock(goal.xCoord, goal.yCoord, goal.zCoord)
                .getMaterial() == Material.air
            && eyeMaterial(destination) == Material.air;
    }

    private Node searchFallback(PathPoint goal, VisitBudget budget, int attemptLimit) {
        Queue<Node> pending = new PriorityQueue<>(
            Comparator.comparingInt((Node node) -> node.steps + manhattanDistance(node.cell, goal))
                .thenComparingInt(node -> manhattanDistance(node.cell, goal)));
        Map<PathPoint, Node> visited = new HashMap<>();
        pending.add(this.start);
        visited.put(this.start.cell, this.start);
        int minY = Math.max(0, Math.min(this.start.cell.yCoord, goal.yCoord) - RANGE);
        int maxY = Math.min(
            this.world.getActualHeight() - (int) Math.ceil(this.bounds.maxY - this.bounds.minY),
            Math.max(this.start.cell.yCoord, goal.yCoord) + RANGE);
        for (int visits = 0; !pending.isEmpty() && visits < attemptLimit && budget.remaining > 0; visits++) {
            Node node = pending.remove();
            if (visited.get(node.cell) != node) {
                continue;
            }
            budget.remaining--;
            if (node.previous != null && node.cell.equals(goal)) {
                return node;
            }
            for (DirectionStep direction : DIRECTIONS) {
                PathPoint cell = new PathPoint(
                    node.cell.xCoord + direction.x,
                    node.cell.yCoord + direction.y,
                    node.cell.zCoord + direction.z);
                Node previous = visited.get(cell);
                int dx = cell.xCoord - this.start.cell.xCoord;
                int dz = cell.zCoord - this.start.cell.zCoord;
                if (previous != null && previous.steps <= node.steps + 1 || dx * dx + dz * dz > RANGE * RANGE
                    || cell.yCoord < minY
                    || cell.yCoord > maxY) {
                    continue;
                }
                Node next = step(node, direction.x, direction.y, direction.z, cell);
                if (canEnter(next)) {
                    visited.put(cell, next);
                    pending.add(next);
                }
            }
        }
        return null;
    }

    private static int manhattanDistance(PathPoint first, PathPoint second) {
        return Math.abs(first.xCoord - second.xCoord) + Math.abs(first.yCoord - second.yCoord)
            + Math.abs(first.zCoord - second.zCoord);
    }

    private static final class VisitBudget {

        private int remaining;

        private VisitBudget(int remaining) {
            this.remaining = remaining;
        }
    }

    /** Finds a water destination or returns the closest explored route when the destination is unreachable. */
    PathEntity findPath(PathPoint goal, float range) {
        return findTargetPath(Collections.singleton(goal), range, 0, 1.0F);
    }

    /**
     * Finds a route to any requested block, using Manhattan arrival accuracy and a scaled node budget.
     * The current 1.7.10 standing collision volume remains authoritative for every candidate.
     */
    public PathEntity findPath(Set<BlockPos> goals, float range, int accuracy, float searchDepthMultiplier) {
        Set<PathPoint> targets = new HashSet<>();
        for (BlockPos goal : goals) {
            targets.add(new PathPoint(goal.getX(), goal.getY(), goal.getZ()));
        }
        return findTargetPath(targets, range, accuracy, searchDepthMultiplier);
    }

    private SwimPath findTargetPath(Set<PathPoint> goals, float range, int accuracy, float searchDepthMultiplier) {
        this.terrainCache.clear();
        if (goals.isEmpty()) {
            return null;
        }
        TargetResult result = searchTargetPath(targetStart(), goals, range, accuracy, searchDepthMultiplier);
        List<Node> route = new ArrayList<>();
        for (Node node = result.end; node.previous != null; node = node.previous) {
            route.add(node);
        }
        Collections.reverse(route);
        if (route.isEmpty()) {
            // PathNavigate rejects empty routes; preserve the physical start rather than centering it.
            route.add(result.end);
        }
        List<PathPoint> points = new ArrayList<>();
        List<Vec3> positions = new ArrayList<>();
        for (Node node : route) {
            Node from = node.previous;
            if (from != null && from.cell.yCoord != node.cell.yCoord
                && (from.cell.xCoord != node.cell.xCoord || from.cell.zCoord != node.cell.zCoord)) {
                // Execute the same two segments that cleared the standing collision checks.
                // The legacy swim mover cannot follow a straight diagonal through the ledge.
                boolean rising = node.y > from.y;
                if (rising) {
                    // Large custom steps must not exceed the mover's per-waypoint timeout at low speed.
                    // The full source-column sweep already checked every intermediate standing position.
                    for (double y = from.y + 1.0D; y < node.y; y += 1.0D) {
                        points.add(new PathPoint(from.cell.xCoord, MathHelper.floor_double(y), from.cell.zCoord));
                        positions.add(Vec3.createVectorHelper(from.x, y, from.z));
                    }
                }
                points.add(
                    new PathPoint(
                        rising ? from.cell.xCoord : node.cell.xCoord,
                        rising ? node.cell.yCoord : from.cell.yCoord,
                        rising ? from.cell.zCoord : node.cell.zCoord));
                positions.add(
                    Vec3.createVectorHelper(
                        rising ? from.x : node.x,
                        rising ? node.y : from.y,
                        rising ? from.z : node.z));
            }
            points.add(node.cell);
            positions.add(Vec3.createVectorHelper(node.x, node.y, node.z));
        }
        return new SwimPath(
            points.toArray(new PathPoint[0]),
            positions.toArray(new Vec3[0]),
            result.goal,
            result.reached,
            goals,
            accuracy);
    }

    // Shared with the arrival map; preserve the physical position alongside the evaluator's rounded cell.
    Node targetStart() {
        PathPoint startCell = new PathPoint(
            MathHelper.floor_double(this.bounds.minX),
            MathHelper.floor_double(this.bounds.minY + 0.5D),
            MathHelper.floor_double(this.bounds.minZ));
        return new Node(startCell, null, this.start.x, this.start.y, this.start.z, 0);
    }

    // PORT: upstream MaidUnderWaterNodeEvaluator and vanilla AmphibiousNodeEvaluator/WalkNodeEvaluator.
    // Only the caller applies search bounds or budgets; A* and food BFS share the same standing-volume graph.
    List<Node> targetNeighbors(Node from, Predicate<Node> accepts) {
        List<Node> neighbors = new ArrayList<>();
        Node[] cardinal = new Node[HORIZONTAL_DIRECTIONS.length];
        for (int i = 0; i < HORIZONTAL_DIRECTIONS.length; i++) {
            DirectionStep direction = HORIZONTAL_DIRECTIONS[i];
            Node next = horizontalNeighbor(from, direction.x, direction.z);
            // Keep side nodes even when visited: diagonal validity does not require unvisited sides.
            cardinal[i] = next;
            if (next != null && !isSlantedShore(from, next)) {
                offerNeighbor(neighbors, next, accepts);
            }
        }
        offerDiagonal(neighbors, from, cardinal[1], cardinal[3], -1, -1, accepts);
        offerDiagonal(neighbors, from, cardinal[2], cardinal[3], 1, -1, accepts);
        offerDiagonal(neighbors, from, cardinal[1], cardinal[0], -1, 1, accepts);
        offerDiagonal(neighbors, from, cardinal[2], cardinal[0], 1, 1, accepts);
        offerVertical(neighbors, from, 1, accepts);
        if (!(blockAt(from.cell) instanceof BlockTrapDoor)) {
            offerVertical(neighbors, from, -1, accepts);
        }
        if (isSurfaceRise(from.cell, DIRECTIONS[0])) {
            Node exit = step(
                from,
                0,
                1,
                0,
                new PathPoint(from.cell.xCoord, from.cell.yCoord + 1, from.cell.zCoord),
                from.surfaceMalus + 1);
            if (canEnter(exit)) {
                offerNeighbor(neighbors, exit, accepts);
            }
        }
        return neighbors;
    }

    private void offerNeighbor(List<Node> neighbors, Node next, Predicate<Node> accepts) {
        if (acceptedTarget(next) != null && accepts.test(next)) {
            neighbors.add(next);
        }
    }

    private void offerVertical(List<Node> neighbors, Node from, int dy, Predicate<Node> accepts) {
        Node next = step(from, 0, dy, 0, new PathPoint(from.cell.xCoord, from.cell.yCoord + dy, from.cell.zCoord));
        // Amphibious accepts only pure WATER vertically, not WATER_BORDER or a dry unsupported node.
        if (canEnter(next) && terrainAt(next.cell) == Terrain.WATER) {
            offerNeighbor(neighbors, next, accepts);
        }
    }

    private void offerDiagonal(List<Node> neighbors, Node from, Node sideX, Node sideZ, int dx, int dz,
        Predicate<Node> accepts) {
        if (sideX == null || sideZ == null
            || sideX.cell.yCoord > from.cell.yCoord
            || sideZ.cell.yCoord > from.cell.yCoord
            || isClosedDoor(sideX.cell)
            || isClosedDoor(sideZ.cell)) {
            return;
        }
        Node next = horizontalNeighbor(from, dx, dz);
        if (next != null && !isClosedDoor(next.cell)) {
            offerNeighbor(neighbors, next, accepts);
        }
    }

    private Node horizontalNeighbor(Node from, int dx, int dz) {
        Node level = horizontalStep(from, dx, 0, dz);
        if (hasClearance(from, level)) {
            if (hasSupport(level)) {
                return acceptedTarget(level);
            }
            // An OPEN land cell must resolve to a supported node within the safe-fall limit.
            // Move over the edge before descending; a single swept box would intersect the ledge.
            for (int drop = 1; drop <= this.maxFallDistance; drop++) {
                Node lower = horizontalStep(from, dx, -drop, dz);
                if (!hasClearance(level, lower)) {
                    return null;
                }
                if (hasSupport(lower)) {
                    return acceptedTarget(lower);
                }
            }
            return null;
        }
        if (!canStepOver(level.cell)
            || terrainAt(new PathPoint(from.cell.xCoord, from.cell.yCoord + 1, from.cell.zCoord)).malus < 0) {
            return null;
        }
        // WalkNodeEvaluator retries above blocked cells using floor(max(1, maxUpStep)).
        // Keep the standing rise-then-horizontal sweep; fractional collision floors remain separate.
        for (int rise = 1; rise <= this.maxStepNodes; rise++) {
            Node raised = step(
                from,
                0,
                rise,
                0,
                new PathPoint(from.cell.xCoord, from.cell.yCoord + rise, from.cell.zCoord));
            Node upper = horizontalStep(from, dx, rise, dz);
            if (upper.y - from.y > this.maxStepRise || !hasClearance(from, raised)) {
                return null;
            }
            if (hasClearance(raised, upper)) {
                return hasSupport(upper) ? acceptedTarget(upper) : null;
            }
            if (!canStepOver(upper.cell)) {
                return null;
            }
        }
        return null;
    }

    private boolean canStepOver(PathPoint cell) {
        Block obstacle = blockAt(cell);
        return obstacle != null && !obstacle.getMaterial()
            .isLiquid()
            && !(obstacle instanceof BlockFence)
            && !(obstacle instanceof BlockWall)
            && !(obstacle instanceof BlockFenceGate)
            && !(obstacle instanceof BlockDoor)
            && !(obstacle instanceof BlockTrapDoor)
            && !(obstacle instanceof BlockRailBase);
    }

    private Node acceptedTarget(Node node) {
        if (node.terrain == null) {
            node.terrain = terrainAt(node.cell);
        }
        // Both A* and food BFS reject negative types; positive hazards remain reachable.
        return node.terrain.malus >= 0 ? node : null;
    }

    private static Node horizontalStep(Node from, int dx, int dy, int dz) {
        PathPoint cell = new PathPoint(from.cell.xCoord + dx, from.cell.yCoord + dy, from.cell.zCoord + dz);
        return new Node(
            cell,
            from,
            cell.xCoord + 0.5D,
            dy == 0 ? from.y : cell.yCoord,
            cell.zCoord + 0.5D,
            from.steps + 1);
    }

    private boolean isSlantedShore(Node from, Node next) {
        Block origin = blockAt(from.cell);
        Block destination = blockAt(next.cell);
        return origin != null && destination != null
            && origin.getMaterial() == Material.water
            && !destination.getMaterial()
                .isLiquid()
            && from.cell.yCoord != next.cell.yCoord;
    }

    private Block blockAt(PathPoint cell) {
        return this.world.blockExists(cell.xCoord, cell.yCoord, cell.zCoord)
            ? this.world.getBlock(cell.xCoord, cell.yCoord, cell.zCoord)
            : null;
    }

    private boolean isClosedDoor(PathPoint cell) {
        Block block = blockAt(cell);
        return block instanceof BlockDoor
            && !block.getBlocksMovement(this.world, cell.xCoord, cell.yCoord, cell.zCoord);
    }

    // PORT: upstream MaidSelectivePathFinding / MaidUnderWaterBoardingPathFinder and vanilla 1.20 PathFinder.
    private TargetResult searchTargetPath(Node searchStart, Set<PathPoint> goals, float range, int accuracy,
        float searchDepthMultiplier) {
        List<Target> targets = new ArrayList<>();
        boolean boarding = false;
        for (PathPoint goal : goals) {
            targets.add(new Target(goal));
            boarding |= isBoardingTarget(goal);
        }
        NodeHeap pending = new NodeHeap();
        Map<PathPoint, Node> visited = new HashMap<>();
        searchStart.priority = updateBestTargets(searchStart, targets, boarding);
        pending.add(searchStart);
        visited.put(searchStart.cell, searchStart);
        int budget = (int) (MAX_VISITS * searchDepthMultiplier);
        boolean reached = false;
        for (int visits = 0; !pending.isEmpty();) {
            if (++visits >= budget) {
                break;
            }
            Node node = pending.remove();
            node.closed = true;
            for (Target target : targets) {
                if (manhattanDistance(node.cell, target.goal) <= accuracy) {
                    target.reached = true;
                    reached = true;
                }
            }
            if (reached) {
                break;
            }
            if (!(node.cell.distanceTo(searchStart.cell) < range)) {
                continue;
            }
            for (Node candidate : targetNeighbors(node, next -> {
                Node previous = visited.get(next.cell);
                return previous == null || !previous.closed;
            })) {
                Node next = visited.get(candidate.cell);
                if (next == null) {
                    next = candidate;
                    visited.put(next.cell, next);
                }
                float distance = node.cell.distanceTo(next.cell);
                if (next.terrain == null) {
                    next.terrain = terrainAt(next.cell);
                }
                // WalkNodeEvaluator retains the maximum base malus on its canonical node. Amphibious
                // then adds a shallow-water preference on each emitted WATER node, not WATER_BORDER.
                next.costMalus = Math.max(next.costMalus, next.terrain.malus);
                if (next.terrain == Terrain.WATER && next.cell.yCoord < VANILLA_SEA_LEVEL - 10) {
                    next.costMalus++;
                }
                // Like the upstream evaluator, the extra surface-entry penalty belongs to the cached node.
                next.costMalus += candidate.surfaceMalus - node.surfaceMalus;
                next.walkedDistance = node.walkedDistance + distance;
                float cost = node.pathCost + distance + next.costMalus;
                if (!(next.walkedDistance < range) || next.heapIndex >= 0 && !(cost < next.pathCost)) {
                    continue;
                }
                next.previous = node;
                next.x = candidate.x;
                next.y = candidate.y;
                next.z = candidate.z;
                next.steps = node.steps + 1;
                next.surfaceMalus = candidate.surfaceMalus;
                next.pathCost = cost;
                float priority = cost + updateBestTargets(next, targets, boarding) * 1.5F;
                if (next.heapIndex >= 0) {
                    pending.update(next, priority);
                } else {
                    next.priority = priority;
                    pending.add(next);
                }
            }
        }
        Target chosen = null;
        for (Target target : targets) {
            if (reached && !target.reached) {
                continue;
            }
            if (chosen == null || isBetterTarget(target, chosen, reached)) {
                chosen = target;
            }
        }
        return new TargetResult(chosen.best, chosen.goal, reached);
    }

    private static boolean isBetterTarget(Target candidate, Target previous, boolean reached) {
        if (!reached) {
            int distance = manhattanDistance(candidate.best.cell, candidate.goal);
            int previousDistance = manhattanDistance(previous.best.cell, previous.goal);
            if (distance != previousDistance) {
                return distance < previousDistance;
            }
        }
        return nodeCount(candidate.best) < nodeCount(previous.best);
    }

    private static int nodeCount(Node node) {
        int count = 0;
        for (Node cursor = node; cursor != null; cursor = cursor.previous) {
            count++;
        }
        return count;
    }

    private static float updateBestTargets(Node node, List<Target> targets, boolean boarding) {
        float best = Float.MAX_VALUE;
        for (Target target : targets) {
            float distance = pathHeuristic(node.cell, target.goal, boarding);
            if (distance < target.distance) {
                target.best = node;
                target.distance = distance;
            }
            best = Math.min(best, distance);
        }
        return best;
    }

    private static final class Target {

        private final PathPoint goal;
        private float distance = Float.MAX_VALUE;
        private Node best;
        private boolean reached;

        private Target(PathPoint goal) {
            this.goal = goal;
        }
    }

    private record TargetResult(Node end, PathPoint goal, boolean reached) {}

    // PORT: upstream MaidUnderWaterNodeEvaluator / vanilla WalkNodeEvaluator hazard types.
    // Cache only within this target query (or the arrival map's single candidate scan).
    private Terrain terrainAt(PathPoint cell) {
        return this.terrainCache.computeIfAbsent(cell, this::classifyTerrain);
    }

    private Terrain classifyTerrain(PathPoint cell) {
        Terrain result = Terrain.OPEN;
        int width = MathHelper.floor_double(this.bounds.maxX - this.bounds.minX + 1.0D);
        int height = MathHelper.floor_double(this.bounds.maxY - this.bounds.minY + 1.0D);
        int depth = MathHelper.floor_double(this.bounds.maxZ - this.bounds.minZ + 1.0D);
        for (int x = cell.xCoord; x < cell.xCoord + width; x++) {
            for (int y = cell.yCoord; y < cell.yCoord + height; y++) {
                for (int z = cell.zCoord; z < cell.zCoord + depth; z++) {
                    Terrain type = terrainAt(x, y, z);
                    if (type.malus < 0) {
                        return type;
                    }
                    if (type.malus > result.malus || type == Terrain.WATER && result == Terrain.OPEN) {
                        result = type;
                    }
                }
            }
        }
        return result;
    }

    private Terrain terrainAt(int x, int y, int z) {
        if (!this.world.blockExists(x, y, z)) {
            return Terrain.OPEN;
        }
        Block block = this.world.getBlock(x, y, z);
        Terrain hazard = hazardAt(block, x, y, z);
        if (hazard != null) {
            return hazard;
        }
        if (block.getMaterial() == Material.water) {
            for (DirectionStep direction : DIRECTIONS) {
                if (isRawBlocked(x + direction.x, y + direction.y, z + direction.z)) {
                    return Terrain.WATER_BORDER;
                }
            }
            return Terrain.WATER;
        }
        // Ordinary passable flowers/grass are raw OPEN too; lily pads keep their special trapdoor type.
        boolean rawOpen = block.getMaterial() == Material.air
            || block instanceof BlockBush && block != Blocks.waterlily && block.getBlocksMovement(this.world, x, y, z);
        if (rawOpen && this.world.blockExists(x, y - 1, z)) {
            Block support = this.world.getBlock(x, y - 1, z);
            Terrain below = hazardAt(support, x, y - 1, z);
            // WalkNodeEvaluator propagates direct damage upwards before checking WALKABLE neighbors.
            if (below == Terrain.DAMAGE_FIRE || below == Terrain.DAMAGE_OTHER) {
                return below;
            }
            if (World.doesBlockHaveSolidTopSurface(this.world, x, y - 1, z)) {
                return nearbyTerrain(x, y, z);
            }
        }
        return Terrain.OPEN;
    }

    private Terrain hazardAt(Block block, int x, int y, int z) {
        if (block == Blocks.cactus) {
            return Terrain.DAMAGE_OTHER;
        }
        // Lava itself is forbidden, even though neighboring lava is a positive fire danger.
        if (block.getMaterial() == Material.lava) {
            return Terrain.LAVA;
        }
        return isBurning(block, x, y, z) ? Terrain.DAMAGE_FIRE : null;
    }

    private Terrain nearbyTerrain(int x, int y, int z) {
        // WalkNodeEvaluator checks 24 neighbors in x/y/z order, skipping the entire center column.
        // The first match wins (including water), rather than the maximum danger in the neighborhood.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0 || !this.world.blockExists(x + dx, y + dy, z + dz)) {
                        continue;
                    }
                    Block block = this.world.getBlock(x + dx, y + dy, z + dz);
                    if (block == Blocks.cactus) {
                        return Terrain.DANGER_OTHER;
                    }
                    if (isBurning(block, x + dx, y + dy, z + dz)) {
                        return Terrain.DANGER_FIRE;
                    }
                    if (block.getMaterial() == Material.water) {
                        return Terrain.WATER_BORDER;
                    }
                }
            }
        }
        return Terrain.WALKABLE;
    }

    private boolean isBurning(Block block, int x, int y, int z) {
        Material material = block.getMaterial();
        // Forge's real 1.7.10 contact-damage hook, not Material#getCanBurn (flammability).
        return material == Material.fire || material == Material.lava || block.isBurning(this.world, x, y, z);
    }

    private boolean isRawBlocked(int x, int y, int z) {
        if (!this.world.blockExists(x, y, z)) {
            return false;
        }
        Block block = this.world.getBlock(x, y, z);
        Material material = block.getMaterial();
        // These have distinct vanilla raw path types, even when their collision blocks movement.
        // 1.7.10 exposes no modern path-type hook; other blocks use its actual movement predicate.
        if (material == Material.air || material.isLiquid()
            || isBurning(block, x, y, z)
            || material == Material.cactus
            || block == Blocks.waterlily
            || block instanceof BlockDoor
            || block instanceof BlockFence
            || block instanceof BlockFenceGate
            || block instanceof BlockWall
            || block instanceof BlockTrapDoor
            || block instanceof BlockRailBase
            || block instanceof BlockLeavesBase) {
            return false;
        }
        return !block.getBlocksMovement(this.world, x, y, z);
    }

    private enum Terrain {

        OPEN(0),
        WATER(0),
        WATER_BORDER(4),
        WALKABLE(6),
        LAVA(-1),
        DAMAGE_FIRE(16),
        DANGER_FIRE(8),
        DAMAGE_OTHER(-1),
        DANGER_OTHER(8);

        private final int malus;

        Terrain(int malus) {
            this.malus = malus;
        }
    }

    private boolean isSurfaceRise(PathPoint from, DirectionStep direction) {
        return direction.x == 0 && direction.y == 1
            && direction.z == 0
            && this.world.blockExists(from.xCoord, from.yCoord, from.zCoord)
            && this.world.getBlock(from.xCoord, from.yCoord, from.zCoord)
                .getMaterial() == Material.water
            && this.world.blockExists(from.xCoord, from.yCoord + 1, from.zCoord)
            && !this.world.getBlock(from.xCoord, from.yCoord + 1, from.zCoord)
                .getMaterial()
                .isLiquid();
    }

    private boolean isBoardingTarget(PathPoint goal) {
        return this.world.blockExists(goal.xCoord, goal.yCoord, goal.zCoord)
            && !this.world.getBlock(goal.xCoord, goal.yCoord, goal.zCoord)
                .getMaterial()
                .isLiquid();
    }

    private static float pathHeuristic(PathPoint node, PathPoint goal, boolean boarding) {
        float distance = node.distanceTo(goal);
        if (boarding && node.yCoord < goal.yCoord) {
            distance += (goal.yCoord - node.yCoord) * 100.0F;
        }
        return distance;
    }

    private Node search(Queue<Node> pending, Predicate<Node> goal, Predicate<PathPoint> inBounds, int maxVisits) {
        return search(this.start, pending, goal, inBounds, DIRECTIONS, maxVisits);
    }

    private Node search(Node searchStart, Queue<Node> pending, Predicate<Node> goal, Predicate<PathPoint> inBounds,
        int maxVisits) {
        return search(searchStart, pending, goal, inBounds, DIRECTIONS, maxVisits);
    }

    private Node search(Node searchStart, Queue<Node> pending, Predicate<Node> goal, Predicate<PathPoint> inBounds,
        DirectionStep[] directions, int maxVisits) {
        Map<PathPoint, Node> visited = new HashMap<>();
        pending.add(searchStart);
        visited.put(searchStart.cell, searchStart);
        for (int visits = 0; !pending.isEmpty() && (maxVisits == UNLIMITED || visits < maxVisits); visits++) {
            Node node = pending.remove();
            if (visited.get(node.cell) != node) {
                continue;
            }
            if (node.previous != null && goal.test(node)) {
                return node;
            }
            for (DirectionStep direction : directions) {
                PathPoint cell = new PathPoint(
                    node.cell.xCoord + direction.x,
                    node.cell.yCoord + direction.y,
                    node.cell.zCoord + direction.z);
                Node previous = visited.get(cell);
                if (previous != null && previous.steps <= node.steps + 1 || !inBounds.test(cell)) {
                    continue;
                }
                Node next = step(node, direction.x, direction.y, direction.z, cell);
                if (canEnter(next)) {
                    visited.put(cell, next);
                    pending.add(next);
                }
            }
        }
        return null;
    }

    private boolean withinAirSearchBounds(PathPoint cell) {
        int dx = cell.xCoord - this.start.cell.xCoord;
        int dy = cell.yCoord - this.start.cell.yCoord;
        int dz = cell.zCoord - this.start.cell.zCoord;
        return dx * dx + dz * dz <= RANGE * RANGE && Math.abs(dy) <= RANGE;
    }

    private static Node step(Node node, int offsetX, int offsetY, int offsetZ, PathPoint cell) {
        return step(node, offsetX, offsetY, offsetZ, cell, node.surfaceMalus);
    }

    private static Node step(Node node, int offsetX, int offsetY, int offsetZ, PathPoint cell, int surfaceMalus) {
        return offsetY == 0
            ? new Node(cell, node, cell.xCoord + 0.5D, node.y, cell.zCoord + 0.5D, node.steps + 1, surfaceMalus)
            : new Node(cell, node, node.x, cell.yCoord, node.z, node.steps + 1, surfaceMalus);
    }

    private record DirectionStep(int x, int y, int z) {}

    private boolean canEnter(Node next) {
        return hasClearance(next.previous, next) && hasSupport(next);
    }

    private boolean hasClearance(Node from, Node next) {
        int eyeY = MathHelper.floor_double(next.y + this.eyeHeight);
        if (next.y < 0 || next.y + (bounds.maxY - bounds.minY) > world.getActualHeight()
            || !world.blockExists(next.cell.xCoord, eyeY, next.cell.zCoord)) {
            return false;
        }
        Material eye = eyeMaterial(next);
        if (eye != Material.water && eye != Material.air) {
            return false;
        }
        AxisAlignedBB destination = bounds.getOffsetBoundingBox(next.x - start.x, next.y - start.y, next.z - start.z);
        AxisAlignedBB swept = destination.addCoord(from.x - next.x, from.y - next.y, from.z - next.z);
        return world.checkChunksExist(
            MathHelper.floor_double(swept.minX),
            MathHelper.floor_double(swept.minY),
            MathHelper.floor_double(swept.minZ),
            MathHelper.floor_double(swept.maxX),
            MathHelper.floor_double(swept.maxY),
            MathHelper.floor_double(swept.maxZ))
            && world.func_147461_a(swept)
                .isEmpty()
            && !world.isMaterialInBB(swept, Material.lava);
    }

    private boolean hasSupport(Node next) {
        AxisAlignedBB destination = bounds.getOffsetBoundingBox(next.x - start.x, next.y - start.y, next.z - start.z);
        return eyeMaterial(next) == Material.water || world.isMaterialInBB(destination, Material.water)
            || world.blockExists(next.cell.xCoord, next.cell.yCoord - 1, next.cell.zCoord)
                && (world.getBlock(next.cell.xCoord, next.cell.yCoord - 1, next.cell.zCoord)
                    .getMaterial() == Material.water
                    || World
                        .doesBlockHaveSolidTopSurface(world, next.cell.xCoord, next.cell.yCoord - 1, next.cell.zCoord));
    }

    private Material eyeMaterial(Node node) {
        return world.getBlock(node.cell.xCoord, MathHelper.floor_double(node.y + eyeHeight), node.cell.zCoord)
            .getMaterial();
    }

    private static Deque<Vec3> routeTo(Node end) {
        Deque<Vec3> route = new ArrayDeque<>();
        for (Node node = end; node.previous != null; node = node.previous) {
            route.addFirst(Vec3.createVectorHelper(node.x, node.y, node.z));
        }
        return route;
    }

    static final class Node {

        private final PathPoint cell;
        private Node previous;
        private double x;
        private double y;
        private double z;
        private int steps;
        private int surfaceMalus;
        private float walkedDistance;
        private float pathCost;
        private float costMalus;
        private float priority;
        private Terrain terrain;
        private int heapIndex = -1;
        private boolean closed;

        private Node(PathPoint cell, Node previous, double x, double y, double z, int steps, int surfaceMalus) {
            this.cell = cell;
            this.previous = previous;
            this.x = x;
            this.y = y;
            this.z = z;
            this.steps = steps;
            this.surfaceMalus = surfaceMalus;
            this.walkedDistance = previous == null ? 0.0F : previous.walkedDistance + cell.distanceTo(previous.cell);
            this.pathCost = previous == null ? 0.0F
                : previous.pathCost + cell.distanceTo(previous.cell) + surfaceMalus - previous.surfaceMalus;
        }

        private Node(PathPoint cell, Node previous, double x, double y, double z, int steps) {
            this(cell, previous, x, y, z, steps, previous == null ? 0 : previous.surfaceMalus);
        }

        PathPoint cell() {
            return this.cell;
        }
    }

    // MIT. Indexed minimum heap with the upstream strict comparisons and right-child equal-cost rule.
    // Updating a cached node in place avoids stale queue entries changing the expansion order or budget.
    private static final class NodeHeap {

        private final List<Node> nodes = new ArrayList<>();

        private boolean isEmpty() {
            return this.nodes.isEmpty();
        }

        private void add(Node node) {
            if (node.heapIndex >= 0) {
                throw new IllegalStateException("Node is already queued");
            }
            node.heapIndex = this.nodes.size();
            this.nodes.add(node);
            rise(node);
        }

        private Node remove() {
            Node first = this.nodes.get(0);
            Node tail = this.nodes.remove(this.nodes.size() - 1);
            first.heapIndex = -1;
            if (!this.nodes.isEmpty()) {
                tail.heapIndex = 0;
                this.nodes.set(0, tail);
                sink(tail);
            }
            return first;
        }

        private void update(Node node, float priority) {
            float old = node.priority;
            node.priority = priority;
            if (priority < old) {
                rise(node);
            } else {
                sink(node);
            }
        }

        private void rise(Node node) {
            while (node.heapIndex > 0) {
                Node parent = this.nodes.get((node.heapIndex - 1) / 2);
                if (!(node.priority < parent.priority)) {
                    break;
                }
                swap(node, parent);
            }
        }

        private void sink(Node node) {
            while (node.heapIndex * 2 + 1 < this.nodes.size()) {
                int left = node.heapIndex * 2 + 1;
                int right = left + 1;
                int child = right < this.nodes.size()
                    && !(this.nodes.get(left).priority < this.nodes.get(right).priority) ? right : left;
                Node next = this.nodes.get(child);
                if (!(next.priority < node.priority)) {
                    break;
                }
                swap(node, next);
            }
        }

        private void swap(Node first, Node second) {
            int index = first.heapIndex;
            this.nodes.set(second.heapIndex, first);
            first.heapIndex = second.heapIndex;
            this.nodes.set(index, second);
            second.heapIndex = index;
        }
    }

    public static final class SwimPath extends PathEntity {

        private final Vec3[] positions;
        private final PathPoint requestedGoal;
        private final boolean reached;
        private final Set<PathPoint> requestedGoals;
        private final int accuracy;

        SwimPath(PathPoint[] points, Vec3[] positions, PathPoint requestedGoal, boolean reached) {
            this(points, positions, requestedGoal, reached, Collections.singleton(requestedGoal), 0);
        }

        private SwimPath(PathPoint[] points, Vec3[] positions, PathPoint requestedGoal, boolean reached,
            Set<PathPoint> requestedGoals, int accuracy) {
            super(points);
            this.positions = positions;
            this.requestedGoal = requestedGoal;
            this.reached = reached;
            this.requestedGoals = new HashSet<>(requestedGoals);
            this.accuracy = accuracy;
        }

        boolean hasTarget(PathPoint goal) {
            return this.accuracy == 0 && this.requestedGoals.size() == 1 && this.requestedGoal.equals(goal);
        }

        public BlockPos getTarget() {
            return new BlockPos(this.requestedGoal.xCoord, this.requestedGoal.yCoord, this.requestedGoal.zCoord);
        }

        public boolean canReach() {
            return this.reached;
        }

        @Override
        public boolean isSamePath(PathEntity other) {
            return other instanceof SwimPath swimming && this.reached == swimming.reached
                && this.accuracy == swimming.accuracy
                && this.requestedGoal.equals(swimming.requestedGoal)
                && this.requestedGoals.equals(swimming.requestedGoals)
                && super.isSamePath(other);
        }

        @Override
        public Vec3 getVectorFromIndex(Entity entity, int index) {
            return this.positions[index];
        }
    }
}
