package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.block.material.Material;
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
        Deque<Node> pending = new ArrayDeque<>();
        Set<PathPoint> visited = new HashSet<>();
        pending.add(this.start);
        visited.add(this.start.cell);
        while (!pending.isEmpty()) {
            Node node = pending.removeFirst();
            if (node.previous != null && eyeMaterial(node) == Material.air) {
                return routeTo(node);
            }
            if (node.steps >= MAX_STEPS) {
                continue;
            }
            for (ForgeDirection direction : DIRECTIONS) {
                PathPoint cell = new PathPoint(
                    node.cell.xCoord + direction.offsetX,
                    node.cell.yCoord + direction.offsetY,
                    node.cell.zCoord + direction.offsetZ);
                if (visited.size() >= MAX_VISITS || visited.contains(cell)
                    || this.start.cell.distanceToSquared(cell) > RANGE * RANGE) {
                    continue;
                }
                Node next = step(node, direction, cell);
                if (canEnter(next)) {
                    visited.add(cell);
                    pending.addLast(next);
                }
            }
        }
        return new ArrayDeque<>();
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
        AxisAlignedBB swept = bounds.getOffsetBoundingBox(from.x - start.x, from.y - start.y, from.z - start.z)
            .addCoord(next.x - from.x, next.y - from.y, next.z - from.z);
        return world.checkChunksExist(
            MathHelper.floor_double(swept.minX),
            eyeY,
            MathHelper.floor_double(swept.minZ),
            MathHelper.floor_double(swept.maxX),
            eyeY,
            MathHelper.floor_double(swept.maxZ))
            && world.func_147461_a(swept)
                .isEmpty()
            && !world.isMaterialInBB(swept, Material.lava);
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
}
