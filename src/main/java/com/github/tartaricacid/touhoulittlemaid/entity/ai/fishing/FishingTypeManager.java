package com.github.tartaricacid.touhoulittlemaid.entity.ai.fishing;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.api.entity.fishing.IFishingType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.projectile.MaidFishingHook;

/** PORT: upstream FishingTypeManager and DefaultFishingType. */
public final class FishingTypeManager {

    private static final List<IFishingType> FISHING_TYPES = new CopyOnWriteArrayList<>();
    private static final IFishingType DEFAULT_TYPE = new IFishingType() {

        @Override
        public boolean isFishingRod(ItemStack rod) {
            return rod.getItem() instanceof ItemFishingRod;
        }

        @Override
        public boolean allowsTemporaryOutOfWater() {
            return true;
        }

        @Override
        public MaidFishingHook getFishingHook(EntityMaid maid, World world, ItemStack rod, Vec3 position) {
            return new MaidFishingHook(maid, position);
        }
    };

    private FishingTypeManager() {}

    /** Registers a type before the default rod check. The first matching registration wins. */
    public static void addFishingType(IFishingType fishingType) {
        FISHING_TYPES.add(Objects.requireNonNull(fishingType));
    }

    /** Returns the type of a usable rod, or null if the stack cannot be cast. */
    public static IFishingType getFishingType(ItemStack rod) {
        if (rod == null || rod.stackSize <= 0) {
            return null;
        }
        for (IFishingType type : FISHING_TYPES) {
            if (type.isFishingRod(rod)) {
                return type;
            }
        }
        return DEFAULT_TYPE.isFishingRod(rod) ? DEFAULT_TYPE : null;
    }
}
