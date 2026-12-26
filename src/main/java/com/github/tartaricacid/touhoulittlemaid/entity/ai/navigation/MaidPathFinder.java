package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import net.minecraft.pathfinding.PathEntity;
import net.minecraft.pathfinding.PathPoint;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// MIT. PORT: upstream MaidPathNavigation / MaidNodeEvaluator — weighted land search over the shared arrival graph.
// Native PathPoint has no type, cost or predecessor API; query state stays in this local node table.
final class MaidPathFinder {

    private static final int MAX_VISITS = 1024;

    private final MaidLandNodeEvaluator evaluator;
    private final PathPoint goal;
    private final float range;

    MaidPathFinder(EntityMaid maid, PathPoint goal, float range) {
        this.evaluator = new MaidLandNodeEvaluator(maid);
        this.goal = goal;
        this.range = range;
    }

    PathEntity find() {
        PathPoint start = this.evaluator.start();
        Node first = new Node(start, null, 0, 0, heuristic(start));
        Node closest = first;
        PriorityQueue<Node> pending = new PriorityQueue<>(
            Comparator.comparingDouble(Node::priority)
                .thenComparingDouble(Node::heuristic));
        Map<PathPoint, Node> best = new HashMap<>();
        pending.add(first);
        best.put(start, first);
        for (int visits = 0; visits < MAX_VISITS && !pending.isEmpty();) {
            Node node = pending.remove();
            if (node != best.get(node.point)) {
                continue;
            }
            visits++;
            if (node.point.equals(this.goal)) {
                return toPath(node);
            }
            if (node.heuristic < closest.heuristic) {
                closest = node;
            }
            if (!(node.walked < this.range)) {
                continue;
            }
            for (PathPoint point : this.evaluator.neighbors(node.point)) {
                float walked = node.walked + node.point.distanceTo(point);
                if (!(walked < this.range)) {
                    continue;
                }
                float cost = node.cost + node.point.distanceTo(point) + this.evaluator.cost(point);
                Node previous = best.get(point);
                if (previous == null || cost < previous.cost) {
                    Node next = new Node(point, node, cost, walked, heuristic(point));
                    best.put(point, next);
                    pending.add(next);
                }
            }
        }
        return closest.previous == null ? null : toPath(closest);
    }

    private double heuristic(PathPoint point) {
        // All emitted edges cost at least their Euclidean length; this remains admissible with positive terrain malus.
        return point.distanceTo(this.goal);
    }

    private PathEntity toPath(Node last) {
        List<PathPoint> points = new ArrayList<>();
        for (Node node = last; node != null; node = node.previous) {
            points.add(this.evaluator.movementPoint(node.point));
        }
        Collections.reverse(points);
        return new PathEntity(points.toArray(new PathPoint[0]));
    }

    private record Node(PathPoint point, Node previous, float cost, float walked, double heuristic) {

        private double priority() {
            return this.cost + this.heuristic;
        }
    }
}
