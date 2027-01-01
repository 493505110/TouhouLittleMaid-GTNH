package com.github.tartaricacid.touhoulittlemaid.item;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IIcon;
import net.minecraft.util.StatCollector;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

/**
 * PORT: upstream {@code item/ItemEntityPlaceholder.java}. Upstream exposes one
 * placeholder per non-item altar recipe in the creative menu and spawns the
 * recipe output on a block's top face. Air right-clicks additionally open
 * the recipe in NEI, replacing upstream's JEI integration.
 */
public class ItemEntityPlaceholder extends Item {

    private static final String RECIPE_ID_TAG = "RecipeId";

    private final Map<String, IIcon> recipeIcons = new HashMap<>();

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

    public static String getRecipeNameTranslationKey(String id) {
        RecipeName name = RecipeName.parse(id);
        return name == null ? null : "jei." + name.namespace + ".altar_craft." + name.basename + ".result";
    }

    public static String getRecipeIconName(String id) {
        RecipeName name = RecipeName.parse(id);
        return name == null ? null : name.namespace + ":" + name.basename;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void registerIcons(IIconRegister iconRegister) {
        super.registerIcons(iconRegister);
        this.recipeIcons.clear();
        for (AltarRecipe recipe : AltarRecipes.getRecipes()) {
            if (!recipe.isItemCraft()) {
                String iconName = getRecipeIconName(recipe.getId());
                if (iconName != null) {
                    this.recipeIcons.put(recipe.getId(), iconRegister.registerIcon(iconName));
                }
            }
        }
    }

    @Override
    @SideOnly(Side.CLIENT)
    public IIcon getIcon(ItemStack stack, int pass) {
        IIcon icon = this.recipeIcons.get(getRecipeId(stack));
        return icon == null ? super.getIcon(stack, pass) : icon;
    }

    public IIcon getFallbackIcon() {
        return this.itemIcon;
    }

    @Override
    public String getItemStackDisplayName(ItemStack stack) {
        String key = getRecipeNameTranslationKey(getRecipeId(stack));
        return key == null ? super.getItemStackDisplayName(stack) : StatCollector.translateToLocal(key);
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

    private record RecipeName(String namespace, String basename) {

        private static RecipeName parse(String id) {
            if (id == null || id.isEmpty()) {
                return null;
            }
            String namespace = TouhouLittleMaid.MOD_ID;
            String path = id;
            int separator = id.indexOf(':');
            if (separator >= 0) {
                if (separator == 0 || separator == id.length() - 1 || id.indexOf(':', separator + 1) >= 0) {
                    return null;
                }
                namespace = id.substring(0, separator);
                path = id.substring(separator + 1);
            }
            int slash = path.lastIndexOf('/');
            String basename = path.substring(slash + 1);
            if (basename.isEmpty()) {
                return null;
            }
            return new RecipeName(namespace.toLowerCase(Locale.US), basename.toLowerCase(Locale.US));
        }
    }
}
