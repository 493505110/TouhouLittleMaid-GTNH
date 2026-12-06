package com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.gui;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.patchouli.client.book.BookContents;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

// PORT: Patchouli PageDoubleRecipeRegistry#loadRecipe and PageSpotlight#build.
// 1.7.10 recipes have no names; use the same native recipe adapters as the displayed page.
public final class BookPageMappings {

    private BookPageMappings() {}

    public static boolean matches(JsonObject page, ItemStack stack) {
        String type = BookContents.text(page, "type");
        if (type.startsWith("patchouli:")) type = type.substring("patchouli:".length());
        if (type.equals("spotlight")) {
            return BookContents.bool(page, "link_recipe") && items(page.get("item")).stream()
                .anyMatch(candidate -> matches(candidate, stack));
        }
        return switch (type) {
            case "crafting", "smelting", "blasting", "smoking", "campfire", "campfire_cooking", "stonecutting", "smithing" -> recipeMatches(
                page,
                "recipe",
                type,
                stack) || recipeMatches(page, "recipe2", type, stack);
            default -> false;
        };
    }

    private static boolean recipeMatches(JsonObject page, String field, String type, ItemStack stack) {
        String id = BookContents.text(page, field);
        if (id.isEmpty()) return false;
        BookRecipeRegistry.Recipe recipe = BookRecipeRegistry.find(id, type);
        return recipe != null && matches(recipe.output(), stack);
    }

    private static boolean matches(ItemStack candidate, ItemStack stack) {
        return candidate.getItem() == stack.getItem() && (candidate.getItemDamage() == OreDictionary.WILDCARD_VALUE
            || candidate.getItemDamage() == stack.getItemDamage());
    }

    private static List<ItemStack> items(JsonElement value) {
        if (value == null || value.isJsonNull()) return List.of();
        if (value.isJsonPrimitive()) return BookPages.resolveItems(value.getAsString());
        List<ItemStack> result = new ArrayList<>();
        if (value.isJsonArray()) {
            for (JsonElement element : value.getAsJsonArray()) result.addAll(items(element));
        } else {
            JsonObject object = value.getAsJsonObject();
            if (object.has("tag")) return BookPages.resolveItems("tag:" + BookContents.text(object, "tag"));
            if (object.has("ore")) return BookPages.resolveItems("ore:" + BookContents.text(object, "ore"));
            String specification = BookContents.text(object, "item");
            int damage = object.has("data") ? BookContents.number(object, "data")
                : BookContents.number(object, "damage");
            if (damage != 0) specification += "@" + damage;
            result.addAll(BookPages.resolveItems(specification));
        }
        return result;
    }
}
