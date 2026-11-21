package com.github.tartaricacid.touhoulittlemaid.entity.passive;

/**
 * PORT: upstream {@code entity/passive/PickType}. Upstream has an XP pickup
 * mode as well; 1.7.10 keeps the same three states so the maid config page
 * matches upstream even before XP pickup is wired into the AI.
 */
public enum PickType {

    ONLY_ITEM(true, false),
    ONLY_XP(false, true),
    ALL(true, true);

    private static final PickType[] VALUES = values();

    private final boolean pickItem;
    private final boolean pickXp;

    PickType(boolean pickItem, boolean pickXp) {
        this.pickItem = pickItem;
        this.pickXp = pickXp;
    }

    public boolean canPickItem() {
        return this.pickItem;
    }

    public boolean canPickXp() {
        return this.pickXp;
    }

    public PickType next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public PickType previous() {
        int index = ordinal() - 1;
        return VALUES[index < 0 ? index + VALUES.length : index];
    }

    public static PickType byOrdinal(int ordinal) {
        int index = ordinal % VALUES.length;
        return VALUES[index < 0 ? index + VALUES.length : index];
    }

    public static String getTransKey(PickType type) {
        switch (type) {
            case ONLY_ITEM:
                return "gui.touhou_little_maid.maid_config.value.item";
            case ONLY_XP:
                return "gui.touhou_little_maid.maid_config.value.xp";
            default:
                return "gui.touhou_little_maid.maid_config.value.all";
        }
    }
}
