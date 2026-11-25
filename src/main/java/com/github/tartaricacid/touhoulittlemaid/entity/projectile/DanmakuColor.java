package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import java.util.Random;

// PORT: upstream entity/projectile/DanmakuColor — enum order matches the texture columns.
public enum DanmakuColor {

    RED,
    ORANGE,
    YELLOW,
    LIME,
    LIGHT_GREEN,
    GREEN,
    CYAN,
    LIGHT_BLUE,
    BLUE,
    PURPLE,
    MAGENTA,
    PINK,
    GRAY;

    private static final DanmakuColor[] VALUES = values();

    public static DanmakuColor getColor(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : RED;
    }

    public static DanmakuColor random(Random random) {
        return VALUES[random.nextInt(VALUES.length)];
    }
}
