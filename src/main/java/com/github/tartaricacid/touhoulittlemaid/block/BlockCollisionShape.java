package com.github.tartaricacid.touhoulittlemaid.block;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

/** MIT. PORT: upstream VoxelShape unions using native 1.7.10 collision and ray primitives. */
final class BlockCollisionShape {

    private final AxisAlignedBB[] boxes;
    private final AxisAlignedBB bounds;

    BlockCollisionShape(double[]... coordinates) {
        this.boxes = new AxisAlignedBB[coordinates.length];
        double minX = Double.POSITIVE_INFINITY, minY = minX, minZ = minX;
        double maxX = Double.NEGATIVE_INFINITY, maxY = maxX, maxZ = maxX;
        for (int index = 0; index < coordinates.length; index++) {
            double[] box = coordinates[index];
            this.boxes[index] = AxisAlignedBB
                .getBoundingBox(box[0] / 16, box[1] / 16, box[2] / 16, box[3] / 16, box[4] / 16, box[5] / 16);
            minX = Math.min(minX, box[0] / 16);
            minY = Math.min(minY, box[1] / 16);
            minZ = Math.min(minZ, box[2] / 16);
            maxX = Math.max(maxX, box[3] / 16);
            maxY = Math.max(maxY, box[4] / 16);
            maxZ = Math.max(maxZ, box[5] / 16);
        }
        this.bounds = AxisAlignedBB.getBoundingBox(minX, minY, minZ, maxX, maxY, maxZ);
    }

    AxisAlignedBB bounds(int x, int y, int z) {
        return this.bounds.getOffsetBoundingBox(x, y, z);
    }

    void setBounds(Block block) {
        block.setBlockBounds(
            (float) this.bounds.minX,
            (float) this.bounds.minY,
            (float) this.bounds.minZ,
            (float) this.bounds.maxX,
            (float) this.bounds.maxY,
            (float) this.bounds.maxZ);
    }

    void addCollisionBoxes(int x, int y, int z, AxisAlignedBB mask, List<AxisAlignedBB> result) {
        for (AxisAlignedBB box : this.boxes) {
            AxisAlignedBB translated = box.getOffsetBoundingBox(x, y, z);
            if (mask.intersectsWith(translated)) {
                result.add(translated);
            }
        }
    }

    MovingObjectPosition rayTrace(int x, int y, int z, Vec3 start, Vec3 end) {
        Vec3 localStart = start.addVector(-x, -y, -z);
        Vec3 localEnd = end.addVector(-x, -y, -z);
        Vec3 direction = Vec3
            .createVectorHelper(
                localEnd.xCoord - localStart.xCoord,
                localEnd.yCoord - localStart.yCoord,
                localEnd.zCoord - localStart.zCoord)
            .normalize();
        Vec3 closest = null;
        int closestSide = -1;
        for (AxisAlignedBB box : this.boxes) {
            Vec3[] candidates = { localStart.getIntermediateWithYValue(localEnd, box.minY),
                localStart.getIntermediateWithYValue(localEnd, box.maxY),
                localStart.getIntermediateWithZValue(localEnd, box.minZ),
                localStart.getIntermediateWithZValue(localEnd, box.maxZ),
                localStart.getIntermediateWithXValue(localEnd, box.minX),
                localStart.getIntermediateWithXValue(localEnd, box.maxX) };
            for (int side = 0; side < candidates.length; side++) {
                Vec3 hit = candidates[side];
                if (hit == null || hit.xCoord < box.minX
                    || hit.xCoord > box.maxX
                    || hit.yCoord < box.minY
                    || hit.yCoord > box.maxY
                    || hit.zCoord < box.minZ
                    || hit.zCoord > box.maxZ) {
                    continue;
                }
                // A union has no selectable face between touching or overlapping cuboids.
                if (contains(
                    hit.addVector(-direction.xCoord * 1e-7, -direction.yCoord * 1e-7, -direction.zCoord * 1e-7))
                    && contains(
                        hit.addVector(direction.xCoord * 1e-7, direction.yCoord * 1e-7, direction.zCoord * 1e-7))) {
                    continue;
                }
                if (closest == null || localStart.squareDistanceTo(hit) < localStart.squareDistanceTo(closest)) {
                    closest = hit;
                    closestSide = side;
                }
            }
        }
        return closest == null ? null : new MovingObjectPosition(x, y, z, closestSide, closest.addVector(x, y, z));
    }

    private boolean contains(Vec3 point) {
        for (AxisAlignedBB box : this.boxes) {
            if (box.isVecInside(point)) {
                return true;
            }
        }
        return false;
    }
}
