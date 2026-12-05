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
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.mixin.PathFinderAccessor;

// MIT. PORT: upstream entity/ai/navigation/MaidNodeEvaluator — share land types and costs between A* and food BFS.
// Legacy getSafePoint still supplies cardinal step/fall geometry; doors and ladders use the port's existing graph.
final class MaidLandNodeEvaluator {

    private static final int[] STEP_X = { 0, -1, 1, 0 };
    private static final int[] STEP_Z = { 1, 0, 0, -1 };

    private final EntityMaid maid;
    private final World world;
    private final MaidPathTerrain terrain;
    private final PathFinder legacy;
    private final PathPoint size;
    private final Map<PathPoint, Integer> costs = new HashMap<>();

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
        return new PathPoint(
            MathHelper.floor_double(this.maid.boundingBox.minX),
            MathHelper.floor_double(this.maid.boundingBox.minY + 0.5D),
            MathHelper.floor_double(this.maid.boundingBox.minZ));
    }

    List<PathPoint> neighbors(PathPoint from) {
        Map<PathPoint, PathPoint> result = new LinkedHashMap<>();
        if (!hasLoadedEvaluationColumn(from.xCoord, from.yCoord, from.zCoord)) {
            return new ArrayList<>();
        }
        int step = this.legacy.getVerticalOffset(this.maid, from.xCoord, from.yCoord + 1, from.zCoord, this.size) == 1
            ? 1
            : 0;
        for (int i = 0; i < STEP_X.length; i++) {
            int x = from.xCoord + STEP_X[i];
            int z = from.zCoord + STEP_Z[i];
            if (!hasLoadedEvaluationColumn(x, from.yCoord, z)) {
                continue;
            }
            PathPoint next = ((PathFinderAccessor) this.legacy)
                .touhou_little_maid$getSafePoint(this.maid, x, from.yCoord, z, this.size, step);
            offer(result, next);
        }
        if (this.maid.isOpenDoor() || this.maid.isOpenFenceGate() || this.maid.isActiveClimbing()) {
            addSpecialNeighbors(from, result);
        }
        return new ArrayList<>(result.values());
    }

    int cost(PathPoint point) {
        return this.costs.computeIfAbsent(point, cell -> {
            if (cell.yCoord < 0 || cell.yCoord + this.size.yCoord > this.world.getActualHeight()) {
                return -1;
            }
            return this.terrain.malus(this.terrain.classify(cell));
        });
    }

    private void offer(Map<PathPoint, PathPoint> result, PathPoint point) {
        if (point != null && cost(point) >= 0) {
            result.putIfAbsent(point, point);
        }
    }

    private void addSpecialNeighbors(PathPoint from, Map<PathPoint, PathPoint> result) {
        int y = from.yCoord;
        for (int i = 0; i < STEP_X.length; i++) {
            int x = from.xCoord + STEP_X[i];
            int z = from.zCoord + STEP_Z[i];
            if (!hasLoadedEvaluationColumn(x, y, z)) {
                continue;
            }
            if (canStand(x, y, z)) {
                offer(result, new PathPoint(x, y, z));
            } else if (isClear(from.xCoord, y + 2, from.zCoord) && canStand(x, y + 1, z)) {
                offer(result, new PathPoint(x, y + 1, z));
            } else if (isClear(x, y + 1, z) && isClear(x, y, z) && canStand(x, y - 1, z)) {
                offer(result, new PathPoint(x, y - 1, z));
            }
        }
        if (ladderAt(from.xCoord, y, from.zCoord) && isClear(from.xCoord, y + 2, from.zCoord)
            && canStand(from.xCoord, y + 1, from.zCoord)) {
            offer(result, new PathPoint(from.xCoord, y + 1, from.zCoord));
        }
        if (ladderAt(from.xCoord, y - 1, from.zCoord) && canStand(from.xCoord, y - 1, from.zCoord)) {
            offer(result, new PathPoint(from.xCoord, y - 1, from.zCoord));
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
