package com.github.tartaricacid.touhoulittlemaid.api.entity.fishing;

import net.minecraft.block.material.Material;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook;

// PORT: upstream api/entity/fishing/IFishingType — use 1.7.10 block coordinates and materials.
public interface IFishingType {

    boolean isFishingRod(ItemStack rod);

    /** Checks an already loaded block for a cast and for keeping that hook active. */
    default boolean suitableFishingHook(EntityMaid maid, World world, ItemStack rod, int x, int y, int z) {
        return world.getBlock(x, y, z)
            .getMaterial() == Material.water && world.isAirBlock(x, y + 1, z);
    }

    /** Whether this type keeps a default water hook alive briefly when its water surface disappears. */
    default boolean allowsTemporaryOutOfWater() {
        return false;
    }

    /** Creates a hook for the maid's equipped rod. The caller spawns the returned entity. */
    MaidFishingHook getFishingHook(EntityMaid maid, World world, ItemStack rod, Vec3 position);
}
