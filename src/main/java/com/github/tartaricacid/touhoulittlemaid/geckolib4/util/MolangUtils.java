package com.github.tartaricacid.touhoulittlemaid.geckolib4.util;

import net.minecraft.util.ResourceLocation;

import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;

public class MolangUtils {
    public static float normalizeTime(long timestamp) {
        return ((float) (timestamp + 6000L) / 24000) % 1;
    }

    public static ResourceLocation parseResourceLocation(IContext<?> context, String value) {
        try {
            return new ResourceLocation(value);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
