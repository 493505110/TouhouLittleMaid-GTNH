package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import com.github.tartaricacid.touhoulittlemaid.block.BlockMaidBed;
import com.github.tartaricacid.touhoulittlemaid.tileentity.TileEntityMaidBed;

/**
 * PORT: upstream {@code ItemMaidBed}. Upstream stores {@code DyeColor}; the
 * port stores wool color metadata (matching upstream color IDs) in the {@code BedColor} tag.
 */
public class ItemMaidBed extends ItemMultiBlock {

    private static final String COLOR_TAG = "BedColor";
    private static final String[] COLOR_NAMES = { "white", "", "", "", "yellow", "", "pink", "", "", "", "purple",
        "blue", "", "green", "", "black" };

    public ItemMaidBed(Block block) {
        super(block);
        setMaxStackSize(1);
    }

    @Override
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        // Mirror ItemBlock's target adjustment. Block#canPlaceBlockAt has no player yaw.
        Block clicked = world.getBlock(x, y, z);
        boolean thinSnow = clicked == Blocks.snow_layer && (world.getBlockMetadata(x, y, z) & 7) == 0;
        boolean offset = !thinSnow && clicked != Blocks.vine
            && clicked != Blocks.tallgrass
            && clicked != Blocks.deadbush
            && !clicked.isReplaceable(world, x, y, z);
        ForgeDirection face = offset ? ForgeDirection.getOrientation(side) : ForgeDirection.UNKNOWN;
        return BlockMaidBed.hasRoomForHead(world, x + face.offsetX, y + face.offsetY, z + face.offsetZ, player)
            && super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ, int metadata) {
        return BlockMaidBed.hasRoomForHead(world, x, y, z, player)
            && super.placeBlockAt(stack, player, world, x, y, z, side, hitX, hitY, hitZ, metadata);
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
            EnumChatFormatting.GRAY + StatCollector.translateToLocalFormatted(
                "item.color",
                StatCollector.translateToLocal("color.touhou_little_maid." + name)));
    }
}
