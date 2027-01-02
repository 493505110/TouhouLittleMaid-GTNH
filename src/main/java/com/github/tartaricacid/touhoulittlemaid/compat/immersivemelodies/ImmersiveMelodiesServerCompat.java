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
        BiFunction<EntityMaid, Predicate<ItemStack>, ItemStack> selector = ImmersiveMelodiesServerCompat::select;
        try {
            Class.forName("net.conczin.immersivemelodies.item.MobInstrumentRegistry")
                .getMethod("register", Class.class, BiFunction.class)
                .invoke(null, EntityMaid.class, selector);
        } catch (ClassNotFoundException | NoSuchMethodException e) {
            TouhouLittleMaid.LOGGER.info("Using legacy Immersive Melodies equipment handling");
        } catch (ReflectiveOperationException | LinkageError e) {
            TouhouLittleMaid.LOGGER.warn("Failed to register maid instrument selection", e);
        }
    }

    public static ItemStack select(EntityMaid maid, Predicate<ItemStack> instrument) {
        if (maid.isSleeping()) return null;
        ItemStack main = maid.getItemInHand(MaidInventory.MAIN_HAND);
        if (instrument.test(main)) return main;
        ItemStack off = maid.getItemInHand(MaidInventory.OFF_HAND);
        return instrument.test(off) ? off : null;
    }
}
