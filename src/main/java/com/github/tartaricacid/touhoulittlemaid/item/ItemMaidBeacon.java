package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBeacon;

/**
 * PORT: upstream {@code ItemMaidBeacon}. The 1.20 item stores the beacon's
 * metadata; the port keeps the stored power in a top-level {@code StoragePower}
 * tag (the potion selection is not persisted).
 */
public class ItemMaidBeacon extends ItemBlock {

    private static final String STORAGE_POWER_TAG = TileEntityMaidBeacon.STORAGE_POWER_TAG;

    public ItemMaidBeacon(Block block) {
        super(block);
        setMaxStackSize(1);
    }

    public static void setStoragePower(ItemStack stack, float storagePower) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        stack.stackTagCompound.setFloat(STORAGE_POWER_TAG, storagePower);
    }

    public static float getStoragePower(ItemStack stack) {
        if (stack.stackTagCompound != null && stack.stackTagCompound.hasKey(STORAGE_POWER_TAG)) {
            return stack.stackTagCompound.getFloat(STORAGE_POWER_TAG);
        }
        return 0.0F;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            StatCollector.translateToLocalFormatted(
                "tooltips.touhou_little_maid.maid_beacon.desc",
                String.format("%.2f", getStoragePower(stack))));
    }
}
