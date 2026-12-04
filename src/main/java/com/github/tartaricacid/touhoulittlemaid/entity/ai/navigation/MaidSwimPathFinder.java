package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.function.Predicate;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream MaidBreathAirTask / MaidPathFindingBFS — search loaded 1.7.10 water cells in three dimensions.
public final class MaidSwimPathFinder {

    // PORT: PathNavigation constructs its budget once from the default follow range (64 * 16).
    private static final int MAX_VISITS = 1024;
    private static final int MAX_FALLBACK_VISITS = 65_536;
    private static final int RANGE = 16;
    private static final int UNLIMITED = -1;
    private static final DirectionStep[] DIRECTIONS = { new DirectionStep(0, 1, 0), new DirectionStep(0, 0, -1),
        new DirectionStep(0, 0, 1), new DirectionStep(-1, 0, 0), new DirectionStep(1, 0, 0),
        new DirectionStep(0, -1, 0) };
    // Ordinary target paths follow the upstream amphibious evaluator's horizontal diagonals.
    // Air-search and sea-level fallback keep six-axis movement for their escape semantics.
    private static final DirectionStep[] TARGET_DIRECTIONS = { new DirectionStep(0, 1, 0), new DirectionStep(0, 0, -1),
        new DirectionStep(0, 0, 1), new DirectionStep(-1, 0, 0), new DirectionStep(1, 0, 0),
        new DirectionStep(0, -1, 0), new DirectionStep(-1, 0, -1), new DirectionStep(-1, 0, 1),
        new DirectionStep(1, 0, -1), new DirectionStep(1, 0, 1) };

    private final World world;
    private final AxisAlignedBB bounds;
    private final double eyeHeight;
    private final Node start;

    public MaidSwimPathFinder(EntityMaid maid) {
        this.world = maid.worldObj;
        this.bounds = maid.boundingBox.copy();
        this.eyeHeight = maid.posY + maid.getEyeHeight() - bounds.minY;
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

    /** Finds an exact destination in water, or a place to stand at its edge. */
    PathEntity findPath(PathPoint goal, float range) {
        PathPoint startCell = new PathPoint(
            MathHelper.floor_double(this.bounds.minX),
            MathHelper.floor_double(this.bounds.minY + 0.5D),
            MathHelper.floor_double(this.bounds.minZ));
        Node searchStart = new Node(startCell, null, this.start.x, this.start.y, this.start.z, 0);
        boolean boarding = isBoardingTarget(goal);
        Node end = searchTargetPath(searchStart, goal, boarding, range);
        if (end == null) {
            return null;
        }
        PathPoint[] points = new PathPoint[end.steps];
        Vec3[] positions = new Vec3[end.steps];
        for (Node node = end; node.previous != null; node = node.previous) {
            points[node.steps - 1] = node.cell;
            positions[node.steps - 1] = Vec3.createVectorHelper(node.x, node.y, node.z);
        }
        return new SwimPath(points, positions);
    }

    private Node searchTargetPath(Node searchStart, PathPoint goal, boolean boarding, float range) {
        // The upstream evaluator adds one malus to nodes that rise from water into air.
        Queue<Node> pending = new PriorityQueue<>(
            Comparator.comparingDouble((Node node) -> targetCost(node) + pathHeuristic(node.cell, goal, boarding))
                .thenComparingInt(node -> node.surfaceMalus)
                .thenComparingInt(node -> node.steps));
        Map<PathPoint, Node> visited = new HashMap<>();
        pending.add(searchStart);
        visited.put(searchStart.cell, searchStart);
        for (int visits = 1; !pending.isEmpty() && visits < MAX_VISITS;) {
            Node node = pending.remove();
            if (visited.get(node.cell) != node) {
                continue;
            }
            visits++;
            if (node.previous != null && node.cell.equals(goal)) {
                return node;
            }
            // PORT: vanilla 1.20 PathFinder checks the popped node before expanding its neighbors.
            if (!(node.cell.distanceTo(searchStart.cell) < range)) {
                continue;
            }
            for (DirectionStep direction : TARGET_DIRECTIONS) {
                PathPoint cell = new PathPoint(
                    node.cell.xCoord + direction.x,
                    node.cell.yCoord + direction.y,
                    node.cell.zCoord + direction.z);
                int surfaceMalus = node.surfaceMalus + (isSurfaceRise(node.cell, direction) ? 1 : 0);
                Node next = step(node, direction.x, direction.y, direction.z, cell, surfaceMalus);
                // Range bounds geometric travel; surface penalties only affect path preference.
                if (!(next.walkedDistance < range)) {
                    continue;
                }
                Node previous = visited.get(cell);
                if (previous != null && (targetCost(previous) < targetCost(next)
                    || targetCost(previous) == targetCost(next) && (previous.surfaceMalus < next.surfaceMalus
                        || previous.surfaceMalus == next.surfaceMalus && previous.steps <= next.steps))) {
                    continue;
                }
                if (canEnter(next)) {
                    visited.put(cell, next);
                    pending.add(next);
                }
            }
        }
        return null;
    }

    private static float targetCost(Node node) {
        return node.pathCost;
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

    private static double pathHeuristic(PathPoint node, PathPoint goal, boolean boarding) {
        if (!boarding) {
            int dx = Math.abs(node.xCoord - goal.xCoord);
            int dy = Math.abs(node.yCoord - goal.yCoord);
            int dz = Math.abs(node.zCoord - goal.zCoord);
            return Math.max(dx, dz) + dy;
        }
        double distance = node.distanceTo(goal);
        if (node.yCoord < goal.yCoord) {
            distance += (goal.yCoord - node.yCoord) * 100.0D;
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
        int eyeY = MathHelper.floor_double(next.y + this.eyeHeight);
        if (next.y < 0 || next.y + (bounds.maxY - bounds.minY) > world.getActualHeight()
            || !world.blockExists(next.cell.xCoord, eyeY, next.cell.zCoord)) {
            return false;
        }
        Material eye = eyeMaterial(next);
        if (eye != Material.water && eye != Material.air) {
            return false;
        }
        Node from = next.previous;
        AxisAlignedBB destination = bounds.getOffsetBoundingBox(next.x - start.x, next.y - start.y, next.z - start.z);
        AxisAlignedBB swept = destination.addCoord(from.x - next.x, from.y - next.y, from.z - next.z);
        return world.checkChunksExist(
            MathHelper.floor_double(swept.minX),
            eyeY,
            MathHelper.floor_double(swept.minZ),
            MathHelper.floor_double(swept.maxX),
            eyeY,
            MathHelper.floor_double(swept.maxZ))
            && world.func_147461_a(swept)
                .isEmpty()
            && !world.isMaterialInBB(swept, Material.lava)
            && (eye == Material.water || world.isMaterialInBB(destination, Material.water)
                || world.getBlock(next.cell.xCoord, next.cell.yCoord - 1, next.cell.zCoord)
                    .getMaterial() == Material.water
                || World.doesBlockHaveSolidTopSurface(world, next.cell.xCoord, next.cell.yCoord - 1, next.cell.zCoord));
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

    private record Node(PathPoint cell, Node previous, double x, double y, double z, int steps, int surfaceMalus,
        float walkedDistance, float pathCost) {

        private Node(PathPoint cell, Node previous, double x, double y, double z, int steps, int surfaceMalus) {
            this(
                cell,
                previous,
                x,
                y,
                z,
                steps,
                surfaceMalus,
                previous == null ? 0.0F : previous.walkedDistance + cell.distanceTo(previous.cell),
                previous == null ? 0.0F
                    : previous.pathCost + cell.distanceTo(previous.cell) + (surfaceMalus - previous.surfaceMalus));
        }

        private Node(PathPoint cell, Node previous, double x, double y, double z, int steps) {
            this(cell, previous, x, y, z, steps, previous == null ? 0 : previous.surfaceMalus);
        }
    }

    static final class SwimPath extends PathEntity {

        private final Vec3[] positions;

        SwimPath(PathPoint[] points, Vec3[] positions) {
            super(points);
            this.positions = positions;
        }

        @Override
        public Vec3 getVectorFromIndex(Entity entity, int index) {
            return this.positions[index];
        }
    }
}
