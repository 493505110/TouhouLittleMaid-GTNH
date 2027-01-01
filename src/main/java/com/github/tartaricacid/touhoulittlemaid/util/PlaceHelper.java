package com.github.tartaricacid.touhoulittlemaid.util;

import net.minecraft.block.Block;
import net.minecraft.world.World;

/**
 * PORT: upstream {@code util/PlaceHelper.java}. 1.7.10 has no
 * {@code BlockState}; collision boxes are queried through the block instance.
 */
public final class PlaceHelper {

    private PlaceHelper() {}

    /**
     * Whether the two blocks above {@code (x, y, z)} are free enough to spawn
     * a maid on top of it.
     */
    public static boolean notSuitableForPlaceMaid(World world, int x, int y, int z) {
        return hasCollisionBoundingBox(world, x, y + 1, z) || hasCollisionBoundingBox(world, x, y + 2, z);
    }

    /** Whether the block at {@code (x, y, z)} has a collision box. */
    public static boolean hasCollisionBoundingBox(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        return block.getCollisionBoundingBoxFromPool(world, x, y, z) != null;
    }
}
