package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

/** Named recipe adapters for the unnamed 1.7.10 recipe registries and mod machines. */
public final class BookRecipeRegistry {

    private static final Map<String, Recipe> RECIPES = new ConcurrentHashMap<>();

    private BookRecipeRegistry() {}

    public static void register(ResourceLocation id, Recipe recipe) {
        RECIPES.put(id.toString(), java.util.Objects.requireNonNull(recipe));
    }

    public static void registerCrafting(ResourceLocation id, IRecipe recipe) {
        register(id, crafting(recipe));
    }

    /** Read-only lookup; returned display data are detached from the live crafting recipe. */
    public static Recipe find(String id, String type) {
        Recipe registered = RECIPES.get(id);
        if (registered != null) return registered;
        List<ItemStack> targets = BookPages.resolveItems(id);
        if (targets.isEmpty()) return null;
        if (type.equals("crafting")) {
            for (Object value : CraftingManager.getInstance()
                .getRecipeList()) {
                if (value instanceof IRecipe recipe && matchesAny(targets, recipe.getRecipeOutput())) {
                    Recipe converted = crafting(recipe);
                    if (converted != null) return converted;
                }
            }
        } else if (type.equals("smelting")) {
            for (Object value : FurnaceRecipes.smelting()
                .getSmeltingList()
                .entrySet()) {
                Map.Entry<?, ?> entry = (Map.Entry<?, ?>) value;
                if (entry.getKey() instanceof ItemStack input && entry.getValue() instanceof ItemStack output
                    && matchesAny(targets, output)) return new Recipe(List.of(List.of(input.copy())), 1, output.copy());
            }
        }
        return null;
    }

    private static boolean matchesAny(List<ItemStack> targets, ItemStack output) {
        return output != null && targets.stream()
            .anyMatch(stack -> stack.isItemEqual(output));
    }

    private static Recipe crafting(IRecipe recipe) {
        List<?> ingredients;
        int width;
        if (recipe instanceof ShapedRecipes shaped) {
            ingredients = Arrays.asList(shaped.recipeItems);
            width = shaped.recipeWidth;
        } else if (recipe instanceof ShapelessRecipes shapeless) {
            ingredients = shapeless.recipeItems;
            width = Math.min(3, Math.max(1, ingredients.size()));
        } else if (recipe instanceof ShapedOreRecipe shaped) {
            ingredients = Arrays.asList(shaped.getInput());
            // Forge 1.7.10 exposes getInput() but no width accessor; this is an unmapped Forge field.
            try {
                var field = ShapedOreRecipe.class.getDeclaredField("width");
                field.setAccessible(true);
                width = field.getInt(shaped);
            } catch (ReflectiveOperationException failure) {
                return null;
            }
        } else if (recipe instanceof ShapelessOreRecipe shapeless) {
            ingredients = shapeless.getInput();
            width = Math.min(3, Math.max(1, ingredients.size()));
        } else return null;
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (Object ingredient : ingredients) {
            if (ingredient instanceof ItemStack stack) inputs.add(List.of(stack.copy()));
            else if (ingredient instanceof List<?>list) {
                // Forge 1.7.10's UnmodifiableArrayList delegates iteration but inherits ArrayList's
                // spliterator over its own empty storage. Streams therefore lose real ore candidates.
                List<ItemStack> alternatives = new ArrayList<>();
                for (Object value : list) {
                    if (value instanceof ItemStack stack) alternatives.add(stack.copy());
                }
                inputs.add(alternatives);
            } else inputs.add(List.of());
        }
        return recipe.getRecipeOutput() == null ? null
            : new Recipe(
                inputs,
                width,
                recipe.getRecipeOutput(),
                recipe instanceof ShapelessRecipes || recipe instanceof ShapelessOreRecipe);
    }

    public record Recipe(List<List<ItemStack>> inputs, int width, ItemStack output, boolean shapeless) {

        public Recipe(List<List<ItemStack>> inputs, int width, ItemStack output) {
            this(inputs, width, output, false);
        }

        public Recipe {
            if (width < 1 || width > 3 || inputs.size() > 9 || output == null || output.getItem() == null) {
                throw new IllegalArgumentException(
                    "Book recipes require a 1..3 wide grid of at most nine inputs and an output");
            }
            List<List<ItemStack>> copiedInputs = new ArrayList<>();
            for (List<ItemStack> candidates : inputs) {
                List<ItemStack> copiedCandidates = new ArrayList<>();
                // Public adapters may also supply Forge's delegated UnmodifiableArrayList.
                for (ItemStack stack : candidates) copiedCandidates.add(stack.copy());
                copiedInputs.add(List.copyOf(copiedCandidates));
            }
            inputs = List.copyOf(copiedInputs);
            output = output.copy();
        }
    }
}
