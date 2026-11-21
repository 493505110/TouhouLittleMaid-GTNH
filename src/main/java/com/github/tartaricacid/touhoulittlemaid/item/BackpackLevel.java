package com.github.tartaricacid.touhoulittlemaid.item;

/**
 * PORT: upstream {@code item/BackpackLevel}. {@code BIG_CAPACITY} is 33 here
 * because the 1.7.10 maid inventory has six equipment slots plus 27 backpack
 * slots, while upstream uses 36 total.
 */
public final class BackpackLevel {

    public static final int EMPTY_CAPACITY = 6;
    public static final int SMALL_CAPACITY = 12;
    public static final int MIDDLE_CAPACITY = 24;
    public static final int BIG_CAPACITY = 33;
    public static final int CRAFTING_TABLE_CAPACITY = 18;
    public static final int FURNACE_CAPACITY = 18;
    public static final int TANK_CAPACITY = 18;

    private BackpackLevel() {}
}
