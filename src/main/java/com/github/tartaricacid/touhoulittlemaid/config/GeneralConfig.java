package com.github.tartaricacid.touhoulittlemaid.config;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

/**
 * Early configuration surface. More options are added as ported systems come
 * online; keeping a single loader avoids scattering file I/O across the mod.
 */
public final class GeneralConfig {

    private static final String CATEGORY_GENERAL = "general";

    /** Enables verbose logging for porting diagnostics. */
    public static boolean debugLog = false;

    /**
     * Global multiplier for maid voice frequency, in percent. Upstream
     * {@code MaidConfig.GLOBAL_MAID_SOUND_FREQUENCY}; the per-maid value is
     * multiplied by this on the server before a voice is broadcast.
     */
    public static int globalMaidSoundFrequency = 100;

    private GeneralConfig() {}

    public static void load(File file) {
        Configuration configuration = new Configuration(file);
        configuration.load();

        debugLog = configuration.getBoolean("debugLog", CATEGORY_GENERAL, false, "Enable verbose porting diagnostics");
        globalMaidSoundFrequency = configuration.getInt(
            "globalMaidSoundFrequency",
            CATEGORY_GENERAL,
            100,
            0,
            100,
            "Global maid voice frequency in percent (multiplied with each maid's own setting)");

        if (configuration.hasChanged()) {
            configuration.save();
        }
    }
}
