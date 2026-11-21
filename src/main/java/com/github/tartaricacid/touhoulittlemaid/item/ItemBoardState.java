package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code item/ItemBoardState.java}. Board-state items are
 * loot-chest collectibles; upstream draws the board in a tooltip image when
 * Shift is held. 1.7.10 has no tooltip image component, so the port shows the
 * description and author lines only.
 */
public class ItemBoardState extends Item {

    public static final String DATA_TAG = "BoardStateData";
    public static final String DESC_TAG = "BoardStateDesc";
    public static final String AUTHOR_TAG = "BoardStateAuthor";

    public ItemBoardState(String name) {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid." + name);
        setTextureName(TouhouLittleMaid.MOD_ID + ":" + name);
    }

    public static void setState(ItemStack stack, String data, String desc, String author) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        NBTTagCompound tag = stack.getTagCompound();
        tag.setString(DATA_TAG, data);
        tag.setString(DESC_TAG, desc);
        tag.setString(AUTHOR_TAG, author);
    }

    /** Returns {@code {data, desc, author}} or {@code null} when empty. */
    public static String[] getState(ItemStack stack) {
        if (stack == null || !stack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound tag = stack.getTagCompound();
        if (!tag.hasKey(DATA_TAG, 8)) {
            return null;
        }
        return new String[] { tag.getString(DATA_TAG), tag.getString(DESC_TAG), tag.getString(AUTHOR_TAG) };
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        String[] state = getState(stack);
        if (state == null) {
            list.add(
                EnumChatFormatting.GRAY
                    + StatCollector.translateToLocal("tooltips.touhou_little_maid.board_state.empty"));
            return;
        }
        if (!state[1].isEmpty()) {
            list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal(state[1]));
        }
        if (!state[2].isEmpty()) {
            list.add(
                EnumChatFormatting.GRAY + StatCollector
                    .translateToLocalFormatted("tooltips.touhou_little_maid.board_state.author", state[2]));
        }
        list.add(
            EnumChatFormatting.DARK_GRAY + ""
                + EnumChatFormatting.ITALIC
                + StatCollector.translateToLocal("board_state.touhou_little_maid.show_picture"));
    }
}
