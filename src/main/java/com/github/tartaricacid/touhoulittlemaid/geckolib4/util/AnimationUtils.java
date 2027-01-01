package com.github.tartaricacid.touhoulittlemaid.geckolib4.util;

/** Time conversion helpers used by the animation loader. */
public class AnimationUtils {
    public static double convertTicksToSeconds(double ticks) {
        return ticks / 20;
    }

    public static double convertSecondsToTicks(double seconds) {
        return seconds * 20;
    }
}
