package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;

/**
 * PORT: upstream {@code item/ItemEntityPlaceholder.java}. Upstream exposes one
 * placeholder per non-item altar recipe in the creative menu and spawns the
 * recipe output on use. The 1.7.10 port has no altar recipe registry yet, so
 * the item is registered but only explains that.
 */
public class ItemEntityPlaceholder extends Item {

    private static final String RECIPE_ID_TAG = "RecipeId";

    public ItemEntityPlaceholder() {
        setMaxStackSize(1);
        setCreativeTab(ModItems.TAB);
        setUnlocalizedName("touhou_little_maid.entity_placeholder");
        setTextureName(TouhouLittleMaid.MOD_ID + ":entity_placeholder");
    }

    public static void setRecipeId(ItemStack stack, String id) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
        }
        stack.getTagCompound()
            .setString(RECIPE_ID_TAG, id);
    }

    public static String getRecipeId(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            return null;
        }
        String id = stack.getTagCompound()
            .getString(RECIPE_ID_TAG);
        return id.isEmpty() ? null : id;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        if (!world.isRemote) {
            player
                .addChatMessage(new ChatComponentTranslation("message.touhou_little_maid.entity_placeholder.no_altar"));
        }
        return stack;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void addInformation(ItemStack stack, EntityPlayer player, List list, boolean advanced) {
        list.add(
            EnumChatFormatting.GRAY
                + StatCollector.translateToLocal("tooltips.touhou_little_maid.entity_placeholder.desc"));
    }
}
