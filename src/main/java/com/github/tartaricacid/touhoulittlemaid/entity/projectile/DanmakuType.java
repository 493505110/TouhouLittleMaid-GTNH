package com.github.tartaricacid.touhoulittlemaid.entity.projectile;

import java.util.Random;

// PORT: upstream entity/projectile/DanmakuType — enum order matches the texture rows.
public enum DanmakuType {

    PELLET(0.6D),
    BALL(0.5D),
    ORBS(0.3D),
    BIG_BALL(0.5D);

    private static final DanmakuType[] VALUES = values();
    private final double size;

    DanmakuType(double size) {
        this.size = size;
    }

    public double getSize() {
        return size;
    }

    public static DanmakuType getType(int index) {
        return index >= 0 && index < VALUES.length ? VALUES[index] : PELLET;
    }

    public static DanmakuType random(Random random) {
        return VALUES[random.nextInt(VALUES.length)];
    }
}
