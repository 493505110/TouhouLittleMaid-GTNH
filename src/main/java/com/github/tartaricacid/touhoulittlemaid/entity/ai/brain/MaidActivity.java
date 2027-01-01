package com.github.tartaricacid.touhoulittlemaid.entity.ai.brain;

/**
 * PORT: subset of 1.20 {@code net.minecraft.world.entity.schedule.Activity}.
 *
 * <p>
 * CORE is always on and is represented by the entity's permanent
 * {@code EntityAIBase} entries.
 * </p>
 */
public enum MaidActivity {

    CORE,
    IDLE,
    WORK,
    REST,
    PANIC,
    RIDE_IDLE,
    RIDE_WORK,
    RIDE_REST;

    MaidActivity rideVariant() {
        return switch (this) {
            case IDLE -> RIDE_IDLE;
            case WORK -> RIDE_WORK;
            case REST -> RIDE_REST;
            default -> this;
        };
    }

    MaidActivity unmountedVariant() {
        return switch (this) {
            case RIDE_IDLE -> IDLE;
            case RIDE_WORK -> WORK;
            case RIDE_REST -> REST;
            default -> this;
        };
    }
}
