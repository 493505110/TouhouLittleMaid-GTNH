package com.github.tartaricacid.touhoulittlemaid.entity.ai.edible;

import java.util.ArrayList;
import java.util.List;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMaidEdibleBlock;

/** Registry for built-in and addon-provided edible blocks. */
public final class MaidEdibleBlockManager {

    public static final MaidEdibleBlockManager INSTANCE = new MaidEdibleBlockManager();

    private static final List<IMaidEdibleBlock> EDIBLE_BLOCKS = new ArrayList<>();
    private static boolean cakeRegistered;

    private MaidEdibleBlockManager() {}

    public void add(IMaidEdibleBlock edibleBlock) {
        register(edibleBlock);
    }

    public static synchronized void init() {
        if (!cakeRegistered) {
            EDIBLE_BLOCKS.add(new CakeEdible());
            cakeRegistered = true;
        }
    }

    public static synchronized void register(IMaidEdibleBlock edibleBlock) {
        if (edibleBlock == null) {
            throw new NullPointerException("edibleBlock");
        }
        EDIBLE_BLOCKS.add(edibleBlock);
    }

    public static synchronized List<IMaidEdibleBlock> getEdibleBlocks() {
        return List.copyOf(EDIBLE_BLOCKS);
    }
}
