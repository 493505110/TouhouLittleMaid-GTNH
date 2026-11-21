package com.github.tartaricacid.touhoulittlemaid.entity.passive;

/**
 * PORT: upstream {@code entity/ai/brain/MaidSchedule}. 1.7.10 has no Brain
 * activities, so only the schedule mode itself is stored; tasks read it to
 * decide whether they may run at the current day time.
 */
public enum MaidSchedule {

    DAY,
    NIGHT,
    ALL;

    private static final MaidSchedule[] VALUES = values();

    public MaidSchedule next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public static MaidSchedule byOrdinal(int ordinal) {
        int index = ordinal % VALUES.length;
        return VALUES[index < 0 ? index + VALUES.length : index];
    }
}
