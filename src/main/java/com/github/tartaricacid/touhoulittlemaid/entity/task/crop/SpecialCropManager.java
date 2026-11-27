package com.github.tartaricacid.touhoulittlemaid.entity.task.crop;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;

import com.github.tartaricacid.touhoulittlemaid.api.task.ISpecialCropHandler;

/** Registry for normal-farm seed and crop overrides. */
public final class SpecialCropManager {

    public static final SpecialCropManager INSTANCE = new SpecialCropManager();

    private static final Map<Item, ISpecialCropHandler> ITEM_SEED_HANDLERS = new HashMap<>();
    private static final Map<Block, ISpecialCropHandler> BLOCK_CROP_HANDLERS = new HashMap<>();
    private static boolean initialized;

    private SpecialCropManager() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        NetherWartCropHandler handler = new NetherWartCropHandler();
        ITEM_SEED_HANDLERS.putIfAbsent(Items.nether_wart, handler);
        BLOCK_CROP_HANDLERS.putIfAbsent(Blocks.nether_wart, handler);
        initialized = true;
    }

    public static synchronized void add(Item seed, Block crop, ISpecialCropHandler handler) {
        addSeed(seed, handler);
        addCrop(crop, handler);
    }

    public static synchronized void addSeed(Item seed, ISpecialCropHandler handler) {
        ITEM_SEED_HANDLERS.put(Objects.requireNonNull(seed, "seed"), Objects.requireNonNull(handler, "handler"));
    }

    public static synchronized void addCrop(Block crop, ISpecialCropHandler handler) {
        BLOCK_CROP_HANDLERS.put(Objects.requireNonNull(crop, "crop"), Objects.requireNonNull(handler, "handler"));
    }

    public static synchronized ISpecialCropHandler getItemSeedHandler(Item seed) {
        return ITEM_SEED_HANDLERS.get(seed);
    }

    public static synchronized ISpecialCropHandler getBlockCropHandler(Block crop) {
        return BLOCK_CROP_HANDLERS.get(crop);
    }
}
