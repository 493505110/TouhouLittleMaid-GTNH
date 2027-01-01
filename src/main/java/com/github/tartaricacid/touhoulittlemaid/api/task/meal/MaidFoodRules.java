package com.github.tartaricacid.touhoulittlemaid.api.task.meal;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** MIT. Additional server-side effects for food consumed through normal maid completion. */
public final class MaidFoodRules {

    private static final Map<ItemFood, List<BiConsumer<EntityMaid, ItemStack>>> EFFECTS = new IdentityHashMap<>();

    private MaidFoodRules() {}

    /**
     * Register during initialization. Each callback receives its own one-portion copy including NBT.
     * Do not consume or return containers here. For a replacement use action see IMaidMeal.
     */
    public static void register(ItemFood food, BiConsumer<EntityMaid, ItemStack> effect) {
        Objects.requireNonNull(food);
        Objects.requireNonNull(effect);
        EFFECTS.computeIfAbsent(food, ignored -> new ArrayList<>())
            .add(effect);
    }

    public static void apply(EntityMaid maid, ItemStack stack) {
        var effects = EFFECTS.get(stack.getItem());
        if (effects == null || maid.worldObj.isRemote) return;
        for (var effect : effects) {
            ItemStack portion = stack.copy();
            portion.stackSize = 1;
            effect.accept(maid, portion);
        }
    }
}
