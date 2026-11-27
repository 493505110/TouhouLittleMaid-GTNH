package com.github.tartaricacid.touhoulittlemaid.entity.backpack;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.api.backpack.IMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.item.BackpackLevel;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

/**
 * PORT: upstream {@code entity/backpack/BackpackManager}. Only the server-side
 * registry (id -> backpack, item -> backpack) is needed on 1.7.10; the client
 * model map is deferred until backpack rendering lands.
 *
 * <p>
 * Must be called after {@link ModItems#register()}.
 * </p>
 */
public final class BackpackManager {

    public static final BackpackManager INSTANCE = new BackpackManager();

    private static final Map<String, IMaidBackpack> BY_ID = new HashMap<>();
    private static final Map<Item, IMaidBackpack> BY_ITEM = new HashMap<>();
    private static IMaidBackpack emptyBackpack;

    private BackpackManager() {}

    public static void init() {
        BY_ID.clear();
        BY_ITEM.clear();
        emptyBackpack = add(new SimpleBackpack("empty", null, BackpackLevel.EMPTY_CAPACITY));
        add(new SimpleBackpack("small_backpack", ModItems.MAID_BACKPACK_SMALL, BackpackLevel.SMALL_CAPACITY));
        add(new SimpleBackpack("middle_backpack", ModItems.MAID_BACKPACK_MIDDLE, BackpackLevel.MIDDLE_CAPACITY));
        add(new SimpleBackpack("big_backpack", ModItems.MAID_BACKPACK_BIG, BackpackLevel.BIG_CAPACITY));
        add(
            new SimpleBackpack(
                "crafting_table_backpack",
                ModItems.CRAFTING_TABLE_BACKPACK,
                BackpackLevel.CRAFTING_TABLE_CAPACITY));
        // The ender chest uses the opening player's inventory instead of extra slots.
        add(new SimpleBackpack("ender_chest_backpack", ModItems.ENDER_CHEST_BACKPACK, BackpackLevel.EMPTY_CAPACITY));
        add(new SimpleBackpack("furnace_backpack", ModItems.FURNACE_BACKPACK, BackpackLevel.FURNACE_CAPACITY));
        add(new SimpleBackpack("tank_backpack", ModItems.TANK_BACKPACK, BackpackLevel.TANK_CAPACITY));
    }

    public static IMaidBackpack add(IMaidBackpack backpack) {
        BY_ID.put(backpack.getId(), backpack);
        if (backpack.getItem() != null) {
            BY_ITEM.put(backpack.getItem(), backpack);
        }
        return backpack;
    }

    public static IMaidBackpack getEmptyBackpack() {
        return emptyBackpack;
    }

    public static IMaidBackpack find(String id) {
        return BY_ID.get(id);
    }

    public static IMaidBackpack find(ItemStack stack) {
        return stack == null ? null : BY_ITEM.get(stack.getItem());
    }

    public static IMaidBackpack find(Item item) {
        return BY_ITEM.get(item);
    }
}
