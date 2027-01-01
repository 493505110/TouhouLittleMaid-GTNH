package com.github.tartaricacid.touhoulittlemaid.compat.nei;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.item.ItemStack;
import net.minecraft.util.StatCollector;

import com.github.tartaricacid.touhoulittlemaid.crafting.AltarIngredient;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;
import com.github.tartaricacid.touhoulittlemaid.item.ItemEntityPlaceholder;
import com.github.tartaricacid.touhoulittlemaid.item.ModItems;

import codechicken.nei.PositionedStack;
import codechicken.nei.recipe.TemplateRecipeHandler;

// PORT: upstream AltarRecipeCategory (JEI) -- GTNH NEI recipe/usage handlers.
public class AltarRecipeHandler extends TemplateRecipeHandler {

    public static final String ID = "tlm_altar";

    @Override
    public String getRecipeName() {
        return StatCollector.translateToLocal("gui.touhou_little_maid.altar.recipes");
    }

    @Override
    public String getGuiTexture() {
        return "minecraft:textures/gui/container/crafting_table.png";
    }

    @Override
    public int recipiesPerPage() {
        return 2;
    }

    @Override
    public String getOverlayIdentifier() {
        return ID;
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (ID.equals(outputId)) {
            String filter = results.length > 0 && results[0] instanceof String ? (String) results[0] : "";
            for (AltarRecipe recipe : AltarRecipes.getRecipes()) {
                if (filter.isEmpty() || filter.equals(recipe.getId())) {
                    arecipes.add(new CachedAltar(recipe));
                }
            }
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        for (AltarRecipe recipe : AltarRecipes.getRecipes()) {
            ItemStack output = recipe.getDisplayOutput();
            if (result.getItem() != output.getItem()) {
                continue;
            }
            if (result.getItem() == ModItems.ENTITY_PLACEHOLDER) {
                if (recipe.getId()
                    .equals(ItemEntityPlaceholder.getRecipeId(result))) {
                    arecipes.add(new CachedAltar(recipe));
                }
            } else if (result.getItemDamage() == output.getItemDamage()) {
                arecipes.add(new CachedAltar(recipe));
            }
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        for (AltarRecipe recipe : AltarRecipes.getRecipes()) {
            for (AltarIngredient input : recipe.getIngredients()) {
                if (input.matches(ingredient)) {
                    arecipes.add(new CachedAltar(recipe));
                    break;
                }
            }
        }
    }

    @Override
    public void drawBackground(int recipeIndex) {
        Gui.drawRect(0, 0, 166, 74, 0xFFE0D7C4);
        for (int i = 0; i < 6; i++) {
            int x = 8 + i % 3 * 20;
            int y = 7 + i / 3 * 20;
            Gui.drawRect(x - 1, y - 1, x + 17, y + 17, 0xFF77746C);
        }
        Gui.drawRect(127, 16, 145, 34, 0xFF77746C);
    }

    @Override
    public void drawExtras(int recipeIndex) {
        CachedAltar recipe = (CachedAltar) arecipes.get(recipeIndex);
        Minecraft.getMinecraft().fontRenderer.drawString("->", 91, 23, 0x333333);
        Minecraft.getMinecraft().fontRenderer
            .drawString(String.format(java.util.Locale.ROOT, "%.2f P", recipe.recipe.getPowerCost()), 8, 54, 0x333333);
    }

    public class CachedAltar extends CachedRecipe {

        private final AltarRecipe recipe;
        private final List<PositionedStack> ingredients = new ArrayList<>();
        private final PositionedStack result;

        CachedAltar(AltarRecipe recipe) {
            this.recipe = recipe;
            int i = 0;
            for (AltarIngredient ingredient : recipe.getIngredients()) {
                ingredients.add(new PositionedStack(ingredient.getDisplayStacks(), 8 + i % 3 * 20, 7 + i / 3 * 20));
                i++;
            }
            result = new PositionedStack(recipe.getDisplayOutput(), 128, 17);
        }

        @Override
        public PositionedStack getResult() {
            return result;
        }

        @Override
        public List<PositionedStack> getIngredients() {
            return getCycledIngredients(cycleticks / 20, ingredients);
        }
    }
}
