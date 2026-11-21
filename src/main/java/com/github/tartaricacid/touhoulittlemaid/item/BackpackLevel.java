package com.github.tartaricacid.touhoulittlemaid.item;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/**
 * PORT: upstream {@code item/BackpackLevel}. Upstream capacities count storage
 * slots only; the port's shared inventory puts six equipment slots before them.
 * These constants are exclusive inventory indices, capped at 27 storage slots.
 */
public final class BackpackLevel {

    public static final int EMPTY_CAPACITY = MaidInventory.EQUIPMENT_SLOTS + 6;
    public static final int SMALL_CAPACITY = MaidInventory.EQUIPMENT_SLOTS + 12;
    public static final int MIDDLE_CAPACITY = MaidInventory.EQUIPMENT_SLOTS + 24;
    public static final int BIG_CAPACITY = MaidInventory.SIZE;
    public static final int CRAFTING_TABLE_CAPACITY = MaidInventory.EQUIPMENT_SLOTS + 18;
    public static final int FURNACE_CAPACITY = MaidInventory.EQUIPMENT_SLOTS + 18;
    public static final int TANK_CAPACITY = MaidInventory.EQUIPMENT_SLOTS + 18;

    private BackpackLevel() {}
}
