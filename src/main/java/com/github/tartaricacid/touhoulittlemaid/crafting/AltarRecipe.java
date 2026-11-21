package com.github.tartaricacid.touhoulittlemaid.crafting;

import java.util.List;

import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBox;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;

/**
 * PORT: upstream {@code crafting/AltarRecipe}. Recipes are defined in Java
 * ({@link AltarRecipes}) instead of being loaded from the upstream JSON
 * datapack: 1.7.10 has no datapack or recipe registry, and the 1.20 item ids
 * need a hand-written mapping to 1.7.10 items anyway.
 */
public final class AltarRecipe {

    public enum Output {
        ITEM,
        BOX,
        MAID,
        LIGHTNING
    }

    private static final String COPY_MAID_TAG = AbstractStoreMaidItem.MAID_INFO;

    private final String id;
    private final float powerCost;
    private final AltarIngredient[] inputs;
    private final Output output;
    private final ItemStack resultItem;
    private final AltarIngredient copyInput;

    private AltarRecipe(String id, float powerCost, Output output, ItemStack resultItem, AltarIngredient copyInput,
        AltarIngredient[] inputs) {
        this.id = id;
        this.powerCost = powerCost;
        this.output = output;
        this.resultItem = resultItem;
        this.copyInput = copyInput;
        this.inputs = inputs;
    }

    public static AltarRecipe ofItem(String id, float powerCost, ItemStack result, AltarIngredient... inputs) {
        return new AltarRecipe(id, powerCost, Output.ITEM, result, null, inputs);
    }

    public static AltarRecipe ofMaid(String id, float powerCost, AltarIngredient copyInput, AltarIngredient... inputs) {
        return new AltarRecipe(id, powerCost, Output.MAID, null, copyInput, inputs);
    }

    public static AltarRecipe ofLightning(String id, float powerCost, AltarIngredient... inputs) {
        return new AltarRecipe(id, powerCost, Output.LIGHTNING, null, null, inputs);
    }

    public static AltarRecipe ofBox(String id, float powerCost, AltarIngredient... inputs) {
        return new AltarRecipe(id, powerCost, Output.BOX, null, null, inputs);
    }

    public String getId() {
        return this.id;
    }

    public float getPowerCost() {
        return this.powerCost;
    }

    public java.util.List<AltarIngredient> getIngredients() {
        return java.util.Collections.unmodifiableList(java.util.Arrays.asList(inputs));
    }

    public ItemStack getDisplayOutput() {
        if (resultItem != null) {
            return resultItem.copy();
        }
        ItemStack placeholder = new ItemStack(
            com.github.tartaricacid.touhoulittlemaid.item.ModItems.ENTITY_PLACEHOLDER);
        com.github.tartaricacid.touhoulittlemaid.item.ItemEntityPlaceholder.setRecipeId(placeholder, id);
        return placeholder;
    }

    public int getIngredientCount() {
        return this.inputs.length;
    }

    /** PORT: upstream {@code AltarRecipe.isItemCraft()}. */
    public boolean isItemCraft() {
        return this.output == Output.ITEM;
    }

    /**
     * Every non-empty inventory stack has to match a distinct ingredient.
     */
    public boolean matches(List<ItemStack> stacks) {
        if (stacks.size() != this.inputs.length) {
            return false;
        }
        return matchFrom(0, stacks, new boolean[stacks.size()]);
    }

    private boolean matchFrom(int index, List<ItemStack> stacks, boolean[] used) {
        if (index >= this.inputs.length) {
            return true;
        }
        AltarIngredient ingredient = this.inputs[index];
        for (int i = 0; i < stacks.size(); i++) {
            if (!used[i] && ingredient.matches(stacks.get(i))) {
                used[i] = true;
                if (matchFrom(index + 1, stacks, used)) {
                    return true;
                }
                used[i] = false;
            }
        }
        return false;
    }

    public boolean spawnOutput(World world, double x, double y, double z, List<ItemStack> inventory) {
        return spawnOutput(world, x, y, z, inventory, null);
    }

    public boolean spawnOutput(World world, double x, double y, double z, List<ItemStack> inventory,
        net.minecraft.entity.player.EntityPlayer player) {
        return switch (this.output) {
            case ITEM -> {
                ItemStack result = resultItem.copy();
                if (player != null) {
                    com.github.tartaricacid.touhoulittlemaid.item.ItemSmartSlab.setInitMaidOwner(
                        result,
                        player.getUniqueID()
                            .toString());
                }
                yield world.spawnEntityInWorld(new EntityItem(world, x, y, z, result));
            }
            case BOX -> {
                EntityBox box = new EntityBox(world);
                box.setPosition(x, y, z);
                yield world.checkNoEntityCollision(box.boundingBox)
                    && world.getCollidingBoundingBoxes(box, box.boundingBox)
                        .isEmpty()
                    && world.spawnEntityInWorld(box);
            }
            case MAID -> {
                NBTTagCompound data = findCopyData(inventory);
                yield data != null && AbstractStoreMaidItem.spawnMaid(world, data, x, y, z) != null;
            }
            case LIGHTNING -> world.addWeatherEffect(new EntityLightningBolt(world, x, y, z));
        };
    }

    private NBTTagCompound findCopyData(List<ItemStack> inventory) {
        if (this.copyInput == null) {
            return new NBTTagCompound();
        }
        for (ItemStack stack : inventory) {
            if (this.copyInput.matches(stack) && stack.hasTagCompound()) {
                NBTTagCompound tag = stack.getTagCompound();
                if (tag.hasKey(COPY_MAID_TAG, 10)) {
                    if (stack.getItem() instanceof com.github.tartaricacid.touhoulittlemaid.item.ItemFilm) {
                        return AbstractStoreMaidItem.hasMaidData(stack)
                            ? com.github.tartaricacid.touhoulittlemaid.item.ItemFilm.getRebornData(stack)
                            : null;
                    }
                    return (NBTTagCompound) tag.getCompoundTag(COPY_MAID_TAG)
                        .copy();
                }
            }
        }
        return null;
    }
}
