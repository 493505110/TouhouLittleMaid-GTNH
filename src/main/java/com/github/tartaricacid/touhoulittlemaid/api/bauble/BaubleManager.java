package com.github.tartaricacid.touhoulittlemaid.api.bauble;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** PORT: upstream item/bauble/BaubleManager — Forge 1.7.10 item instances replace RegistryObject. */
public final class BaubleManager {

    public static final BaubleManager INSTANCE = new BaubleManager();

    private static final Map<Item, IMaidBauble> BAUBLES = new HashMap<>();

    private BaubleManager() {}

    /** Binds an item's behavior during common mod initialization. */
    public static void bind(Item item, IMaidBauble bauble) {
        BAUBLES.put(Objects.requireNonNull(item), Objects.requireNonNull(bauble));
    }

    public static IMaidBauble getBauble(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 ? null : BAUBLES.get(stack.getItem());
    }

    public static boolean hasBindings() {
        return !BAUBLES.isEmpty();
    }
}
