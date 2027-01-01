package com.github.tartaricacid.touhoulittlemaid.crafting;

import java.util.List;
import java.util.Set;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityLeashKnot;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.effect.EntityLightningBolt;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityPainting;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

import com.github.tartaricacid.touhoulittlemaid.TouhouLittleMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.item.EntityBox;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.item.AbstractStoreMaidItem;

/**
 * PORT: upstream {@code crafting/AltarRecipe}. The built-in recipes map 1.20
 * item IDs to 1.7.10 items in {@link AltarRecipes}. CraftTweaker scripts can
 * edit that registry in place of upstream's JSON datapacks.
 */
public final class AltarRecipe {

    public enum Output {
        ITEM,
        BOX,
        MAID,
        LIGHTNING,
        ENTITY
    }

    private static final String COPY_MAID_TAG = AbstractStoreMaidItem.MAID_INFO;
    // PORT: 1.7.10 only exposes full readFromNBT, rather than readAdditionalSaveData.
    // Keep fresh identity and altar placement when merging additional entity data.
    private static final Set<String> PLACEMENT_TAGS = Set.of(
        "id",
        "Pos",
        "Motion",
        "Dimension",
        "UUIDMost",
        "UUIDLeast",
        "PersistentIDMSB",
        "PersistentIDLSB",
        "Riding",
        "Passengers",
        "TileX",
        "TileY",
        "TileZ");

    private final String id;
    private final float powerCost;
    private final AltarIngredient[] inputs;
    private final Output output;
    private final ItemStack resultItem;
    private final AltarIngredient copyInput;
    private final String entityName;
    private final NBTTagCompound extraData;
    private final String copyTag;

    private AltarRecipe(String id, float powerCost, Output output, ItemStack resultItem, AltarIngredient copyInput,
        AltarIngredient[] inputs) {
        this(id, powerCost, output, resultItem, copyInput, null, null, null, inputs);
    }

    private AltarRecipe(String id, float powerCost, Output output, ItemStack resultItem, AltarIngredient copyInput,
        String entityName, NBTTagCompound extraData, String copyTag, AltarIngredient[] inputs) {
        this.id = id;
        this.powerCost = powerCost;
        this.output = output;
        this.resultItem = resultItem;
        this.copyInput = copyInput;
        this.inputs = inputs.clone();
        this.entityName = entityName;
        this.extraData = extraData == null ? new NBTTagCompound() : (NBTTagCompound) extraData.copy();
        this.copyTag = copyTag == null ? "" : copyTag;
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

    /** Entity names are exact 1.7.10 EntityList names, e.g. Pig or touhou_little_maid.maid. */
    public static AltarRecipe ofEntity(String id, float powerCost, String entityName, NBTTagCompound extraData,
        AltarIngredient copyInput, String copyTag, AltarIngredient... inputs) {
        Class<?> entityClass = EntityList.stringToClassMapping.get(entityName);
        if (entityClass == null || EntityPlayer.class.isAssignableFrom(entityClass)) {
            throw new IllegalArgumentException("Unknown or unsupported 1.7.10 entity: " + entityName);
        }
        if (inputs.length == 0 || inputs.length > 6) {
            throw new IllegalArgumentException("Altar recipes need one to six ingredients");
        }
        ItemStack display = EntityItem.class.isAssignableFrom(entityClass) && extraData != null
            ? ItemStack.loadItemStackFromNBT(extraData.getCompoundTag("Item"))
            : null;
        if (display != null && (display.getItem() == null || display.stackSize <= 0)) {
            display = null;
        }
        if (display != null) {
            display = display.copy();
        }
        return new AltarRecipe(
            id,
            powerCost,
            Output.ENTITY,
            display,
            copyInput,
            entityName,
            extraData,
            copyTag,
            inputs);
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
        return this.output == Output.ITEM || this.output == Output.ENTITY
            && EntityItem.class.isAssignableFrom(EntityList.stringToClassMapping.get(this.entityName));
    }

    /** Creates an unspawned client preview; never runs spawn initialization or modifies world blocks. */
    public Entity createDisplayEntity(World world) {
        if (world == null || !world.isRemote || isItemCraft()) {
            return null;
        }
        Entity entity = switch (this.output) {
            // The upstream book shows the summoned maid instead of the unopened cake box.
            case BOX, MAID -> new EntityMaid(world);
            // The vanilla constructor can ignite blocks on the logical server. Only client worlds are accepted above.
            case LIGHTNING -> new EntityLightningBolt(world, 0, 0, 0);
            case ENTITY -> EntityList.createEntityByName(this.entityName, world);
            case ITEM -> null;
        };
        if (entity != null && this.output == Output.ENTITY) {
            if (entity instanceof EntityPainting painting && painting.art == null) {
                painting.art = EntityPainting.EnumArt.Kebab;
            }
            NBTTagCompound data = new NBTTagCompound();
            entity.writeToNBT(data);
            mergeEntityData(data, this.extraData, entity);
            entity.readFromNBT(data);
        }
        return entity;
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
        if (world.isRemote) {
            return false;
        }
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
            case ENTITY -> spawnEntity(world, x, y, z, inventory);
        };
    }

    private boolean spawnEntity(World world, double x, double y, double z, List<ItemStack> inventory) {
        try {
            Entity entity = EntityList.createEntityByName(this.entityName, world);
            if (entity == null) {
                return false;
            }
            entity.setPosition(x, y, z);
            // Do not call onSpawnWithEgg: spider/zombie initialization can spawn other entities
            // before collision checks or a canceled EntityJoinWorldEvent can reject this output.
            if (entity instanceof EntityPainting painting && painting.art == null) {
                painting.art = EntityPainting.EnumArt.Kebab;
            }
            NBTTagCompound data = new NBTTagCompound();
            entity.writeToNBT(data);
            mergeEntityData(data, this.extraData, entity);
            if (this.copyInput != null && inventory != null) {
                for (ItemStack stack : inventory) {
                    if (this.copyInput.matches(stack) && stack.hasTagCompound()) {
                        NBTTagCompound source = stack.getTagCompound();
                        if (this.copyTag.isEmpty()) {
                            mergeEntityData(data, source, entity);
                        } else if (source.hasKey(this.copyTag, 10)) {
                            mergeEntityData(data, source.getCompoundTag(this.copyTag), entity);
                        }
                        break;
                    }
                }
            }
            if (entity instanceof EntityHanging) {
                data.setInteger("TileX", MathHelper.floor_double(x));
                data.setInteger("TileY", MathHelper.floor_double(y));
                data.setInteger("TileZ", MathHelper.floor_double(z));
            }
            entity.readFromNBT(data);
            entity.dimension = world.provider.dimensionId;
            if (entity instanceof EntityHanging hanging) {
                return !entity.isDead && placeHanging(hanging, x, y, z) && world.spawnEntityInWorld(entity);
            }
            entity.setPosition(x, y, z);
            if (entity.isDead || !world.checkNoEntityCollision(entity.boundingBox)
                || !world.getCollidingBoundingBoxes(entity, entity.boundingBox)
                    .isEmpty()) {
                return false;
            }
            return world.spawnEntityInWorld(entity);
        } catch (RuntimeException failure) {
            TouhouLittleMaid.LOGGER
                .error("Unable to create altar output {} for recipe {}", this.entityName, this.id, failure);
            return false;
        }
    }

    private static boolean placeHanging(EntityHanging hanging, double x, double y, double z) {
        hanging.field_146063_b = MathHelper.floor_double(x);
        hanging.field_146064_c = MathHelper.floor_double(y);
        hanging.field_146062_d = MathHelper.floor_double(z);
        if (hanging instanceof EntityLeashKnot) {
            // Vanilla knots sit inside their fence; ordinary block collision checks would reject them.
            if (EntityLeashKnot.getKnotForBlock(
                hanging.worldObj,
                hanging.field_146063_b,
                hanging.field_146064_c,
                hanging.field_146062_d) != null) {
                return false;
            }
            hanging.setPosition(
                hanging.field_146063_b + 0.5D,
                hanging.field_146064_c + 0.5D,
                hanging.field_146062_d + 0.5D);
        } else {
            if (hanging.hangingDirection < 0 || hanging.hangingDirection > 3) {
                return false;
            }
            // Use the real 1.7.10 direction setter to rebuild painting/frame bounds from the fixed anchor.
            hanging.setDirection(hanging.hangingDirection);
        }
        return hanging.onValidSurface();
    }

    private static void mergeEntityData(NBTTagCompound target, NBTTagCompound source, Entity entity) {
        mergeAdditionalData(target, source, true);
        if (entity instanceof EntityHanging && !(entity instanceof EntityLeashKnot)
            && (source.hasKey("Direction") || source.hasKey("Dir"))) {
            boolean modern = source.hasKey("Direction");
            String key = modern ? "Direction" : "Dir";
            if (!source.hasKey(key, 99)) {
                throw new IllegalArgumentException("Hanging entity direction must be a number between 0 and 3");
            }
            int direction = source.getInteger(key);
            if (direction < 0 || direction > 3) {
                throw new IllegalArgumentException("Hanging entity direction must be between 0 and 3");
            }
            target.setByte("Direction", (byte) (modern ? direction : new int[] { 2, 1, 0, 3 }[direction]));
        }
    }

    private static void mergeAdditionalData(NBTTagCompound target, NBTTagCompound source, boolean root) {
        for (String key : source.func_150296_c()) {
            if (root && PLACEMENT_TAGS.contains(key)) {
                continue;
            }
            if (target.hasKey(key, 10) && source.hasKey(key, 10)) {
                mergeAdditionalData(target.getCompoundTag(key), source.getCompoundTag(key), false);
            } else {
                target.setTag(
                    key,
                    source.getTag(key)
                        .copy());
            }
        }
    }

    private NBTTagCompound findCopyData(List<ItemStack> inventory) {
        // PORT: upstream spawnOutputEntity accepts null for creative-menu placeholders.
        if (this.copyInput == null || inventory == null) {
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
