package com.github.tartaricacid.touhoulittlemaid.compat.immersivemelodies;

import java.util.function.BiFunction;
import java.util.function.Predicate;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

import cpw.mods.fml.common.Loader;

// PORT: upstream compat/immersivemelodies/server — 1.7.10 exposes only the main hand to vanilla mobs.
public final class ImmersiveMelodiesServerCompat {

    private ImmersiveMelodiesServerCompat() {}

    public static void register() {
        if (!Loader.isModLoaded("immersive_melodies")) return;
        // Resolve the optional API once. Playback ticks call the typed selector directly.
        BiFunction<EntityMaid, Predicate<ItemStack>, ItemStack> main = (maid,
            test) -> selectHand(maid, test, MaidInventory.MAIN_HAND);
        BiFunction<EntityMaid, Predicate<ItemStack>, ItemStack> off = (maid,
            test) -> selectHand(maid, test, MaidInventory.OFF_HAND);
        try {
            Class.forName("net.conczin.immersivemelodies.item.MobInstrumentRegistry")
                .getMethod("register", Class.class, BiFunction.class, BiFunction.class)
                .invoke(null, EntityMaid.class, main, off);
        } catch (ReflectiveOperationException | LinkageError e) {
            TouhouLittleMaid.LOGGER.warn("Failed to register maid instrument selection", e);
        }
    }

    private static ItemStack selectHand(EntityMaid maid, Predicate<ItemStack> instrument, int hand) {
        if (maid.isSleeping()) return null;
        ItemStack stack = maid.getItemInHand(hand);
        return instrument.test(stack) ? stack : null;
    }
}
