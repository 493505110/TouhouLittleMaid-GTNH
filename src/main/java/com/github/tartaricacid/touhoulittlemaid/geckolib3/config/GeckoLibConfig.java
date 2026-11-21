package com.github.tartaricacid.touhoulittlemaid.geckolib3.config;

/**
 * Replaces the example mod's {@code ConfigHandler} that the vendored Geckolib
 * fork referenced. Only the debug switch is used by the runtime.
 */
public final class GeckoLibConfig {

    public static boolean debugPrintStacktraces = false;

    private GeckoLibConfig() {}
}
