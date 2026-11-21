package net.minecraft.core;

/** 1.7.10 stand-in for the 1.20 Direction enum (model geometry only). */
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
