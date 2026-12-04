package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;

/**
 * PORT: upstream {@code ItemMaidBed}. Upstream stores {@code DyeColor}; the
 * port stores wool color metadata (matching upstream color IDs) in the {@code BedColor} tag.
 */
public class ItemMaidBed extends ItemBlock {

    private static final String COLOR_TAG = "BedColor";
    private static final String[] COLOR_NAMES = { "white", "", "", "", "yellow", "", "pink", "", "", "", "purple",
        "blue", "", "green", "", "black" };

    public ItemMaidBed(Block block) {
        super(block);
        setMaxStackSize(1);
    }

    public static void setColor(ItemStack stack, int color) {
        if (stack.stackTagCompound == null) {
            stack.stackTagCompound = new NBTTagCompound();
        }
        stack.stackTagCompound.setInteger(COLOR_TAG, color & 15);
    }

    public static int getColor(ItemStack stack) {
        if (stack.stackTagCompound != null && stack.stackTagCompound.hasKey(COLOR_TAG)) {
            return stack.stackTagCompound.getInteger(COLOR_TAG) & 15;
        }
        return TileEntityMaidBed.DEFAULT_COLOR;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        String name = COLOR_NAMES[getColor(stack)];
        list.add(
            StatCollector.translateToLocalFormatted(
                "item.color",
                StatCollector.translateToLocal("color.touhou_little_maid." + name)));
    }
}
