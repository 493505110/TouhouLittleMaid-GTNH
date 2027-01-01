package com.github.tartaricacid.touhoulittlemaid.compat.tconstruct;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

import cpw.mods.fml.common.Loader;

/** Optional TiC harvest tools, including mattocks, shovels, axes and picks. */
public final class TConstructHarvestCompat {

    private static final Class<?> HARVEST_TOOL = resolve();

    private TConstructHarvestCompat() {}

    private static Class<?> resolve() {
        if (!Loader.isModLoaded("TConstruct")) {
            return null;
        }
        try {
            return Class.forName("tconstruct.library.tools.HarvestTool");
        } catch (ClassNotFoundException | LinkageError exception) {
            TouhouLittleMaid.LOGGER.warn("TConstruct harvest compatibility is unavailable", exception);
            return null;
        }
    }

    public static boolean isTool(ItemStack stack) {
        return HARVEST_TOOL != null && stack != null && HARVEST_TOOL.isInstance(stack.getItem());
    }

    public static boolean canUse(ItemStack stack, Block block, int meta) {
        if (!isTool(stack) || stack.stackSize <= 0
            || !stack.hasTagCompound()
            || !stack.getTagCompound()
                .hasKey("InfiTool", 10)
            || stack.getTagCompound()
                .getCompoundTag("InfiTool")
                .getBoolean("Broken")) {
            return false;
        }
        Item item = stack.getItem();
        return item.canHarvestBlock(block, stack) && item.getDigSpeed(stack, block, meta) >= 1.0F;
    }

    /**
     * Call once after a successful direct harvest, with the original hand and block state.
     * Mining and logging tasks using player break hooks must not also call this method.
     */
    public static void afterHarvest(EntityMaid maid, ItemStack stack, Block block, int meta, int x, int y, int z) {
        if (maid.worldObj.isRemote || stack != maid.getHeldItem() || !canUse(stack, block, meta)) {
            return;
        }
        stack.getItem()
            .onBlockDestroyed(stack, maid.worldObj, block, x, y, z, maid);
        IguanaToolExperience.onHarvest(maid, stack, block, meta);
    }
}
