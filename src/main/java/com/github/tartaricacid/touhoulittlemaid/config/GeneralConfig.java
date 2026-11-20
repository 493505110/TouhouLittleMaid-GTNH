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

    private GeneralConfig() {}

    public static void load(File file) {
        Configuration configuration = new Configuration(file);
        configuration.load();

        debugLog = configuration
            .getBoolean("debugLog", CATEGORY_GENERAL, false, "Enable verbose porting diagnostics");

        if (configuration.hasChanged()) {
            configuration.save();
        }
    }
}
