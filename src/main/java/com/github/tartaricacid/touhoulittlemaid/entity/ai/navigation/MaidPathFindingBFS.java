package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

import net.minecraft.pathfinding.PathFinder;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.mixin.PathFinderAccessor;

// MIT. PORT: upstream entity/passive/MaidPathFindingBFS — share the active node graph across candidates.
// The legacy runtime has no NodeEvaluator; land delegates to PathFinder and swimming reuses its swept evaluator.
public final class MaidPathFindingBFS {

    private static final int VERTICAL_SEARCH_RANGE = 7;

    private final EntityMaid maid;
    private final World world;
    private final PathFinderAccessor evaluator;
    private final MaidPathFinder specialEvaluator;
    private final MaidSwimPathFinder swimEvaluator;
    private final PathPoint size;
    private final PathPoint center;
    private final double rangeSquared;
    private final boolean restrictNodes;
    private final Queue<ArrivalStep> pending = new ArrayDeque<>();
    private final Set<PathPoint> visited = new HashSet<>();

    public MaidPathFindingBFS(EntityMaid maid) {
        this.maid = maid;
        this.world = maid.worldObj;
        this.size = new PathPoint(
            MathHelper.floor_float(maid.width + 1.0F),
            MathHelper.floor_float(maid.height + 1.0F),
            MathHelper.floor_float(maid.width + 1.0F));
        this.swimEvaluator = maid.isInWater() ? new MaidSwimPathFinder(maid) : null;
        MaidSwimPathFinder.Node swimStart = this.swimEvaluator == null ? null : this.swimEvaluator.targetStart();
        PathPoint start = swimStart == null
            ? new PathPoint(
                MathHelper.floor_double(maid.boundingBox.minX),
                MathHelper.floor_double(maid.boundingBox.minY + 0.5D),
                MathHelper.floor_double(maid.boundingBox.minZ))
            : swimStart.cell();
        if (maid.hasHome()) {
            var home = maid.getHomePosition();
            this.center = new PathPoint(home.posX, home.posY, home.posZ);
        } else {
            this.center = new PathPoint(
                MathHelper.floor_double(maid.posX),
                MathHelper.floor_double(maid.posY),
                MathHelper.floor_double(maid.posZ));
        }
        float range = maid.getTask()
            .searchRadius(maid);
        this.rangeSquared = range * (double) range;
        this.restrictNodes = maid.hasHome() && maid.isWithinHomeDistanceCurrentPosition();
        this.evaluator = this.swimEvaluator == null
            ? (PathFinderAccessor) new PathFinder(
                this.world,
                true,
                maid.isOpenDoor(),
                maid.getNavigator()
                    .getAvoidsWater(),
                false)
            : null;
        this.specialEvaluator = this.swimEvaluator == null ? new MaidPathFinder(maid, start, range) : null;
        // Upstream marks the evaluator's starting cell before applying bounds to newly discovered neighbors.
        this.visited.add(start);
        this.pending.add(new ArrivalStep(start, swimStart));
    }

    /** Upstream accepts the queried cell or the cell immediately above it. */
    public boolean canPathReach(int x, int y, int z) {
        while (!isVisited(x, y, z) && !this.pending.isEmpty()) {
            searchStep();
        }
        return isVisited(x, y, z);
    }

    /** PORT: MaidStealEdibleMoveBlockTask#checkPathReach queries the target's 3x3x3 neighborhood. */
    public boolean canReachEdible(int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (canPathReach(x + dx, y + dy, z + dz)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isVisited(int x, int y, int z) {
        return this.visited.contains(new PathPoint(x, y, z)) || this.visited.contains(new PathPoint(x, y + 1, z));
    }

    private void searchStep() {
        ArrivalStep arrival = this.pending.remove();
        PathPoint from = arrival.point();
        if (this.swimEvaluator != null) {
            for (MaidSwimPathFinder.Node neighbor : this.swimEvaluator
                .targetNeighbors(arrival.swimNode(), candidate -> canOffer(candidate.cell()))) {
                offer(neighbor.cell(), neighbor);
            }
            return;
        }
        if (!hasLoadedEvaluationArea(from)) {
            return;
        }
        // Native findPathOptions normally clips around a target in 3D. Only the outer upstream cylinder clips here.
        int count = this.evaluator
            .touhou_little_maid$findPathOptions(this.maid, from, this.size, this.center, Float.MAX_VALUE);
        PathPoint[] neighbors = this.evaluator.touhou_little_maid$getPathOptions();
        for (int index = 0; index < count; index++) {
            offer(neighbors[index]);
        }
        if (this.maid.isOpenDoor() || this.maid.isOpenFenceGate() || this.maid.isActiveClimbing()) {
            for (MaidPathFinder.Step step : this.specialEvaluator.getNeighbors(from)) {
                offer(step.point());
            }
        }
    }

    private void offer(PathPoint point) {
        offer(point, null);
    }

    private void offer(PathPoint point, MaidSwimPathFinder.Node swimNode) {
        if (canOffer(point) && this.visited.add(point)) {
            this.pending.add(new ArrivalStep(point, swimNode));
        }
    }

    private boolean canOffer(PathPoint point) {
        int dx = point.xCoord - this.center.xCoord;
        int dy = point.yCoord - this.center.yCoord;
        int dz = point.zCoord - this.center.zCoord;
        if (Math.abs(dy) > VERTICAL_SEARCH_RANGE || dx * (double) dx + dz * (double) dz > this.rangeSquared
            || this.swimEvaluator == null
                && (point.yCoord < 0 || point.yCoord + this.size.yCoord > this.world.getActualHeight())
            || this.restrictNodes && !this.maid.isWithinHomeDistance(point.xCoord, point.yCoord, point.zCoord)) {
            return false;
        }
        return !this.visited.contains(point);
    }

    private record ArrivalStep(PathPoint point, MaidSwimPathFinder.Node swimNode) {}

    private boolean hasLoadedEvaluationArea(PathPoint point) {
        // findPathOptions reads all four horizontal neighbors, their headroom, and safe-fall columns.
        // Checking the full envelope before invoking it also protects special door/gate/ladder steps.
        int lowestY = Math.max(0, point.yCoord - this.maid.getMaxSafePointTries() - 1);
        int highestY = Math.min(this.world.getActualHeight() - 1, point.yCoord + this.size.yCoord + 1);
        return this.world.checkChunksExist(
            point.xCoord - 1,
            lowestY,
            point.zCoord - 1,
            point.xCoord + this.size.xCoord,
            highestY,
            point.zCoord + this.size.zCoord);
    }
}
