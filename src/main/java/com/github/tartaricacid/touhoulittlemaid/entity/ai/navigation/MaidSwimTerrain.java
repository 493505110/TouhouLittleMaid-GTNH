package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.EnumSet;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// MIT. PORT: upstream MaidUnderWaterNodeEvaluator / vanilla WalkNodeEvaluator raw and aggregate path types.
// Legacy collision shapes and motion remain the caller's responsibility; no modern path-type hook is invented.
final class MaidSwimTerrain {

    private static final int[][] DIRECTIONS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };

    private final World world;
    private final int width;
    private final int height;
    private final int depth;
    private final boolean startsOnRail;

    MaidSwimTerrain(EntityMaid maid) {
        this.world = maid.worldObj;
        this.width = MathHelper.floor_double(maid.boundingBox.maxX - maid.boundingBox.minX + 1.0D);
        this.height = MathHelper.floor_double(maid.boundingBox.maxY - maid.boundingBox.minY + 1.0D);
        this.depth = MathHelper.floor_double(maid.boundingBox.maxZ - maid.boundingBox.minZ + 1.0D);
        int x = MathHelper.floor_double(maid.posX);
        int y = MathHelper.floor_double(maid.boundingBox.minY);
        int z = MathHelper.floor_double(maid.posZ);
        this.startsOnRail = isRail(x, y, z) || isRail(x, y - 1, z);
    }

    /** Classifies the standing node volume, including the maid's rail-entry restriction. */
    Terrain classify(PathPoint cell) {
        EnumSet<Terrain> types = EnumSet.noneOf(Terrain.class);
        Terrain origin = Terrain.BLOCKED;
        for (int dx = 0; dx < this.width; dx++) {
            for (int dy = 0; dy < this.height; dy++) {
                for (int dz = 0; dz < this.depth; dz++) {
                    Terrain type = typeAt(cell.xCoord + dx, cell.yCoord + dy, cell.zCoord + dz);
                    if (dx == 0 && dy == 0 && dz == 0) {
                        origin = type;
                    }
                    types.add(type);
                }
            }
        }
        // WalkNodeEvaluator gives these structural barriers priority over other negative volume types.
        if (types.contains(Terrain.FENCE)) {
            return Terrain.FENCE;
        }
        if (types.contains(Terrain.UNPASSABLE_RAIL)) {
            return Terrain.UNPASSABLE_RAIL;
        }
        Terrain result = Terrain.BLOCKED;
        for (Terrain type : types) {
            if (type.malus < 0) {
                return type;
            }
            if (type.malus >= result.malus) {
                result = type;
            }
        }
        return origin == Terrain.OPEN && result.malus == 0 && this.width <= 1 ? Terrain.OPEN : result;
    }

    /** Classifies one logical node cell, then applies support, nearby hazards and rail context. */
    Terrain typeAt(int x, int y, int z) {
        Terrain type = rawTypeAt(x, y, z);
        if (type == Terrain.WATER) {
            for (int[] direction : DIRECTIONS) {
                if (isRawBlocked(x + direction[0], y + direction[1], z + direction[2])) {
                    return Terrain.WATER_BORDER;
                }
            }
            return Terrain.WATER;
        }
        if (type == Terrain.OPEN && y >= 1 && this.world.blockExists(x, y - 1, z)) {
            Terrain below = rawTypeAt(x, y - 1, z);
            type = below != Terrain.WALKABLE && below != Terrain.OPEN && below != Terrain.WATER && below != Terrain.LAVA
                ? Terrain.WALKABLE
                : Terrain.OPEN;
            if (below == Terrain.DAMAGE_FIRE || below == Terrain.DAMAGE_OTHER) {
                type = below;
            }
        }
        if (type == Terrain.WALKABLE) {
            type = nearbyTypeAt(x, y, z);
        }
        if (type == Terrain.RAIL && !this.startsOnRail) {
            return Terrain.UNPASSABLE_RAIL;
        }
        return type;
    }

    /** Returns the raw block type, before standing support or mob-specific adjustments. */
    Terrain rawTypeAt(int x, int y, int z) {
        // Callers independently enforce loaded search bounds and collision-column checks.
        if (!this.world.blockExists(x, y, z)) {
            return Terrain.OPEN;
        }
        Block block = this.world.getBlock(x, y, z);
        Material material = block.getMaterial();
        if (block.isAir(this.world, x, y, z)) {
            return Terrain.OPEN;
        }
        if (block instanceof BlockTrapDoor || block == Blocks.waterlily) {
            return Terrain.TRAPDOOR;
        }
        if (block == Blocks.cactus) {
            return Terrain.DAMAGE_OTHER;
        }
        if (block == Blocks.cocoa) {
            return Terrain.COCOA;
        }
        if (material == Material.lava) {
            return Terrain.LAVA;
        }
        if (isBurning(block, x, y, z)) {
            return Terrain.DAMAGE_FIRE;
        }
        if (block instanceof BlockDoor door) {
            if (door.func_150015_f(this.world, x, y, z)) {
                return Terrain.DOOR_OPEN;
            }
            return material == Material.wood ? Terrain.DOOR_WOOD_CLOSED : Terrain.DOOR_IRON_CLOSED;
        }
        if (block instanceof BlockRailBase) {
            return Terrain.RAIL;
        }
        if (block instanceof BlockLeavesBase || block.isLeaves(this.world, x, y, z)) {
            return Terrain.LEAVES;
        }
        if (block instanceof BlockFence || block instanceof BlockWall
            || block instanceof BlockFenceGate
                && !BlockFenceGate.isFenceGateOpen(this.world.getBlockMetadata(x, y, z))) {
            return Terrain.FENCE;
        }
        // The underwater evaluator can pass existing open doors, but cannot open closed doors or gates.
        // Passable plants, vines, reeds and cobwebs follow the real legacy LAND movement predicate.
        if (!block.getBlocksMovement(this.world, x, y, z)) {
            return Terrain.BLOCKED;
        }
        return material == Material.water ? Terrain.WATER : Terrain.OPEN;
    }

    boolean isRawBlocked(int x, int y, int z) {
        return rawTypeAt(x, y, z) == Terrain.BLOCKED;
    }

    private Terrain nearbyTypeAt(int x, int y, int z) {
        // WalkNodeEvaluator scans 24 cells in x/y/z order; the first match, including water, wins.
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
        // Forge's actual contact-damage hook, not the material's flammability property.
        return material == Material.fire || material == Material.lava || block.isBurning(this.world, x, y, z);
    }

    private boolean isRail(int x, int y, int z) {
        return this.world.blockExists(x, y, z) && this.world.getBlock(x, y, z) instanceof BlockRailBase;
    }

    enum Terrain {

        BLOCKED(-1),
        OPEN(0),
        WALKABLE(6),
        WALKABLE_DOOR(0),
        TRAPDOOR(0),
        FENCE(-1),
        LAVA(-1),
        WATER(0),
        WATER_BORDER(4),
        RAIL(0),
        UNPASSABLE_RAIL(-1),
        DANGER_FIRE(8),
        DAMAGE_FIRE(16),
        DANGER_OTHER(8),
        DAMAGE_OTHER(-1),
        DOOR_OPEN(0),
        DOOR_WOOD_CLOSED(-1),
        DOOR_IRON_CLOSED(-1),
        LEAVES(-1),
        // MaidPathNavigation sets this mob-wide malus before creating its underwater navigation.
        COCOA(-1);

        final int malus;

        Terrain(int malus) {
            this.malus = malus;
        }
    }
}
