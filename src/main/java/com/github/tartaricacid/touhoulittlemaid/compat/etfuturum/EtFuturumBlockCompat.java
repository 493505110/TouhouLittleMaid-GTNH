package com.github.tartaricacid.touhoulittlemaid.compat.etfuturum;

import net.minecraft.block.Block;

/** Optional block checks for Et Futurum integrations. */
public final class EtFuturumBlockCompat {

    private EtFuturumBlockCompat() {}

    public static boolean isFrostedIce(Block block) {
        return "etfuturum:frosted_ice".equals(Block.blockRegistry.getNameForObject(block));
    }
}
