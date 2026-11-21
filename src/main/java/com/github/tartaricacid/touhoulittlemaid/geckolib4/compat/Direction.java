package com.github.tartaricacid.touhoulittlemaid.geckolib4.compat;

/**
 * PORT: 1.7.10 stand-in for the 1.20 {@code Direction} enum (model geometry
 * only). Kept out of the {@code net.minecraft.*} namespace: on 1.7.10 FML/RFB
 * treats any {@code net/minecraft/**} class in a mod jar as a Minecraft class
 * provider, which breaks loading of the real classes (e.g. BlockContainer).
 */
public enum Direction {

    DOWN,
    UP,
    NORTH,
    SOUTH,
    WEST,
    EAST;

    public Direction getOpposite() {
        return values()[ordinal() ^ 1];
    }

    public int get3DDataValue() {
        return ordinal();
    }

    public org.joml.Vector3f step() {
        switch (this) {
            case DOWN:
                return new org.joml.Vector3f(0, -1, 0);
            case UP:
                return new org.joml.Vector3f(0, 1, 0);
            case NORTH:
                return new org.joml.Vector3f(0, 0, -1);
            case SOUTH:
                return new org.joml.Vector3f(0, 0, 1);
            case WEST:
                return new org.joml.Vector3f(-1, 0, 0);
            default:
                return new org.joml.Vector3f(1, 0, 0);
        }
    }

    public Axis getAxis() {
        return Axis.values()[ordinal() / 2];
    }

    public enum Axis {
        X,
        Y,
        Z
    }
}
