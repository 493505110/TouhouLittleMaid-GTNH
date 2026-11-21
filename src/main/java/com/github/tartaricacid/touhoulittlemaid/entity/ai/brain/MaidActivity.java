package com.github.tartaricacid.touhoulittlemaid.entity.ai.brain;

/**
 * PORT: subset of 1.20 {@code net.minecraft.world.entity.schedule.Activity}.
 *
 * <p>
 * The 1.7.10 brain only switches between the activities that have behaviours
 * behind them today (WORK / IDLE / REST / PANIC). CORE is always on and is
 * represented by the entity's permanent {@code EntityAIBase} entries; the
 * RIDE_* values exist so {@link MaidSchedule} can name them once riding lands,
 * but {@link MaidBrain} never activates them yet.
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
    RIDE_REST
}
