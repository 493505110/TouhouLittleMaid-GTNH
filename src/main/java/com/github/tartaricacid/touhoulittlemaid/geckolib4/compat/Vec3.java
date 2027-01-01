package com.github.tartaricacid.touhoulittlemaid.geckolib4.compat;

/**
 * PORT: 1.7.10 stand-in for the 1.20 {@code Vec3} used by the geometry parser.
 * Kept out of {@code net.minecraft.*}; see {@link Direction}.
 */
public class Vec3 {

    public final double x;
    public final double y;
    public final double z;

    public Vec3(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public org.joml.Vector3f toVector3f() {
        return new org.joml.Vector3f((float) x, (float) y, (float) z);
    }

    public Vec3 add(Vec3 other) {
        return new Vec3(x + other.x, y + other.y, z + other.z);
    }

    public Vec3 subtract(Vec3 other) {
        return new Vec3(x - other.x, y - other.y, z - other.z);
    }

    public Vec3 multiply(double fx, double fy, double fz) {
        return new Vec3(x * fx, y * fy, z * fz);
    }

    public double length() {
        return Math.sqrt(x * x + y * y + z * z);
    }

    public Vec3 normalize() {
        double len = length();
        return len < 1.0E-4D ? new Vec3(0, 0, 0) : new Vec3(x / len, y / len, z / len);
    }

    public double distanceTo(Vec3 other) {
        return Math.sqrt(distanceToSqr(other));
    }

    public double distanceToSqr(Vec3 other) {
        double dx = x - other.x;
        double dy = y - other.y;
        double dz = z - other.z;
        return dx * dx + dy * dy + dz * dz;
    }
}
