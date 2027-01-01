package com.github.tartaricacid.touhoulittlemaid.compat.crafttweaker;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.capability.PowerCapability;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarIngredient;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipe;
import com.github.tartaricacid.touhoulittlemaid.crafting.AltarRecipes;

import minetweaker.IUndoableAction;
import minetweaker.MineTweakerAPI;
import minetweaker.api.data.IData;
import minetweaker.api.item.IIngredient;
import minetweaker.api.item.IItemStack;
import minetweaker.api.minecraft.MineTweakerMC;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

/** Optional GTNH CraftTweaker equivalent of the upstream altar datapack hooks. */
@ZenClass("mods.touhoulittlemaid.Altar")
public final class AltarTweaker {

    private AltarTweaker() {}

    public static void register() {
        MineTweakerAPI.registerClass(AltarTweaker.class);
    }

    @ZenMethod
    public static void addRecipe(String id, IItemStack output, float power, IIngredient[] inputs) {
        validateId(id);
        ItemStack result = MineTweakerMC.getItemStack(output);
        if (result == null || result.getItem() == null
            || result.stackSize <= 0
            || result.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
            throw new IllegalArgumentException("Altar recipe " + id + " needs a concrete item output");
        }
        AltarIngredient[] ingredients = validateRecipe(id, power, inputs);
        MineTweakerAPI.apply(new EditRecipe(id, AltarRecipe.ofItem(id, power, result.copy(), ingredients)));
    }

    @ZenMethod
    public static void addEntityRecipe(String id, String entityName, IData data, float power, IIngredient[] inputs) {
        addEntityRecipe(id, entityName, data, power, inputs, null, "");
    }

    /** PORT: upstream AltarRecipeSerializer entity data, copyInput and copyTag. */
    @ZenMethod
    public static void addEntityRecipe(String id, String entityName, IData data, float power, IIngredient[] inputs,
        IIngredient copyInput, String copyTag) {
        AltarIngredient[] ingredients = validateRecipe(id, power, inputs);
        NBTBase raw = data == null ? new NBTTagCompound() : MineTweakerMC.getNBT(data);
        if (!(raw instanceof NBTTagCompound tag)) {
            throw new IllegalArgumentException("Altar entity output data must be an NBT compound");
        }
        AltarIngredient source = copyInput == null ? null : toIngredient(id, copyInput);
        MineTweakerAPI
            .apply(new EditRecipe(id, AltarRecipe.ofEntity(id, power, entityName, tag, source, copyTag, ingredients)));
    }

    private static AltarIngredient[] validateRecipe(String id, float power, IIngredient[] inputs) {
        validateId(id);
        if (!Float.isFinite(power) || power < 0 || power > PowerCapability.MAX_POWER) {
            throw new IllegalArgumentException(
                "Altar recipe " + id + " needs power between 0 and " + PowerCapability.MAX_POWER);
        }
        if (inputs == null || inputs.length == 0 || inputs.length > 6) {
            throw new IllegalArgumentException("Altar recipe " + id + " needs one to six ingredients");
        }
        AltarIngredient[] ingredients = new AltarIngredient[inputs.length];
        for (int i = 0; i < inputs.length; i++) {
            ingredients[i] = toIngredient(id, inputs[i]);
        }
        return ingredients;
    }

    private static AltarIngredient toIngredient(String id, IIngredient input) {
        if (input == null || input.getAmount() != 1
            || input.hasTransformers()
            || !input.getLiquids()
                .isEmpty()) {
            throw new IllegalArgumentException(
                "Altar recipe " + id + " ingredients must consume one item without a transformer");
        }
        return AltarIngredient
            .matching(stack -> input.matches(MineTweakerMC.getIItemStack(stack.copy())), () -> displayStacks(input));
    }

    @ZenMethod
    public static void removeRecipe(String id) {
        validateId(id);
        MineTweakerAPI.apply(new EditRecipe(id, null));
    }

    private static void validateId(String id) {
        if (id == null || id.isEmpty() || !id.matches("[a-z0-9_./-]+(:[a-z0-9_./-]+)?")) {
            throw new IllegalArgumentException("Invalid altar recipe ID: " + id);
        }
    }

    private static List<ItemStack> displayStacks(IIngredient ingredient) {
        List<ItemStack> examples = new ArrayList<>();
        for (ItemStack stack : MineTweakerMC.getExamples(ingredient)) {
            if (stack != null && stack.getItem() != null) {
                ItemStack example = stack.copy();
                example.stackSize = 1;
                examples.add(example);
            }
        }
        return examples;
    }

    private static final class EditRecipe implements IUndoableAction {

        private final String id;
        private final AltarRecipe replacement;
        private Runnable undo;

        private EditRecipe(String id, AltarRecipe replacement) {
            this.id = id;
            this.replacement = replacement;
        }

        @Override
        public void apply() {
            undo = AltarRecipes.editRecipe(id, replacement);
        }

        @Override
        public boolean canUndo() {
            return true;
        }

        @Override
        public void undo() {
            undo.run();
        }

        @Override
        public String describe() {
            return (replacement == null ? "Removing altar recipe " : "Setting altar recipe ") + id;
        }

        @Override
        public String describeUndo() {
            return "Restoring altar recipe " + id;
        }

        @Override
        public Object getOverrideKey() {
            return null;
        }
    }
}
