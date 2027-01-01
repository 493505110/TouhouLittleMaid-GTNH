package com.github.tartaricacid.touhoulittlemaid.compat.nei;

import codechicken.nei.recipe.GuiCraftingRecipe;

public final class NEIAltarAccess {

    private NEIAltarAccess() {}

    public static void open(String id) {
        GuiCraftingRecipe.openRecipeGui(AltarRecipeHandler.ID, id);
    }
}
