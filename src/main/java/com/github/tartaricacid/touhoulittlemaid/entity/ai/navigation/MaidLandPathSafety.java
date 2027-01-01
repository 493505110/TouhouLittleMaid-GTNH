package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// MIT. PORT: vanilla GroundPathNavigation shortcut safety — the legacy shortcut ignores path-type malus.
// Keep its DDA and collision checks, rejecting dangerous cells before its world lookups.
public final class MaidLandPathSafety {

    private final World world;
    private final MaidPathTerrain terrain;
    private final int evaluationWidth;
    private final int evaluationHeight;
    private final int evaluationDepth;
    private final Map<PathPoint, Boolean> safeCells = new HashMap<>();

    public MaidLandPathSafety(EntityMaid maid) {
        this.world = maid.worldObj;
        this.terrain = MaidPathTerrain.forLand(maid);
        this.evaluationWidth = MathHelper.floor_double(maid.boundingBox.maxX - maid.boundingBox.minX + 1.0D);
        this.evaluationHeight = MathHelper.floor_double(maid.boundingBox.maxY - maid.boundingBox.minY + 1.0D);
        this.evaluationDepth = MathHelper.floor_double(maid.boundingBox.maxZ - maid.boundingBox.minZ + 1.0D);
    }

    /** Checks the same forward-facing footprint that PathNavigate#isSafeToStandAt will read. */
    public boolean isSafeToStandAt(int x, int y, int z, int width, int height, int depth, Vec3 origin,
        double directionX, double directionZ) {
        int minX = x - width / 2;
        int minZ = z - depth / 2;
        int highestY = y + Math.max(height, this.evaluationHeight);
        if (y < 1 || highestY >= this.world.getActualHeight()
            || !this.world.checkChunksExist(
                minX - 1,
                y - 1,
                minZ - 1,
                minX + width + this.evaluationWidth - 1,
                highestY,
                minZ + depth + this.evaluationDepth - 1)) {
            return false;
        }
        // The one-cell halo covers neighbor hazards and known legacy connected-shape callbacks.
        // Unknown mod callbacks that read arbitrarily far away still require their own adaptation.
        for (int cellX = minX; cellX < minX + width; cellX++) {
            for (int cellZ = minZ; cellZ < minZ + depth; cellZ++) {
                double dx = cellX + 0.5D - origin.xCoord;
                double dz = cellZ + 0.5D - origin.zCoord;
                if (dx * directionX + dz * directionZ >= 0.0D
                    && !this.safeCells.computeIfAbsent(new PathPoint(cellX, y, cellZ), this::isSafeCell)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean isSafeCell(PathPoint cell) {
        MaidPathTerrain.Terrain type = this.terrain.classify(cell);
        int malus = this.terrain.malus(type);
        // Modern ground smoothing rejects negative path types and malus >= 8, even when A* may use them.
        return malus >= 0 && malus < 8;
    }
}
