package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.material.Material;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// PORT: upstream MaidNodeEvaluator. 1.7.10 has no replaceable node evaluator.
// Search a bounded alternate route when vanilla cannot reach the destination.
final class MaidPathFinder {

    private static final int MAX_VISITS = 1024;
    private static final int[] STEP_X = { 1, -1, 0, 0 };
    private static final int[] STEP_Z = { 0, 0, 1, -1 };

    private final EntityMaid maid;
    private final World world;
    private final PathPoint start;
    private final PathPoint goal;
    private final float rangeSquared;
    private final PriorityQueue<Node> pending = new PriorityQueue<>(
        Comparator.comparingInt(Node::score)
            .thenComparingInt(Node::remaining));
    private final Map<PathPoint, Node> best = new HashMap<>();

    MaidPathFinder(EntityMaid maid, PathPoint goal, float range) {
        this.maid = maid;
        this.world = maid.worldObj;
        this.start = new PathPoint(
            MathHelper.floor_double(maid.posX),
            MathHelper.floor_double(maid.boundingBox.minY + 0.1D),
            MathHelper.floor_double(maid.posZ));
        this.goal = goal;
        this.rangeSquared = range * range;
    }

    PathEntity find() {
        enqueue(null, this.start, 0, false);
        for (int visited = 0; visited < MAX_VISITS && !this.pending.isEmpty(); visited++) {
            Node node = this.pending.remove();
            if (node != this.best.get(node.point())) {
                continue;
            }
            if (node.point()
                .equals(this.goal)) {
                return node.special() ? toPath(node) : null;
            }
            addNeighbors(node);
        }
        return null;
    }

    private void addNeighbors(Node node) {
        for (Step step : getNeighbors(node.point())) {
            PathPoint point = step.point();
            offer(node, point.xCoord, point.yCoord, point.zCoord, step.climb());
        }
    }

    // Shared with the arrival map so gate and ladder routes remain available in both searches.
    List<Step> getNeighbors(PathPoint from) {
        List<Step> neighbors = new ArrayList<>();
        int y = from.yCoord;
        boolean climbable = ladderAt(from.xCoord, y, from.zCoord);
        for (int i = 0; i < STEP_X.length; i++) {
            int x = from.xCoord + STEP_X[i];
            int z = from.zCoord + STEP_Z[i];
            if (canStand(x, y, z)) {
                neighbors.add(new Step(new PathPoint(x, y, z), false));
            } else if (isClear(from.xCoord, y + 2, from.zCoord) && canStand(x, y + 1, z)) {
                neighbors.add(new Step(new PathPoint(x, y + 1, z), false));
            } else if (isClear(x, y + 1, z) && isClear(x, y, z) && canStand(x, y - 1, z)) {
                neighbors.add(new Step(new PathPoint(x, y - 1, z), false));
            }
        }
        if (climbable && isClear(from.xCoord, y + 2, from.zCoord) && canStand(from.xCoord, y + 1, from.zCoord)) {
            neighbors.add(new Step(new PathPoint(from.xCoord, y + 1, from.zCoord), true));
        }
        if (ladderAt(from.xCoord, y - 1, from.zCoord) && canStand(from.xCoord, y - 1, from.zCoord)) {
            neighbors.add(new Step(new PathPoint(from.xCoord, y - 1, from.zCoord), true));
        }
        return neighbors;
    }

    private void offer(Node from, int x, int y, int z, boolean climb) {
        PathPoint point = new PathPoint(x, y, z);
        if (this.start.distanceToSquared(point) > this.rangeSquared) {
            return;
        }
        Block block = this.world.getBlock(x, y, z);
        boolean doorway = (block instanceof BlockFenceGate || block instanceof BlockDoor)
            && !block.getBlocksMovement(this.world, x, y, z);
        int cost = from.cost() + 1 + Math.abs(from.point().yCoord - y);
        Node old = this.best.get(point);
        if (old == null || cost < old.cost()) {
            enqueue(from, point, cost, from.special() || climb || doorway);
        }
    }

    private void enqueue(Node from, PathPoint point, int cost, boolean special) {
        int remaining = Math.abs(point.xCoord - this.goal.xCoord) + Math.abs(point.yCoord - this.goal.yCoord)
            + Math.abs(point.zCoord - this.goal.zCoord);
        Node node = new Node(point, from, cost, remaining, special);
        this.best.put(point, node);
        this.pending.add(node);
    }

    private boolean canStand(int x, int y, int z) {
        return y > 0 && y + 1 < this.world.getHeight()
            && this.world.blockExists(x, y, z)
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
        if (material.isLiquid() || material == Material.fire || material == Material.cactus) {
            return false;
        }
        return block.getBlocksMovement(this.world, x, y, z)
            || (block instanceof BlockDoor && material == Material.wood && this.maid.isOpenDoor())
            || (block instanceof BlockFenceGate && this.maid.isOpenFenceGate())
            || ladderAt(x, y, z);
    }

    private boolean ladderAt(int x, int y, int z) {
        return this.maid.isActiveClimbing() && this.world.blockExists(x, y, z)
            && this.world.getBlock(x, y, z)
                .isLadder(this.world, x, y, z, this.maid);
    }

    private static PathEntity toPath(Node last) {
        List<PathPoint> points = new ArrayList<>();
        for (Node node = last; node != null; node = node.previous()) {
            points.add(node.point());
        }
        Collections.reverse(points);
        return new PathEntity(points.toArray(new PathPoint[0]));
    }

    record Step(PathPoint point, boolean climb) {}

    private record Node(PathPoint point, Node previous, int cost, int remaining, boolean special) {

        private int score() {
            return this.cost + this.remaining;
        }
    }
}
