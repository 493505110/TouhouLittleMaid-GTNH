package com.github.tartaricacid.touhoulittlemaid.api.task.meal;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream api/task/meal/IMaidMeal — use maid equipment slot indices for hands. */
public interface IMaidMeal {

    /** Legacy sentinel for extensions that check food outside a hand; new home meals receive a real hand. */
    int NO_HAND = -1;

    /** Tests a nonempty candidate without changing inventory or maid state. */
    boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand);

    /**
     * Runs on the server. For a hand meal, the stack is already in the given
     * hand and the rule can consume it immediately or call {@code maid.startUsingItem(hand)}.
     * Home meals also use a real hand, holding one portion borrowed from their container.
     */
    void onMaidEat(EntityMaid maid, ItemStack stack, int hand);

    /**
     * 1.7.10 item completion hooks require a player. Return true after providing
     * custom completion, or false to let the maid apply its food or potion completion.
     * This adapter belongs to the use action started by the rule, including an explicit stop/restart.
     * Rechecking a running action keeps its original adapter; a nested rule that starts the action
     * keeps its own adapter when the outer callback returns.
     */
    default boolean onMaidFinishEating(EntityMaid maid, ItemStack stack, int hand) {
        return false;
    }
}
