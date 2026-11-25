package com.github.tartaricacid.touhoulittlemaid.api.bauble;

import net.minecraft.entity.Entity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;

import org.apache.commons.lang3.mutable.MutableFloat;

import com.github.tartaricacid.touhoulittlemaid.api.task.IRangedAttackTask;
import com.github.tartaricacid.touhoulittlemaid.api.task.meal.MaidMealType;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream api/bauble/IMaidBauble. */
public interface IMaidBauble {

    /** Invoked on the server when a player equips this accessory. */
    default void onPutOn(EntityMaid maid, ItemStack baubleItem) {}

    /** Invoked on the server when a player removes this accessory. */
    default void onTakeOff(EntityMaid maid, ItemStack baubleItem) {}

    /** Changes the health damage remaining after reductions. Return true to cancel that damage. */
    default boolean onInjured(EntityMaid maid, ItemStack baubleItem, DamageSource source, MutableFloat damage) {
        return false;
    }

    /** Return true to prevent death. A callback may also restore the maid's health. */
    default boolean onDeath(EntityMaid maid, ItemStack baubleItem, DamageSource source) {
        return false;
    }

    /** Invoked for each equipped stack on the server during the maid's living update. */
    default void onTick(EntityMaid maid, ItemStack baubleItem) {}

    /** Invoked on the server before the maid deals melee damage. */
    default void onMeleeAttack(EntityMaid maid, ItemStack baubleItem, Entity target) {}

    /** Invoked on the server for an equipped stack before the active ranged task fires. */
    default void onRangedAttack(EntityMaid maid, ItemStack baubleItem, IRangedAttackTask task) {}

    /** Invoked on the server when the maid starts a meal, before its effects are applied. */
    default void onMaidEat(EntityMaid maid, ItemStack baubleItem, ItemStack foodItem, MaidMealType mealType) {}

    /** Invoked on the server after a favorability level change updates equipment slots and attributes. */
    default void onFavorabilityLevelChange(EntityMaid maid, ItemStack baubleItem, int oldLevel, int newLevel) {}

    /** Return true on the server to publish this stack to players tracking the maid. */
    default boolean syncClient(EntityMaid maid, ItemStack baubleItem) {
        return false;
    }
}
