package com.github.tartaricacid.touhoulittlemaid.entity.ai.navigation;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockLeavesBase;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockWall;
import net.minecraft.block.material.Material;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.block.MaidPathRules;
import com.github.tartaricacid.touhoulittlemaid.api.block.MaidPathRules.Risk;
import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

// MIT. PORT: upstream MaidNodeEvaluator / MaidUnderWaterNodeEvaluator and vanilla WalkNodeEvaluator path types.
// Legacy collision shapes and motion remain the caller's responsibility; no modern path-type hook is invented.
final class MaidPathTerrain {

    private static final int[][] DIRECTIONS = { { 0, -1, 0 }, { 0, 1, 0 }, { 0, 0, -1 }, { 0, 0, 1 }, { -1, 0, 0 },
        { 1, 0, 0 } };

    private final EntityMaid maid;
    private final World world;
    private final boolean land;
    private final boolean restrictNodes;
    private final int width;
    private final int height;
    private final int depth;
    private final boolean startsOnRail;

    MaidPathTerrain(EntityMaid maid) {
        this(maid, false);
    }

    private MaidPathTerrain(EntityMaid maid, boolean land) {
        this.maid = maid;
        this.world = maid.worldObj;
        this.land = land;
        this.restrictNodes = land && maid.hasHome() && maid.isWithinHomeDistanceCurrentPosition();
        this.width = MathHelper.floor_double(maid.boundingBox.maxX - maid.boundingBox.minX + 1.0D);
        this.height = MathHelper.floor_double(maid.boundingBox.maxY - maid.boundingBox.minY + 1.0D);
        this.depth = MathHelper.floor_double(maid.boundingBox.maxZ - maid.boundingBox.minZ + 1.0D);
        int x = MathHelper.floor_double(maid.posX);
        int y = MathHelper.floor_double(maid.boundingBox.minY);
        int z = MathHelper.floor_double(maid.posZ);
        this.startsOnRail = isRail(x, y, z) || isRail(x, y - 1, z);
    }

    static MaidPathTerrain forLand(EntityMaid maid) {
        return new MaidPathTerrain(maid, true);
    }

    /** Amphibious navigation overrides these three mob costs; ordinary land navigation does not. */
    int malus(Terrain type) {
        if (this.land) {
            if (type == Terrain.WALKABLE) {
                return 0;
            }
            if (type == Terrain.WATER || type == Terrain.WATER_BORDER) {
                return 8;
            }
        }
        return type.malus;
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
            if (malus(type) < 0) {
                return type;
            }
            if (malus(type) >= malus(result)) {
                result = type;
            }
        }
        return origin == Terrain.OPEN && malus(result) == 0 && this.width <= 1 ? Terrain.OPEN : result;
    }

    /** Classifies one logical node cell, then applies support, nearby hazards and rail context. */
    Terrain typeAt(int x, int y, int z) {
        Terrain type = rawTypeAt(x, y, z);
        Risk floor = null;
        Risk contact = riskAt(x, y, z);
        if (contact == Risk.AVOID) return Terrain.DAMAGE_OTHER;
        if (!this.land && type == Terrain.WATER) {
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
            floor = riskAt(x, y - 1, z);
            if (floor == Risk.AVOID || below == Terrain.DAMAGE_OTHER) return Terrain.DAMAGE_OTHER;
            if (below == Terrain.DAMAGE_FIRE) return Terrain.DAMAGE_FIRE;
        }
        // Additional costs must never turn a fall, liquid or collision into a standing node.
        if (type == Terrain.WALKABLE) {
            if (contact == Risk.HOT || floor == Risk.HOT) return Terrain.DAMAGE_FIRE;
            if (contact == Risk.STICKY || floor == Risk.STICKY) return Terrain.STICKY_HONEY;
            if (contact == Risk.SLOW || floor == Risk.SLOW) return Terrain.SLOW;
            type = nearbyTypeAt(x, y, z);
        }
        if (this.land && type == Terrain.DOOR_WOOD_CLOSED) {
            return Terrain.WALKABLE_DOOR;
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
            return this.land ? Terrain.BLOCKED : Terrain.OPEN;
        }
        Block block = this.world.getBlock(x, y, z);
        if (this.land) {
            if (this.restrictNodes && !this.maid.isWithinHomeDistance(x, y, z)) {
                return Terrain.BLOCKED;
            }
            // The port's snack-stand mapping is the cabinet, also used by IMaidEdibleBlock.
            // Upstream MAID_AVOID_BLOCK includes its snack-stand tag before all other raw checks.
            if (block == ModBlocks.SNACK_CABINET) {
                return Terrain.DAMAGE_OTHER;
            }
            if (block.isAir(this.world, x, y, z)) {
                return Terrain.OPEN;
            }
            if (block instanceof BlockFenceGate) {
                if (BlockFenceGate.isFenceGateOpen(this.world.getBlockMetadata(x, y, z))) {
                    return Terrain.DOOR_OPEN;
                }
                return this.maid.isOpenFenceGate() ? Terrain.DOOR_WOOD_CLOSED : Terrain.DOOR_IRON_CLOSED;
            }
            if (this.maid.isActiveClimbing() && block.isLadder(this.world, x, y, z, this.maid)) {
                return Terrain.WALKABLE;
            }
            Terrain type = baseRawTypeAt(block, x, y, z);
            if (type != Terrain.BLOCKED && type != Terrain.DOOR_OPEN
                && type != Terrain.DOOR_WOOD_CLOSED
                && collisionHeight(block, x, y, z) > 0.5D) {
                type = Terrain.BLOCKED;
            }
            if (type == Terrain.DOOR_WOOD_CLOSED && !this.maid.isOpenDoor()) {
                return Terrain.DOOR_IRON_CLOSED;
            }
            return type;
        }
        return baseRawTypeAt(block, x, y, z);
    }

    private Terrain baseRawTypeAt(Block block, int x, int y, int z) {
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

    private double collisionHeight(Block block, int x, int y, int z) {
        // 1.7.10's multi-box callback is the equivalent of inspecting the local collision shape.
        // In particular it refreshes metadata-dependent bounds before reporting boxes.
        if (!canReadCollisionShape(block, x, y, z)) {
            return Double.POSITIVE_INFINITY;
        }
        AxisAlignedBB mask = AxisAlignedBB.getBoundingBox(x, y, z, x + 1.0D, y + 2.0D, z + 1.0D);
        List<AxisAlignedBB> boxes = new ArrayList<>();
        block.addCollisionBoxesToList(this.world, x, y, z, mask, boxes, null);
        double height = 0.0D;
        for (AxisAlignedBB box : boxes) {
            height = Math.max(height, box.maxY - y);
        }
        return height;
    }

    boolean canReadCollisionShape(Block block, int x, int y, int z) {
        // Match the swim graph's known connected-shape dependencies, without adding a halo to normal cells.
        if (!(block instanceof BlockStairs || block instanceof BlockFence
            || block instanceof BlockWall
            || block instanceof BlockPane)) {
            return true;
        }
        for (int[] direction : DIRECTIONS) {
            if (direction[1] == 0 && !this.world.blockExists(x + direction[0], y, z + direction[2])) {
                return false;
            }
        }
        return true;
    }

    boolean isBlockCollisionFree(AxisAlignedBB bounds) {
        int minX = MathHelper.floor_double(bounds.minX);
        int minY = MathHelper.floor_double(bounds.minY);
        int minZ = MathHelper.floor_double(bounds.minZ);
        int maxX = MathHelper.floor_double(bounds.maxX + 1.0D) - 1;
        int maxY = MathHelper.floor_double(bounds.maxY + 1.0D) - 1;
        int maxZ = MathHelper.floor_double(bounds.maxZ + 1.0D) - 1;
        if (!this.world.checkChunksExist(minX, minY, minZ, maxX, maxY, maxZ)) {
            return false;
        }
        // Match World#func_147461_a's extra lower collision row before invoking block callbacks.
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int y = minY - 1; y <= maxY; y++) {
                    if (!canReadCollisionShape(this.world.getBlock(x, y, z), x, y, z)) {
                        return false;
                    }
                }
            }
        }
        return this.world.func_147461_a(bounds)
            .isEmpty();
    }

    boolean isRawBlocked(int x, int y, int z) {
        return rawTypeAt(x, y, z) == Terrain.BLOCKED;
    }

    private Risk riskAt(int x, int y, int z) {
        if (MaidPathRules.isEmpty() || !this.world.blockExists(x, y, z)) return null;
        return MaidPathRules.at(this.world, this.world.getBlock(x, y, z), x, y, z);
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
                    Risk risk = MaidPathRules.at(this.world, block, x + dx, y + dy, z + dz);
                    if (risk == Risk.AVOID || block == Blocks.cactus) {
                        return Terrain.DANGER_OTHER;
                    }
                    if (risk == Risk.HOT || isBurning(block, x + dx, y + dy, z + dz)) {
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
        SLOW(8),
        STICKY_HONEY(8),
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
