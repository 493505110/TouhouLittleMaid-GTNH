package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.molang;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.MathHelper;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.oredict.OreDictionary;

import com.github.tartaricacid.touhoulittlemaid.compat.backhand.BackhandCompat;
import com.github.tartaricacid.touhoulittlemaid.compat.etfuturum.EtFuturumMendingCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.MaidInventory;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.binding.ContextBinding;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.context.IContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib4.core.molang.function.ContextFunction;
import com.github.tartaricacid.touhoulittlemaid.item.enchantment.ModEnchantments;
import com.github.tartaricacid.touhoulittlemaid.molang.runtime.ExecutionContext;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;
import cpw.mods.fml.common.registry.GameRegistry;

// PORT: upstream client/animation/gecko/molang/functions and geckolib3 query durability functions —
// use native 1.7.10 equipment and explicitly map the vanilla effect/enchantment IDs absent from its registries.
public final class MolangQueryFunctions {

    private MolangQueryFunctions() {}

    public static void registerYsm(ContextBinding binding) {
        binding.function("effect_level", new EffectLevel());
        binding.function("equipped_enchantment_level", new EquipmentValue(EquipmentValue.ENCHANTMENT));
        binding.function("relative_block_name", new RelativeBlockName());
        binding.function("mod_version", new ModVersion());
    }

    public static void registerQuery(ContextBinding binding) {
        binding.function("biome_has_all_tags", new TagQuery(TagSource.BIOME, true));
        binding.function("biome_has_any_tag", new TagQuery(TagSource.BIOME, false));
        binding.function("relative_block_has_all_tags", new TagQuery(TagSource.BLOCK, true));
        binding.function("relative_block_has_any_tag", new TagQuery(TagSource.BLOCK, false));
        binding.function("equipped_item_all_tags", new TagQuery(TagSource.EQUIPMENT, true));
        binding.function("equipped_item_any_tag", new TagQuery(TagSource.EQUIPMENT, false));
        binding.function("max_durability", new EquipmentValue(EquipmentValue.MAXIMUM));
        binding.function("remaining_durability", new EquipmentValue(EquipmentValue.REMAINING));
    }

    public static ItemStack equipment(EntityLivingBase entity, String name) {
        if (name == null) return null;
        int slot = switch (name.toLowerCase(Locale.ROOT)) {
            case "mainhand", "main_hand" -> MaidInventory.MAIN_HAND;
            case "offhand", "off_hand" -> MaidInventory.OFF_HAND;
            case "head" -> MaidInventory.HEAD;
            case "chest" -> MaidInventory.CHEST;
            case "legs" -> MaidInventory.LEGS;
            case "feet" -> MaidInventory.FEET;
            default -> -1;
        };
        if (slot < 0) return null;
        if (entity instanceof EntityMaid maid) return nonEmpty(
            maid.getMaidInventory()
                .getStackInSlot(slot));
        if (slot == MaidInventory.MAIN_HAND) return nonEmpty(entity.getHeldItem());
        if (slot == MaidInventory.OFF_HAND) {
            return entity instanceof EntityPlayer player && BackhandCompat.isLoaded()
                ? nonEmpty(player.inventory.getStackInSlot(BackhandCompat.getOffhandSlot(player)))
                : null;
        }
        return nonEmpty(entity.getEquipmentInSlot(MaidInventory.EQUIPMENT_SLOTS - slot));
    }

    private static ItemStack nonEmpty(ItemStack stack) {
        return stack == null || stack.stackSize <= 0 || stack.getItem() == null ? null : stack;
    }

    public static boolean isSleeping(Entity entity) {
        return entity instanceof EntityMaid maid ? maid.isSleeping()
            : entity instanceof EntityPlayer player && player.isPlayerSleeping();
    }

    private static String canonicalId(String value) {
        if (value == null || value.isEmpty()) return null;
        String id = value.indexOf(':') < 0 ? "minecraft:" + value : value;
        return id.matches("[a-z0-9_.-]+:[a-z0-9/._-]+") ? id : null;
    }

    private static Potion effect(String name) {
        // Forge 1.7.10 has only numeric potion IDs, not a ResourceLocation registry.
        return switch (canonicalId(name)) {
            case null -> null;
            case "minecraft:speed" -> Potion.moveSpeed;
            case "minecraft:slowness" -> Potion.moveSlowdown;
            case "minecraft:haste" -> Potion.digSpeed;
            case "minecraft:mining_fatigue" -> Potion.digSlowdown;
            case "minecraft:strength" -> Potion.damageBoost;
            case "minecraft:instant_health" -> Potion.heal;
            case "minecraft:instant_damage" -> Potion.harm;
            case "minecraft:jump_boost" -> Potion.jump;
            case "minecraft:nausea" -> Potion.confusion;
            case "minecraft:regeneration" -> Potion.regeneration;
            case "minecraft:resistance" -> Potion.resistance;
            case "minecraft:fire_resistance" -> Potion.fireResistance;
            case "minecraft:water_breathing" -> Potion.waterBreathing;
            case "minecraft:invisibility" -> Potion.invisibility;
            case "minecraft:blindness" -> Potion.blindness;
            case "minecraft:night_vision" -> Potion.nightVision;
            case "minecraft:hunger" -> Potion.hunger;
            case "minecraft:weakness" -> Potion.weakness;
            case "minecraft:poison" -> Potion.poison;
            case "minecraft:wither" -> Potion.wither;
            case "minecraft:health_boost" -> Potion.field_76434_w;
            case "minecraft:absorption" -> Potion.field_76444_x;
            case "minecraft:saturation" -> Potion.field_76443_y;
            default -> null;
        };
    }

    private static Enchantment enchantment(String name) {
        // Keep the port's configurable IDs; never assume a modern registry ID is the numeric effectId.
        return switch (canonicalId(name)) {
            case null -> null;
            case "minecraft:protection" -> Enchantment.protection;
            case "minecraft:fire_protection" -> Enchantment.fireProtection;
            case "minecraft:feather_falling" -> Enchantment.featherFalling;
            case "minecraft:blast_protection" -> Enchantment.blastProtection;
            case "minecraft:projectile_protection" -> Enchantment.projectileProtection;
            case "minecraft:respiration" -> Enchantment.respiration;
            case "minecraft:aqua_affinity" -> Enchantment.aquaAffinity;
            case "minecraft:thorns" -> Enchantment.thorns;
            case "minecraft:sharpness" -> Enchantment.sharpness;
            case "minecraft:smite" -> Enchantment.smite;
            case "minecraft:bane_of_arthropods" -> Enchantment.baneOfArthropods;
            case "minecraft:knockback" -> Enchantment.knockback;
            case "minecraft:fire_aspect" -> Enchantment.fireAspect;
            case "minecraft:looting" -> Enchantment.looting;
            case "minecraft:efficiency" -> Enchantment.efficiency;
            case "minecraft:silk_touch" -> Enchantment.silkTouch;
            case "minecraft:unbreaking" -> Enchantment.unbreaking;
            case "minecraft:fortune" -> Enchantment.fortune;
            case "minecraft:power" -> Enchantment.power;
            case "minecraft:punch" -> Enchantment.punch;
            case "minecraft:flame" -> Enchantment.flame;
            case "minecraft:infinity" -> Enchantment.infinity;
            case "minecraft:luck_of_the_sea" -> Enchantment.field_151370_z;
            case "minecraft:lure" -> Enchantment.field_151369_A;
            case "touhou_little_maid:speedy" -> ModEnchantments.SPEEDY;
            case "touhou_little_maid:impeding" -> ModEnchantments.IMPEDING;
            case "touhou_little_maid:enders_ender" -> ModEnchantments.ENDERS_ENDER;
            case "minecraft:multishot", "touhou_little_maid:multishot" -> ModEnchantments.MULTISHOT;
            case "minecraft:quick_charge", "touhou_little_maid:quick_charge" -> ModEnchantments.QUICK_CHARGE;
            case "minecraft:mending" -> EtFuturumMendingCompat.getMendingEnchantment();
            default -> null;
        };
    }

    private static final class EffectLevel extends ContextFunction<Entity> {

        @Override
        protected boolean validateContext(IContext<?> context) {
            return context.entity() instanceof Entity;
        }

        @Override
        protected Object eval(ExecutionContext<IContext<Entity>> context, ArgumentCollection arguments) {
            String id = canonicalId(arguments.getAsString(context, 0));
            if (id == null) return null;
            Potion potion = effect(id);
            if (potion == null) return 0;
            if (!(context.entity()
                .entity() instanceof EntityLivingBase living)) return null;
            PotionEffect active = living.getActivePotionEffect(potion);
            return active == null ? 0 : active.getAmplifier() + 1;
        }

        @Override
        public boolean validateArgumentSize(int size) {
            return size == 1;
        }
    }

    private static final class EquipmentValue extends ContextFunction<EntityLivingBase> {

        private static final int MAXIMUM = 0;
        private static final int REMAINING = 1;
        private static final int ENCHANTMENT = 2;
        private final int type;

        private EquipmentValue(int type) {
            this.type = type;
        }

        @Override
        protected boolean validateContext(IContext<?> context) {
            return context.entity() instanceof EntityLivingBase;
        }

        @Override
        protected Object eval(ExecutionContext<IContext<EntityLivingBase>> context, ArgumentCollection arguments) {
            String slot = arguments.getAsString(context, 0);
            String id = null;
            if (this.type == ENCHANTMENT) {
                if (slot == null || !switch (slot.toLowerCase(Locale.ROOT)) {
                    case "mainhand", "main_hand", "offhand", "off_hand", "head", "chest", "legs", "feet" -> true;
                    default -> false;
                }) return null;
                id = canonicalId(arguments.getAsString(context, 1));
                if (id == null) return null;
            }
            ItemStack stack = equipment(
                context.entity()
                    .entity(),
                slot);
            if (stack == null) return 0;
            if (this.type == MAXIMUM) return stack.getMaxDamage();
            if (this.type == REMAINING) return stack.getMaxDamage() - stack.getItemDamage();
            Enchantment enchantment = enchantment(id);
            return enchantment == null ? 0 : EnchantmentHelper.getEnchantmentLevel(enchantment.effectId, stack);
        }

        @Override
        public boolean validateArgumentSize(int size) {
            return size == (this.type == ENCHANTMENT ? 2 : 1);
        }
    }

    // PORT: 1.7.10 exposes biome types and ore names instead of data-pack tag registries.
    private enum TagSource {

        BIOME(0),
        BLOCK(3),
        EQUIPMENT(1);

        final int firstTag;

        TagSource(int firstTag) {
            this.firstTag = firstTag;
        }
    }

    private static final class TagQuery extends ContextFunction<Entity> {

        private final TagSource source;
        private final boolean all;

        TagQuery(TagSource source, boolean all) {
            this.source = source;
            this.all = all;
        }

        @Override
        protected boolean validateContext(IContext<?> context) {
            return context.entity() instanceof Entity;
        }

        @Override
        public boolean validateArgumentSize(int size) {
            return size > source.firstTag;
        }

        @Override
        protected Object eval(ExecutionContext<IContext<Entity>> context, ArgumentCollection arguments) {
            Entity entity = context.entity()
                .entity();
            if (entity.worldObj == null) return false;
            Set<String> tags = new HashSet<>();
            int x = MathHelper.floor_double(entity.posX);
            int z = MathHelper.floor_double(entity.posZ);
            if (source == TagSource.BIOME) {
                if (!entity.worldObj.blockExists(x, 0, z)) return false;
                for (BiomeDictionary.Type type : BiomeDictionary
                    .getTypesForBiome(entity.worldObj.getBiomeGenForCoords(x, z))) {
                    String name = type.name()
                        .toLowerCase(Locale.ROOT);
                    tags.add(name);
                    tags.add("forge:" + name);
                    tags.add("minecraft:is_" + name);
                }
            } else {
                ItemStack stack;
                if (source == TagSource.EQUIPMENT) {
                    if (!(entity instanceof EntityLivingBase living)) return false;
                    stack = equipment(living, arguments.getAsString(context, 0));
                } else {
                    int dx = arguments.getAsInt(context, 0);
                    int dy = arguments.getAsInt(context, 1);
                    int dz = arguments.getAsInt(context, 2);
                    if (Math.abs((long) dx) > 8 || Math.abs((long) dy) > 8 || Math.abs((long) dz) > 8) return false;
                    x += dx;
                    z += dz;
                    int y = MathHelper.floor_double(entity.posY) + dy;
                    if (!entity.worldObj.blockExists(x, y, z)) return false;
                    Block block = entity.worldObj.getBlock(x, y, z);
                    if (Item.getItemFromBlock(block) == null) return false;
                    stack = new ItemStack(block, 1, entity.worldObj.getBlockMetadata(x, y, z));
                }
                if (stack == null) return false;
                for (int id : OreDictionary.getOreIDs(stack)) {
                    String ore = OreDictionary.getOreName(id);
                    tags.add(ore);
                    tags.add("ore:" + ore);
                    switch (ore) {
                        case "logWood" -> tags.add("minecraft:logs");
                        case "plankWood" -> tags.add("minecraft:planks");
                        case "treeLeaves" -> tags.add("minecraft:leaves");
                        case "treeSapling" -> tags.add("minecraft:saplings");
                        default -> {}
                    }
                }
            }
            for (int i = source.firstTag; i < arguments.size(); i++) {
                if (tags.contains(arguments.getAsString(context, i)) != all) return !all;
            }
            return all;
        }
    }

    private static final class RelativeBlockName extends ContextFunction<Entity> {

        @Override
        protected boolean validateContext(IContext<?> context) {
            return context.entity() instanceof Entity;
        }

        @Override
        protected Object eval(ExecutionContext<IContext<Entity>> context, ArgumentCollection arguments) {
            Entity entity = context.entity()
                .entity();
            int x = arguments.getAsInt(context, 0);
            int y = arguments.getAsInt(context, 1);
            int z = arguments.getAsInt(context, 2);
            if (Math.abs((long) x) > 8 || Math.abs((long) y) > 8 || Math.abs((long) z) > 8) return false;
            // Retain upstream's truncation before applying offsets, including negative coordinates.
            Block block = entity.worldObj.getBlock((int) entity.posX + x, (int) entity.posY + y, (int) entity.posZ + z);
            GameRegistry.UniqueIdentifier id = GameRegistry.findUniqueIdentifierFor(block);
            return id == null ? null : id.modId + ":" + id.name;
        }

        @Override
        public boolean validateArgumentSize(int size) {
            return size == 3;
        }
    }

    private static final class ModVersion extends ContextFunction<Object> {

        @Override
        protected Object eval(ExecutionContext<IContext<Object>> context, ArgumentCollection arguments) {
            ModContainer container = Loader.instance()
                .getIndexedModList()
                .get(arguments.getAsString(context, 0));
            return container == null ? null : container.getVersion();
        }

        @Override
        public boolean validateArgumentSize(int size) {
            return size == 1;
        }
    }
}
