package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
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
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream MaidBreathAirTask / MaidPathFindingBFS — search loaded 1.7.10 water cells in three dimensions.
public final class MaidSwimPathFinder {

    private static final int MAX_VISITS = 1024;
    private static final int MAX_STEPS = 24;
    private static final int RANGE = 16;
    private static final int UNLIMITED = -1;
    private static final ForgeDirection[] DIRECTIONS = { ForgeDirection.UP, ForgeDirection.NORTH, ForgeDirection.SOUTH,
        ForgeDirection.WEST, ForgeDirection.EAST, ForgeDirection.DOWN };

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
        Node surface = findStraightSurface();
        if (surface != null) {
            return routeTo(surface);
        }
        Node end = search(
            new ArrayDeque<>(),
            node -> eyeMaterial(node) == Material.air,
            this::withinAirSearchBounds,
            UNLIMITED,
            UNLIMITED);
        return end == null ? new ArrayDeque<>() : routeTo(end);
    }

    /** Finds an exact destination in water, or a place to stand at its edge. */
    PathEntity findPath(PathPoint goal) {
        if (this.start.cell.distanceToSquared(goal) > RANGE * RANGE) {
            return null;
        }
        Queue<Node> pending = new PriorityQueue<>(
            Comparator.comparingInt(
                node -> node.steps + Math.abs(node.cell.xCoord - goal.xCoord)
                    + Math.abs(node.cell.yCoord - goal.yCoord)
                    + Math.abs(node.cell.zCoord - goal.zCoord)));
        Node end = search(
            pending,
            node -> node.cell.equals(goal),
            cell -> this.start.cell.distanceToSquared(cell) <= RANGE * RANGE,
            MAX_VISITS,
            MAX_STEPS);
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

    private Node search(Queue<Node> pending, Predicate<Node> goal, Predicate<PathPoint> inBounds, int maxVisits,
        int maxSteps) {
        Map<PathPoint, Node> visited = new HashMap<>();
        pending.add(this.start);
        visited.put(this.start.cell, this.start);
        for (int visits = 0; !pending.isEmpty() && (maxVisits == UNLIMITED || visits < maxVisits); visits++) {
            Node node = pending.remove();
            if (visited.get(node.cell) != node) {
                continue;
            }
            if (node.previous != null && goal.test(node)) {
                return node;
            }
            if (maxSteps != UNLIMITED && node.steps >= maxSteps) {
                continue;
            }
            for (ForgeDirection direction : DIRECTIONS) {
                PathPoint cell = new PathPoint(
                    node.cell.xCoord + direction.offsetX,
                    node.cell.yCoord + direction.offsetY,
                    node.cell.zCoord + direction.offsetZ);
                Node previous = visited.get(cell);
                if (previous != null && previous.steps <= node.steps + 1 || !inBounds.test(cell)) {
                    continue;
                }
                Node next = step(node, direction, cell);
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

    private Node findStraightSurface() {
        Node node = this.start;
        for (int dy = 1; dy <= RANGE; dy++) {
            PathPoint above = new PathPoint(start.cell.xCoord, start.cell.yCoord + dy, start.cell.zCoord);
            node = step(node, ForgeDirection.UP, above);
            if (!canEnter(node)) {
                return null;
            }
            if (eyeMaterial(node) == Material.air) {
                return node;
            }
        }
        return null;
    }

    private static Node step(Node node, ForgeDirection direction, PathPoint cell) {
        return direction.offsetY == 0
            ? new Node(cell, node, cell.xCoord + 0.5D, node.y, cell.zCoord + 0.5D, node.steps + 1)
            : new Node(cell, node, node.x, cell.yCoord, node.z, node.steps + 1);
    }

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

    private record Node(PathPoint cell, Node previous, double x, double y, double z, int steps) {}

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
