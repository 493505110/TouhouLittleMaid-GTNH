// MIT. Exercises the release helper with a native nonzero-offset entity.
package com.github.tartaricacid.touhoulittlemaid.item;

import net.minecraft.entity.item.EntityBoat;
import net.minecraft.init.Blocks;
import net.minecraft.world.WorldServer;

/** Calls the production spawn-position helper with a native entity whose yOffset is nonzero. */
public final class DedicatedSpawnEggPositionProbe {

    private DedicatedSpawnEggPositionProbe() {}

    public static void check(WorldServer world, int x, int y, int z) {
        EntityBoat floorBoat = new EntityBoat(world);
        require(floorBoat.yOffset != 0.0F, "native boat exposes a nonzero yOffset");
        SpawnEggEntityData.position(floorBoat, world, x, y, z, true, false);
        require(
            Math.abs(floorBoat.boundingBox.minY - y) < 1.0E-6D,
            "native boat spawn offset preserves the floor surface after setLocationAndAngles");

        world.setBlock(x, y, z, Blocks.stone_slab, 0, 2);
        EntityBoat slabBoat = new EntityBoat(world);
        SpawnEggEntityData.position(slabBoat, world, x, y + 1, z, true, true);
        require(
            Math.abs(slabBoat.boundingBox.minY - (y + 0.5D)) < 1.0E-6D,
            "native boat spawn offset preserves the lower-slab surface after setLocationAndAngles");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
