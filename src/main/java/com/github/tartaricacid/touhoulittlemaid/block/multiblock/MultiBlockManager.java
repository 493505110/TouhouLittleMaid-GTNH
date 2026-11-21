package com.github.tartaricacid.touhoulittlemaid.block.multiblock;

import java.util.ArrayList;
import java.util.List;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMultiBlock;

/**
 * PORT: upstream {@code block/multiblock/MultiBlockManager.java}. The upstream
 * extension hook ({@code ILittleMaid#addMultiBlock}) is not ported, so the
 * built-in altar is the only registered structure for now.
 */
public final class MultiBlockManager {

    private static final List<IMultiBlock> MULTI_BLOCK_LIST = new ArrayList<>();

    private MultiBlockManager() {}

    public static void init() {
        if (MULTI_BLOCK_LIST.isEmpty()) {
            MULTI_BLOCK_LIST.add(new MultiBlockAltar());
        }
    }

    public static List<IMultiBlock> getMultiBlockList() {
        return MULTI_BLOCK_LIST;
    }
}
