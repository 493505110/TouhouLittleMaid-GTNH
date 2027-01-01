package com.github.tartaricacid.touhoulittlemaid.entity.passive;

import com.github.tartaricacid.touhoulittlemaid.entity.ai.brain.MaidActivity;

/**
 * PORT: upstream {@code entity/ai/brain/MaidSchedule}. 1.7.10 has no Brain
 * activities, so only the schedule mode itself is stored; {@link
 * #getActivityAt(long)} mirrors upstream's {@code ScheduleBuilder} tables and
 * {@code MaidBrain} turns the result into task enable/disable.
 */
public enum MaidSchedule {

    DAY,
    NIGHT,
    ALL;

    private static final MaidSchedule[] VALUES = values();
    private static final long DAY_LENGTH = 24000L;

    public MaidSchedule next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public static MaidSchedule byOrdinal(int ordinal) {
        int index = ordinal % VALUES.length;
        return VALUES[index < 0 ? index + VALUES.length : index];
    }

    /**
     * PORT: upstream {@code InitEntities.MAID_*_SHIFT_SCHEDULES}.
     * <ul>
     * <li>DAY: 06:00–18:00 work, 18:00–22:00 idle, 22:00–06:00 rest.</li>
     * <li>NIGHT: 18:00–06:00 work, 06:00–14:00 rest, 14:00–18:00 idle.</li>
     * <li>ALL: work around the clock.</li>
     * </ul>
     */
    public MaidActivity getActivityAt(long dayTime) {
        int time = (int) Math.floorMod(dayTime, DAY_LENGTH);
        switch (this) {
            case NIGHT:
                if (time < 8000) {
                    return MaidActivity.REST;
                }
                if (time < 12000) {
                    return MaidActivity.IDLE;
                }
                return MaidActivity.WORK;
            case ALL:
                return MaidActivity.WORK;
            case DAY:
            default:
                if (time < 12000) {
                    return MaidActivity.WORK;
                }
                if (time < 16000) {
                    return MaidActivity.IDLE;
                }
                return MaidActivity.REST;
        }
    }
}
