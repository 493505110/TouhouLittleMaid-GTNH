package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;

/**
 * PORT: upstream {@code item/ItemEntityPlaceholder.java}. Upstream exposes one
 * placeholder per non-item altar recipe in the creative menu and spawns the
 * recipe output on a block's top face. Air right-clicks additionally open
 * the recipe in NEI, replacing upstream's JEI integration.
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
    public boolean onItemUse(ItemStack stack, EntityPlayer player, World world, int x, int y, int z, int side,
        float hitX, float hitY, float hitZ) {
        if (stack.stackSize <= 0 || side != 1
            || !player.canPlayerEdit(x, y, z, side, stack)
            || !player.canPlayerEdit(x, y + 1, z, side, stack)) {
            return false;
        }
        String id = getRecipeId(stack);
        if (id == null) {
            return false;
        }
        for (AltarRecipe recipe : AltarRecipes.getRecipes()) {
            if (id.equals(recipe.getId()) && !recipe.isItemCraft()) {
                if (world.isRemote) {
                    return true;
                }
                // No altar inventory: upstream skips copying ingredients for placeholder outputs.
                if (!recipe.spawnOutput(world, x + 0.5D, y + 1.0D, z + 0.5D, null)) {
                    return false;
                }
                // The native player manager restores creative stacks after this callback.
                --stack.stackSize;
                return true;
            }
        }
        return false;
    }

    @Override
    public ItemStack onItemRightClick(ItemStack stack, World world, EntityPlayer player) {
        String id = getRecipeId(stack);
        if (world.isRemote && id != null) {
            TouhouLittleMaid.PROXY.showAltarRecipe(id);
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
