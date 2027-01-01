package com.github.tartaricacid.touhoulittlemaid.api.block;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.block.ModBlocks;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;

/** PORT: upstream api/block/IMaidEdibleBlock using 1.7.10 block metadata. */
public interface IMaidEdibleBlock {

    static boolean belowIsSnackStand(EntityMaid maid, int x, int y, int z) {
        return maid.worldObj.getBlock(x, y - 1, z) == ModBlocks.SNACK_CABINET;
    }

    boolean shouldMoveTo(EntityMaid maid, int x, int y, int z, Block block, int metadata);

    int getFavorabilityPoints(EntityMaid maid, int x, int y, int z, Block block, int metadata);

    boolean consume(EntityMaid maid, int x, int y, int z, Block block, int metadata);

    default boolean canPlaceAsFood(EntityMaid maid, ItemStack stack, int slotIndex) {
        return false;
    }

    default boolean shouldPlaceTo(EntityMaid maid, int x, int y, int z, ItemStack stack) {
        World world = maid.worldObj;
        return !(x == MathHelper.floor_double(maid.posX) && y == MathHelper.floor_double(maid.posY)
            && z == MathHelper.floor_double(maid.posZ)) && world.getBlock(x, y, z)
                .isReplaceable(world, x, y, z)
            && belowIsSnackStand(maid, x, y, z);
    }

    default boolean placeAsFood(EntityMaid maid, int x, int y, int z, ItemStack stack, int slotIndex) {
        if (maid.worldObj.isRemote || slotIndex < 0
            || slotIndex >= maid.getAvailableBackpackIndex()
            || slotIndex >= MaidInventory.HEAD && slotIndex < MaidInventory.EQUIPMENT_SLOTS) {
            return false;
        }
        MaidInventory inventory = maid.getMaidInventory();
        ItemStack current = inventory.getStackInSlot(slotIndex);
        if (current == null || current.stackSize <= 0) {
            return false;
        }
        // PORT: upstream extracts from the actual slot before placement and does not refund failure.
        ItemStack extracted = inventory.decrStackSize(slotIndex, 1);
        return extracted != null && extracted.stackSize > 0 && maid.placeItemBlock(x, y, z, extracted);
    }
}
