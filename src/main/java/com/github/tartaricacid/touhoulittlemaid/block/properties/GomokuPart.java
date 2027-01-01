package com.github.tartaricacid.touhoulittlemaid.block.properties;

/**
 * PORT: upstream {@code block/properties/GomokuPart}. 1.7.10 has no
 * {@code StringRepresentable}; the ordinal is stored in block metadata.
 */
public enum GomokuPart {

    LEFT_UP("left_up", -1, -1),
    UP("up", 0, -1),
    RIGHT_UP("right_up", 1, -1),
    LEFT_CENTER("left_center", -1, 0),
    CENTER("center", 0, 0),
    RIGHT_CENTER("right_center", 1, 0),
    LEFT_DOWN("left_down", -1, 1),
    DOWN("down", 0, 1),
    RIGHT_DOWN("right_down", 1, 1);

    private static final GomokuPart[] VALUES = values();

    private final String name;
    private final int posX;
    private final int posY;

    GomokuPart(String name, int posX, int posY) {
        this.name = name;
        this.posX = posX;
        this.posY = posY;
    }

    public static GomokuPart byOrdinal(int ordinal) {
        int index = ordinal % VALUES.length;
        return VALUES[index < 0 ? index + VALUES.length : index];
    }

    public static GomokuPart getPartByPos(int x, int y) {
        for (GomokuPart part : VALUES) {
            if (part.posX == x && part.posY == y) {
                return part;
            }
        }
        return null;
    }

    public int getPosX() {
        return this.posX;
    }

    public int getPosY() {
        return this.posY;
    }

    public String getName() {
        return this.name;
    }

    public boolean isCenter() {
        return this == CENTER;
    }
}
