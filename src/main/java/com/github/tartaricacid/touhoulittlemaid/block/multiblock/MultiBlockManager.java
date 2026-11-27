package com.github.tartaricacid.touhoulittlemaid.block.multiblock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import com.github.tartaricacid.touhoulittlemaid.api.block.IMultiBlock;

/**
 * PORT: upstream {@code block/multiblock/MultiBlockManager.java}. Extensions
 * register their 1.7.10 {@link IMultiBlock} implementations through
 * {@link #register(IMultiBlock)}.
 */
public final class MultiBlockManager {

    public static final MultiBlockManager INSTANCE = new MultiBlockManager();

    private static final List<IMultiBlock> MULTI_BLOCK_LIST = new ArrayList<>();

    private MultiBlockManager() {}

    public void add(IMultiBlock multiBlock) {
        register(multiBlock);
    }

    public static synchronized void init() {
        if (MULTI_BLOCK_LIST.isEmpty()) {
            MULTI_BLOCK_LIST.add(new MultiBlockAltar());
        }
    }

    public static synchronized void register(IMultiBlock multiBlock) {
        Objects.requireNonNull(multiBlock, "multiBlock");
        init();
        MULTI_BLOCK_LIST.add(multiBlock);
    }

    public static synchronized List<IMultiBlock> getMultiBlockList() {
        init();
        return Collections.unmodifiableList(new ArrayList<>(MULTI_BLOCK_LIST));
    }
}
