package com.github.tartaricacid.touhoulittlemaid.client.animation.gecko.condition;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.util.ResourceLocation;

/**
 * PORT: upstream {@code ConditionManager}. Model packs declare their extra
 * clips by naming them after the trigger, e.g. {@code swing$minecraft:iron_sword}
 * or {@code head$minecraft:diamond_helmet}; registering the animation file
 * feeds every name through here so the predicates can look them up.
 *
 * <p>
 * 1.20 has eleven tables including TAC guns; the port drops {@code TAC}
 * (no TAC mod on GTNH) and keeps the rest. Item tags become OreDictionary names.
 * </p>
 */
public final class ConditionManager {

    public static final Map<ResourceLocation, ConditionalSwing> SWING_MAINHAND = new HashMap<>();
    public static final Map<ResourceLocation, ConditionalSwing> SWING_OFFHAND = new HashMap<>();
    public static final Map<ResourceLocation, ConditionalUse> USE_MAINHAND = new HashMap<>();
    public static final Map<ResourceLocation, ConditionalUse> USE_OFFHAND = new HashMap<>();
    public static final Map<ResourceLocation, ConditionalHold> HOLD_MAINHAND = new HashMap<>();
    public static final Map<ResourceLocation, ConditionalHold> HOLD_OFFHAND = new HashMap<>();
    public static final Map<ResourceLocation, ConditionArmor> ARMOR = new HashMap<>();
    public static final Map<ResourceLocation, ConditionalVehicle> VEHICLE = new HashMap<>();
    public static final Map<ResourceLocation, ConditionalPassenger> PASSENGER = new HashMap<>();
    public static final Map<ResourceLocation, ConditionalChair> CHAIR = new HashMap<>();

    private ConditionManager() {}

    public static void addTest(ResourceLocation id, String name) {
        SWING_MAINHAND.computeIfAbsent(id, k -> new ConditionalSwing(false))
            .addTest(name);
        SWING_OFFHAND.computeIfAbsent(id, k -> new ConditionalSwing(true))
            .addTest(name);
        USE_MAINHAND.computeIfAbsent(id, k -> new ConditionalUse(false))
            .addTest(name);
        USE_OFFHAND.computeIfAbsent(id, k -> new ConditionalUse(true))
            .addTest(name);
        HOLD_MAINHAND.computeIfAbsent(id, k -> new ConditionalHold(false))
            .addTest(name);
        HOLD_OFFHAND.computeIfAbsent(id, k -> new ConditionalHold(true))
            .addTest(name);
        ARMOR.computeIfAbsent(id, k -> new ConditionArmor())
            .addTest(name);
        VEHICLE.computeIfAbsent(id, k -> new ConditionalVehicle())
            .addTest(name);
        PASSENGER.computeIfAbsent(id, k -> new ConditionalPassenger())
            .addTest(name);
        CHAIR.computeIfAbsent(id, k -> new ConditionalChair())
            .addTest(name);
    }

    /** Remove one reloaded animation file without erasing conditions registered by another extension. */
    public static void remove(ResourceLocation id) {
        SWING_MAINHAND.remove(id);
        SWING_OFFHAND.remove(id);
        USE_MAINHAND.remove(id);
        USE_OFFHAND.remove(id);
        HOLD_MAINHAND.remove(id);
        HOLD_OFFHAND.remove(id);
        ARMOR.remove(id);
        VEHICLE.remove(id);
        PASSENGER.remove(id);
        CHAIR.remove(id);
    }

    public static void clear() {
        SWING_MAINHAND.clear();
        SWING_OFFHAND.clear();
        USE_MAINHAND.clear();
        USE_OFFHAND.clear();
        HOLD_MAINHAND.clear();
        HOLD_OFFHAND.clear();
        ARMOR.clear();
        VEHICLE.clear();
        PASSENGER.clear();
        CHAIR.clear();
        clearEntityTags();
    }

    public static void clearEntityTags() {
        EntityAnimationTags.clear();
    }

    public static ConditionalSwing getSwingMainhand(ResourceLocation id) {
        return SWING_MAINHAND.get(id);
    }

    public static ConditionalSwing getSwingOffhand(ResourceLocation id) {
        return SWING_OFFHAND.get(id);
    }

    public static ConditionalUse getUseMainhand(ResourceLocation id) {
        return USE_MAINHAND.get(id);
    }

    public static ConditionalUse getUseOffhand(ResourceLocation id) {
        return USE_OFFHAND.get(id);
    }

    public static ConditionalHold getHoldMainhand(ResourceLocation id) {
        return HOLD_MAINHAND.get(id);
    }

    public static ConditionalHold getHoldOffhand(ResourceLocation id) {
        return HOLD_OFFHAND.get(id);
    }

    public static ConditionArmor getArmor(ResourceLocation id) {
        return ARMOR.get(id);
    }

    public static ConditionalVehicle getVehicle(ResourceLocation id) {
        return VEHICLE.get(id);
    }

    public static ConditionalPassenger getPassenger(ResourceLocation id) {
        return PASSENGER.get(id);
    }

    public static ConditionalChair getChair(ResourceLocation id) {
        return CHAIR.get(id);
    }
}
