package com.github.tartaricacid.touhoulittlemaid.crafting;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraftforge.oredict.OreDictionary;

/**
 * PORT: upstream uses 1.20 {@code Ingredient} plus {@code FallbackIngredient}
 * to accept either a concrete item or a forge tag. 1.7.10 has no tag system,
 * so the forge tags are translated to {@link OreDictionary} names by hand and
 * this class holds either an item/meta pair or an ore dictionary entry.
 */
public final class AltarIngredient {

    private final Item item;
    private final int meta;
    private final boolean anyMeta;
    private final String oreName;
    private final Predicate<ItemStack> predicate;
    private final Supplier<List<ItemStack>> displayStacks;

    private AltarIngredient(Item item, int meta, boolean anyMeta, String oreName) {
        this(item, meta, anyMeta, oreName, null, null);
    }

    private AltarIngredient(Item item, int meta, boolean anyMeta, String oreName, Predicate<ItemStack> predicate,
        Supplier<List<ItemStack>> displayStacks) {
        this.item = item;
        this.meta = meta;
        this.anyMeta = anyMeta;
        this.oreName = oreName;
        this.predicate = predicate;
        this.displayStacks = displayStacks;
    }

    public static AltarIngredient matching(Predicate<ItemStack> predicate, Supplier<List<ItemStack>> displayStacks) {
        return new AltarIngredient(null, 0, false, null, predicate, displayStacks);
    }

    /** Matches the item regardless of damage value. */
    public static AltarIngredient anyMeta(Item item) {
        return new AltarIngredient(item, 0, true, null);
    }

    public static AltarIngredient of(Item item, int meta) {
        return new AltarIngredient(item, meta, false, null);
    }

    public static AltarIngredient of(ItemStack stack) {
        return of(stack.getItem(), stack.getItemDamage());
    }

    public static AltarIngredient ore(String oreName) {
        return new AltarIngredient(null, 0, true, oreName);
    }

    public java.util.List<ItemStack> getDisplayStacks() {
        if (displayStacks != null) {
            return displayStacks.get();
        }
        if (oreName != null) {
            java.util.List<ItemStack> ores = new java.util.ArrayList<>();
            for (ItemStack stack : OreDictionary.getOres(oreName)) {
                if (stack != null && stack.getItem() != null) {
                    ores.add(stack.copy());
                }
            }
            if (ores.isEmpty()) {
                ores.add(new ItemStack(net.minecraft.init.Items.paper).setStackDisplayName("[" + oreName + "]"));
            }
            return ores;
        }
        return java.util.Collections.singletonList(new ItemStack(item, 1, anyMeta ? 0 : meta));
    }

    public boolean matches(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        if (predicate != null) {
            return predicate.test(stack);
        }
        if (this.oreName != null) {
            for (ItemStack oreStack : OreDictionary.getOres(this.oreName)) {
                if (oreStack == null) {
                    continue;
                }
                if (oreStack.getItem() == stack.getItem() && (oreStack.getItemDamage() == OreDictionary.WILDCARD_VALUE
                    || oreStack.getItemDamage() == stack.getItemDamage())) {
                    return true;
                }
            }
            return false;
        }
        return stack.getItem() == this.item && (this.anyMeta || stack.getItemDamage() == this.meta);
    }
}
