package com.github.tartaricacid.touhoulittlemaid.api.task.meal;

import net.minecraft.item.ItemStack;

import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;

/** PORT: upstream api/task/meal/IMaidMeal — use maid equipment slot indices for hands. */
public interface IMaidMeal {

    /** Immediate home meals receive one portion directly from their container. */
    int NO_HAND = -1;

    /** Tests a nonempty candidate without changing inventory or maid state. */
    boolean canMaidEat(EntityMaid maid, ItemStack stack, int hand);

    /**
     * Runs on the server. For a hand meal, the stack is already in the given
     * hand and the rule can consume it immediately or call {@code maid.startUsingItem(hand)}.
     * For a home meal, the stack is the portion already removed from the container.
     */
    void onMaidEat(EntityMaid maid, ItemStack stack, int hand);

    /**
     * 1.7.10 item completion hooks require a player. Return true after providing
     * custom completion, or false to let the maid apply its food or potion completion.
     */
    default boolean onMaidFinishEating(EntityMaid maid, ItemStack stack, int hand) {
        return false;
    }
}
